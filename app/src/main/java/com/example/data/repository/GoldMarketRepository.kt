package com.example.data.repository

import com.example.data.local.CandleEntity
import com.example.data.local.DailyHistoryEntity
import com.example.data.local.GoldCacheDao
import com.example.data.local.HistoryMetaEntity
import com.example.data.local.SpotQuoteEntity
import com.example.data.local.TimeframeMetaEntity
import com.example.data.remote.RangeBoundsDto
import com.example.data.remote.XausApiService
import com.example.data.remote.YahooForexApiService
import com.example.domain.analysis.CandleResampler
import com.example.domain.analysis.CandleResampler.isValidOhlc
import com.example.domain.model.CachedChartSeries
import com.example.domain.model.DailyHistoryPoint
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.DataState
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.PriceRange
import com.example.domain.model.SpotQuote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

sealed interface FetchOutcome {
    data object Updated : FetchOutcome
    data object CacheFresh : FetchOutcome
    data class RateLimited(val untilMillis: Long) : FetchOutcome
    data object UpstreamUnavailable : FetchOutcome
    data object NetworkError : FetchOutcome
}

class GoldMarketRepository(
    private val api: XausApiService,
    private val dao: GoldCacheDao,
    private val yahooForexApi: YahooForexApiService = YahooForexApiService.create(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val requestMutex = Mutex()
    private val inFlight = mutableMapOf<String, Deferred<FetchOutcome>>()

    // Guard below XAUS CDN ceiling of 20 req/min shared across /history and /chart
    private val rateMutex = Mutex()
    private val heavyEndpointTimestamps = ArrayDeque<Long>()

    private val _rateLimitedUntilMillis = MutableStateFlow(0L)
    val rateLimitedUntilMillis: StateFlow<Long> = _rateLimitedUntilMillis.asStateFlow()

    fun observeSpotQuote(): Flow<SpotQuote?> =
        dao.observeSpotQuote().map { it?.toDomain() }

    fun observeHistory(): Flow<MarketHistory?> =
        combine(dao.observeDailyHistory(), dao.observeHistoryMeta()) { points, meta ->
            if (meta == null) return@combine null
            MarketHistory(
                points = points.map { DailyHistoryPoint(it.dateIso, it.close, it.high, it.low) },
                high52w = meta.high52w,
                low52w = meta.low52w,
                dayRange = rangeOf(meta.dayLow, meta.dayHigh),
                weekRange = rangeOf(meta.weekLow, meta.weekHigh),
                monthRange = rangeOf(meta.monthLow, meta.monthHigh),
                yearRange = rangeOf(meta.yearLow, meta.yearHigh),
                apiReturn1yPct = meta.apiReturn1yPct,
                apiReturnYtdPct = meta.apiReturnYtdPct,
                firstPartyFrom = meta.firstPartyFrom,
                updatedAtIso = meta.updatedAtIso,
                dataState = DataState(
                    status = DataFreshnessStatus.fromApi(meta.status),
                    asOfIso = meta.asOfIso,
                    source = meta.source,
                    ageSeconds = meta.ageSeconds,
                ),
                fetchedAtMillis = meta.fetchedAtMillis,
            )
        }

    fun observeCandles(asset: MarketAsset, timeframe: Timeframe): Flow<CachedChartSeries> {
        val key = timeframe.storageKeyFor(asset)
        return combine(
            dao.observeCandles(key),
            dao.observeTimeframeMeta(key),
        ) { entities, meta ->
            val rawCandles = entities.map {
                GoldCandle(
                    timestampSec = it.timestampSec,
                    open = it.open,
                    high = it.high,
                    low = it.low,
                    close = it.close,
                    volume = it.volume,
                )
            }
            val candles = if (timeframe.isResampledFromH1) {
                CandleResampler.resampleTo4Hour(rawCandles)
            } else {
                rawCandles
            }
            CachedChartSeries(
                asset = asset,
                timeframe = timeframe,
                candles = candles,
                servedRange = meta?.servedRange,
                servedInterval = if (timeframe.isResampledFromH1 && meta != null) "4h" else meta?.servedInterval,
                dataState = meta?.let {
                    DataState(
                        status = DataFreshnessStatus.fromApi(it.status),
                        asOfIso = it.asOfIso,
                        source = it.source,
                        ageSeconds = it.ageSeconds,
                    )
                },
                note = meta?.note,
                fetchedAtMillis = meta?.fetchedAtMillis,
            )
        }.flowOn(computeDispatcher)
    }

    suspend fun refreshSpot(force: Boolean = false): FetchOutcome =
        deduplicated("spot") {
            withContext(ioDispatcher) {
                try {
                    val now = clock()
                    val cached = dao.getSpotQuote()
                    val minAge = if (force) MIN_FORCE_SPOT_GAP_MS else SPOT_TTL_MS
                    val hasCachedFx = cached?.gbpUsd != null && cached.gbpJpy != null && cached.eurUsd != null
                    if (cached != null && cached.priceUsdOz > 0.0 && hasCachedFx && now - cached.fetchedAtMillis < minAge) {
                        return@withContext FetchOutcome.CacheFresh
                    }

                    val isRateLimited = now < _rateLimitedUntilMillis.value

                    coroutineScope {
                        val xausDeferred = if (!isRateLimited) {
                            async { runCatching { api.getSpot(compact = 1) }.getOrNull() }
                        } else {
                            null
                        }
                        val gbpUsdDeferred = async { fetchYahooSpotPrice(MarketAsset.GBPUSD) }
                        val gbpJpyDeferred = async { fetchYahooSpotPrice(MarketAsset.GBPJPY) }
                        val eurUsdDeferred = async { fetchYahooSpotPrice(MarketAsset.EURUSD) }

                        val response = xausDeferred?.await()
                        val freshGbpUsd = gbpUsdDeferred.await() ?: cached?.gbpUsd
                        val freshGbpJpy = gbpJpyDeferred.await() ?: cached?.gbpJpy
                        val freshEurUsd = eurUsdDeferred.await() ?: cached?.eurUsd

                        suspend fun persistFxFallback() {
                            if (freshGbpUsd == null && freshGbpJpy == null && freshEurUsd == null) return
                            if (cached != null) {
                                if (freshGbpUsd != cached.gbpUsd || freshGbpJpy != cached.gbpJpy || freshEurUsd != cached.eurUsd) {
                                    dao.upsertSpotQuote(
                                        cached.copy(
                                            gbpUsd = freshGbpUsd,
                                            gbpJpy = freshGbpJpy,
                                            eurUsd = freshEurUsd,
                                        )
                                    )
                                }
                            } else {
                                dao.upsertSpotQuote(
                                    SpotQuoteEntity(
                                        id = 0,
                                        priceUsdOz = 0.0,
                                        perGramUsd = null,
                                        perKgUsd = null,
                                        silverUsdOz = null,
                                        goldSilverRatio = null,
                                        xautUsd = null,
                                        paxgUsd = null,
                                        btcUsd = null,
                                        btcGoldOz = null,
                                        btcGoldKg = null,
                                        btcMarketCapUsd = null,
                                        goldMarketCapUsd = null,
                                        btcVsGoldMcapPct = null,
                                        bitcoinGoldParityUsd = null,
                                        gbpUsd = freshGbpUsd,
                                        gbpJpy = freshGbpJpy,
                                        eurUsd = freshEurUsd,
                                        updatedAtIso = null,
                                        priceAsOfIso = null,
                                        status = "fresh",
                                        asOfIso = null,
                                        source = "yahoo_fx",
                                        ageSeconds = 0L,
                                        fetchedAtMillis = clock(),
                                    )
                                )
                            }
                        }

                        if (isRateLimited) {
                            persistFxFallback()
                            return@coroutineScope FetchOutcome.RateLimited(_rateLimitedUntilMillis.value)
                        }

                        if (response == null) {
                            persistFxFallback()
                            return@coroutineScope FetchOutcome.NetworkError
                        }

                        when {
                            response.code() == 429 -> triggerRateLimit(now)
                            response.code() == 503 -> FetchOutcome.UpstreamUnavailable
                            response.isSuccessful -> {
                                val body = response.body() ?: return@coroutineScope FetchOutcome.UpstreamUnavailable
                                val price = body.spotUsdOz ?: body.xau?.price
                                val status = DataFreshnessStatus.fromApi(body.dataState?.status)
                                if (status == DataFreshnessStatus.UNAVAILABLE || price == null || !price.isFinite() || price <= 0.0) {
                                    return@coroutineScope FetchOutcome.UpstreamUnavailable
                                }
                                dao.upsertSpotQuote(
                                    SpotQuoteEntity(
                                        id = 0,
                                        priceUsdOz = price,
                                        perGramUsd = body.perGramUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        perKgUsd = body.perKgUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        silverUsdOz = body.silverUsdOz?.takeIf { it.isFinite() && it > 0.0 },
                                        goldSilverRatio = body.goldSilverRatio?.takeIf { it.isFinite() && it > 0.0 },
                                        xautUsd = body.xautUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        paxgUsd = body.paxgUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        btcUsd = body.btcUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        btcGoldOz = body.btcGoldOz?.takeIf { it.isFinite() && it > 0.0 },
                                        btcGoldKg = body.btcGoldKg?.takeIf { it.isFinite() && it > 0.0 },
                                        btcMarketCapUsd = body.btcMarketCapUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        goldMarketCapUsd = body.goldMarketCapUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        btcVsGoldMcapPct = body.btcVsGoldMcapPct?.takeIf { it.isFinite() && it >= 0.0 },
                                        bitcoinGoldParityUsd = body.bitcoinGoldParityUsd?.takeIf { it.isFinite() && it > 0.0 },
                                        gbpUsd = freshGbpUsd,
                                        gbpJpy = freshGbpJpy,
                                        eurUsd = freshEurUsd,
                                        updatedAtIso = body.updatedAt,
                                        priceAsOfIso = body.priceAsOf,
                                        status = body.dataState?.status ?: if (body.stale == true) "stale" else "fresh",
                                        asOfIso = body.dataState?.asOf ?: body.priceAsOf ?: body.updatedAt,
                                        source = body.dataState?.source,
                                        ageSeconds = body.dataState?.ageSeconds,
                                        fetchedAtMillis = clock(),
                                    )
                                )
                                FetchOutcome.Updated
                            }
                            else -> FetchOutcome.NetworkError
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    FetchOutcome.NetworkError
                }
            }
        }

    suspend fun refreshHistory(force: Boolean = false): FetchOutcome =
        deduplicated("history") {
            withContext(ioDispatcher) {
                try {
                    val now = clock()
                    val cached = dao.getHistoryMeta()
                    val ttl = if (force) MIN_FORCE_HEAVY_GAP_MS else HISTORY_TTL_MS
                    if (cached != null && now - cached.fetchedAtMillis < ttl) {
                        return@withContext FetchOutcome.CacheFresh
                    }
                    val blockedUntil = reserveHeavySlot(now)
                    if (blockedUntil != null) {
                        return@withContext FetchOutcome.RateLimited(blockedUntil)
                    }

                    val response = api.getHistory(days = 370)
                    when {
                        response.code() == 429 -> triggerRateLimit(clock())
                        response.code() == 503 -> FetchOutcome.UpstreamUnavailable
                        response.isSuccessful -> {
                            val body = response.body() ?: return@withContext FetchOutcome.UpstreamUnavailable
                            val status = DataFreshnessStatus.fromApi(body.dataState?.status)
                            val validPoints = body.points.orEmpty()
                                .mapNotNull { pt ->
                                    val date = pt.d?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                    val close = pt.c?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
                                    val high = pt.h?.takeIf { it.isFinite() && it > 0.0 } ?: close
                                    val low = pt.l?.takeIf { it.isFinite() && it > 0.0 } ?: close
                                    DailyHistoryEntity(
                                        dateIso = date,
                                        close = close,
                                        high = max(high, close),
                                        low = min(low, close),
                                    )
                                }
                                .distinctBy { it.dateIso }
                                .sortedBy { it.dateIso }

                            // /history returns HTTP 200 with points: [] and status=unavailable during outages
                            if (status == DataFreshnessStatus.UNAVAILABLE || validPoints.isEmpty()) {
                                return@withContext FetchOutcome.UpstreamUnavailable
                            }

                            val meta = HistoryMetaEntity(
                                id = 0,
                                high52w = body.high52w?.takeIf { it.isFinite() && it > 0.0 },
                                low52w = body.low52w?.takeIf { it.isFinite() && it > 0.0 },
                                dayLow = body.ranges?.day.validLow(),
                                dayHigh = body.ranges?.day.validHigh(),
                                weekLow = body.ranges?.week.validLow(),
                                weekHigh = body.ranges?.week.validHigh(),
                                monthLow = body.ranges?.month.validLow(),
                                monthHigh = body.ranges?.month.validHigh(),
                                yearLow = body.ranges?.year.validLow(),
                                yearHigh = body.ranges?.year.validHigh(),
                                apiReturn1yPct = body.return1yPct?.takeIf { it.isFinite() },
                                apiReturnYtdPct = body.returnYtdPct?.takeIf { it.isFinite() },
                                firstPartyFrom = body.firstPartyFrom,
                                updatedAtIso = body.updatedAt,
                                status = body.dataState?.status ?: "fresh",
                                asOfIso = body.dataState?.asOf ?: body.updatedAt,
                                source = body.dataState?.source,
                                ageSeconds = body.dataState?.ageSeconds,
                                fetchedAtMillis = clock(),
                            )
                            dao.replaceHistory(validPoints, meta)
                            FetchOutcome.Updated
                        }
                        else -> FetchOutcome.NetworkError
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    FetchOutcome.NetworkError
                }
            }
        }

    suspend fun refreshChart(
        asset: MarketAsset,
        timeframe: Timeframe,
        force: Boolean = false,
    ): FetchOutcome {
        val key = timeframe.storageKeyFor(asset)
        return deduplicated("chart_$key") {
            withContext(ioDispatcher) {
                try {
                    val now = clock()
                    val cachedMeta = dao.getTimeframeMeta(key)
                    val cachedCount = if (cachedMeta != null) dao.countCandles(key) else 0
                    val ttl = if (force) MIN_FORCE_HEAVY_GAP_MS else timeframe.cacheTtlMillis
                    if (cachedMeta != null && cachedCount > 0 && now - cachedMeta.fetchedAtMillis < ttl) {
                        return@withContext FetchOutcome.CacheFresh
                    }
                    if (asset.isForex) {
                        return@withContext refreshForexChart(asset, timeframe, key)
                    }
                    val blockedUntil = reserveHeavySlot(now)
                    if (blockedUntil != null) {
                        return@withContext FetchOutcome.RateLimited(blockedUntil)
                    }

                    val response = api.getChart(
                        symbol = asset.apiSymbol,
                        range = timeframe.apiRange,
                        interval = timeframe.apiInterval,
                    )
                    when {
                        response.code() == 429 -> triggerRateLimit(clock())
                        response.code() == 503 -> FetchOutcome.UpstreamUnavailable
                        response.isSuccessful -> {
                            val body = response.body() ?: return@withContext FetchOutcome.UpstreamUnavailable
                            val status = DataFreshnessStatus.fromApi(body.dataState?.status)
                            val validCandles = body.points.orEmpty()
                                .mapNotNull { pt ->
                                    val t = pt.t ?: return@mapNotNull null
                                    val o = pt.o ?: return@mapNotNull null
                                    val h = pt.h ?: return@mapNotNull null
                                    val l = pt.l ?: return@mapNotNull null
                                    val c = pt.c ?: return@mapNotNull null
                                    val v = (pt.v ?: 0.0).coerceAtLeast(0.0)
                                    val normalizedHigh = max(max(o, c), max(h, l))
                                    val normalizedLow = min(min(o, c), min(h, l))
                                    val domain = GoldCandle(t, o, normalizedHigh, normalizedLow, c, v)
                                    if (!domain.isValidOhlc()) return@mapNotNull null
                                    CandleEntity(
                                        storageKey = key,
                                        timestampSec = domain.timestampSec,
                                        open = domain.open,
                                        high = domain.high,
                                        low = domain.low,
                                        close = domain.close,
                                        volume = domain.volume,
                                    )
                                }
                                .associateBy { it.timestampSec }
                                .values
                                .sortedBy { it.timestampSec }

                            if (status == DataFreshnessStatus.UNAVAILABLE || validCandles.isEmpty()) {
                                return@withContext FetchOutcome.UpstreamUnavailable
                            }

                            val meta = TimeframeMetaEntity(
                                storageKey = key,
                                servedRange = body.range ?: timeframe.apiRange,
                                servedInterval = body.interval ?: timeframe.apiInterval,
                                status = body.dataState?.status ?: "fresh",
                                asOfIso = body.dataState?.asOf,
                                source = body.dataState?.source,
                                ageSeconds = body.dataState?.ageSeconds,
                                note = body.note,
                                fetchedAtMillis = clock(),
                            )
                            dao.replaceSeries(key, validCandles, meta)
                            FetchOutcome.Updated
                        }
                        else -> FetchOutcome.NetworkError
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    FetchOutcome.NetworkError
                }
            }
        }
    }

    private suspend fun fetchYahooSpotPrice(asset: MarketAsset): Double? = try {
        val response = yahooForexApi.getForexChart(
            symbol = asset.apiSymbol,
            range = "1d",
            interval = "15m",
        )
        if (!response.isSuccessful) {
            null
        } else {
            val result = response.body()?.chart?.result?.firstOrNull()
            val metaPrice = result?.meta?.regularMarketPrice?.takeIf { it.isFinite() && it > 0.0 }
            metaPrice ?: result?.indicators?.quote?.firstOrNull()?.close
                ?.lastOrNull { it != null && it.isFinite() && it > 0.0 }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        null
    }

    private suspend fun refreshForexChart(
        asset: MarketAsset,
        timeframe: Timeframe,
        storageKey: String,
    ): FetchOutcome = try {
        val response = yahooForexApi.getForexChart(
            symbol = asset.apiSymbol,
            range = timeframe.apiRange,
            interval = timeframe.apiInterval,
        )
        when {
            response.code() == 429 -> FetchOutcome.UpstreamUnavailable
            response.code() == 503 -> FetchOutcome.UpstreamUnavailable
            response.isSuccessful -> {
                val result = response.body()?.chart?.result?.firstOrNull()
                    ?: return FetchOutcome.UpstreamUnavailable
                val timestamps = result.timestamp.orEmpty()
                val quote = result.indicators?.quote?.firstOrNull()
                    ?: return FetchOutcome.UpstreamUnavailable
                val opens = quote.open.orEmpty()
                val highs = quote.high.orEmpty()
                val lows = quote.low.orEmpty()
                val closes = quote.close.orEmpty()
                val volumes = quote.volume.orEmpty()

                val validCandles = ArrayList<CandleEntity>(timestamps.size)
                for (i in timestamps.indices) {
                    val t = timestamps[i]
                    val c = closes.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: continue
                    val o = opens.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: c
                    val rawH = highs.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: max(o, c)
                    val rawL = lows.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: min(o, c)
                    val normalizedHigh = max(max(o, c), max(rawH, rawL))
                    val normalizedLow = min(min(o, c), min(rawH, rawL))
                    val v = (volumes.getOrNull(i) ?: 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
                    val domain = GoldCandle(t, o, normalizedHigh, normalizedLow, c, v)
                    if (!domain.isValidOhlc()) continue
                    validCandles.add(
                        CandleEntity(
                            storageKey = storageKey,
                            timestampSec = domain.timestampSec,
                            open = domain.open,
                            high = domain.high,
                            low = domain.low,
                            close = domain.close,
                            volume = domain.volume,
                        )
                    )
                }

                val deduped = validCandles
                    .associateBy { it.timestampSec }
                    .values
                    .sortedBy { it.timestampSec }

                if (deduped.isEmpty()) {
                    return FetchOutcome.UpstreamUnavailable
                }

                val meta = TimeframeMetaEntity(
                    storageKey = storageKey,
                    servedRange = timeframe.apiRange,
                    servedInterval = timeframe.apiInterval,
                    status = "fresh",
                    asOfIso = null,
                    source = "yahoo_fx",
                    ageSeconds = 0L,
                    note = null,
                    fetchedAtMillis = clock(),
                )
                dao.replaceSeries(storageKey, deduped, meta)

                val latestSpot = result.meta?.regularMarketPrice?.takeIf { it.isFinite() && it > 0.0 }
                    ?: deduped.lastOrNull()?.close
                if (latestSpot != null && latestSpot > 0.0) {
                    dao.getSpotQuote()?.let { existing ->
                        val updated = when (asset) {
                            MarketAsset.GBPUSD -> existing.copy(gbpUsd = latestSpot)
                            MarketAsset.GBPJPY -> existing.copy(gbpJpy = latestSpot)
                            MarketAsset.EURUSD -> existing.copy(eurUsd = latestSpot)
                            else -> existing
                        }
                        if (updated != existing) {
                            dao.upsertSpotQuote(updated)
                        }
                    }
                }
                FetchOutcome.Updated
            }
            else -> FetchOutcome.NetworkError
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        FetchOutcome.NetworkError
    }

    private suspend fun deduplicated(
        key: String,
        block: suspend () -> FetchOutcome,
    ): FetchOutcome = coroutineScope {
        val existingOrNew = requestMutex.withLock {
            val active = inFlight[key]
            if (active != null && active.isActive) {
                active
            } else {
                val created = async { block() }
                inFlight[key] = created
                created
            }
        }
        try {
            existingOrNew.await()
        } finally {
            requestMutex.withLock {
                if (inFlight[key] === existingOrNew) {
                    inFlight.remove(key)
                }
            }
        }
    }

    private suspend fun reserveHeavySlot(now: Long): Long? = rateMutex.withLock {
        if (now < _rateLimitedUntilMillis.value) {
            return@withLock _rateLimitedUntilMillis.value
        }
        while (heavyEndpointTimestamps.isNotEmpty() && now - heavyEndpointTimestamps.first() >= RATE_WINDOW_MS) {
            heavyEndpointTimestamps.removeFirst()
        }
        if (heavyEndpointTimestamps.size >= MAX_HEAVY_REQUESTS_PER_WINDOW) {
            val retryAt = heavyEndpointTimestamps.first() + RATE_WINDOW_MS
            _rateLimitedUntilMillis.value = retryAt
            return@withLock retryAt
        }
        heavyEndpointTimestamps.addLast(now)
        if (_rateLimitedUntilMillis.value != 0L && now >= _rateLimitedUntilMillis.value) {
            _rateLimitedUntilMillis.value = 0L
        }
        null
    }

    private suspend fun triggerRateLimit(now: Long): FetchOutcome.RateLimited = rateMutex.withLock {
        val until = now + SERVER_RATE_LIMIT_COOLDOWN_MS
        _rateLimitedUntilMillis.value = until
        FetchOutcome.RateLimited(until)
    }

    private fun SpotQuoteEntity.toDomain() = SpotQuote(
        priceUsdOz = priceUsdOz,
        perGramUsd = perGramUsd,
        perKgUsd = perKgUsd,
        silverUsdOz = silverUsdOz,
        goldSilverRatio = goldSilverRatio,
        xautUsd = xautUsd,
        paxgUsd = paxgUsd,
        btcUsd = btcUsd,
        btcGoldOz = btcGoldOz,
        btcGoldKg = btcGoldKg,
        btcMarketCapUsd = btcMarketCapUsd,
        goldMarketCapUsd = goldMarketCapUsd,
        btcVsGoldMcapPct = btcVsGoldMcapPct,
        bitcoinGoldParityUsd = bitcoinGoldParityUsd,
        gbpUsd = gbpUsd,
        gbpJpy = gbpJpy,
        eurUsd = eurUsd,
        updatedAtIso = updatedAtIso,
        priceAsOfIso = priceAsOfIso,
        dataState = DataState(
            status = DataFreshnessStatus.fromApi(status),
            asOfIso = asOfIso,
            source = source,
            ageSeconds = ageSeconds,
        ),
        fetchedAtMillis = fetchedAtMillis,
    )

    private fun rangeOf(low: Double?, high: Double?): PriceRange? {
        if (low == null || high == null || low <= 0.0 || high <= 0.0) return null
        return PriceRange(min(low, high), max(low, high))
    }

    private fun RangeBoundsDto?.validLow(): Double? =
        this?.low?.takeIf { it.isFinite() && it > 0.0 }

    private fun RangeBoundsDto?.validHigh(): Double? =
        this?.high?.takeIf { it.isFinite() && it > 0.0 }

    companion object {
        private const val SPOT_TTL_MS = 12_000L
        private const val HISTORY_TTL_MS = 10 * 60_000L
        private const val MIN_FORCE_SPOT_GAP_MS = 3_000L
        private const val MIN_FORCE_HEAVY_GAP_MS = 8_000L
        private const val RATE_WINDOW_MS = 60_000L
        private const val MAX_HEAVY_REQUESTS_PER_WINDOW = 16
        private const val SERVER_RATE_LIMIT_COOLDOWN_MS = 60_000L
    }
}
