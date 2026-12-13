package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.MarketAsset
import com.example.domain.model.RiskCalculationResult
import com.example.domain.model.RiskInputState
import com.example.domain.model.RiskWarning
import com.example.domain.model.TradeDirection
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters
import java.util.Locale

private val ACCOUNT_PRESETS = listOf(
    "50" to "$50",
    "100" to "$100",
    "500" to "$500",
    "1000" to "$1K",
    "5000" to "$5K",
    "10000" to "$10K",
    "50000" to "$50K",
)

private val RISK_PERCENT_PRESETS = listOf("0.5", "1.0", "2.0", "3.0", "5.0")
private val LEVERAGE_PRESETS = listOf(1, 10, 20, 50, 100)
private val RR_PRESETS = listOf(1.5, 2.0, 3.0, 5.0)

@Composable
fun RiskManagementCard(
    asset: MarketAsset,
    input: RiskInputState,
    result: RiskCalculationResult,
    liveSpotPrice: Double?,
    atr14: Double?,
    onAccountBalanceChange: (String) -> Unit,
    onRiskPercentChange: (String) -> Unit,
    onDirectionChange: (TradeDirection) -> Unit,
    onSyncSignal: () -> Unit,
    onEntryChange: (String) -> Unit,
    onUseLiveEntry: () -> Unit,
    onStopLossChange: (String) -> Unit,
    onApplySlDistance: (Double, Double?) -> Unit,
    onTakeProfitChange: (String) -> Unit,
    onApplyRewardRatio: (Double) -> Unit,
    onLeverageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val (activeAccent, activeContainer, activeOnContainer) = when {
        asset == MarketAsset.BTC ->
            Triple(colors.btcAccent, colors.btcContainer, colors.onBtcContainer)
        asset.isForex -> Triple(
            colors.ema20,
            colors.ema20.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.onSurface,
        )
        else -> Triple(colors.goldAccent, colors.goldContainer, colors.onGoldContainer)
    }

    val riskPct = result.riskPercent
    val (badgeText, badgeColor, badgeBg) = when {
        riskPct <= 0.0 -> Triple("ENTER RISK %", colors.textMuted, colors.elevatedSurface)
        riskPct <= 2.0 -> Triple(
            stringResource(R.string.risk_badge_safe),
            colors.bullish,
            colors.bullishContainer,
        )
        riskPct <= 3.5 -> Triple(
            stringResource(R.string.risk_badge_elevated),
            colors.neutral,
            colors.neutralContainer,
        )
        else -> Triple(
            stringResource(R.string.risk_badge_high),
            colors.bearish,
            colors.bearishContainer,
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = activeAccent,
        unfocusedBorderColor = colors.cardBorder,
        focusedLabelColor = activeAccent,
        unfocusedLabelColor = colors.textMuted,
        cursorColor = activeAccent,
        focusedContainerColor = colors.elevatedSurface,
        unfocusedContainerColor = colors.elevatedSurface,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("risk_management_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(activeContainer)
                        .border(1.dp, activeAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = activeOnContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.section_risk_management),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.risk_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                )
            }
        }

        // Account Size Input + Any-Balance Presets
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedTextField(
                    value = input.accountBalanceInput,
                    onValueChange = onAccountBalanceChange,
                    label = { Text(stringResource(R.string.label_account_size)) },
                    singleLine = true,
                    textStyle = MarketTextStyles.monoLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("risk_account_balance_input"),
                )
                OutlinedTextField(
                    value = input.riskPercentInput,
                    onValueChange = onRiskPercentChange,
                    label = { Text(stringResource(R.string.label_risk_percent)) },
                    singleLine = true,
                    suffix = { Text("%", style = MarketTextStyles.monoSmall, color = colors.textMuted) },
                    textStyle = MarketTextStyles.monoLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("risk_percent_input"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ACCOUNT_PRESETS.forEach { (rawVal, label) ->
                    val isSelected = input.accountBalanceInput == rawVal
                    RiskPresetChip(
                        label = label,
                        selected = isSelected,
                        accent = activeAccent,
                        container = activeContainer,
                        onContainer = activeOnContainer,
                        onClick = { onAccountBalanceChange(rawVal) },
                        testTag = "account_preset_$rawVal",
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RISK_PERCENT_PRESETS.forEach { pctRaw ->
                    val isSelected = input.riskPercentInput.toDoubleOrNull() == pctRaw.toDouble()
                    RiskPresetChip(
                        label = "$pctRaw%",
                        selected = isSelected,
                        accent = activeAccent,
                        container = activeContainer,
                        onContainer = activeOnContainer,
                        onClick = { onRiskPercentChange(pctRaw) },
                        testTag = "risk_pct_preset_$pctRaw",
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.bearishContainer)
                        .border(1.dp, colors.bearish.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "${stringResource(R.string.label_max_loss_budget)}: ${MarketFormatters.formatUsd(result.riskBudgetUsd)}",
                        style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onBearishContainer,
                        modifier = Modifier.testTag("risk_budget_usd_text"),
                    )
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.7f))

        // Direction (BUY / SELL) + Sync Signal
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TradeDirection.entries.forEach { dir ->
                val isBuy = dir == TradeDirection.BUY
                val selected = input.direction == dir
                val tint = if (isBuy) colors.bullish else colors.bearish
                val bg = if (selected) {
                    if (isBuy) colors.bullishContainer else colors.bearishContainer
                } else {
                    colors.elevatedSurface
                }
                val fg = if (selected) {
                    if (isBuy) colors.onBullishContainer else colors.onBearishContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("risk_direction_${dir.name.lowercase()}")
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) tint else colors.cardBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onDirectionChange(dir) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = dir.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = fg,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("risk_sync_signal_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(activeContainer)
                    .border(1.dp, activeAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onSyncSignal)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoGraph,
                    contentDescription = null,
                    tint = activeOnContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.label_sync_signal),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = activeOnContainer,
                )
            }
        }

        // Entry / Stop Loss / Take Profit Fields
        val displayEntry = if (input.useLiveEntryAutomatically && liveSpotPrice != null) {
            String.format(Locale.US, "%.${asset.priceDecimals}f", liveSpotPrice)
        } else {
            input.entryPriceInput
        }

        OutlinedTextField(
            value = displayEntry,
            onValueChange = onEntryChange,
            label = { Text(stringResource(R.string.label_entry_price)) },
            singleLine = true,
            textStyle = MarketTextStyles.monoLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = fieldColors,
            shape = RoundedCornerShape(12.dp),
            trailingIcon = {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("risk_use_live_entry_button")
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (input.useLiveEntryAutomatically) activeContainer else colors.cardSurface)
                        .border(
                            1.dp,
                            if (input.useLiveEntryAutomatically) activeAccent else colors.cardBorder,
                            RoundedCornerShape(6.dp),
                        )
                        .clickable(onClick = onUseLiveEntry)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.label_use_live),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (input.useLiveEntryAutomatically) activeOnContainer else colors.textMuted,
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("risk_entry_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = input.stopLossInput,
                onValueChange = onStopLossChange,
                label = { Text(stringResource(R.string.label_stop_loss)) },
                singleLine = true,
                textStyle = MarketTextStyles.monoMedium.copy(color = colors.bearish),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("risk_sl_input"),
            )
            OutlinedTextField(
                value = input.takeProfitInput,
                onValueChange = onTakeProfitChange,
                label = { Text(stringResource(R.string.label_take_profit)) },
                singleLine = true,
                textStyle = MarketTextStyles.monoMedium.copy(color = colors.bullish),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("risk_tp_input"),
            )
        }

        // Quick SL distance & ATR + R:R Presets
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (atr14 != null && atr14 > 0.0) {
                    val atrDist = atr14 * 1.5
                    RiskPresetChip(
                        label = "SL 1.5×ATR (${MarketFormatters.formatPrice(atrDist, asset.priceDecimals)})",
                        selected = false,
                        accent = activeAccent,
                        container = activeContainer,
                        onContainer = activeOnContainer,
                        onClick = { onApplySlDistance(atrDist, 2.0) },
                        testTag = "sl_preset_atr",
                    )
                }
                val slOffsets: List<Pair<String, Double>> = when (asset) {
                    MarketAsset.XAU -> listOf(
                        "SL -$2" to 2.0,
                        "SL -$5" to 5.0,
                        "SL -$10" to 10.0,
                        "SL -$20" to 20.0,
                    )
                    MarketAsset.BTC -> {
                        val ref = result.entryPrice ?: liveSpotPrice ?: 45_000.0
                        listOf(
                            "SL 0.5%" to ref * 0.005,
                            "SL 1%" to ref * 0.01,
                            "SL 2%" to ref * 0.02,
                            "SL 3%" to ref * 0.03,
                        )
                    }
                    MarketAsset.GBPUSD,
                    MarketAsset.GBPJPY,
                    MarketAsset.EURUSD -> listOf(
                        "SL 10p" to 10.0 * asset.pipSize,
                        "SL 20p" to 20.0 * asset.pipSize,
                        "SL 30p" to 30.0 * asset.pipSize,
                        "SL 50p" to 50.0 * asset.pipSize,
                    )
                }
                slOffsets.forEachIndexed { idx, (label, dist) ->
                    RiskPresetChip(
                        label = label,
                        selected = false,
                        accent = colors.bearish,
                        container = colors.bearishContainer,
                        onContainer = colors.onBearishContainer,
                        onClick = { onApplySlDistance(dist, null) },
                        testTag = "sl_preset_$idx",
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RR_PRESETS.forEach { rr ->
                    val rrLabel = if (rr % 1.0 == 0.0) "TP 1:${rr.toInt()}" else "TP 1:$rr"
                    RiskPresetChip(
                        label = rrLabel,
                        selected = result.rewardRiskRatio?.let { kotlin.math.abs(it - rr) < 0.05 } == true,
                        accent = colors.bullish,
                        container = colors.bullishContainer,
                        onContainer = colors.onBullishContainer,
                        onClick = { onApplyRewardRatio(rr) },
                        testTag = "tp_rr_preset_$rr",
                    )
                }
                LEVERAGE_PRESETS.forEach { lev ->
                    RiskPresetChip(
                        label = "${lev}x",
                        selected = input.leverage == lev,
                        accent = activeAccent,
                        container = activeContainer,
                        onContainer = activeOnContainer,
                        onClick = { onLeverageChange(lev) },
                        testTag = "leverage_preset_$lev",
                    )
                }
            }
        }

        // Warning Banner (small account < 0.01 gold lot / insufficient margin / invalid direction)
        AnimatedVisibility(visible = result.warning != RiskWarning.NONE) {
            val warningText = when (result.warning) {
                RiskWarning.BELOW_MIN_GOLD_LOT -> stringResource(
                    R.string.risk_warning_min_lot,
                    MarketFormatters.formatUsd(result.minLotLossUsd),
                    MarketFormatters.formatPercentPlain(
                        if (result.accountBalance > 0.0 && result.minLotLossUsd != null) {
                            (result.minLotLossUsd / result.accountBalance) * 100.0
                        } else {
                            null
                        }
                    ),
                )
                RiskWarning.INSUFFICIENT_MARGIN -> stringResource(
                    R.string.risk_warning_margin,
                    MarketFormatters.formatUsd(result.requiredMarginUsd),
                    MarketFormatters.formatUsd(result.accountBalance),
                    input.leverage,
                )
                RiskWarning.INVALID_DIRECTION_LEVELS -> stringResource(
                    R.string.risk_warning_direction,
                    input.direction.name,
                    if (input.direction == TradeDirection.BUY) "below" else "above",
                    if (input.direction == TradeDirection.BUY) "above" else "below",
                )
                RiskWarning.NONE -> ""
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bearishContainer)
                    .border(1.dp, colors.bearish.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag("risk_warning_banner"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = colors.bearish,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = warningText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBearishContainer,
                )
            }
        }

        // Calculated Position Output Grid
        if (result.safeUnits != null && result.actualMaxLossUsd != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.elevatedSurface)
                    .border(1.dp, activeAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(
                                if (asset == MarketAsset.XAU || asset.isForex) R.string.label_recommended_lot else R.string.label_recommended_btc
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                        )
                        val primarySizeText = when {
                            asset == MarketAsset.XAU -> String.format(
                                Locale.US,
                                "%.2f lots (%.1f oz)",
                                result.safeGoldLots ?: 0.0,
                                result.safeUnits,
                            )
                            asset.isForex -> String.format(
                                Locale.US,
                                "%.2f lots (%,.0f units)",
                                result.safeGoldLots ?: 0.0,
                                result.safeUnits,
                            )
                            result.safeUnits < 0.001 -> String.format(Locale.US, "%.6f BTC", result.safeUnits)
                            else -> String.format(Locale.US, "%.4f BTC", result.safeUnits)
                        }
                        Text(
                            text = primarySizeText,
                            style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = activeAccent,
                            modifier = Modifier.testTag("risk_recommended_size_text"),
                        )
                    }
                    result.rewardRiskRatio?.let { rr ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bullishContainer)
                                .border(1.dp, colors.bullish.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = String.format(Locale.US, "1 : %.2f R:R", rr),
                                style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onBullishContainer,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutputMetricCell(
                        label = stringResource(R.string.label_actual_loss),
                        value = "-${MarketFormatters.formatUsd(result.actualMaxLossUsd)} (${MarketFormatters.formatPercentPlain(result.actualLossPercent)})",
                        valueColor = colors.bearish,
                        modifier = Modifier.weight(1f),
                    )
                    OutputMetricCell(
                        label = stringResource(R.string.label_target_profit),
                        value = result.potentialProfitUsd?.let { "+${MarketFormatters.formatUsd(it)}" }
                            ?: stringResource(R.string.label_not_available),
                        valueColor = if (result.potentialProfitUsd != null) colors.bullish else colors.textMuted,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutputMetricCell(
                        label = stringResource(R.string.label_sl_distance),
                        value = "${MarketFormatters.formatPrice(result.slDistance, asset.priceDecimals)} (${MarketFormatters.formatPercentPlain(result.slDistancePercent)})",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    OutputMetricCell(
                        label = "${stringResource(R.string.label_required_margin)} (${input.leverage}x)",
                        value = MarketFormatters.formatUsd(result.requiredMarginUsd),
                        valueColor = if (result.warning == RiskWarning.INSUFFICIENT_MARGIN) {
                            colors.bearish
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else if (result.warning == RiskWarning.NONE) {
            Text(
                text = stringResource(R.string.risk_prompt_enter_sl),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }

        // Consecutive Loss Survival Table (works immediately for ANY account size + risk %)
        if (result.survivalSteps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.elevatedSurface.copy(alpha = 0.7f))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("risk_survival_table"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.label_losing_streak_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.label_losing_streak_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.label_col_streak),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        modifier = Modifier.weight(0.9f),
                    )
                    Text(
                        text = stringResource(R.string.label_col_compounded),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f),
                    )
                    Text(
                        text = stringResource(R.string.label_col_fixed),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f),
                    )
                }

                result.survivalSteps.forEach { step ->
                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.55f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${step.consecutiveLosses} SL (-${MarketFormatters.formatPercentPlain(step.drawdownPercent)})",
                            style = MarketTextStyles.monoSmall,
                            color = colors.bearish,
                            modifier = Modifier.weight(0.9f),
                        )
                        Text(
                            text = MarketFormatters.formatUsd(step.remainingCompoundedUsd),
                            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f),
                        )
                        Text(
                            text = MarketFormatters.formatUsd(step.remainingFixedUsd),
                            style = MarketTextStyles.monoSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskPresetChip(
    label: String,
    selected: Boolean,
    accent: Color,
    container: Color,
    onContainer: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = LocalMarketColors.current
    Box(
        modifier = Modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) container else colors.elevatedSurface)
            .border(
                width = if (selected) 1.3.dp else 1.dp,
                color = if (selected) accent else colors.cardBorder,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MarketTextStyles.monoSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun OutputMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
    }
}
