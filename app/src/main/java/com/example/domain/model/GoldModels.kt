package com.example.domain.model

enum class MarketAsset(
    val apiSymbol: String,
    val pairLabel: String,
    val mtSymbol: String,
    val displayName: String,
    val quoteUnit: String,
    val priceDecimals: Int,
    val pipSize: Double,
    val is24x7Utc: Boolean,
    val isForex: Boolean = false,
) {
    XAU(
        apiSymbol = "xau",
        pairLabel = "XAU/USD",
        mtSymbol = "XAUUSD",
        displayName = "Gold Spot · US Dollar",
        quoteUnit = "USD / troy oz",
        priceDecimals = 2,
        pipSize = 0.10,
        is24x7Utc = false,
    ),
    BTC(
        apiSymbol = "bitcoin",
        pairLabel = "BTC/USD",
        mtSymbol = "BTCUSD",
        displayName = "Bitcoin · US Dollar",
        quoteUnit = "USD / BTC",
        priceDecimals = 2,
        pipSize = 1.0,
        is24x7Utc = true,
    ),
    GBPUSD(
        apiSymbol = "GBPUSD=X",
        pairLabel = "GBP/USD",
        mtSymbol = "GBPUSD",
        displayName = "British Pound · US Dollar",
        quoteUnit = "USD / GBP",
        priceDecimals = 5,
        pipSize = 0.0001,
        is24x7Utc = false,
        isForex = true,
    ),
    GBPJPY(
        apiSymbol = "GBPJPY=X",
        pairLabel = "GBP/JPY",
        mtSymbol = "GBPJPY",
        displayName = "British Pound · Japanese Yen",
        quoteUnit = "JPY / GBP",
        priceDecimals = 3,
        pipSize = 0.01,
        is24x7Utc = false,
        isForex = true,
    ),
    EURUSD(
        apiSymbol = "EURUSD=X",
        pairLabel = "EUR/USD",
        mtSymbol = "EURUSD",
        displayName = "Euro · US Dollar",
        quoteUnit = "USD / EUR",
        priceDecimals = 5,
        pipSize = 0.0001,
        is24x7Utc = false,
        isForex = true,
    ),
}

enum class Timeframe(
    val label: String,
    val apiRange: String,
    val apiInterval: String,
    val storageKey: String,
    val cacheTtlMillis: Long,
    val autoRefreshMillis: Long,
    val bucketSeconds: Long,
    val defaultVisibleBars: Int,
    val isResampledFromH1: Boolean = false,
) {
    M1(
        label = "M1",
        apiRange = "1d",
        apiInterval = "1m",
        storageKey = "xau_1d_1m",
        cacheTtlMillis = 30_000L,
        autoRefreshMillis = 35_000L,
        bucketSeconds = 60L,
        defaultVisibleBars = 70,
    ),
    M5(
        label = "M5",
        apiRange = "5d",
        apiInterval = "5m",
        storageKey = "xau_5d_5m",
        cacheTtlMillis = 60_000L,
        autoRefreshMillis = 60_000L,
        bucketSeconds = 300L,
        defaultVisibleBars = 72,
    ),
    M15(
        label = "M15",
        apiRange = "5d",
        apiInterval = "15m",
        storageKey = "xau_5d_15m",
        cacheTtlMillis = 120_000L,
        autoRefreshMillis = 90_000L,
        bucketSeconds = 900L,
        defaultVisibleBars = 72,
    ),
    M30(
        label = "M30",
        apiRange = "1mo",
        apiInterval = "30m",
        storageKey = "xau_1mo_30m",
        cacheTtlMillis = 180_000L,
        autoRefreshMillis = 120_000L,
        bucketSeconds = 1_800L,
        defaultVisibleBars = 72,
    ),
    H1(
        label = "H1",
        apiRange = "3mo",
        apiInterval = "1h",
        storageKey = "xau_3mo_1h",
        cacheTtlMillis = 240_000L,
        autoRefreshMillis = 150_000L,
        bucketSeconds = 3_600L,
        defaultVisibleBars = 76,
    ),
    H4(
        label = "H4",
        apiRange = "3mo",
        apiInterval = "1h",
        storageKey = "xau_3mo_1h", // Shares real H1 cache & aggregates into UTC 4-hour candles
        cacheTtlMillis = 240_000L,
        autoRefreshMillis = 180_000L,
        bucketSeconds = 14_400L,
        defaultVisibleBars = 72,
        isResampledFromH1 = true,
    ),
    D1(
        label = "D1",
        apiRange = "2y",
        apiInterval = "1d",
        storageKey = "xau_2y_1d",
        cacheTtlMillis = 480_000L,
        autoRefreshMillis = 300_000L,
        bucketSeconds = 86_400L,
        defaultVisibleBars = 80,
    ),
    W1(
        label = "W1",
        apiRange = "5y",
        apiInterval = "1wk",
        storageKey = "xau_5y_1wk",
        cacheTtlMillis = 900_000L,
        autoRefreshMillis = 300_000L,
        bucketSeconds = 604_800L,
        defaultVisibleBars = 78,
    ),
    MN1(
        label = "MN1",
        apiRange = "max",
        apiInterval = "1mo",
        storageKey = "xau_max_1mo",
        cacheTtlMillis = 1_800_000L,
        autoRefreshMillis = 600_000L,
        bucketSeconds = 2_592_000L,
        defaultVisibleBars = 72,
    );

    fun storageKeyFor(asset: MarketAsset): String {
        val suffix = storageKey.removePrefix("xau_")
        return "${asset.apiSymbol}_$suffix"
    }
}

enum class DataFreshnessStatus {
    FRESH,
    STALE,
    UNAVAILABLE;

    companion object {
        fun fromApi(raw: String?): DataFreshnessStatus = when (raw?.lowercase()) {
            "fresh" -> FRESH
            "stale" -> STALE
            else -> UNAVAILABLE
        }
    }
}

data class DataState(
    val status: DataFreshnessStatus,
    val asOfIso: String?,
    val source: String?,
    val ageSeconds: Long?,
)

data class GoldCandle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
) {
    val isBullish: Boolean get() = close >= open
    val change: Double get() = close - open
    val changePercent: Double
        get() = if (open > 0.0) ((close - open) / open) * 100.0 else 0.0
}

data class CachedChartSeries(
    val asset: MarketAsset,
    val timeframe: Timeframe,
    val candles: List<GoldCandle>,
    val servedRange: String?,
    val servedInterval: String?,
    val dataState: DataState?,
    val note: String?,
    val fetchedAtMillis: Long?,
)

data class SpotQuote(
    val priceUsdOz: Double,
    val perGramUsd: Double?,
    val perKgUsd: Double?,
    val silverUsdOz: Double?,
    val goldSilverRatio: Double?,
    val xautUsd: Double?,
    val paxgUsd: Double?,
    val btcUsd: Double?,
    val btcGoldOz: Double?,
    val btcGoldKg: Double?,
    val btcMarketCapUsd: Double?,
    val goldMarketCapUsd: Double?,
    val btcVsGoldMcapPct: Double?,
    val bitcoinGoldParityUsd: Double?,
    val gbpUsd: Double? = null,
    val gbpJpy: Double? = null,
    val eurUsd: Double? = null,
    val updatedAtIso: String?,
    val priceAsOfIso: String?,
    val dataState: DataState,
    val fetchedAtMillis: Long,
) {
    fun priceFor(asset: MarketAsset): Double? = when (asset) {
        MarketAsset.XAU -> priceUsdOz.takeIf { it > 0.0 }
        MarketAsset.BTC -> btcUsd?.takeIf { it > 0.0 }
        MarketAsset.GBPUSD -> gbpUsd?.takeIf { it > 0.0 }
        MarketAsset.GBPJPY -> gbpJpy?.takeIf { it > 0.0 }
        MarketAsset.EURUSD -> eurUsd?.takeIf { it > 0.0 }
    }
}

data class PriceRange(
    val low: Double,
    val high: Double,
)

data class DailyHistoryPoint(
    val dateIso: String,
    val close: Double,
    val high: Double,
    val low: Double,
)

data class MarketHistory(
    val points: List<DailyHistoryPoint>,
    val high52w: Double?,
    val low52w: Double?,
    val dayRange: PriceRange?,
    val weekRange: PriceRange?,
    val monthRange: PriceRange?,
    val yearRange: PriceRange?,
    val apiReturn1yPct: Double?,
    val apiReturnYtdPct: Double?,
    val firstPartyFrom: String?,
    val updatedAtIso: String?,
    val dataState: DataState,
    val fetchedAtMillis: Long,
)

enum class PerformancePeriod {
    DAY,
    WEEK,
    MONTH,
    YTD,
    YEAR,
}

data class PerformanceMetric(
    val period: PerformancePeriod,
    val changePercent: Double?,
    val changeAbsolute: Double?,
    val referenceClose: Double?,
)

enum class SignalAction {
    STRONG_BUY,
    BUY,
    NEUTRAL,
    SELL,
    STRONG_SELL,
    UNAVAILABLE,
}

enum class IndicatorCategory {
    MOVING_AVERAGE,
    OSCILLATOR,
}

data class IndicatorVote(
    val name: String,
    val category: IndicatorCategory,
    val formattedValue: String,
    val action: SignalAction,
)

data class TechnicalSummary(
    val action: SignalAction,
    val score: Float, // -1.0 (Strong Sell) .. +1.0 (Strong Buy)
    val buyCount: Int,
    val neutralCount: Int,
    val sellCount: Int,
    val maAction: SignalAction,
    val maBuyCount: Int,
    val maNeutralCount: Int,
    val maSellCount: Int,
    val oscAction: SignalAction,
    val oscBuyCount: Int,
    val oscNeutralCount: Int,
    val oscSellCount: Int,
    val indicators: List<IndicatorVote>,
    val evaluatedCandleCount: Int,
) {
    companion object {
        fun unavailable(candleCount: Int = 0) = TechnicalSummary(
            action = SignalAction.UNAVAILABLE,
            score = 0f,
            buyCount = 0,
            neutralCount = 0,
            sellCount = 0,
            maAction = SignalAction.UNAVAILABLE,
            maBuyCount = 0,
            maNeutralCount = 0,
            maSellCount = 0,
            oscAction = SignalAction.UNAVAILABLE,
            oscBuyCount = 0,
            oscNeutralCount = 0,
            oscSellCount = 0,
            indicators = emptyList(),
            evaluatedCandleCount = candleCount,
        )
    }
}

data class TimeframeSignalCheck(
    val timeframe: Timeframe,
    val action: SignalAction,
    val score: Float,
    val candleTimestampSec: Long?,
) {
    val direction: TradeDirection?
        get() = when (action) {
            SignalAction.BUY, SignalAction.STRONG_BUY -> TradeDirection.BUY
            SignalAction.SELL, SignalAction.STRONG_SELL -> TradeDirection.SELL
            else -> null
        }
}

data class MultiTimeframeConsensus(
    val checks: List<TimeframeSignalCheck> = emptyList(),
    val alignedDirection: TradeDirection? = null,
    val decisionAction: SignalAction = SignalAction.UNAVAILABLE,
    val averageScore: Float = 0f,
    val latestBarTimestampSec: Long? = null,
) {
    val isAligned: Boolean
        get() = alignedDirection != null && checks.size == REQUIRED_TIMEFRAMES.size

    companion object {
        val REQUIRED_TIMEFRAMES: List<Timeframe> = listOf(
            Timeframe.M1,
            Timeframe.M5,
            Timeframe.M15,
            Timeframe.H1,
        )

        fun unavailable(): MultiTimeframeConsensus = MultiTimeframeConsensus(
            checks = REQUIRED_TIMEFRAMES.map { tf ->
                TimeframeSignalCheck(
                    timeframe = tf,
                    action = SignalAction.UNAVAILABLE,
                    score = 0f,
                    candleTimestampSec = null,
                )
            },
            alignedDirection = null,
            decisionAction = SignalAction.UNAVAILABLE,
            averageScore = 0f,
            latestBarTimestampSec = null,
        )
    }
}

data class ChartOverlays(
    val showEma9: Boolean = true,
    val showEma20: Boolean = true,
    val showEma50: Boolean = false,
    val showVolume: Boolean = true,
)

enum class MobileSectionTab {
    CHART,
    TECHNICALS,
    RISK,
    STATS,
    AUTO_TRADE,
}

sealed interface FeedBanner {
    data object None : FeedBanner
    data class RateLimited(val retryAfterSeconds: Int) : FeedBanner
    data object UpstreamUnavailable : FeedBanner
    data class StaleFeed(val asOfLabel: String?) : FeedBanner
    data object NetworkUsingCache : FeedBanner
}

enum class PriceFlashDirection {
    NONE,
    UP,
    DOWN,
}

enum class TradeDirection {
    BUY,
    SELL,
}

enum class RiskWarning {
    NONE,
    BELOW_MIN_GOLD_LOT,
    INSUFFICIENT_MARGIN,
    INVALID_DIRECTION_LEVELS,
}

data class RiskInputState(
    val accountBalanceInput: String = "1000",
    val riskPercentInput: String = "1.0",
    val direction: TradeDirection = TradeDirection.BUY,
    val entryPriceInput: String = "",
    val stopLossInput: String = "",
    val takeProfitInput: String = "",
    val leverage: Int = 20,
    val useLiveEntryAutomatically: Boolean = true,
)

data class LossSurvivalStep(
    val consecutiveLosses: Int,
    val remainingCompoundedUsd: Double,
    val remainingFixedUsd: Double,
    val drawdownPercent: Double,
)

data class RiskCalculationResult(
    val asset: MarketAsset,
    val accountBalance: Double,
    val riskPercent: Double,
    val riskBudgetUsd: Double,
    val entryPrice: Double?,
    val stopLossPrice: Double?,
    val takeProfitPrice: Double?,
    val slDistance: Double?,
    val slDistancePercent: Double?,
    val recommendedUnits: Double?,
    val safeUnits: Double?,
    val safeGoldLots: Double?,
    val exactGoldLots: Double?,
    val actualMaxLossUsd: Double?,
    val actualLossPercent: Double?,
    val potentialProfitUsd: Double?,
    val rewardRiskRatio: Double?,
    val notionalValueUsd: Double?,
    val requiredMarginUsd: Double?,
    val minLotLossUsd: Double?,
    val warning: RiskWarning,
    val survivalSteps: List<LossSurvivalStep>,
)

