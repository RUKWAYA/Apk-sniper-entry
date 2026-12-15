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

    @Test
    fun tradingAccount_signalFlowEligibilityEnforcesSafetyGuards() {
        val demoArmed = com.example.domain.model.TradingAccount(
            id = "acc_1",
            requestedMode = "DEMO",
            realModeConfirmed = false,
            autoTradingEnabled = true,
            riskLimitHalted = false,
            eaStatus = "AWAITING_EA",
        )
        assertEquals(true, demoArmed.isSignalFlowEligible())

        val unconfirmedReal = demoArmed.copy(requestedMode = "REAL", realModeConfirmed = false)
        assertEquals(false, unconfirmedReal.isSignalFlowEligible())

        val confirmedReal = demoArmed.copy(requestedMode = "REAL", realModeConfirmed = true)
        assertEquals(true, confirmedReal.isSignalFlowEligible())

        val riskHalted = demoArmed.copy(riskLimitHalted = true)
        assertEquals(false, riskHalted.isSignalFlowEligible())

        val disconnected = demoArmed.copy(eaStatus = "DISCONNECTED")
        assertEquals(false, disconnected.isSignalFlowEligible())
    }

    @Test
    fun multiTimeframeConsensus_requiresAllFourTimeframesToAgree() {
        val base = 1_796_000_000L
        fun bullSeries(stepSec: Long) = (0 until 80).map { i ->
            val open = 3500.0 + i * 2.5
            GoldCandle(base + i * stepSec, open, open + 3.0, open - 1.0, open + 2.2, 100.0)
        }
        fun bearSeries(stepSec: Long) = (0 until 80).map { i ->
            val open = 3900.0 - i * 2.5
            GoldCandle(base + i * stepSec, open, open + 1.0, open - 3.0, open - 2.2, 100.0)
        }

        val allBuy = TechnicalAnalyzer.evaluateMultiTimeframeConsensus(
            mapOf(
                Timeframe.M1 to bullSeries(60L),
                Timeframe.M5 to bullSeries(300L),
                Timeframe.M15 to bullSeries(900L),
                Timeframe.H1 to bullSeries(3600L),
            )
        )
        assertEquals(true, allBuy.isAligned)
        assertEquals(TradeDirection.BUY, allBuy.alignedDirection)

        val allSell = TechnicalAnalyzer.evaluateMultiTimeframeConsensus(
            mapOf(
                Timeframe.M1 to bearSeries(60L),
                Timeframe.M5 to bearSeries(300L),
                Timeframe.M15 to bearSeries(900L),
                Timeframe.H1 to bearSeries(3600L),
            )
        )
        assertEquals(true, allSell.isAligned)
        assertEquals(TradeDirection.SELL, allSell.alignedDirection)

        // M1, M5, M15 say BUY, but H1 says SELL -> must NOT trade
        val mismatchH1 = TechnicalAnalyzer.evaluateMultiTimeframeConsensus(
            mapOf(
                Timeframe.M1 to bullSeries(60L),
                Timeframe.M5 to bullSeries(300L),
                Timeframe.M15 to bullSeries(900L),
                Timeframe.H1 to bearSeries(3600L),
            )
        )
        assertEquals(false, mismatchH1.isAligned)
        assertEquals(null, mismatchH1.alignedDirection)
        assertEquals(SignalAction.NEUTRAL, mismatchH1.decisionAction)

        // Missing H1 data -> must NOT trade
        val missingH1 = TechnicalAnalyzer.evaluateMultiTimeframeConsensus(
            mapOf(
                Timeframe.M1 to bullSeries(60L),
                Timeframe.M5 to bullSeries(300L),
                Timeframe.M15 to bullSeries(900L),
            )
        )
        assertEquals(false, missingH1.isAligned)
        assertEquals(null, missingH1.alignedDirection)
    }

    @Test
    fun forexPairs_formatPricesDeriveHistoryAndCalculateLots() {
        assertEquals("1.27540", MarketFormatters.formatAssetPrice(1.2754, MarketAsset.GBPUSD))
        assertEquals("193.450", MarketFormatters.formatAssetPrice(193.45, MarketAsset.GBPJPY))
        assertEquals("1.08425", MarketFormatters.formatAssetPrice(1.08425, MarketAsset.EURUSD))
        assertEquals("+0.00120", MarketFormatters.formatSignedAssetPrice(0.0012, MarketAsset.GBPUSD))
        assertEquals("-0.250", MarketFormatters.formatSignedAssetPrice(-0.25, MarketAsset.GBPJPY))

        assertEquals("GBPUSD=X_3mo_1h", Timeframe.H1.storageKeyFor(MarketAsset.GBPUSD))
        assertEquals("GBPUSD=X_3mo_1h", Timeframe.H4.storageKeyFor(MarketAsset.GBPUSD))
        assertEquals("GBPJPY=X_5y_1wk", Timeframe.W1.storageKeyFor(MarketAsset.GBPJPY))
        assertEquals("EURUSD=X_2y_1d", Timeframe.D1.storageKeyFor(MarketAsset.EURUSD))

        val day1 = MarketFormatters.parseIsoUtcMillis("2026-12-11T00:00:00Z")!! / 1_000L
        val day2 = MarketFormatters.parseIsoUtcMillis("2026-12-12T00:00:00Z")!! / 1_000L
        val fxSeries = CachedChartSeries(
            asset = MarketAsset.EURUSD,
            timeframe = Timeframe.D1,
            candles = listOf(
                GoldCandle(day1, open = 1.0800, high = 1.0860, low = 1.0780, close = 1.0840, volume = 0.0),
                GoldCandle(day2, open = 1.0840, high = 1.0910, low = 1.0830, close = 1.0890, volume = 0.0),
            ),
            servedRange = "2y",
            servedInterval = "1d",
            dataState = DataState(DataFreshnessStatus.FRESH, "2026-12-12T05:00:00Z", "yahoo", 0),
            note = null,
            fetchedAtMillis = day2 * 1_000L,
        )
        val nowMillis = MarketFormatters.parseIsoUtcMillis("2026-12-12T05:00:00Z")!!
        val fxHistory = PerformanceCalculator.historyFromDailyCandles(fxSeries, nowMillis)
        assertNotNull(fxHistory)
        assertEquals(1.0840, PerformanceCalculator.findPreviousClose(fxHistory, nowMillis, is24x7Utc = true)!!, 0.00001)
        assertEquals(1.0910, fxHistory!!.dayRange!!.high, 0.00001)

        // GBP/USD: $10,000 risking 1% ($100) with 20 pips (0.0020) SL -> 50,000 units = 0.50 lots
        val gbpUsdRisk = RiskCalculator.calculate(
            asset = MarketAsset.GBPUSD,
            input = RiskInputState(
                accountBalanceInput = "10000",
                riskPercentInput = "1.0",
                direction = TradeDirection.BUY,
                entryPriceInput = "1.27500",
                stopLossInput = "1.27300",
                takeProfitInput = "1.27900",
                leverage = 50,
                useLiveEntryAutomatically = false,
            ),
            liveSpotPrice = 1.2750,
        )
        assertEquals(0.50, gbpUsdRisk.safeGoldLots!!, 0.0001)
        assertEquals(50_000.0, gbpUsdRisk.safeUnits!!, 0.1)
        assertEquals(100.0, gbpUsdRisk.actualMaxLossUsd!!, 0.01)
        assertEquals(200.0, gbpUsdRisk.potentialProfitUsd!!, 0.01)
        assertEquals(RiskWarning.NONE, gbpUsdRisk.warning)

        // GBP/JPY: $10,000 risking 1% ($100) with 0.30 JPY SL and USD/JPY = 150.0 -> 0.50 lots ($0.002/unit)
        val gbpJpyRisk = RiskCalculator.calculate(
            asset = MarketAsset.GBPJPY,
            input = RiskInputState(
                accountBalanceInput = "10000",
                riskPercentInput = "1.0",
                direction = TradeDirection.BUY,
                entryPriceInput = "193.500",
                stopLossInput = "193.200",
                takeProfitInput = "194.100",
                leverage = 50,
                useLiveEntryAutomatically = false,
            ),
            liveSpotPrice = 193.50,
            usdJpyRate = 150.0,
        )
        assertEquals(0.50, gbpJpyRisk.safeGoldLots!!, 0.0001)
        assertEquals(50_000.0, gbpJpyRisk.safeUnits!!, 0.1)
        assertEquals(100.0, gbpJpyRisk.actualMaxLossUsd!!, 0.01)
        assertEquals(200.0, gbpJpyRisk.potentialProfitUsd!!, 0.01)
        assertEquals(RiskWarning.NONE, gbpJpyRisk.warning)
    }

    @Test
    fun subscription_sevenDayTrialAdminDayAdjustmentsAndAccessGateWorkCorrectly() {
        val now = 1_800_000_000_000L
        val sevenDayExpiry = now + com.example.domain.model.AdminConfig.TRIAL_DURATION_MILLIS

        val trialSub = com.example.domain.model.UserSubscription(
            id = "u1",
            userId = "u1",
            status = com.example.domain.model.SubscriptionStatus.TRIAL.name,
            trialDaysGranted = 7,
            trialStartedAtMillis = now,
            expiresAtMillis = sevenDayExpiry,
            blockedByAdmin = false,
        )
        assertEquals(true, trialSub.hasActiveAccess(now + 1_000L))
        assertEquals(7, trialSub.remainingDaysCeil(now + 1_000L))
        assertEquals(com.example.domain.model.SubscriptionStatus.TRIAL, trialSub.effectiveStatus(now + 1_000L))

        // After 7 days -> EXPIRED and blocked from signals
        val afterSevenDays = sevenDayExpiry + 1_000L
        assertEquals(false, trialSub.hasActiveAccess(afterSevenDays))
        assertEquals(com.example.domain.model.SubscriptionStatus.EXPIRED, trialSub.effectiveStatus(afterSevenDays))
        assertEquals("Expired", trialSub.formatCountdown(afterSevenDays))

        // Admin adds +30 days to an expired user -> starts from now, +30 days
        val extendedExpiry = com.example.domain.model.UserSubscription.computeAdjustedExpiry(
            currentExpiresAtMillis = sevenDayExpiry,
            deltaDays = 30,
            nowMillis = afterSevenDays,
        )
        assertEquals(afterSevenDays + 30L * com.example.domain.model.AdminConfig.DAY_MILLIS, extendedExpiry)
        val activeSub = trialSub.copy(
            status = com.example.domain.model.SubscriptionStatus.ACTIVE.name,
            expiresAtMillis = extendedExpiry,
        )
        assertEquals(true, activeSub.hasActiveAccess(afterSevenDays))
        assertEquals(30, activeSub.remainingDaysCeil(afterSevenDays + 1L))

        // Admin reduces -35 days -> expires immediately
        val reducedExpiry = com.example.domain.model.UserSubscription.computeAdjustedExpiry(
            currentExpiresAtMillis = extendedExpiry,
            deltaDays = -35,
            nowMillis = afterSevenDays,
        )
        val reducedSub = activeSub.copy(expiresAtMillis = reducedExpiry)
        assertEquals(false, reducedSub.hasActiveAccess(afterSevenDays))
        assertEquals(com.example.domain.model.SubscriptionStatus.EXPIRED, reducedSub.effectiveStatus(afterSevenDays))

        // Admin suspends user even with days left -> SUSPENDED
        val suspendedSub = activeSub.copy(blockedByAdmin = true)
        assertEquals(false, suspendedSub.hasActiveAccess(afterSevenDays))
        assertEquals(com.example.domain.model.SubscriptionStatus.SUSPENDED, suspendedSub.effectiveStatus(afterSevenDays))

        val paidOrder = com.example.domain.model.NowPaymentOrder(paymentStatus = "finished")
        assertEquals(true, paidOrder.checkConfirmedOrFinished())
        assertEquals(false, paidOrder.checkTerminalFailure())

        // Verify subscription pricing tiers ($20/month, $40 for 2 months)
        val pkg1m = com.example.domain.model.SubscriptionPackage.PRO_30D
        val pkg2m = com.example.domain.model.SubscriptionPackage.PRO_60D
        val pkg3m = com.example.domain.model.SubscriptionPackage.PRO_90D
        val pkg12m = com.example.domain.model.SubscriptionPackage.VIP_365D
        assertEquals(30, pkg1m.durationDays)
        assertEquals(20.0, pkg1m.priceUsd, 0.001)
        assertEquals(60, pkg2m.durationDays)
        assertEquals(40.0, pkg2m.priceUsd, 0.001)
        assertEquals(90, pkg3m.durationDays)
        assertEquals(60.0, pkg3m.priceUsd, 0.001)
        assertEquals(365, pkg12m.durationDays)
        assertEquals(240.0, pkg12m.priceUsd, 0.001)
        assertEquals(pkg2m, com.example.domain.model.SubscriptionPackage.fromId("PRO_60D"))
    }
}
