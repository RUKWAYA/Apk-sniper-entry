package com.example

import com.example.domain.analysis.CandleResampler
import com.example.domain.analysis.PerformanceCalculator
import com.example.domain.analysis.RiskCalculator
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.CachedChartSeries
import com.example.domain.model.DailyHistoryPoint
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.DataState
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.PerformancePeriod
import com.example.domain.model.RiskInputState
import com.example.domain.model.RiskWarning
import com.example.domain.model.SignalAction
import com.example.domain.model.SpotQuote
import com.example.domain.model.Timeframe
import com.example.domain.model.TradeDirection
import com.example.util.MarketFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldMarketDomainTest {

    @Test
    fun resampleTo4Hour_aggregatesOhlcvStrictlyByUtcBucket() {
        val base = 1_796_947_200L // aligned UTC 4-hour boundary
        val h1 = listOf(
            GoldCandle(base + 0L, open = 3650.0, high = 3660.0, low = 3645.0, close = 3658.0, volume = 100.0),
            GoldCandle(base + 3600L, open = 3658.0, high = 3675.0, low = 3655.0, close = 3670.0, volume = 150.0),
            GoldCandle(base + 7200L, open = 3670.0, high = 3672.0, low = 3640.0, close = 3648.0, volume = 200.0),
            GoldCandle(base + 14_400L, open = 3649.0, high = 3680.0, low = 3647.0, close = 3679.0, volume = 90.0),
        )
        val h4 = CandleResampler.resampleTo4Hour(h1)
        assertEquals(2, h4.size)
        assertEquals(base, h4[0].timestampSec)
        assertEquals(3650.0, h4[0].open, 0.0001)
        assertEquals(3675.0, h4[0].high, 0.0001)
        assertEquals(3640.0, h4[0].low, 0.0001)
        assertEquals(3648.0, h4[0].close, 0.0001)
        assertEquals(450.0, h4[0].volume, 0.0001)
        assertEquals(base + 14_400L, h4[1].timestampSec)
        assertEquals(3679.0, h4[1].close, 0.0001)
    }

    @Test
    fun technicalAnalyzer_returnsBuyOnSustainedUptrendAndSellOnDowntrend() {
        val base = 1_796_000_000L
        val bullish = (0 until 80).map { i ->
            val open = 3500.0 + i * 2.5
            GoldCandle(base + i * 900L, open, open + 3.0, open - 1.0, open + 2.2, 100.0)
        }
        val bearish = (0 until 80).map { i ->
            val open = 3900.0 - i * 2.5
            GoldCandle(base + i * 900L, open, open + 1.0, open - 3.0, open - 2.2, 100.0)
        }
        val bullSummary = TechnicalAnalyzer.analyze(bullish)
        val bearSummary = TechnicalAnalyzer.analyze(bearish)

        assertTrue(
            "Expected bullish verdict but got ${bullSummary.action}",
            bullSummary.action == SignalAction.BUY || bullSummary.action == SignalAction.STRONG_BUY,
        )
        assertTrue(
            "Expected bearish verdict but got ${bearSummary.action}",
            bearSummary.action == SignalAction.SELL || bearSummary.action == SignalAction.STRONG_SELL,
        )
        assertEquals(SignalAction.UNAVAILABLE, TechnicalAnalyzer.analyze(bullish.take(5)).action)
    }

    @Test
    fun performanceCalculator_computesRealPeriodReturnsFromHistoryAndSpot() {
        val nowMillis = MarketFormatters.parseIsoUtcMillis("2026-12-11T08:10:00Z")!!
        val fresh = DataState(DataFreshnessStatus.FRESH, "2026-12-11T08:09:24Z", "upstream", 43)
        val spot = SpotQuote(
            priceUsdOz = 3700.0,
            perGramUsd = 118.96,
            perKgUsd = 118957.0,
            silverUsdOz = 43.4,
            goldSilverRatio = 85.2,
            xautUsd = 3693.0,
            paxgUsd = 3690.0,
            btcUsd = 47500.0,
            btcGoldOz = 12.84,
            btcGoldKg = 0.399,
            btcMarketCapUsd = 932_000_000_000.0,
            goldMarketCapUsd = 26_200_000_000_000.0,
            btcVsGoldMcapPct = 3.56,
            bitcoinGoldParityUsd = 1_302_556.0,
            updatedAtIso = "2026-12-11T08:10:00Z",
            priceAsOfIso = "2026-12-11T08:09:24Z",
            dataState = fresh,
            fetchedAtMillis = nowMillis,
        )
        val history = MarketHistory(
            points = listOf(
                DailyHistoryPoint("2025-12-10", close = 4000.0, high = 4020.0, low = 3980.0),
                DailyHistoryPoint("2025-12-31", close = 4200.0, high = 4210.0, low = 4150.0),
                DailyHistoryPoint("2026-11-10", close = 3800.0, high = 3810.0, low = 3750.0),
                DailyHistoryPoint("2026-12-04", close = 3600.0, high = 3620.0, low = 3590.0),
                DailyHistoryPoint("2026-12-10", close = 3650.0, high = 3690.0, low = 3640.0),
                DailyHistoryPoint("2026-12-11", close = 3660.0, high = 3688.0, low = 3643.0),
            ),
            high52w = 5318.4,
            low52w = 3515.4,
            dayRange = null,
            weekRange = null,
            monthRange = null,
            yearRange = null,
            apiReturn1yPct = -15.25,
            apiReturnYtdPct = -15.8,
            firstPartyFrom = "2026-11-24",
            updatedAtIso = "2026-12-11T05:29:29Z",
            dataState = fresh,
            fetchedAtMillis = nowMillis,
        )

        val metrics = PerformanceCalculator.computeMetrics(spot, history, nowMillis)
            .associateBy { it.period }

        val day = metrics[PerformancePeriod.DAY]
        assertNotNull(day?.changePercent)
        assertEquals(50.0, day!!.changeAbsolute!!, 0.001)
        assertEquals((50.0 / 3650.0) * 100.0, day.changePercent!!, 0.001)

        val week = metrics[PerformancePeriod.WEEK]!!
        assertEquals(100.0, week.changeAbsolute!!, 0.001)

        val month = metrics[PerformancePeriod.MONTH]!!
        assertEquals(-100.0, month.changeAbsolute!!, 0.001)

        val year = metrics[PerformancePeriod.YEAR]!!
        assertEquals(-7.5, year.changePercent!!, 0.001)
    }

    @Test
    fun btcHistoryAndStorageKeys_useMidnightUtcAndSharedH1Cache() {
        assertEquals("bitcoin_3mo_1h", Timeframe.H1.storageKeyFor(MarketAsset.BTC))
        assertEquals("bitcoin_3mo_1h", Timeframe.H4.storageKeyFor(MarketAsset.BTC))
        assertEquals("xau_5y_1wk", Timeframe.W1.storageKeyFor(MarketAsset.XAU))
        assertEquals("bitcoin_5y_1wk", Timeframe.W1.storageKeyFor(MarketAsset.BTC))

        val day1 = MarketFormatters.parseIsoUtcMillis("2026-12-11T00:00:00Z")!! / 1_000L
        val day2 = MarketFormatters.parseIsoUtcMillis("2026-12-12T00:00:00Z")!! / 1_000L
        val series = CachedChartSeries(
            asset = MarketAsset.BTC,
            timeframe = Timeframe.D1,
            candles = listOf(
                GoldCandle(day1, open = 46000.0, high = 47200.0, low = 45800.0, close = 47000.0, volume = 20_000_000_000.0),
                GoldCandle(day2, open = 47000.0, high = 48000.0, low = 46900.0, close = 47500.0, volume = 12_000_000_000.0),
            ),
            servedRange = "2y",
            servedInterval = "1d",
            dataState = DataState(DataFreshnessStatus.FRESH, "2026-12-12T05:00:00Z", "upstream", 0),
            note = null,
            fetchedAtMillis = day2 * 1_000L,
        )
        val nowMillis = MarketFormatters.parseIsoUtcMillis("2026-12-12T05:00:00Z")!!
        val btcHistory = PerformanceCalculator.historyFromDailyCandles(series, nowMillis)
        assertNotNull(btcHistory)
        assertEquals(47000.0, PerformanceCalculator.findPreviousClose(btcHistory, nowMillis, is24x7Utc = true)!!, 0.001)
        assertEquals(48000.0, btcHistory!!.dayRange!!.high, 0.001)
        assertEquals(45800.0, btcHistory.low52w!!, 0.001)
    }

    @Test
    fun riskCalculator_handlesAnyAccountSizeGoldLotsBtcUnitsAndStreakSurvival() {
        // $10,000 account risking 1% ($100) on XAU/USD with $5 SL -> 20 oz = 0.20 lots
        val goldResult = RiskCalculator.calculate(
            asset = MarketAsset.XAU,
            input = RiskInputState(
                accountBalanceInput = "10000",
                riskPercentInput = "1.0",
                direction = TradeDirection.BUY,
                entryPriceInput = "3700.00",
                stopLossInput = "3695.00",
                takeProfitInput = "3715.00",
                leverage = 20,
                useLiveEntryAutomatically = false,
            ),
            liveSpotPrice = 3700.0,
        )
        assertEquals(100.0, goldResult.riskBudgetUsd, 0.001)
        assertEquals(0.20, goldResult.safeGoldLots!!, 0.0001)
        assertEquals(20.0, goldResult.safeUnits!!, 0.001)
        assertEquals(100.0, goldResult.actualMaxLossUsd!!, 0.001)
        assertEquals(300.0, goldResult.potentialProfitUsd!!, 0.001)
        assertEquals(3.0, goldResult.rewardRiskRatio!!, 0.001)
        assertEquals(RiskWarning.NONE, goldResult.warning)
        assertEquals(4, goldResult.survivalSteps.size)
        assertEquals(9900.0, goldResult.survivalSteps[0].remainingCompoundedUsd, 0.01)

        // Small $100 account risking 1% ($1) with $10 SL -> needs 0.1 oz (< 0.01 min lot = 1 oz), triggers warning
        val tinyAccount = RiskCalculator.calculate(
            asset = MarketAsset.XAU,
            input = RiskInputState(
                accountBalanceInput = "100",
                riskPercentInput = "1.0",
                direction = TradeDirection.SELL,
                entryPriceInput = "3700.00",
                stopLossInput = "3710.00",
                leverage = 50,
                useLiveEntryAutomatically = false,
            ),
            liveSpotPrice = 3700.0,
        )
        assertEquals(RiskWarning.BELOW_MIN_GOLD_LOT, tinyAccount.warning)
        assertEquals(10.0, tinyAccount.minLotLossUsd!!, 0.001)

        // BTC/USD sizing: $2,500 account risking 2% ($50) with $500 SL -> 0.1000 BTC
        val btcResult = RiskCalculator.calculate(
            asset = MarketAsset.BTC,
            input = RiskInputState(
                accountBalanceInput = "2500",
                riskPercentInput = "2.0",
                direction = TradeDirection.BUY,
                entryPriceInput = "47500",
                stopLossInput = "47000",
                takeProfitInput = "48500",
                leverage = 10,
                useLiveEntryAutomatically = false,
            ),
            liveSpotPrice = 47500.0,
        )
        assertEquals(0.10, btcResult.safeUnits!!, 0.0001)
        assertEquals(50.0, btcResult.actualMaxLossUsd!!, 0.001)
        assertEquals(100.0, btcResult.potentialProfitUsd!!, 0.001)
        assertEquals(RiskWarning.NONE, btcResult.warning)

        // ATR calculation sanity check
        val candles = (0 until 20).map { i ->
            GoldCandle(1_796_000_000L + i * 900L, 3700.0, 3704.0, 3698.0, 3701.0, 100.0)
        }
        assertEquals(6.0, TechnicalAnalyzer.computeAtr(candles, 14)!!, 0.001)
    }
}
