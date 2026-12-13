package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.EaCommandRecord
import com.example.domain.model.ExecutionStatus
import com.example.domain.model.OpenPositionRecord
import com.example.domain.model.TradeExecutionRecord
import com.example.domain.model.TradeSignalRecord
import com.example.domain.model.TrailingState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters
import java.util.Locale

@Composable
fun AutoTradeOrdersAndHistorySection(
    openPositions: List<OpenPositionRecord>,
    executions: List<TradeExecutionRecord>,
    signals: List<TradeSignalRecord>,
    commands: List<EaCommandRecord>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Open BUY / SELL Orders
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                .padding(16.dp)
                .testTag("auto_trade_open_positions_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Open Positions (${openPositions.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val totalFloating = openPositions.sumOf { it.floatingProfit }
                Text(
                    text = (if (totalFloating >= 0) "+" else "") + MarketFormatters.formatUsd(totalFloating),
                    style = MarketTextStyles.monoMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (totalFloating >= 0) colors.bullish else colors.bearish,
                )
            }

            if (openPositions.isEmpty()) {
                Text(
                    text = "No open positions reported by connected MT4/MT5 EA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            } else {
                openPositions.forEachIndexed { idx, pos ->
                    if (idx > 0) HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                    OpenPositionRow(pos)
                }
            }
        }

        // Closed & Execution History
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                .padding(16.dp)
                .testTag("auto_trade_executions_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Execution & Closed Trade History (${executions.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (executions.isEmpty()) {
                Text(
                    text = "No trade executions synced yet. Real fills, closed trades, duplicate blocks, and risk skips from MT4/MT5 appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            } else {
                executions.take(15).forEachIndexed { idx, exec ->
                    if (idx > 0) HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))
                    ExecutionHistoryRow(exec)
                }
            }
        }

        // Queued Signals & EA Commands Audit
        if (signals.isNotEmpty() || commands.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.cardSurface)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
                    .testTag("auto_trade_signal_queue_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Queued Signals & EA Commands",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                signals.take(5).forEach { sig ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${sig.direction} ${sig.symbolHint} · ${sig.timeframe}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (sig.direction == "BUY") colors.bullish else colors.bearish,
                            )
                            Text(
                                text = sig.signalKey,
                                style = MarketTextStyles.monoSmall,
                                color = colors.textMuted,
                            )
                        }
                        StatusChip(label = sig.status, accent = colors.goldAccent)
                    }
                }
                commands.take(3).forEach { cmd ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "CMD: ${cmd.commandType}${cmd.resultMessage?.let { " · $it" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier.weight(1f),
                        )
                        StatusChip(
                            label = cmd.status,
                            accent = if (cmd.status == "ACKED") colors.bullish else colors.neutral,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenPositionRow(pos: OpenPositionRecord) {
    val colors = LocalMarketColors.current
    val isBuy = pos.direction == "BUY"
    val sideColor = if (isBuy) colors.bullish else colors.bearish
    val pnlColor = if (pos.floatingProfit >= 0.0) colors.bullish else colors.bearish
    val trailColor = when (pos.trailingStateEnum()) {
        TrailingState.TRAILING, TrailingState.PROFIT_LOCKED -> colors.bullish
        TrailingState.BREAKEVEN -> colors.goldAccent
        TrailingState.ARMED -> colors.neutral
        TrailingState.OFF -> colors.textMuted
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(label = "${pos.direction} ${pos.symbol}", accent = sideColor)
                Text(
                    text = String.format(Locale.US, "%.2f lots · %s #%s", pos.lots, pos.platform, pos.ticket),
                    style = MarketTextStyles.monoSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = (if (pos.floatingProfit >= 0.0) "+" else "") + MarketFormatters.formatUsd(pos.floatingProfit),
                style = MarketTextStyles.monoMedium.copy(fontWeight = FontWeight.Bold),
                color = pnlColor,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = String.format(
                    Locale.US,
                    "In %.2f · Now %.2f · SL %.2f · TP %.2f",
                    pos.entryPrice,
                    pos.currentPrice,
                    pos.stopLoss,
                    pos.takeProfit,
                ),
                style = MarketTextStyles.monoSmall,
                color = colors.textMuted,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusChip(label = "TRAIL: ${pos.trailingStatus}", accent = trailColor)
            if (pos.partialClosed) {
                StatusChip(label = "PARTIAL CLOSED", accent = colors.goldAccent)
            }
        }
    }
}

@Composable
private fun ExecutionHistoryRow(exec: TradeExecutionRecord) {
    val colors = LocalMarketColors.current
    val statusEnum = exec.executionStatusEnum()
    val statusColor = when (statusEnum) {
        ExecutionStatus.CLOSED -> if (exec.profitUsd >= 0.0) colors.bullish else colors.bearish
        ExecutionStatus.FILLED -> colors.goldAccent
        ExecutionStatus.REJECTED, ExecutionStatus.RISK_BLOCKED -> colors.bearish
        ExecutionStatus.DUPLICATE_SKIPPED -> colors.neutral
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(label = exec.status, accent = statusColor)
                Text(
                    text = "${exec.direction} ${exec.symbol} (${exec.accountMode})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = (if (exec.profitUsd >= 0.0) "+" else "") + MarketFormatters.formatUsd(exec.profitUsd),
                style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                color = if (exec.profitUsd >= 0.0) colors.bullish else colors.bearish,
            )
        }
        Text(
            text = "${exec.platform} · ${exec.brokerName} · #${exec.ticket} · ${exec.signalId}",
            style = MarketTextStyles.monoSmall,
            color = colors.textMuted,
        )
        exec.note?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
internal fun StatusChip(
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
    }
}
