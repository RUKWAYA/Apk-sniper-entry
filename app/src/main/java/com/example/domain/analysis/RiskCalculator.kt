package com.example.domain.analysis

import com.example.domain.model.LossSurvivalStep
import com.example.domain.model.MarketAsset
import com.example.domain.model.RiskCalculationResult
import com.example.domain.model.RiskInputState
import com.example.domain.model.RiskWarning
import com.example.domain.model.TradeDirection
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

object RiskCalculator {

    private const val GOLD_OZ_PER_LOT = 100.0
    private const val MIN_GOLD_LOT = 0.01
    private const val FX_UNITS_PER_LOT = 100_000.0
    private const val MIN_FX_LOT = 0.01
    private val SURVIVAL_STREAKS = listOf(1, 3, 5, 10)

    fun parsePositiveDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(",", "").replace("$", "")
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    fun calculate(
        asset: MarketAsset,
        input: RiskInputState,
        liveSpotPrice: Double?,
        usdJpyRate: Double? = null,
    ): RiskCalculationResult {
        val accountBalance = parsePositiveDouble(input.accountBalanceInput) ?: 0.0
        val riskPercent = (parsePositiveDouble(input.riskPercentInput) ?: 0.0).coerceAtMost(100.0)
        val riskBudgetUsd = accountBalance * (riskPercent / 100.0)
        val leverage = input.leverage.coerceAtLeast(1)

        val entryPrice = if (input.useLiveEntryAutomatically && liveSpotPrice != null && liveSpotPrice > 0.0) {
            liveSpotPrice
        } else {
            parsePositiveDouble(input.entryPriceInput) ?: liveSpotPrice?.takeIf { it > 0.0 }
        }
        val stopLossPrice = parsePositiveDouble(input.stopLossInput)
        val takeProfitPrice = parsePositiveDouble(input.takeProfitInput)

        val survivalSteps = if (accountBalance > 0.0 && riskPercent > 0.0) {
            val retention = (1.0 - riskPercent / 100.0).coerceIn(0.0, 1.0)
            SURVIVAL_STREAKS.map { losses ->
                val compounded = accountBalance * retention.pow(losses)
                val fixed = (accountBalance - riskBudgetUsd * losses).coerceAtLeast(0.0)
                val drawdownPct = ((accountBalance - compounded) / accountBalance) * 100.0
                LossSurvivalStep(
                    consecutiveLosses = losses,
                    remainingCompoundedUsd = compounded,
                    remainingFixedUsd = fixed,
                    drawdownPercent = drawdownPct,
                )
            }
        } else {
            emptyList()
        }

        if (accountBalance <= 0.0 || riskPercent <= 0.0 || entryPrice == null || stopLossPrice == null) {
            return RiskCalculationResult(
                asset = asset,
                accountBalance = accountBalance,
                riskPercent = riskPercent,
                riskBudgetUsd = riskBudgetUsd,
                entryPrice = entryPrice,
                stopLossPrice = stopLossPrice,
                takeProfitPrice = takeProfitPrice,
                slDistance = null,
                slDistancePercent = null,
                recommendedUnits = null,
                safeUnits = null,
                safeGoldLots = null,
                exactGoldLots = null,
                actualMaxLossUsd = null,
                actualLossPercent = null,
                potentialProfitUsd = null,
                rewardRiskRatio = null,
                notionalValueUsd = null,
                requiredMarginUsd = null,
                minLotLossUsd = null,
                warning = RiskWarning.NONE,
                survivalSteps = survivalSteps,
            )
        }

        val slValidForDirection = when (input.direction) {
            TradeDirection.BUY -> stopLossPrice < entryPrice
            TradeDirection.SELL -> stopLossPrice > entryPrice
        }
        val tpValidForDirection = if (takeProfitPrice == null) {
            true
        } else {
            when (input.direction) {
                TradeDirection.BUY -> takeProfitPrice > entryPrice
                TradeDirection.SELL -> takeProfitPrice < entryPrice
            }
        }

        if (!slValidForDirection || !tpValidForDirection) {
            return RiskCalculationResult(
                asset = asset,
                accountBalance = accountBalance,
                riskPercent = riskPercent,
                riskBudgetUsd = riskBudgetUsd,
                entryPrice = entryPrice,
                stopLossPrice = stopLossPrice,
                takeProfitPrice = takeProfitPrice,
                slDistance = abs(entryPrice - stopLossPrice),
                slDistancePercent = (abs(entryPrice - stopLossPrice) / entryPrice) * 100.0,
                recommendedUnits = null,
                safeUnits = null,
                safeGoldLots = null,
                exactGoldLots = null,
                actualMaxLossUsd = null,
                actualLossPercent = null,
                potentialProfitUsd = null,
                rewardRiskRatio = null,
                notionalValueUsd = null,
                requiredMarginUsd = null,
                minLotLossUsd = null,
                warning = RiskWarning.INVALID_DIRECTION_LEVELS,
                survivalSteps = survivalSteps,
            )
        }

        val slDistance = abs(entryPrice - stopLossPrice)
        val slDistancePercent = (slDistance / entryPrice) * 100.0
        val recommendedUnits = riskBudgetUsd / slDistance

        return when (asset) {
            MarketAsset.XAU -> {
                val exactLots = recommendedUnits / GOLD_OZ_PER_LOT
                val safeLots = floor(exactLots * 100.0 + 1e-9) / 100.0
                val minLotLossUsd = slDistance * 1.0 // 0.01 lot = 1 troy oz
                val belowMinLot = safeLots < MIN_GOLD_LOT
                val effectiveUnits = if (belowMinLot) 1.0 else safeLots * GOLD_OZ_PER_LOT
                val actualLoss = effectiveUnits * slDistance
                val actualLossPct = (actualLoss / accountBalance) * 100.0
                val notional = effectiveUnits * entryPrice
                val requiredMargin = notional / leverage
                val tpDistance = takeProfitPrice?.let { abs(it - entryPrice) }
                val potentialProfit = tpDistance?.let { effectiveUnits * it }
                val rr = tpDistance?.let { it / slDistance }

                val warning = when {
                    belowMinLot -> RiskWarning.BELOW_MIN_GOLD_LOT
                    requiredMargin > accountBalance -> RiskWarning.INSUFFICIENT_MARGIN
                    else -> RiskWarning.NONE
                }

                RiskCalculationResult(
                    asset = asset,
                    accountBalance = accountBalance,
                    riskPercent = riskPercent,
                    riskBudgetUsd = riskBudgetUsd,
                    entryPrice = entryPrice,
                    stopLossPrice = stopLossPrice,
                    takeProfitPrice = takeProfitPrice,
                    slDistance = slDistance,
                    slDistancePercent = slDistancePercent,
                    recommendedUnits = recommendedUnits,
                    safeUnits = effectiveUnits,
                    safeGoldLots = if (belowMinLot) MIN_GOLD_LOT else safeLots,
                    exactGoldLots = exactLots,
                    actualMaxLossUsd = actualLoss,
                    actualLossPercent = actualLossPct,
                    potentialProfitUsd = potentialProfit,
                    rewardRiskRatio = rr,
                    notionalValueUsd = notional,
                    requiredMarginUsd = requiredMargin,
                    minLotLossUsd = minLotLossUsd,
                    warning = warning,
                    survivalSteps = survivalSteps,
                )
            }

            MarketAsset.BTC -> {
                val safeBtc = floor(recommendedUnits * 10_000.0 + 1e-9) / 10_000.0
                val effectiveUnits = if (safeBtc > 0.0) safeBtc else recommendedUnits
                val actualLoss = effectiveUnits * slDistance
                val actualLossPct = (actualLoss / accountBalance) * 100.0
                val notional = effectiveUnits * entryPrice
                val requiredMargin = notional / leverage
                val tpDistance = takeProfitPrice?.let { abs(it - entryPrice) }
                val potentialProfit = tpDistance?.let { effectiveUnits * it }
                val rr = tpDistance?.let { it / slDistance }

                val warning = if (requiredMargin > accountBalance) {
                    RiskWarning.INSUFFICIENT_MARGIN
                } else {
                    RiskWarning.NONE
                }

                RiskCalculationResult(
                    asset = asset,
                    accountBalance = accountBalance,
                    riskPercent = riskPercent,
                    riskBudgetUsd = riskBudgetUsd,
                    entryPrice = entryPrice,
                    stopLossPrice = stopLossPrice,
                    takeProfitPrice = takeProfitPrice,
                    slDistance = slDistance,
                    slDistancePercent = slDistancePercent,
                    recommendedUnits = recommendedUnits,
                    safeUnits = effectiveUnits,
                    safeGoldLots = null,
                    exactGoldLots = null,
                    actualMaxLossUsd = actualLoss,
                    actualLossPercent = actualLossPct,
                    potentialProfitUsd = potentialProfit,
                    rewardRiskRatio = rr,
                    notionalValueUsd = notional,
                    requiredMarginUsd = requiredMargin,
                    minLotLossUsd = null,
                    warning = warning,
                    survivalSteps = survivalSteps,
                )
            }

            MarketAsset.GBPUSD,
            MarketAsset.EURUSD,
            MarketAsset.GBPJPY -> {
                // USD value of 1 quote-currency price unit per 1 base currency unit
                val quoteToUsd = if (asset == MarketAsset.GBPJPY) {
                    val validUsdJpy = usdJpyRate?.takeIf { it.isFinite() && it > 0.0 }
                        ?: (entryPrice / 1.27).takeIf { it > 0.0 }
                        ?: 150.0
                    1.0 / validUsdJpy
                } else {
                    1.0
                }
                val slValueUsdPerUnit = slDistance * quoteToUsd
                val exactFxUnits = riskBudgetUsd / slValueUsdPerUnit
                val exactLots = exactFxUnits / FX_UNITS_PER_LOT
                val safeLots = floor(exactLots * 100.0 + 1e-9) / 100.0
                val minLotUnits = MIN_FX_LOT * FX_UNITS_PER_LOT // 0.01 lot = 1,000 units
                val minLotLossUsd = slValueUsdPerUnit * minLotUnits
                val belowMinLot = safeLots < MIN_FX_LOT
                val effectiveLots = if (belowMinLot) MIN_FX_LOT else safeLots
                val effectiveUnits = effectiveLots * FX_UNITS_PER_LOT
                val actualLoss = effectiveUnits * slValueUsdPerUnit
                val actualLossPct = (actualLoss / accountBalance) * 100.0
                val notional = effectiveUnits * entryPrice * quoteToUsd
                val requiredMargin = notional / leverage
                val tpDistance = takeProfitPrice?.let { abs(it - entryPrice) }
                val potentialProfit = tpDistance?.let { effectiveUnits * it * quoteToUsd }
                val rr = tpDistance?.let { it / slDistance }

                val warning = when {
                    belowMinLot -> RiskWarning.BELOW_MIN_GOLD_LOT
                    requiredMargin > accountBalance -> RiskWarning.INSUFFICIENT_MARGIN
                    else -> RiskWarning.NONE
                }

                RiskCalculationResult(
                    asset = asset,
                    accountBalance = accountBalance,
                    riskPercent = riskPercent,
                    riskBudgetUsd = riskBudgetUsd,
                    entryPrice = entryPrice,
                    stopLossPrice = stopLossPrice,
                    takeProfitPrice = takeProfitPrice,
                    slDistance = slDistance,
                    slDistancePercent = slDistancePercent,
                    recommendedUnits = exactFxUnits,
                    safeUnits = effectiveUnits,
                    safeGoldLots = effectiveLots,
                    exactGoldLots = exactLots,
                    actualMaxLossUsd = actualLoss,
                    actualLossPercent = actualLossPct,
                    potentialProfitUsd = potentialProfit,
                    rewardRiskRatio = rr,
                    notionalValueUsd = notional,
                    requiredMarginUsd = requiredMargin,
                    minLotLossUsd = minLotLossUsd,
                    warning = warning,
                    survivalSteps = survivalSteps,
                )
            }
        }
    }
}
