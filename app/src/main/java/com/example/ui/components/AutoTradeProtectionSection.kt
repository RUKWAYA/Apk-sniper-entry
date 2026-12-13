package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ProtectionUpdateInput
import com.example.domain.model.StopLossMode
import com.example.domain.model.TradingAccount
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles

@Composable
fun AutoTradeProtectionSection(
    account: TradingAccount,
    isSubmitting: Boolean,
    onSaveProtection: (String, ProtectionUpdateInput) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current

    var lotSize by remember(account.id, account.lotSize) { mutableStateOf(account.lotSize.toString()) }
    var maxOpen by remember(account.id, account.maxOpenPositions) { mutableStateOf(account.maxOpenPositions.toString()) }
    var slMode by remember(account.id, account.stopLossMode) { mutableStateOf(account.stopLossModeEnum()) }
    var slPips by remember(account.id, account.stopLossPips) { mutableStateOf(account.stopLossPips.toString()) }
    var slPriceDist by remember(account.id, account.stopLossPriceDistance) { mutableStateOf(account.stopLossPriceDistance.toString()) }
    var tpPips by remember(account.id, account.takeProfitPips) { mutableStateOf(account.takeProfitPips.toString()) }
    var requireSl by remember(account.id, account.requireStopLoss) { mutableStateOf(account.requireStopLoss) }

    var trailingEnabled by remember(account.id, account.trailingEnabled) { mutableStateOf(account.trailingEnabled) }
    var trailingActivation by remember(account.id, account.trailingActivationPips) { mutableStateOf(account.trailingActivationPips.toString()) }
    var trailingDistance by remember(account.id, account.trailingDistancePips) { mutableStateOf(account.trailingDistancePips.toString()) }
    var trailingStep by remember(account.id, account.trailingStepPips) { mutableStateOf(account.trailingStepPips.toString()) }

    var breakEvenEnabled by remember(account.id, account.breakEvenEnabled) { mutableStateOf(account.breakEvenEnabled) }
    var breakEvenTrigger by remember(account.id, account.breakEvenTriggerPips) { mutableStateOf(account.breakEvenTriggerPips.toString()) }
    var breakEvenLock by remember(account.id, account.breakEvenLockPips) { mutableStateOf(account.breakEvenLockPips.toString()) }

    var profitLockEnabled by remember(account.id, account.profitLockEnabled) { mutableStateOf(account.profitLockEnabled) }
    var profitLockTriggerUsd by remember(account.id, account.profitLockTriggerUsd) { mutableStateOf(account.profitLockTriggerUsd.toString()) }
    var profitLockPercent by remember(account.id, account.profitLockPercent) { mutableStateOf(account.profitLockPercent.toString()) }

    var partialCloseEnabled by remember(account.id, account.partialCloseEnabled) { mutableStateOf(account.partialCloseEnabled) }
    var partialTrigger by remember(account.id, account.partialCloseTriggerPips) { mutableStateOf(account.partialCloseTriggerPips.toString()) }
    var partialPercent by remember(account.id, account.partialClosePercent) { mutableStateOf(account.partialClosePercent.toString()) }

    var maxDailyLoss by remember(account.id, account.maxDailyLossPercent) { mutableStateOf(account.maxDailyLossPercent.toString()) }
    var maxDrawdown by remember(account.id, account.maxDrawdownPercent) { mutableStateOf(account.maxDrawdownPercent.toString()) }
    var clearHalt by remember(account.id, account.riskLimitHalted) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("auto_trade_protection_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = "Stop Loss, Trailing & Profit Protection",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Forward-only SL protection synced to ${account.platform} EA",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
        }

        // Order Sizing & Mandatory Stop Loss
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DecimalInputField("Lot Size", lotSize, { lotSize = it }, Modifier.weight(1f), "prot_lot_size_input")
            DecimalInputField("Max Open", maxOpen, { maxOpen = it }, Modifier.weight(1f), "prot_max_open_input")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StopLossMode.entries.forEach { mode ->
                val selected = slMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("prot_sl_mode_${mode.name.lowercase()}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                        .border(
                            1.dp,
                            if (selected) colors.goldAccent else colors.cardBorder,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { slMode = mode }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (slMode == StopLossMode.PRICE) {
                DecimalInputField("SL Price Dist ($)", slPriceDist, { slPriceDist = it }, Modifier.weight(1f), "prot_sl_price_input")
            } else {
                DecimalInputField("SL (Pips)", slPips, { slPips = it }, Modifier.weight(1f), "prot_sl_pips_input")
            }
            DecimalInputField("TP (Pips)", tpPips, { tpPips = it }, Modifier.weight(1f), "prot_tp_pips_input")
        }

        ProtectionToggleRow(
            title = "Mandatory Protective Stop Loss",
            subtitle = "Block opening any unprotected order without Stop Loss",
            checked = requireSl,
            onCheckedChange = { requireSl = it },
            testTag = "prot_require_sl_switch",
        )

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

        // Trailing Stop (Forward-only)
        ProtectionToggleRow(
            title = "Forward-Only Trailing Stop",
            subtitle = "Moves SL only in profitable direction; never widens or deletes SL",
            checked = trailingEnabled,
            onCheckedChange = { trailingEnabled = it },
            testTag = "prot_trailing_switch",
        )
        if (trailingEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DecimalInputField("Activate (pips)", trailingActivation, { trailingActivation = it }, Modifier.weight(1f), "prot_trail_act_input")
                DecimalInputField("Distance (pips)", trailingDistance, { trailingDistance = it }, Modifier.weight(1f), "prot_trail_dist_input")
                DecimalInputField("Step (pips)", trailingStep, { trailingStep = it }, Modifier.weight(1f), "prot_trail_step_input")
            }
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

        // Break-Even Stop Loss
        ProtectionToggleRow(
            title = "Break-Even Stop Loss",
            subtitle = "Lock entry + buffer once trade moves into profit",
            checked = breakEvenEnabled,
            onCheckedChange = { breakEvenEnabled = it },
            testTag = "prot_breakeven_switch",
        )
        if (breakEvenEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DecimalInputField("BE Trigger (pips)", breakEvenTrigger, { breakEvenTrigger = it }, Modifier.weight(1f), "prot_be_trigger_input")
                DecimalInputField("BE Lock (+pips)", breakEvenLock, { breakEvenLock = it }, Modifier.weight(1f), "prot_be_lock_input")
            }
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

        // Automatic Profit Lock & Partial Close
        ProtectionToggleRow(
            title = "Automatic USD Profit Locking",
            subtitle = "Locks a % of unrealized gain when floating profit reaches USD target",
            checked = profitLockEnabled,
            onCheckedChange = { profitLockEnabled = it },
            testTag = "prot_profit_lock_switch",
        )
        if (profitLockEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DecimalInputField("Trigger ($ USD)", profitLockTriggerUsd, { profitLockTriggerUsd = it }, Modifier.weight(1f), "prot_lock_usd_input")
                DecimalInputField("Lock Gain %", profitLockPercent, { profitLockPercent = it }, Modifier.weight(1f), "prot_lock_pct_input")
            }
        }

        ProtectionToggleRow(
            title = "Optional Partial Profit Close",
            subtitle = "Close a % of volume at target pips and trail the runner",
            checked = partialCloseEnabled,
            onCheckedChange = { partialCloseEnabled = it },
            testTag = "prot_partial_close_switch",
        )
        if (partialCloseEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DecimalInputField("Partial Trigger (pips)", partialTrigger, { partialTrigger = it }, Modifier.weight(1f), "prot_partial_pips_input")
                DecimalInputField("Close Volume %", partialPercent, { partialPercent = it }, Modifier.weight(1f), "prot_partial_pct_input")
            }
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

        // Daily Loss & Drawdown Limits
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DecimalInputField("Max Daily Loss %", maxDailyLoss, { maxDailyLoss = it }, Modifier.weight(1f), "prot_max_daily_loss_input")
            DecimalInputField("Max Drawdown %", maxDrawdown, { maxDrawdown = it }, Modifier.weight(1f), "prot_max_drawdown_input")
        }

        if (account.riskLimitHalted) {
            ProtectionToggleRow(
                title = "Clear Risk-Limit Halt on Save",
                subtitle = account.riskHaltReason ?: "Auto trading was halted by risk guard",
                checked = clearHalt,
                onCheckedChange = { clearHalt = it },
                testTag = "prot_clear_halt_switch",
            )
        }

        Button(
            onClick = {
                onSaveProtection(
                    account.id,
                    ProtectionUpdateInput(
                        autoTradingEnabled = account.autoTradingEnabled && (!account.riskLimitHalted || clearHalt),
                        lotSize = (lotSize.toDoubleOrNull() ?: account.lotSize).coerceIn(0.01, 100.0),
                        maxOpenPositions = (maxOpen.toIntOrNull() ?: account.maxOpenPositions.toInt()).coerceIn(1, 50),
                        stopLossMode = slMode,
                        stopLossPips = (slPips.toDoubleOrNull() ?: account.stopLossPips).coerceAtLeast(0.0),
                        stopLossPriceDistance = (slPriceDist.toDoubleOrNull() ?: account.stopLossPriceDistance).coerceAtLeast(0.0),
                        takeProfitPips = (tpPips.toDoubleOrNull() ?: account.takeProfitPips).coerceAtLeast(0.0),
                        requireStopLoss = requireSl,
                        trailingEnabled = trailingEnabled,
                        trailingActivationPips = (trailingActivation.toDoubleOrNull() ?: account.trailingActivationPips).coerceAtLeast(0.0),
                        trailingDistancePips = (trailingDistance.toDoubleOrNull() ?: account.trailingDistancePips).coerceAtLeast(0.0),
                        trailingStepPips = (trailingStep.toDoubleOrNull() ?: account.trailingStepPips).coerceAtLeast(0.0),
                        breakEvenEnabled = breakEvenEnabled,
                        breakEvenTriggerPips = (breakEvenTrigger.toDoubleOrNull() ?: account.breakEvenTriggerPips).coerceAtLeast(0.0),
                        breakEvenLockPips = (breakEvenLock.toDoubleOrNull() ?: account.breakEvenLockPips).coerceAtLeast(0.0),
                        profitLockEnabled = profitLockEnabled,
                        profitLockTriggerUsd = (profitLockTriggerUsd.toDoubleOrNull() ?: account.profitLockTriggerUsd).coerceAtLeast(0.0),
                        profitLockPercent = (profitLockPercent.toDoubleOrNull() ?: account.profitLockPercent).coerceIn(0.0, 100.0),
                        partialCloseEnabled = partialCloseEnabled,
                        partialCloseTriggerPips = (partialTrigger.toDoubleOrNull() ?: account.partialCloseTriggerPips).coerceAtLeast(0.0),
                        partialClosePercent = (partialPercent.toDoubleOrNull() ?: account.partialClosePercent).coerceIn(1.0, 100.0),
                        maxDailyLossPercent = (maxDailyLoss.toDoubleOrNull() ?: account.maxDailyLossPercent).coerceIn(0.1, 100.0),
                        maxDrawdownPercent = (maxDrawdown.toDoubleOrNull() ?: account.maxDrawdownPercent).coerceIn(0.1, 100.0),
                        riskLimitHalted = if (clearHalt) false else account.riskLimitHalted,
                        clearRiskHaltReason = clearHalt,
                        bridgeUrl = account.bridgeUrl,
                    ),
                )
            },
            enabled = !isSubmitting,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.goldAccent,
                contentColor = colors.onGoldContainer,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("save_protection_settings_button"),
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.label_save_protection), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProtectionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun DecimalInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        textStyle = MarketTextStyles.monoMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.testTag(testTag),
    )
}
