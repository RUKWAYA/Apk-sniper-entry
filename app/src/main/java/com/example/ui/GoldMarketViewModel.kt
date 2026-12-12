package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GoldCacheDatabase
import com.example.data.remote.XausApiService
import com.example.data.repository.FetchOutcome
import com.example.data.repository.GoldMarketRepository
import com.example.domain.analysis.PerformanceCalculator
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.CachedChartSeries
import com.example.domain.model.ChartOverlays
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.FeedBanner
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.MobileSectionTab
import com.example.domain.model.PerformanceMetric
import com.example.domain.model.PriceFlashDirection
import com.example.domain.model.SpotQuote
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.util.MarketFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.ceil

data class ComputedChartAnalytics(
    val ema9: List<Double?> = emptyList(),
    val ema20: List<Double?> = emptyList(),
    val ema50: List<Double?> = emptyList(),
    val summary: TechnicalSummary = TechnicalSummary.unavailable(),
)

private data class MarketControlsState(
    val selectedAsset: MarketAsset = MarketAsset.XAU,
    val selectedTimeframe: Timeframe = Timeframe.M15,
    val overlays: ChartOverlays = ChartOverlays(),
    val isAutoRefreshEnabled: Boolean = true,
    val isDarkTheme: Boolean = true,
    val isChartExpanded: Boolean = false,
    val isIndicatorsTableExpanded: Boolean = false,
    val selectedMobileTab: MobileSectionTab = MobileSectionTab.CHART,
)

private data class SyncStatusState(
    val isInitialSpotLoading: Boolean = true,
    val isChartFetching: Boolean = false,
    val isManualRefreshing: Boolean = false,
    val lastSpotOutcome: FetchOutcome? = null,
    val lastChartOutcome: FetchOutcome? = null,
    val lastHistoryOutcome: FetchOutcome? = null,
    val rateLimitSecondsLeft: Int = 0,
    val priceFlash: PriceFlashDirection = PriceFlashDirection.NONE,
    val clockTickMillis: Long = System.currentTimeMillis(),
)

data class GoldMarketUiState(
    val selectedAsset: MarketAsset = MarketAsset.XAU,
    val selectedTimeframe: Timeframe = Timeframe.M15,
    val spotQuote: SpotQuote? = null,
    val previousClose: Double? = null,
    val history: MarketHistory? = null,
    val candles: List<GoldCandle> = emptyList(),
    val chartMeta: CachedChartSeries? = null,
    val performanceMetrics: List<PerformanceMetric> = emptyList(),
    val technicalSummary: TechnicalSummary = TechnicalSummary.unavailable(),
    val ema9: List<Double?> = emptyList(),
    val ema20: List<Double?> = emptyList(),
    val ema50: List<Double?> = emptyList(),
    val overlays: ChartOverlays = ChartOverlays(),
    val isAutoRefreshEnabled: Boolean = true,
    val isDarkTheme: Boolean = true,
    val isChartExpanded: Boolean = false,
    val isIndicatorsTableExpanded: Boolean = false,
    val selectedMobileTab: MobileSectionTab = MobileSectionTab.CHART,
    val isInitialSpotLoading: Boolean = true,
    val isChartLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val banner: FeedBanner = FeedBanner.None,
    val priceFlash: PriceFlashDirection = PriceFlashDirection.NONE,
    val nowMillis: Long = System.currentTimeMillis(),
) {
    val activeSpotPrice: Double?
        get() = spotQuote?.priceFor(selectedAsset)

    val spotVsChartBasis: Double?
        get() {
            val spot = activeSpotPrice ?: return null
            val lastCandleClose = candles.lastOrNull()?.close ?: return null
            return lastCandleClose - spot
        }

    val isUsingCachedErrorState: Boolean
        get() = banner is FeedBanner.NetworkUsingCache || banner is FeedBanner.RateLimited
}

@OptIn(ExperimentalCoroutinesApi::class)
class GoldMarketViewModel(
    application: Application,
    private val repository: GoldMarketRepository,
) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val controls = MutableStateFlow(
        MarketControlsState(
            selectedAsset = runCatching {
                MarketAsset.valueOf(prefs.getString(KEY_ASSET, MarketAsset.XAU.name) ?: MarketAsset.XAU.name)
            }.getOrDefault(MarketAsset.XAU),
            selectedTimeframe = runCatching {
                Timeframe.valueOf(prefs.getString(KEY_TIMEFRAME, Timeframe.M15.name) ?: Timeframe.M15.name)
            }.getOrDefault(Timeframe.M15),
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
        )
    )
    private val syncStatus = MutableStateFlow(SyncStatusState())

    private var lastObservedPrices = mutableMapOf<MarketAsset, Double>()
    private var flashClearJob: Job? = null
    private var chartRefreshJob: Job? = null

    private val spotFlow = repository.observeSpotQuote()
    private val activeHistoryFlow = controls
        .map { it.selectedAsset }
        .distinctUntilChanged()
        .flatMapLatest { asset ->
            when (asset) {
                MarketAsset.XAU -> repository.observeHistory()
                MarketAsset.BTC -> repository.observeCandles(MarketAsset.BTC, Timeframe.D1).map { series ->
                    PerformanceCalculator.historyFromDailyCandles(series)
                }
            }
        }
        .flowOn(Dispatchers.Default)

    private val chartSeriesFlow = controls
        .map { it.selectedAsset to it.selectedTimeframe }
        .distinctUntilChanged()
        .flatMapLatest { (asset, tf) -> repository.observeCandles(asset, tf) }

    private val analyticsFlow = chartSeriesFlow
        .map { series ->
            val candles = series.candles
            if (candles.isEmpty()) {
                ComputedChartAnalytics()
            } else {
                val closes = candles.map { it.close }
                ComputedChartAnalytics(
                    ema9 = TechnicalAnalyzer.computeEmaSeries(closes, 9),
                    ema20 = TechnicalAnalyzer.computeEmaSeries(closes, 20),
                    ema50 = TechnicalAnalyzer.computeEmaSeries(closes, 50),
                    summary = TechnicalAnalyzer.analyze(candles),
                )
            }
        }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<GoldMarketUiState> = combine(
        controls,
        syncStatus,
        spotFlow,
        activeHistoryFlow,
        combine(chartSeriesFlow, analyticsFlow) { series, analytics -> series to analytics },
    ) { ctrl, sync, spot, history, (series, analytics) ->
        val asset = ctrl.selectedAsset
        val now = sync.clockTickMillis
        val refTime = MarketFormatters.parseIsoUtcMillis(spot?.priceAsOfIso ?: spot?.updatedAtIso) ?: now
        val prevClose = PerformanceCalculator.findPreviousClose(history, refTime, is24x7Utc = asset.is24x7Utc)
        val metrics = PerformanceCalculator.computeMetrics(
            spot = spot,
            history = history,
            nowEpochMillis = refTime,
            asset = asset,
            fallbackCurrentPrice = series.candles.lastOrNull()?.close,
        )

        val banner = resolveBanner(
            rateLimitSeconds = sync.rateLimitSecondsLeft,
            spotOutcome = sync.lastSpotOutcome,
            chartOutcome = sync.lastChartOutcome,
            historyOutcome = sync.lastHistoryOutcome,
            spot = spot,
            series = series,
            hasAnyData = spot?.priceFor(asset) != null || series.candles.isNotEmpty(),
        )

        GoldMarketUiState(
            selectedAsset = asset,
            selectedTimeframe = ctrl.selectedTimeframe,
            spotQuote = spot,
            previousClose = prevClose,
            history = history,
            candles = series.candles,
            chartMeta = series,
            performanceMetrics = metrics,
            technicalSummary = analytics.summary,
            ema9 = analytics.ema9,
            ema20 = analytics.ema20,
            ema50 = analytics.ema50,
            overlays = ctrl.overlays,
            isAutoRefreshEnabled = ctrl.isAutoRefreshEnabled,
            isDarkTheme = ctrl.isDarkTheme,
            isChartExpanded = ctrl.isChartExpanded,
            isIndicatorsTableExpanded = ctrl.isIndicatorsTableExpanded,
            selectedMobileTab = ctrl.selectedMobileTab,
            isInitialSpotLoading = sync.isInitialSpotLoading && spot?.priceFor(asset) == null,
            isChartLoading = sync.isChartFetching && series.candles.isEmpty(),
            isRefreshing = sync.isManualRefreshing || sync.isChartFetching,
            banner = banner,
            priceFlash = sync.priceFlash,
            nowMillis = now,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GoldMarketUiState(
            selectedAsset = controls.value.selectedAsset,
            selectedTimeframe = controls.value.selectedTimeframe,
            isDarkTheme = controls.value.isDarkTheme,
        ),
    )

    init {
        observePriceTicksForFlash()
        observeRateLimitCooldown()
        startFreshnessClock()
        triggerInitialLoad()
    }

    private fun observePriceTicksForFlash() {
        viewModelScope.launch {
            spotFlow.collect { quote ->
                if (quote == null) return@collect
                val activeAsset = controls.value.selectedAsset
                var flashDirection: PriceFlashDirection? = null
                for (asset in MarketAsset.entries) {
                    val newPrice = quote.priceFor(asset) ?: continue
                    val prev = lastObservedPrices[asset]
                    lastObservedPrices[asset] = newPrice
                    if (asset == activeAsset && prev != null && newPrice != prev) {
                        flashDirection = if (newPrice > prev) PriceFlashDirection.UP else PriceFlashDirection.DOWN
                    }
                }
                if (flashDirection != null) {
                    syncStatus.value = syncStatus.value.copy(priceFlash = flashDirection)
                    flashClearJob?.cancel()
                    flashClearJob = launch {
                        delay(900L)
                        syncStatus.value = syncStatus.value.copy(priceFlash = PriceFlashDirection.NONE)
                    }
                }
            }
        }
    }

    private fun observeRateLimitCooldown() {
        viewModelScope.launch {
            repository.rateLimitedUntilMillis.collect { until ->
                if (until <= System.currentTimeMillis()) {
                    syncStatus.value = syncStatus.value.copy(rateLimitSecondsLeft = 0)
                    return@collect
                }
                while (true) {
                    val remainingMs = until - System.currentTimeMillis()
                    if (remainingMs <= 0L) {
                        syncStatus.value = syncStatus.value.copy(rateLimitSecondsLeft = 0)
                        break
                    }
                    val secs = ceil(remainingMs / 1_000.0).toInt()
                    syncStatus.value = syncStatus.value.copy(rateLimitSecondsLeft = secs)
                    delay(1_000L)
                }
            }
        }
    }

    private fun startFreshnessClock() {
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                syncStatus.value = syncStatus.value.copy(clockTickMillis = System.currentTimeMillis())
            }
        }
    }

    private fun triggerInitialLoad() {
        viewModelScope.launch {
            val asset = controls.value.selectedAsset
            val tf = controls.value.selectedTimeframe
            syncStatus.value = syncStatus.value.copy(isInitialSpotLoading = true, isChartFetching = true)
            val spotDeferred = async { repository.refreshSpot(force = false) }
            val historyDeferred = async { refreshHistoryFor(asset, tf, force = false) }
            val chartDeferred = async { repository.refreshChart(asset, tf, force = false) }
            val spotOutcome = spotDeferred.await()
            val historyOutcome = historyDeferred.await()
            val chartOutcome = chartDeferred.await()
            syncStatus.value = syncStatus.value.copy(
                isInitialSpotLoading = false,
                isChartFetching = false,
                lastSpotOutcome = spotOutcome,
                lastHistoryOutcome = historyOutcome,
                lastChartOutcome = chartOutcome,
                clockTickMillis = System.currentTimeMillis(),
            )
        }
    }

    private suspend fun refreshHistoryFor(
        asset: MarketAsset,
        activeTimeframe: Timeframe,
        force: Boolean,
    ): FetchOutcome = when (asset) {
        MarketAsset.XAU -> repository.refreshHistory(force = force)
        MarketAsset.BTC -> if (activeTimeframe == Timeframe.D1) {
            FetchOutcome.CacheFresh
        } else {
            repository.refreshChart(MarketAsset.BTC, Timeframe.D1, force = force)
        }
    }

    /**
     * Driven from a lifecycle-scoped LaunchedEffect so polling stops automatically when backgrounded.
     */
    suspend fun pollSpotWhileActive() {
        while (true) {
            delay(SPOT_POLL_INTERVAL_MS)
            if (controls.value.isAutoRefreshEnabled) {
                val outcome = repository.refreshSpot(force = false)
                syncStatus.value = syncStatus.value.copy(
                    isInitialSpotLoading = false,
                    lastSpotOutcome = outcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    /**
     * Driven from a lifecycle-scoped LaunchedEffect keyed on the selected asset and timeframe.
     */
    suspend fun pollChartWhileActive(asset: MarketAsset, timeframe: Timeframe) {
        while (true) {
            delay(timeframe.autoRefreshMillis)
            val current = controls.value
            if (current.isAutoRefreshEnabled && current.selectedAsset == asset && current.selectedTimeframe == timeframe) {
                val chartOutcome = repository.refreshChart(asset, timeframe, force = false)
                val historyOutcome = refreshHistoryFor(asset, timeframe, force = false)
                syncStatus.value = syncStatus.value.copy(
                    lastChartOutcome = chartOutcome,
                    lastHistoryOutcome = historyOutcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    fun selectAsset(asset: MarketAsset) {
        if (controls.value.selectedAsset == asset) return
        controls.value = controls.value.copy(selectedAsset = asset)
        prefs.edit().putString(KEY_ASSET, asset.name).apply()
        syncStatus.value = syncStatus.value.copy(priceFlash = PriceFlashDirection.NONE)
        val tf = controls.value.selectedTimeframe
        chartRefreshJob?.cancel()
        chartRefreshJob = viewModelScope.launch {
            syncStatus.value = syncStatus.value.copy(isChartFetching = true)
            val chartDeferred = async { repository.refreshChart(asset, tf, force = false) }
            val historyDeferred = async { refreshHistoryFor(asset, tf, force = false) }
            val chartOutcome = chartDeferred.await()
            val historyOutcome = historyDeferred.await()
            syncStatus.value = syncStatus.value.copy(
                isChartFetching = false,
                lastChartOutcome = chartOutcome,
                lastHistoryOutcome = historyOutcome,
                clockTickMillis = System.currentTimeMillis(),
            )
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (controls.value.selectedTimeframe == timeframe) return
        controls.value = controls.value.copy(selectedTimeframe = timeframe)
        prefs.edit().putString(KEY_TIMEFRAME, timeframe.name).apply()
        val asset = controls.value.selectedAsset
        chartRefreshJob?.cancel()
        chartRefreshJob = viewModelScope.launch {
            syncStatus.value = syncStatus.value.copy(isChartFetching = true)
            val outcome = repository.refreshChart(asset, timeframe, force = false)
            syncStatus.value = syncStatus.value.copy(
                isChartFetching = false,
                lastChartOutcome = outcome,
                clockTickMillis = System.currentTimeMillis(),
            )
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val asset = controls.value.selectedAsset
            val tf = controls.value.selectedTimeframe
            syncStatus.value = syncStatus.value.copy(isManualRefreshing = true, isChartFetching = true)
            val spotDeferred = async { repository.refreshSpot(force = true) }
            val chartDeferred = async { repository.refreshChart(asset, tf, force = true) }
            val historyDeferred = async { refreshHistoryFor(asset, tf, force = true) }
            val spotOutcome = spotDeferred.await()
            val chartOutcome = chartDeferred.await()
            val historyOutcome = historyDeferred.await()
            syncStatus.value = syncStatus.value.copy(
                isManualRefreshing = false,
                isChartFetching = false,
                isInitialSpotLoading = false,
                lastSpotOutcome = spotOutcome,
                lastChartOutcome = chartOutcome,
                lastHistoryOutcome = historyOutcome,
                clockTickMillis = System.currentTimeMillis(),
            )
        }
    }

    fun toggleAutoRefresh() {
        val next = !controls.value.isAutoRefreshEnabled
        controls.value = controls.value.copy(isAutoRefreshEnabled = next)
        if (next) {
            refreshAll()
        }
    }

    fun toggleTheme() {
        val next = !controls.value.isDarkTheme
        controls.value = controls.value.copy(isDarkTheme = next)
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
    }

    fun toggleEma9() {
        val o = controls.value.overlays
        controls.value = controls.value.copy(overlays = o.copy(showEma9 = !o.showEma9))
    }

    fun toggleEma20() {
        val o = controls.value.overlays
        controls.value = controls.value.copy(overlays = o.copy(showEma20 = !o.showEma20))
    }

    fun toggleEma50() {
        val o = controls.value.overlays
        controls.value = controls.value.copy(overlays = o.copy(showEma50 = !o.showEma50))
    }

    fun toggleVolume() {
        val o = controls.value.overlays
        controls.value = controls.value.copy(overlays = o.copy(showVolume = !o.showVolume))
    }

    fun toggleChartExpanded() {
        controls.value = controls.value.copy(isChartExpanded = !controls.value.isChartExpanded)
    }

    fun toggleIndicatorsTableExpanded() {
        controls.value = controls.value.copy(
            isIndicatorsTableExpanded = !controls.value.isIndicatorsTableExpanded
        )
    }

    fun selectMobileTab(tab: MobileSectionTab) {
        controls.value = controls.value.copy(selectedMobileTab = tab)
    }

    private fun resolveBanner(
        rateLimitSeconds: Int,
        spotOutcome: FetchOutcome?,
        chartOutcome: FetchOutcome?,
        historyOutcome: FetchOutcome?,
        spot: SpotQuote?,
        series: CachedChartSeries,
        hasAnyData: Boolean,
    ): FeedBanner {
        if (rateLimitSeconds > 0) {
            return FeedBanner.RateLimited(rateLimitSeconds)
        }
        val outcomes = listOfNotNull(spotOutcome, chartOutcome, historyOutcome)
        if (outcomes.any { it is FetchOutcome.UpstreamUnavailable }) {
            return FeedBanner.UpstreamUnavailable
        }
        if (hasAnyData && outcomes.any { it is FetchOutcome.NetworkError }) {
            return FeedBanner.NetworkUsingCache
        }
        val spotStale = spot?.dataState?.status == DataFreshnessStatus.STALE
        val chartStale = series.dataState?.status == DataFreshnessStatus.STALE
        if (spotStale || chartStale) {
            val asOf = MarketFormatters.formatIsoClockTime(
                spot?.dataState?.asOfIso ?: series.dataState?.asOfIso
            )
            return FeedBanner.StaleFeed(asOf)
        }
        return FeedBanner.None
    }

    companion object {
        private const val SPOT_POLL_INTERVAL_MS = 15_000L
        private const val PREFS_NAME = "igicwacoinfx_prefs"
        private const val KEY_ASSET = "selected_asset"
        private const val KEY_TIMEFRAME = "selected_timeframe"
        private const val KEY_DARK_THEME = "dark_theme"

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = GoldCacheDatabase.getInstance(application)
                    val api = XausApiService.create()
                    val repo = GoldMarketRepository(api = api, dao = db.goldCacheDao())
                    return GoldMarketViewModel(application = application, repository = repo) as T
                }
            }
    }
}
