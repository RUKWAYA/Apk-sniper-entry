package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.IndicatorCategory
import com.example.domain.model.IndicatorVote
import com.example.domain.model.SignalAction
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun TechnicalSignalCard(
    timeframe: Timeframe,
    summary: TechnicalSummary,
    isTableExpanded: Boolean,
    onToggleTable: () -> Unit,
    alwaysShowTable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val animatedScore by animateFloatAsState(
        targetValue = if (summary.action == SignalAction.UNAVAILABLE) 0f else summary.score.coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "technical_gauge_score",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("technical_summary_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.section_technical_summary),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${timeframe.label} · ${summary.evaluatedCandleCount} XAUS bars",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
            SignalBadgePill(action = summary.action, showIcon = false)
        }

        // Semicircular Investing.com-inspired 5-zone arc gauge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val segStrongSell = colors.bearish
            val segSell = colors.bearish.copy(alpha = 0.62f)
            val segNeutral = colors.neutral.copy(alpha = 0.85f)
            val segBuy = colors.bullish.copy(alpha = 0.62f)
            val segStrongBuy = colors.bullish
            val needleColor = MaterialTheme.colorScheme.onSurface
            val hubBorder = summary.action.palette(colors).accent

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
            ) {
                val strokeWidth = 14.dp.toPx()
                val diameter = min(size.width * 0.78f, (size.height - 16.dp.toPx()) * 2f)
                    .coerceAtLeast(100f)
                val radius = diameter / 2f
                val centerX = size.width / 2f
                val centerY = size.height - 14.dp.toPx()
                val topLeft = Offset(centerX - radius, centerY - radius)
                val arcSize = Size(diameter, diameter)

                val segments = listOf(segStrongSell, segSell, segNeutral, segBuy, segStrongBuy)
                val gapDeg = 3.5f
                val sweepPerSeg = (180f - gapDeg * (segments.size - 1)) / segments.size

                segments.forEachIndexed { idx, color ->
                    val startAngle = 180f + idx * (sweepPerSeg + gapDeg)
                    drawArc(
                        color = if (summary.action == SignalAction.UNAVAILABLE) {
                            colors.cardBorder
                        } else {
                            color
                        },
                        startAngle = startAngle,
                        sweepAngle = sweepPerSeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                    )
                }

                // Needle points from 180 deg (-1 Strong Sell) through 270 deg (0 Neutral) to 360 deg (+1 Strong Buy)
                val angleDeg = 270.0 + animatedScore * 82.0
                val angleRad = angleDeg * PI / 180.0
                val needleLength = radius - strokeWidth * 0.65f
                val tipX = centerX + (needleLength * cos(angleRad)).toFloat()
                val tipY = centerY + (needleLength * sin(angleRad)).toFloat()

                drawLine(
                    color = hubBorder.copy(alpha = 0.35f),
                    start = Offset(centerX, centerY),
                    end = Offset(tipX, tipY),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = needleColor,
                    start = Offset(centerX, centerY),
                    end = Offset(tipX, tipY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = hubBorder,
                    radius = 8.dp.toPx(),
                    center = Offset(centerX, centerY),
                )
                drawCircle(
                    color = colors.cardSurface,
                    radius = 3.8.dp.toPx(),
                    center = Offset(centerX, centerY),
                )
            }
        }

        // Centered Bold Verdict & Total Votes
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = summary.action.labelText(),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = summary.action.palette(colors).accent,
                modifier = Modifier.testTag("technical_verdict_text"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                VoteCounterTile(
                    label = stringResource(R.string.label_signal_buy_count),
                    count = summary.buyCount,
                    color = colors.bullish,
                )
                VoteCounterTile(
                    label = stringResource(R.string.label_signal_neutral_count),
                    count = summary.neutralCount,
                    color = colors.neutral,
                )
                VoteCounterTile(
                    label = stringResource(R.string.label_signal_sell_count),
                    count = summary.sellCount,
                    color = colors.bearish,
                )
            }
        }

        // Moving Averages vs Oscillators sub-cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubGroupSummaryTile(
                title = stringResource(R.string.section_moving_averages),
                action = summary.maAction,
                buy = summary.maBuyCount,
                neutral = summary.maNeutralCount,
                sell = summary.maSellCount,
                modifier = Modifier.weight(1f),
            )
            SubGroupSummaryTile(
                title = stringResource(R.string.section_oscillators),
                action = summary.oscAction,
                buy = summary.oscBuyCount,
                neutral = summary.oscNeutralCount,
                sell = summary.oscSellCount,
                modifier = Modifier.weight(1f),
            )
        }

        if (summary.indicators.isNotEmpty()) {
            val showTable = alwaysShowTable || isTableExpanded
            if (!alwaysShowTable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleTable)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("toggle_indicators_table_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (showTable) {
                            stringResource(R.string.label_hide_all_indicators)
                        } else {
                            stringResource(R.string.label_view_all_indicators)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.goldAccent,
                    )
                    Icon(
                        imageVector = if (showTable) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = stringResource(R.string.cd_expand_indicators),
                        tint = colors.goldAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AnimatedVisibility(visible = showTable) {
                IndicatorBreakdownTable(indicators = summary.indicators)
            }
        }

        Text(
            text = stringResource(R.string.disclaimer_technical),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun VoteCounterTile(
    label: String,
    count: Int,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalMarketColors.current.textMuted,
        )
    }
}

@Composable
private fun SubGroupSummaryTile(
    title: String,
    action: SignalAction,
    buy: Int,
    neutral: Int,
    sell: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val palette = action.palette(colors)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            maxLines = 1,
        )
        Text(
            text = action.labelText(),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.accent,
            maxLines = 1,
        )
        Text(
            text = "B:$buy · N:$neutral · S:$sell",
            style = MarketTextStyles.monoMicro,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun IndicatorBreakdownTable(
    indicators: List<IndicatorVote>,
) {
    val colors = LocalMarketColors.current
    val movingAverages = indicators.filter { it.category == IndicatorCategory.MOVING_AVERAGE }
    val oscillators = indicators.filter { it.category == IndicatorCategory.OSCILLATOR }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (movingAverages.isNotEmpty()) {
            IndicatorGroupTable(
                header = stringResource(R.string.section_moving_averages),
                rows = movingAverages,
            )
        }
        if (oscillators.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            IndicatorGroupTable(
                header = stringResource(R.string.section_oscillators),
                rows = oscillators,
            )
        }
        if (movingAverages.isEmpty() && oscillators.isEmpty()) {
            Text(
                text = stringResource(R.string.label_not_available),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
private fun IndicatorGroupTable(
    header: String,
    rows: List<IndicatorVote>,
) {
    val colors = LocalMarketColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface.copy(alpha = 0.65f))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.elevatedSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = header,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1.2f),
            )
            Text(
                text = stringResource(R.string.label_col_value),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.label_col_action),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.85f),
            )
        }
        rows.forEachIndexed { idx, row ->
            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f), thickness = 1.dp)
            val palette = row.action.palette(colors)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.2f),
                )
                Text(
                    text = row.formattedValue,
                    style = MarketTextStyles.monoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.action.labelText(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f),
                )
            }
            if (idx == rows.lastIndex) {
                Spacer(modifier = Modifier.height(1.dp))
            }
        }
    }
}
