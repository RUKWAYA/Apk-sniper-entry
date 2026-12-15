package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GoldCacheDatabase
import com.example.data.remote.XausApiService
import com.example.data.remote.YahooForexApiService
import com.example.data.repository.FetchOutcome
import com.example.data.repository.GoldMarketRepository
import com.example.domain.analysis.PerformanceCalculator
import com.example.domain.analysis.RiskCalculator
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.CachedChartSeries
import com.example.domain.model.ChartOverlays
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.FeedBanner
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.MobileSectionTab
import com.example.domain.model.MultiTimeframeConsensus
import com.example.domain.model.PerformanceMetric
import com.example.domain.model.PriceFlashDirection
import com.example.domain.model.RiskCalculationResult
import com.example.domain.model.RiskInputState
import com.example.domain.model.SignalAction
import com.example.domain.model.SpotQuote
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.domain.model.TradeDirection
import com.example.util.MarketFormatters
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val atr14: Double? = null,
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
    val riskInput: RiskInputState = RiskInputState(),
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
    val multiTimeframeConsensus: MultiTimeframeConsensus = MultiTimeframeConsensus.unavailable(),
    val ema9: List<Double?> = emptyList(),
    val ema20: List<Double?> = emptyList(),
    val ema50: List<Double?> = emptyList(),
    val atr14: Double? = null,
    val overlays: ChartOverlays = ChartOverlays(),
    val isAutoRefreshEnabled: Boolean = true,
    val isDarkTheme: Boolean = true,
    val isChartExpanded: Boolean = false,
    val isIndicatorsTableExpanded: Boolean = false,
    val selectedMobileTab: MobileSectionTab = MobileSectionTab.CHART,
    val riskInput: RiskInputState = RiskInputState(),
    val riskResult: RiskCalculationResult = RiskCalculator.calculate(
        asset = MarketAsset.XAU,
        input = RiskInputState(),
        liveSpotPrice = null,
    ),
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
            riskInput = RiskInputState(
                accountBalanceInput = prefs.getString(KEY_RISK_BALANCE, "1000") ?: "1000",
                riskPercentInput = prefs.getString(KEY_RISK_PERCENT, "1.0") ?: "1.0",
                leverage = prefs.getInt(KEY_RISK_LEVERAGE, 20).coerceIn(1, 200),
            ),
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
                MarketAsset.BTC,
                MarketAsset.GBPUSD,
                MarketAsset.GBPJPY,
                MarketAsset.EURUSD -> repository.observeCandles(asset, Timeframe.D1).map { series ->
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
                    atr14 = TechnicalAnalyzer.computeAtr(candles, 14),
                    summary = TechnicalAnalyzer.analyze(candles),
                )
            }
        }
        .flowOn(Dispatchers.Default)

    private val multiTfConsensusFlow = controls
        .map { it.selectedAsset }
        .distinctUntilChanged()
        .flatMapLatest { asset ->
            combine(
                repository.observeCandles(asset, Timeframe.M1),
                repository.observeCandles(asset, Timeframe.M5),
                repository.observeCandles(asset, Timeframe.M15),
                repository.observeCandles(asset, Timeframe.H1),
            ) { s1, s5, s15, s60 ->
                TechnicalAnalyzer.evaluateMultiTimeframeConsensus(
                    mapOf(
                        Timeframe.M1 to s1.candles,
                        Timeframe.M5 to s5.candles,
                        Timeframe.M15 to s15.candles,
                        Timeframe.H1 to s60.candles,
                    )
                )
            }
        }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<GoldMarketUiState> = combine(
        controls,
        syncStatus,
        spotFlow,
        activeHistoryFlow,
        combine(chartSeriesFlow, analyticsFlow, multiTfConsensusFlow) { series, analytics, consensus ->
            Triple(series, analytics, consensus)
        },
    ) { ctrl, sync, spot, history, (series, analytics, consensus) ->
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

        val liveAssetPrice = spot?.priceFor(asset) ?: series.candles.lastOrNull()?.close
        val usdJpyRate = spot?.gbpJpy?.let { gj ->
            spot.gbpUsd?.takeIf { it > 0.0 }?.let { gu -> gj / gu }
        }
        val riskResult = RiskCalculator.calculate(
            asset = asset,
            input = ctrl.riskInput,
            liveSpotPrice = liveAssetPrice,
            usdJpyRate = usdJpyRate,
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
            multiTimeframeConsensus = consensus,
            ema9 = analytics.ema9,
            ema20 = analytics.ema20,
            ema50 = analytics.ema50,
            atr14 = analytics.atr14,
            overlays = ctrl.overlays,
            isAutoRefreshEnabled = ctrl.isAutoRefreshEnabled,
            isDarkTheme = ctrl.isDarkTheme,
            isChartExpanded = ctrl.isChartExpanded,
            isIndicatorsTableExpanded = ctrl.isIndicatorsTableExpanded,
            selectedMobileTab = ctrl.selectedMobileTab,
            riskInput = ctrl.riskInput,
            riskResult = riskResult,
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
            try {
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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep UI alive if local cache flow encounters an OEM SQLite error
            }
        }
    }

    private fun observeRateLimitCooldown() {
        viewModelScope.launch {
            try {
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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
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
            try {
                val (spotOutcome, historyOutcome, chartOutcome) = coroutineScope {
                    val spotDeferred = async { repository.refreshSpot(force = false) }
                    val historyDeferred = async { refreshHistoryFor(asset, tf, force = false) }
                    val chartDeferred = async { repository.refreshChart(asset, tf, force = false) }
                    val mtfDeferred = async { refreshConfirmationTimeframes(asset, excluding = tf, force = false) }
                    val s = spotDeferred.await()
                    val h = historyDeferred.await()
                    val c = chartDeferred.await()
                    mtfDeferred.await()
                    Triple(s, h, c)
                }
                syncStatus.value = syncStatus.value.copy(
                    isInitialSpotLoading = false,
                    isChartFetching = false,
                    lastSpotOutcome = spotOutcome,
                    lastHistoryOutcome = historyOutcome,
                    lastChartOutcome = chartOutcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                syncStatus.value = syncStatus.value.copy(
                    isInitialSpotLoading = false,
                    isChartFetching = false,
                    lastSpotOutcome = FetchOutcome.NetworkError,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    private suspend fun refreshConfirmationTimeframes(
        asset: MarketAsset,
        excluding: Timeframe? = null,
        force: Boolean = false,
    ) {
        for (reqTf in MultiTimeframeConsensus.REQUIRED_TIMEFRAMES) {
            if (reqTf == excluding) continue
            repository.refreshChart(asset, reqTf, force = force)
        }
    }

    private suspend fun refreshHistoryFor(
        asset: MarketAsset,
        activeTimeframe: Timeframe,
        force: Boolean,
    ): FetchOutcome = when (asset) {
        MarketAsset.XAU -> repository.refreshHistory(force = force)
        MarketAsset.BTC,
        MarketAsset.GBPUSD,
        MarketAsset.GBPJPY,
        MarketAsset.EURUSD -> if (activeTimeframe == Timeframe.D1) {
            FetchOutcome.CacheFresh
        } else {
            repository.refreshChart(asset, Timeframe.D1, force = force)
        }
    }

    /**
     * Driven from a lifecycle-scoped LaunchedEffect so polling stops automatically when backgrounded.
     */
    suspend fun pollSpotWhileActive() {
        while (true) {
            delay(SPOT_POLL_INTERVAL_MS)
            if (controls.value.isAutoRefreshEnabled) {
                val outcome = try {
                    repository.refreshSpot(force = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    FetchOutcome.NetworkError
                }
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
     * Refreshes both the active timeframe and the 4 confirmation timeframes (1m, 5m, 15m, 1h).
     */
    suspend fun pollChartWhileActive(asset: MarketAsset, timeframe: Timeframe) {
        val pollDelayMs = minOf(timeframe.autoRefreshMillis, 30_000L)
        while (true) {
            delay(pollDelayMs)
            val current = controls.value
            if (current.isAutoRefreshEnabled && current.selectedAsset == asset && current.selectedTimeframe == timeframe) {
                val (chartOutcome, historyOutcome) = try {
                    coroutineScope {
                        val c = repository.refreshChart(asset, timeframe, force = false)
                        val h = refreshHistoryFor(asset, timeframe, force = false)
                        refreshConfirmationTimeframes(asset, excluding = timeframe, force = false)
                        c to h
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    FetchOutcome.NetworkError to FetchOutcome.NetworkError
                }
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
        controls.value = controls.value.copy(
            selectedAsset = asset,
            riskInput = controls.value.riskInput.copy(
                entryPriceInput = "",
                stopLossInput = "",
                takeProfitInput = "",
                useLiveEntryAutomatically = true,
            ),
        )
        prefs.edit().putString(KEY_ASSET, asset.name).apply()
        syncStatus.value = syncStatus.value.copy(priceFlash = PriceFlashDirection.NONE)
        val tf = controls.value.selectedTimeframe
        chartRefreshJob?.cancel()
        chartRefreshJob = viewModelScope.launch {
            syncStatus.value = syncStatus.value.copy(isChartFetching = true)
            try {
                val (chartOutcome, historyOutcome) = coroutineScope {
                    val chartDeferred = async { repository.refreshChart(asset, tf, force = false) }
                    val historyDeferred = async { refreshHistoryFor(asset, tf, force = false) }
                    val mtfDeferred = async { refreshConfirmationTimeframes(asset, excluding = tf, force = false) }
                    val c = chartDeferred.await()
                    val h = historyDeferred.await()
                    mtfDeferred.await()
                    c to h
                }
                syncStatus.value = syncStatus.value.copy(
                    isChartFetching = false,
                    lastChartOutcome = chartOutcome,
                    lastHistoryOutcome = historyOutcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                syncStatus.value = syncStatus.value.copy(
                    isChartFetching = false,
                    lastChartOutcome = FetchOutcome.NetworkError,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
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
            try {
                val outcome = coroutineScope {
                    val c = repository.refreshChart(asset, timeframe, force = false)
                    refreshConfirmationTimeframes(asset, excluding = timeframe, force = false)
                    c
                }
                syncStatus.value = syncStatus.value.copy(
                    isChartFetching = false,
                    lastChartOutcome = outcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                syncStatus.value = syncStatus.value.copy(
                    isChartFetching = false,
                    lastChartOutcome = FetchOutcome.NetworkError,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val asset = controls.value.selectedAsset
            val tf = controls.value.selectedTimeframe
            syncStatus.value = syncStatus.value.copy(isManualRefreshing = true, isChartFetching = true)
            try {
                val (spotOutcome, chartOutcome, historyOutcome) = coroutineScope {
                    val spotDeferred = async { repository.refreshSpot(force = true) }
                    val chartDeferred = async { repository.refreshChart(asset, tf, force = true) }
                    val historyDeferred = async { refreshHistoryFor(asset, tf, force = true) }
                    val mtfDeferred = async { refreshConfirmationTimeframes(asset, excluding = tf, force = true) }
                    val s = spotDeferred.await()
                    val c = chartDeferred.await()
                    val h = historyDeferred.await()
                    mtfDeferred.await()
                    Triple(s, c, h)
                }
                syncStatus.value = syncStatus.value.copy(
                    isManualRefreshing = false,
                    isChartFetching = false,
                    isInitialSpotLoading = false,
                    lastSpotOutcome = spotOutcome,
                    lastChartOutcome = chartOutcome,
                    lastHistoryOutcome = historyOutcome,
                    clockTickMillis = System.currentTimeMillis(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                syncStatus.value = syncStatus.value.copy(
                    isManualRefreshing = false,
                    isChartFetching = false,
                    isInitialSpotLoading = false,
                    lastSpotOutcome = FetchOutcome.NetworkError,
                    clockTickMillis = System.currentTimeMillis(),
                )
            }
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

    fun updateAccountBalance(raw: String) {
        val sanitized = filterDecimalInput(raw)
        val current = controls.value.riskInput
        controls.value = controls.value.copy(
            riskInput = current.copy(accountBalanceInput = sanitized),
        )
        prefs.edit().putString(KEY_RISK_BALANCE, sanitized).apply()
    }

    fun updateRiskPercent(raw: String) {
        val sanitized = filterDecimalInput(raw)
        val current = controls.value.riskInput
        controls.value = controls.value.copy(
            riskInput = current.copy(riskPercentInput = sanitized),
        )
        prefs.edit().putString(KEY_RISK_PERCENT, sanitized).apply()
    }

    fun updateRiskLeverage(leverage: Int) {
        val clamped = leverage.coerceIn(1, 200)
        controls.value = controls.value.copy(
            riskInput = controls.value.riskInput.copy(leverage = clamped),
        )
        prefs.edit().putInt(KEY_RISK_LEVERAGE, clamped).apply()
    }

    fun updateRiskDirection(direction: TradeDirection) {
        val current = controls.value.riskInput
        if (current.direction == direction) return
        val entry = effectiveEntryPrice()
        val oldSl = RiskCalculator.parsePositiveDouble(current.stopLossInput)
        val oldTp = RiskCalculator.parsePositiveDouble(current.takeProfitInput)

        val asset = controls.value.selectedAsset
        val newSl = if (entry != null && oldSl != null) {
            val dist = abs(entry - oldSl)
            formatPriceInput(if (direction == TradeDirection.BUY) entry - dist else entry + dist, asset)
        } else {
            current.stopLossInput
        }
        val newTp = if (entry != null && oldTp != null) {
            val dist = abs(oldTp - entry)
            formatPriceInput(if (direction == TradeDirection.BUY) entry + dist else entry - dist, asset)
        } else {
            current.takeProfitInput
        }
        controls.value = controls.value.copy(
            riskInput = current.copy(
                direction = direction,
                stopLossInput = newSl,
                takeProfitInput = newTp,
            ),
        )
    }

    fun syncRiskFromTechnicalSignal() {
        val summary = uiState.value.technicalSummary
        val dir = when (summary.action) {
            SignalAction.SELL, SignalAction.STRONG_SELL -> TradeDirection.SELL
            else -> TradeDirection.BUY
        }
        updateRiskDirection(dir)
        val atr = uiState.value.atr14
        if (atr != null && atr > 0.0) {
            applyStopLossDistance(atr * 1.5, rrMultiple = 2.0)
        }
    }

    fun updateEntryPrice(raw: String) {
        val sanitized = filterDecimalInput(raw)
        controls.value = controls.value.copy(
            riskInput = controls.value.riskInput.copy(
                entryPriceInput = sanitized,
                useLiveEntryAutomatically = false,
            ),
        )
    }

    fun useLiveEntryPrice() {
        val asset = controls.value.selectedAsset
        val live = uiState.value.activeSpotPrice ?: uiState.value.candles.lastOrNull()?.close
        controls.value = controls.value.copy(
            riskInput = controls.value.riskInput.copy(
                entryPriceInput = live?.let { formatPriceInput(it, asset) } ?: "",
                useLiveEntryAutomatically = true,
            ),
        )
    }

    fun updateStopLossPrice(raw: String) {
        val sanitized = filterDecimalInput(raw)
        controls.value = controls.value.copy(
            riskInput = controls.value.riskInput.copy(stopLossInput = sanitized),
        )
    }

    fun updateTakeProfitPrice(raw: String) {
        val sanitized = filterDecimalInput(raw)
        controls.value = controls.value.copy(
            riskInput = controls.value.riskInput.copy(takeProfitInput = sanitized),
        )
    }

    fun applyStopLossDistance(distance: Double, rrMultiple: Double? = null) {
        if (!distance.isFinite() || distance <= 0.0) return
        val asset = controls.value.selectedAsset
        val entry = effectiveEntryPrice() ?: return
        val current = controls.value.riskInput
        val minPriceFloor = asset.pipSize
        val sl = if (current.direction == TradeDirection.BUY) {
            (entry - distance).coerceAtLeast(minPriceFloor)
        } else {
            entry + distance
        }
        val tp = if (rrMultiple != null) {
            if (current.direction == TradeDirection.BUY) {
                entry + distance * rrMultiple
            } else {
                (entry - distance * rrMultiple).coerceAtLeast(minPriceFloor)
            }
        } else {
            RiskCalculator.parsePositiveDouble(current.takeProfitInput)
        }
        controls.value = controls.value.copy(
            riskInput = current.copy(
                entryPriceInput = if (current.useLiveEntryAutomatically) formatPriceInput(entry, asset) else current.entryPriceInput,
                stopLossInput = formatPriceInput(sl, asset),
                takeProfitInput = tp?.let { formatPriceInput(it, asset) } ?: current.takeProfitInput,
            ),
        )
    }

    fun applyRewardRatio(rrMultiple: Double) {
        val asset = controls.value.selectedAsset
        val entry = effectiveEntryPrice() ?: return
        val current = controls.value.riskInput
        val sl = RiskCalculator.parsePositiveDouble(current.stopLossInput) ?: return
        val slDist = abs(entry - sl)
        if (slDist <= 0.0) return
        val minPriceFloor = asset.pipSize
        val tp = if (current.direction == TradeDirection.BUY) {
            entry + slDist * rrMultiple
        } else {
            (entry - slDist * rrMultiple).coerceAtLeast(minPriceFloor)
        }
        controls.value = controls.value.copy(
            riskInput = current.copy(takeProfitInput = formatPriceInput(tp, asset)),
        )
    }

    private fun effectiveEntryPrice(): Double? {
        val current = controls.value.riskInput
        val live = uiState.value.activeSpotPrice ?: uiState.value.candles.lastOrNull()?.close
        return if (current.useLiveEntryAutomatically) {
            live ?: RiskCalculator.parsePositiveDouble(current.entryPriceInput)
        } else {
            RiskCalculator.parsePositiveDouble(current.entryPriceInput) ?: live
        }
    }

    private fun filterDecimalInput(raw: String): String {
        val out = StringBuilder(raw.length)
        var dotSeen = false
        for (ch in raw) {
            when {
                ch.isDigit() -> out.append(ch)
                ch == '.' && !dotSeen -> {
                    dotSeen = true
                    if (out.isEmpty()) out.append('0')
                    out.append('.')
                }
            }
        }
        return out.toString()
    }

    private fun formatPriceInput(value: Double, asset: MarketAsset): String =
        String.format(Locale.US, "%.${asset.priceDecimals}f", value)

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
        private const val KEY_RISK_BALANCE = "risk_balance"
        private const val KEY_RISK_PERCENT = "risk_percent"
        private const val KEY_RISK_LEVERAGE = "risk_leverage"

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = GoldCacheDatabase.getInstance(application)
                    val api = XausApiService.create()
                    val yahooForexApi = YahooForexApiService.create()
                    val repo = GoldMarketRepository(
                        api = api,
                        dao = db.goldCacheDao(),
                        yahooForexApi = yahooForexApi,
                    )
                    return GoldMarketViewModel(application = application, repository = repo) as T
                }
            }
    }
}
