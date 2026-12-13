package com.example.domain.analysis

import com.example.domain.model.GoldCandle
import com.example.domain.model.IndicatorCategory
import com.example.domain.model.IndicatorVote
import com.example.domain.model.MultiTimeframeConsensus
import com.example.domain.model.SignalAction
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.domain.model.TimeframeSignalCheck
import com.example.domain.model.TradeDirection
import java.util.Locale
import kotlin.math.abs

/**
 * Deterministic technical analysis engine modeled after Investing.com's Technical Summary.
 * Computes votes strictly from real OHLCV candles returned by XAUS API.
 */
object TechnicalAnalyzer {

    private const val MIN_CANDLES_FOR_SIGNAL = 15
    private const val MA_NEUTRAL_BAND_RATIO = 0.00015 // 0.015% deadband prevents razor-edge flicker

    data class MacdValue(
        val macd: Double,
        val signal: Double,
        val histogram: Double,
    )

    fun analyze(candles: List<GoldCandle>): TechnicalSummary {
        if (candles.size < MIN_CANDLES_FOR_SIGNAL) {
            return TechnicalSummary.unavailable(candles.size)
        }
        val closes = candles.map { it.close }
        val lastClose = closes.last()
        val votes = mutableListOf<IndicatorVote>()

        // Moving Averages
        val emaPeriods = listOf(9, 20, 50)
        for (period in emaPeriods) {
            val value = computeEmaSeries(closes, period).lastOrNull() ?: continue
            votes.add(
                IndicatorVote(
                    name = "EMA ($period)",
                    category = IndicatorCategory.MOVING_AVERAGE,
                    formattedValue = formatNumber(value),
                    action = voteMovingAverage(lastClose, value),
                )
            )
        }

        val smaPeriods = listOf(10, 20, 50, 200)
        for (period in smaPeriods) {
            val value = computeSma(closes, period) ?: continue
            votes.add(
                IndicatorVote(
                    name = "SMA ($period)",
                    category = IndicatorCategory.MOVING_AVERAGE,
                    formattedValue = formatNumber(value),
                    action = voteMovingAverage(lastClose, value),
                )
            )
        }

        // Oscillators
        computeRsi(closes, 14)?.let { rsi ->
            val action = when {
                rsi <= 30.0 -> SignalAction.BUY       // Oversold bounce zone
                rsi >= 70.0 -> SignalAction.SELL      // Overbought pullback zone
                rsi >= 54.0 -> SignalAction.BUY       // Bullish momentum
                rsi <= 46.0 -> SignalAction.SELL      // Bearish momentum
                else -> SignalAction.NEUTRAL
            }
            votes.add(
                IndicatorVote(
                    name = "RSI (14)",
                    category = IndicatorCategory.OSCILLATOR,
                    formattedValue = String.format(Locale.US, "%.2f", rsi),
                    action = action,
                )
            )
        }

        computeMacd(closes)?.let { macd ->
            val threshold = lastClose * 0.00005
            val action = when {
                macd.histogram > threshold -> SignalAction.BUY
                macd.histogram < -threshold -> SignalAction.SELL
                else -> SignalAction.NEUTRAL
            }
            votes.add(
                IndicatorVote(
                    name = "MACD (12,26)",
                    category = IndicatorCategory.OSCILLATOR,
                    formattedValue = when {
                        lastClose < 10.0 -> String.format(Locale.US, "%+.5f", macd.macd)
                        lastClose < 250.0 -> String.format(Locale.US, "%+.3f", macd.macd)
                        else -> String.format(Locale.US, "%+.2f", macd.macd)
                    },
                    action = action,
                )
            )
        }

        computeStochasticK(candles, period = 14, smoothK = 3)?.let { stoch ->
            val action = when {
                stoch <= 20.0 -> SignalAction.BUY
                stoch >= 80.0 -> SignalAction.SELL
                stoch >= 55.0 -> SignalAction.BUY
                stoch <= 45.0 -> SignalAction.SELL
                else -> SignalAction.NEUTRAL
            }
            votes.add(
                IndicatorVote(
                    name = "STOCH (14,3)",
                    category = IndicatorCategory.OSCILLATOR,
                    formattedValue = String.format(Locale.US, "%.2f", stoch),
                    action = action,
                )
            )
        }

        computeRoc(closes, 12)?.let { roc ->
            val action = when {
                roc > 0.05 -> SignalAction.BUY
                roc < -0.05 -> SignalAction.SELL
                else -> SignalAction.NEUTRAL
            }
            votes.add(
                IndicatorVote(
                    name = "ROC (12)",
                    category = IndicatorCategory.OSCILLATOR,
                    formattedValue = String.format(Locale.US, "%+.2f%%", roc),
                    action = action,
                )
            )
        }

        computeCci(candles, 20)?.let { cci ->
            val action = when {
                cci >= 100.0 -> SignalAction.BUY
                cci <= -100.0 -> SignalAction.SELL
                cci >= 25.0 -> SignalAction.BUY
                cci <= -25.0 -> SignalAction.SELL
                else -> SignalAction.NEUTRAL
            }
            votes.add(
                IndicatorVote(
                    name = "CCI (20)",
                    category = IndicatorCategory.OSCILLATOR,
                    formattedValue = String.format(Locale.US, "%+.1f", cci),
                    action = action,
                )
            )
        }

        if (votes.isEmpty()) return TechnicalSummary.unavailable(candles.size)

        val maVotes = votes.filter { it.category == IndicatorCategory.MOVING_AVERAGE }
        val oscVotes = votes.filter { it.category == IndicatorCategory.OSCILLATOR }

        val maBuy = maVotes.count { it.action == SignalAction.BUY }
        val maNeutral = maVotes.count { it.action == SignalAction.NEUTRAL }
        val maSell = maVotes.count { it.action == SignalAction.SELL }

        val oscBuy = oscVotes.count { it.action == SignalAction.BUY }
        val oscNeutral = oscVotes.count { it.action == SignalAction.NEUTRAL }
        val oscSell = oscVotes.count { it.action == SignalAction.SELL }

        val totalBuy = maBuy + oscBuy
        val totalNeutral = maNeutral + oscNeutral
        val totalSell = maSell + oscSell
        val totalScore = (totalBuy - totalSell).toFloat() / votes.size.toFloat()

        return TechnicalSummary(
            action = scoreToAction(totalScore, votes.size),
            score = totalScore.coerceIn(-1f, 1f),
            buyCount = totalBuy,
            neutralCount = totalNeutral,
            sellCount = totalSell,
            maAction = scoreToAction(
                if (maVotes.isEmpty()) 0f else (maBuy - maSell).toFloat() / maVotes.size,
                maVotes.size,
            ),
            maBuyCount = maBuy,
            maNeutralCount = maNeutral,
            maSellCount = maSell,
            oscAction = scoreToAction(
                if (oscVotes.isEmpty()) 0f else (oscBuy - oscSell).toFloat() / oscVotes.size,
                oscVotes.size,
            ),
            oscBuyCount = oscBuy,
            oscNeutralCount = oscNeutral,
            oscSellCount = oscSell,
            indicators = votes,
            evaluatedCandleCount = candles.size,
        )
    }

    fun evaluateMultiTimeframeConsensus(
        candlesByTimeframe: Map<Timeframe, List<GoldCandle>>,
    ): MultiTimeframeConsensus {
        val checks = MultiTimeframeConsensus.REQUIRED_TIMEFRAMES.map { tf ->
            val candles = candlesByTimeframe[tf].orEmpty()
            val summary = analyze(candles)
            TimeframeSignalCheck(
                timeframe = tf,
                action = summary.action,
                score = summary.score,
                candleTimestampSec = candles.lastOrNull()?.timestampSec,
            )
        }

        val allBuy = checks.all { it.direction == TradeDirection.BUY }
        val allSell = checks.all { it.direction == TradeDirection.SELL }
        val alignedDirection = when {
            allBuy -> TradeDirection.BUY
            allSell -> TradeDirection.SELL
            else -> null
        }

        val decisionAction = when {
            allBuy -> if (checks.all { it.action == SignalAction.STRONG_BUY }) {
                SignalAction.STRONG_BUY
            } else {
                SignalAction.BUY
            }
            allSell -> if (checks.all { it.action == SignalAction.STRONG_SELL }) {
                SignalAction.STRONG_SELL
            } else {
                SignalAction.SELL
            }
            checks.all { it.action == SignalAction.UNAVAILABLE } -> SignalAction.UNAVAILABLE
            else -> SignalAction.NEUTRAL
        }

        val validScores = checks.filter { it.action != SignalAction.UNAVAILABLE }.map { it.score }
        val avgScore = if (validScores.isEmpty()) 0f else validScores.average().toFloat().coerceIn(-1f, 1f)
        val m5Ts = checks.firstOrNull { it.timeframe == Timeframe.M5 }?.candleTimestampSec
        val m1Ts = checks.firstOrNull { it.timeframe == Timeframe.M1 }?.candleTimestampSec

        return MultiTimeframeConsensus(
            checks = checks,
            alignedDirection = alignedDirection,
            decisionAction = decisionAction,
            averageScore = avgScore,
            latestBarTimestampSec = m5Ts ?: m1Ts,
        )
    }

    fun computeEmaSeries(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.isEmpty()) return emptyList()
        val result = arrayOfNulls<Double>(values.size)
        if (values.size < period) return result.toList()

        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var ema = sum / period
        result[period - 1] = ema

        val multiplier = 2.0 / (period + 1.0)
        for (i in period until values.size) {
            ema = (values[i] - ema) * multiplier + ema
            result[i] = ema
        }
        return result.toList()
    }

    fun computeSma(values: List<Double>, period: Int): Double? {
        if (period <= 0 || values.size < period) return null
        var sum = 0.0
        for (i in (values.size - period) until values.size) {
            sum += values[i]
        }
        return sum / period
    }

    fun computeRsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size <= period) return null
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0.0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0.0) diff else 0.0
            val loss = if (diff < 0.0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun computeMacd(
        closes: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signalPeriod: Int = 9,
    ): MacdValue? {
        if (closes.size < slow + signalPeriod) return null
        val fastEma = computeEmaSeries(closes, fast)
        val slowEma = computeEmaSeries(closes, slow)
        val macdLine = mutableListOf<Double>()
        for (i in closes.indices) {
            val f = fastEma[i]
            val s = slowEma[i]
            if (f != null && s != null) {
                macdLine.add(f - s)
            }
        }
        val signal = computeEmaSeries(macdLine, signalPeriod).lastOrNull() ?: return null
        val latestMacd = macdLine.last()
        return MacdValue(
            macd = latestMacd,
            signal = signal,
            histogram = latestMacd - signal,
        )
    }

    fun computeStochasticK(
        candles: List<GoldCandle>,
        period: Int = 14,
        smoothK: Int = 3,
    ): Double? {
        if (candles.size < period + smoothK - 1) return null
        val rawK = ArrayList<Double>(smoothK)
        val startIdx = candles.size - smoothK
        for (idx in startIdx until candles.size) {
            var highestHigh = Double.NEGATIVE_INFINITY
            var lowestLow = Double.POSITIVE_INFINITY
            for (j in (idx - period + 1)..idx) {
                if (candles[j].high > highestHigh) highestHigh = candles[j].high
                if (candles[j].low < lowestLow) lowestLow = candles[j].low
            }
            val span = highestHigh - lowestLow
            rawK.add(if (span <= 0.0) 50.0 else ((candles[idx].close - lowestLow) / span) * 100.0)
        }
        return rawK.average()
    }

    fun computeRoc(closes: List<Double>, period: Int = 12): Double? {
        if (closes.size <= period) return null
        val base = closes[closes.size - 1 - period]
        if (base <= 0.0) return null
        return ((closes.last() - base) / base) * 100.0
    }

    fun computeCci(candles: List<GoldCandle>, period: Int = 20): Double? {
        if (candles.size < period) return null
        val slice = candles.subList(candles.size - period, candles.size)
        val typical = slice.map { (it.high + it.low + it.close) / 3.0 }
        val sma = typical.average()
        val meanDeviation = typical.map { abs(it - sma) }.average()
        if (meanDeviation == 0.0) return 0.0
        return (typical.last() - sma) / (0.015 * meanDeviation)
    }

    fun computeAtr(candles: List<GoldCandle>, period: Int = 14): Double? {
        if (period <= 0 || candles.size <= period) return null
        var trSum = 0.0
        for (i in 1..period) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = maxOf(
                cur.high - cur.low,
                abs(cur.high - prevClose),
                abs(cur.low - prevClose),
            )
            trSum += tr
        }
        var atr = trSum / period
        for (i in (period + 1) until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = maxOf(
                cur.high - cur.low,
                abs(cur.high - prevClose),
                abs(cur.low - prevClose),
            )
            atr = ((atr * (period - 1)) + tr) / period
        }
        return atr.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun voteMovingAverage(price: Double, ma: Double): SignalAction {
        if (ma <= 0.0) return SignalAction.NEUTRAL
        val diffRatio = (price - ma) / ma
        return when {
            diffRatio > MA_NEUTRAL_BAND_RATIO -> SignalAction.BUY
            diffRatio < -MA_NEUTRAL_BAND_RATIO -> SignalAction.SELL
            else -> SignalAction.NEUTRAL
        }
    }

    private fun scoreToAction(score: Float, count: Int): SignalAction {
        if (count == 0) return SignalAction.UNAVAILABLE
        return when {
            score >= 0.55f -> SignalAction.STRONG_BUY
            score >= 0.15f -> SignalAction.BUY
            score <= -0.55f -> SignalAction.STRONG_SELL
            score <= -0.15f -> SignalAction.SELL
            else -> SignalAction.NEUTRAL
        }
    }

    private fun formatNumber(value: Double): String = when {
        abs(value) < 10.0 -> String.format(Locale.US, "%.5f", value)
        abs(value) < 250.0 -> String.format(Locale.US, "%.3f", value)
        else -> String.format(Locale.US, "%,.2f", value)
    }
}
