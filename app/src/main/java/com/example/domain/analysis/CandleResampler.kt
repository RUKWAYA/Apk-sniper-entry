package com.example.domain.analysis

import com.example.domain.model.CachedChartSeries
import com.example.domain.model.DailyHistoryPoint
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.DataState
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.PerformanceMetric
import com.example.domain.model.PerformancePeriod
import com.example.domain.model.PriceRange
import com.example.domain.model.SpotQuote
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

object CandleResampler {
    private const val FOUR_HOURS_SEC = 14_400L

    /**
     * Deterministically aggregates sorted real 1-hour OHLCV bars into UTC-aligned 4-hour candles.
     */
    fun resampleTo4Hour(hourlyCandles: List<GoldCandle>): List<GoldCandle> {
        if (hourlyCandles.isEmpty()) return emptyList()
        val sorted = hourlyCandles
            .asSequence()
            .filter { it.isValidOhlc() }
            .sortedBy { it.timestampSec }
            .toList()
        if (sorted.isEmpty()) return emptyList()

        val result = ArrayList<GoldCandle>(sorted.size / 4 + 2)
        var bucketStart = Math.floorDiv(sorted.first().timestampSec, FOUR_HOURS_SEC) * FOUR_HOURS_SEC
        var open = sorted.first().open
        var high = sorted.first().high
        var low = sorted.first().low
        var close = sorted.first().close
        var volume = sorted.first().volume

        for (i in 1 until sorted.size) {
            val bar = sorted[i]
            val barBucket = Math.floorDiv(bar.timestampSec, FOUR_HOURS_SEC) * FOUR_HOURS_SEC
            if (barBucket == bucketStart) {
                high = max(high, bar.high)
                low = min(low, bar.low)
                close = bar.close
                volume += bar.volume
            } else {
                result.add(
                    GoldCandle(
                        timestampSec = bucketStart,
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        volume = volume,
                    )
                )
                bucketStart = barBucket
                open = bar.open
                high = bar.high
                low = bar.low
                close = bar.close
                volume = bar.volume
            }
        }
        result.add(
            GoldCandle(
                timestampSec = bucketStart,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = volume,
            )
        )
        return result
    }

    fun GoldCandle.isValidOhlc(): Boolean =
        timestampSec > 0L &&
            open.isFinite() && open > 0.0 &&
            high.isFinite() && high > 0.0 &&
            low.isFinite() && low > 0.0 &&
            close.isFinite() && close > 0.0 &&
            volume.isFinite() && volume >= 0.0
}

object PerformanceCalculator {

    /**
     * Derives a MarketHistory snapshot (daily points and Day/Week/Month/52-Week ranges)
     * strictly from real daily OHLCV candles returned by /api/v1/chart?range=2y&interval=1d.
     */
    fun historyFromDailyCandles(
        series: CachedChartSeries,
        referenceEpochMillis: Long = System.currentTimeMillis(),
    ): MarketHistory? {
        if (series.candles.isEmpty()) return null
        val points = series.candles
            .sortedBy { it.timestampSec }
            .map { bar ->
                DailyHistoryPoint(
                    dateIso = formatUtcDate(bar.timestampSec * 1_000L),
                    close = bar.close,
                    high = bar.high,
                    low = bar.low,
                )
            }
            .associateBy { it.dateIso }
            .values
            .sortedBy { it.dateIso }
        if (points.isEmpty()) return null

        fun rangeWithinDays(days: Int): PriceRange? {
            val cutoff = formatUtcDate(referenceEpochMillis - days * 86_400_000L)
            val slice = points.filter { it.dateIso >= cutoff }
            val source = slice.ifEmpty { listOf(points.last()) }
            val low = source.minOf { it.low }
            val high = source.maxOf { it.high }
            return if (low.isFinite() && high.isFinite() && low > 0.0 && high > 0.0) {
                PriceRange(min(low, high), max(low, high))
            } else {
                null
            }
        }

        val lastDay = points.last()
        val yearRange = rangeWithinDays(365)
        return MarketHistory(
            points = points,
            high52w = yearRange?.high,
            low52w = yearRange?.low,
            dayRange = PriceRange(min(lastDay.low, lastDay.high), max(lastDay.low, lastDay.high)),
            weekRange = rangeWithinDays(7),
            monthRange = rangeWithinDays(30),
            yearRange = yearRange,
            apiReturn1yPct = null,
            apiReturnYtdPct = null,
            firstPartyFrom = null,
            updatedAtIso = series.dataState?.asOfIso,
            dataState = series.dataState ?: DataState(DataFreshnessStatus.FRESH, null, "upstream", null),
            fetchedAtMillis = series.fetchedAtMillis ?: referenceEpochMillis,
        )
    }

    /**
     * Finds the previous completed trading day's closing price.
     * Gold rolls over at 22:00 UTC per XAUS OpenAPI spec; 24/7 crypto (BTC) rolls over at 00:00 UTC.
     */
    fun findPreviousClose(
        history: MarketHistory?,
        referenceEpochMillis: Long,
        is24x7Utc: Boolean = false,
    ): Double? {
        val points = history?.points?.sortedBy { it.dateIso }.orEmpty()
        if (points.isEmpty()) return null
        val tradingDateIso = currentTradingDateUtc(referenceEpochMillis, is24x7Utc)
        val completed = points.lastOrNull { it.dateIso < tradingDateIso && it.close > 0.0 }
        if (completed != null) return completed.close
        return if (points.size >= 2) points[points.size - 2].close.takeIf { it > 0.0 } else null
    }

    fun computeMetrics(
        spot: SpotQuote?,
        history: MarketHistory?,
        nowEpochMillis: Long = System.currentTimeMillis(),
        asset: MarketAsset = MarketAsset.XAU,
        fallbackCurrentPrice: Double? = null,
    ): List<PerformanceMetric> {
        val currentPrice = (spot?.priceFor(asset) ?: fallbackCurrentPrice)
            ?.takeIf { it.isFinite() && it > 0.0 }
        val sortedPoints = history?.points?.filter { it.close.isFinite() && it.close > 0.0 }
            ?.sortedBy { it.dateIso }
            .orEmpty()

        val prevClose = findPreviousClose(history, nowEpochMillis, is24x7Utc = asset.is24x7Utc)
        val weekRef = findCloseOnOrBeforeDaysAgo(sortedPoints, nowEpochMillis, daysAgo = 7)
        val monthRef = findCloseOnOrBeforeDaysAgo(sortedPoints, nowEpochMillis, daysAgo = 30)
        val yearStartRef = findPreviousYearEndClose(sortedPoints, nowEpochMillis)
        val yearRef = findCloseOnOrBeforeDaysAgo(sortedPoints, nowEpochMillis, daysAgo = 365)

        val ytdMetric = if (currentPrice != null && yearStartRef != null) {
            metricFrom(PerformancePeriod.YTD, currentPrice, yearStartRef)
        } else {
            PerformanceMetric(
                period = PerformancePeriod.YTD,
                changePercent = history?.apiReturnYtdPct,
                changeAbsolute = null,
                referenceClose = yearStartRef,
            )
        }

        val yearMetric = if (currentPrice != null && yearRef != null) {
            metricFrom(PerformancePeriod.YEAR, currentPrice, yearRef)
        } else {
            PerformanceMetric(
                period = PerformancePeriod.YEAR,
                changePercent = history?.apiReturn1yPct,
                changeAbsolute = null,
                referenceClose = yearRef,
            )
        }

        return listOf(
            metricFrom(PerformancePeriod.DAY, currentPrice, prevClose),
            metricFrom(PerformancePeriod.WEEK, currentPrice, weekRef),
            metricFrom(PerformancePeriod.MONTH, currentPrice, monthRef),
            ytdMetric,
            yearMetric,
        )
    }

    private fun metricFrom(
        period: PerformancePeriod,
        currentPrice: Double?,
        referenceClose: Double?,
    ): PerformanceMetric {
        if (currentPrice == null || referenceClose == null || referenceClose <= 0.0) {
            return PerformanceMetric(period, null, null, referenceClose)
        }
        val delta = currentPrice - referenceClose
        val pct = (delta / referenceClose) * 100.0
        return PerformanceMetric(
            period = period,
            changePercent = pct,
            changeAbsolute = delta,
            referenceClose = referenceClose,
        )
    }

    private fun findCloseOnOrBeforeDaysAgo(
        sortedPoints: List<DailyHistoryPoint>,
        nowEpochMillis: Long,
        daysAgo: Int,
    ): Double? {
        if (sortedPoints.isEmpty()) return null
        val targetDate = formatUtcDate(nowEpochMillis - daysAgo * 86_400_000L)
        return sortedPoints.lastOrNull { it.dateIso <= targetDate }?.close
    }

    private fun findPreviousYearEndClose(
        sortedPoints: List<DailyHistoryPoint>,
        nowEpochMillis: Long,
    ): Double? {
        if (sortedPoints.isEmpty()) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowEpochMillis
        }
        val prevYearCutoff = String.format(Locale.US, "%04d-12-31", cal.get(Calendar.YEAR) - 1)
        return sortedPoints.lastOrNull { it.dateIso <= prevYearCutoff }?.close
    }

    /**
     * Gold's trading day on XAUS rolls over at 22:00 UTC; Bitcoin rolls over at 00:00 UTC.
     */
    private fun currentTradingDateUtc(epochMillis: Long, is24x7Utc: Boolean): String {
        val shifted = if (is24x7Utc) epochMillis else epochMillis + 2L * 3_600_000L
        return formatUtcDate(shifted)
    }

    private fun formatUtcDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(epochMillis)
    }
}
