package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.MarketAsset
import com.example.domain.model.MarketHistory
import com.example.domain.model.PerformanceMetric
import com.example.domain.model.PerformancePeriod
import com.example.domain.model.PriceRange
import com.example.domain.model.SpotQuote
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters
import kotlin.math.max
import kotlin.math.min

@Composable
fun PerformanceStripCard(
    metrics: List<PerformanceMetric>,
    stretchColumns: Boolean,
    asset: MarketAsset = MarketAsset.XAU,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("performance_strip_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.section_performance),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        val ordered = if (metrics.isEmpty()) {
            PerformancePeriod.entries.map { PerformanceMetric(it, null, null, null) }
        } else {
            metrics
        }

        if (stretchColumns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ordered.forEach { metric ->
                    PerformanceTile(
                        metric = metric,
                        asset = asset,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ordered.forEach { metric ->
                    PerformanceTile(
                        metric = metric,
                        asset = asset,
                        modifier = Modifier.widthIn(min = 98.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PerformanceTile(
    metric: PerformanceMetric,
    asset: MarketAsset,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val pct = metric.changePercent
    val (bg, border, valueColor) = when {
        pct == null -> Triple(colors.elevatedSurface, colors.cardBorder, colors.textMuted)
        pct > 0.0 -> Triple(
            colors.bullishContainer,
            colors.bullish.copy(alpha = 0.36f),
            colors.onBullishContainer,
        )
        pct < 0.0 -> Triple(
            colors.bearishContainer,
            colors.bearish.copy(alpha = 0.36f),
            colors.onBearishContainer,
        )
        else -> Triple(colors.elevatedSurface, colors.cardBorder, MaterialTheme.colorScheme.onSurface)
    }

    val periodLabel = when (metric.period) {
        PerformancePeriod.DAY -> stringResource(R.string.period_day)
        PerformancePeriod.WEEK -> stringResource(R.string.period_week)
        PerformancePeriod.MONTH -> stringResource(R.string.period_month)
        PerformancePeriod.YTD -> stringResource(R.string.period_ytd)
        PerformancePeriod.YEAR -> stringResource(R.string.period_year)
    }

    Column(
        modifier = modifier
            .testTag("performance_tile_${metric.period.name.lowercase()}")
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = periodLabel,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            maxLines = 1,
        )
        Text(
            text = MarketFormatters.formatSignedPercent(pct),
            style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
        Text(
            text = metric.changeAbsolute?.let { MarketFormatters.formatSignedAssetPrice(it, asset) }
                ?: stringResource(R.string.label_not_available),
            style = MarketTextStyles.monoMicro,
            color = valueColor.copy(alpha = 0.85f),
            maxLines = 1,
        )
    }
}

@Composable
fun MarketRangesCard(
    history: MarketHistory?,
    currentSpot: Double?,
    asset: MarketAsset = MarketAsset.XAU,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val week52Range = if (history?.low52w != null && history.high52w != null) {
        PriceRange(min(history.low52w, history.high52w), max(history.low52w, history.high52w))
    } else {
        history?.yearRange
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("market_ranges_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.section_market_ranges),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        RangeProgressRow(
            label = stringResource(R.string.range_day),
            range = history?.dayRange,
            currentPrice = currentSpot,
            asset = asset,
        )
        RangeProgressRow(
            label = stringResource(R.string.range_week),
            range = history?.weekRange,
            currentPrice = currentSpot,
            asset = asset,
        )
        RangeProgressRow(
            label = stringResource(R.string.range_month),
            range = history?.monthRange,
            currentPrice = currentSpot,
            asset = asset,
        )
        RangeProgressRow(
            label = stringResource(R.string.range_52w),
            range = week52Range,
            currentPrice = currentSpot,
            asset = asset,
        )
    }
}

@Composable
private fun RangeProgressRow(
    label: String,
    range: PriceRange?,
    currentPrice: Double?,
    asset: MarketAsset,
) {
    val colors = LocalMarketColors.current
    val effectiveLow = if (range != null && currentPrice != null) min(range.low, currentPrice) else range?.low
    val effectiveHigh = if (range != null && currentPrice != null) max(range.high, currentPrice) else range?.high
    val targetFraction = if (effectiveLow != null && effectiveHigh != null && currentPrice != null && effectiveHigh > effectiveLow) {
        ((currentPrice - effectiveLow) / (effectiveHigh - effectiveLow)).toFloat().coerceIn(0f, 1f)
    } else {
        0.5f
    }
    val hasMarker = effectiveLow != null && effectiveHigh != null && currentPrice != null
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "range_pin_$label",
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
            )
            if (hasMarker) {
                Text(
                    text = "${(animatedFraction * 100f).toInt()}%",
                    style = MarketTextStyles.monoMicro,
                    color = colors.goldAccent,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val trackH = 5.dp.toPx()
            val trackY = (size.height - trackH) / 2f
            drawRoundRect(
                color = colors.elevatedSurface,
                topLeft = Offset(0f, trackY),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH, trackH),
            )
            if (hasMarker) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.bearish.copy(alpha = 0.78f),
                            colors.goldAccent.copy(alpha = 0.85f),
                            colors.bullish.copy(alpha = 0.82f),
                        )
                    ),
                    topLeft = Offset(0f, trackY),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH, trackH),
                )
                val markerX = (animatedFraction * size.width).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                drawCircle(
                    color = colors.goldAccent.copy(alpha = 0.3f),
                    radius = 7.dp.toPx(),
                    center = Offset(markerX, size.height / 2f),
                )
                drawCircle(
                    color = colors.goldBright,
                    radius = 4.2.dp.toPx(),
                    center = Offset(markerX, size.height / 2f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = MarketFormatters.formatAssetPrice(effectiveLow, asset),
                style = MarketTextStyles.monoSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = MarketFormatters.formatAssetPrice(effectiveHigh, asset),
                style = MarketTextStyles.monoSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun BullionMetricsCard(
    asset: MarketAsset,
    spot: SpotQuote?,
    previousClose: Double?,
    chartLastClose: Double?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val activeSpot = spot?.priceFor(asset)
    val basis = if (activeSpot != null && chartLastClose != null) chartLastClose - activeSpot else null
    val items = when (asset) {
        MarketAsset.XAU -> listOf(
            stringResource(R.string.label_prev_close) to MarketFormatters.formatUsd(previousClose),
            stringResource(R.string.label_chart_last) to MarketFormatters.formatUsd(chartLastClose),
            stringResource(R.string.label_per_gram) to MarketFormatters.formatUsd(spot?.perGramUsd),
            stringResource(R.string.label_per_kg) to MarketFormatters.formatUsd(spot?.perKgUsd),
            stringResource(R.string.label_silver_spot) to MarketFormatters.formatUsd(spot?.silverUsdOz),
            stringResource(R.string.label_gold_silver_ratio) to MarketFormatters.formatRatio(spot?.goldSilverRatio),
            stringResource(R.string.label_xaut) to MarketFormatters.formatUsd(spot?.xautUsd),
            stringResource(R.string.label_paxg) to MarketFormatters.formatUsd(spot?.paxgUsd),
            stringResource(R.string.label_btc_spot) to MarketFormatters.formatUsd(spot?.btcUsd),
            stringResource(R.string.label_spot_basis) to MarketFormatters.formatSignedPrice(basis),
        )
        MarketAsset.BTC -> listOf(
            stringResource(R.string.label_prev_close) to MarketFormatters.formatUsd(previousClose),
            stringResource(R.string.label_chart_last) to MarketFormatters.formatUsd(chartLastClose),
            stringResource(R.string.label_btc_gold) to MarketFormatters.formatGoldOz(spot?.btcGoldOz),
            stringResource(R.string.label_btc_gold_kg) to MarketFormatters.formatGoldKg(spot?.btcGoldKg),
            stringResource(R.string.label_btc_mcap) to MarketFormatters.formatCompactUsd(spot?.btcMarketCapUsd),
            stringResource(R.string.label_btc_vs_gold_mcap) to MarketFormatters.formatPercentPlain(spot?.btcVsGoldMcapPct),
            stringResource(R.string.label_btc_gold_parity) to MarketFormatters.formatCompactUsd(spot?.bitcoinGoldParityUsd),
            stringResource(R.string.label_gold_spot) to MarketFormatters.formatUsd(spot?.priceUsdOz),
            stringResource(R.string.label_gold_mcap) to MarketFormatters.formatCompactUsd(spot?.goldMarketCapUsd),
            stringResource(R.string.label_spot_basis) to MarketFormatters.formatSignedPrice(basis),
        )
        MarketAsset.GBPUSD,
        MarketAsset.GBPJPY,
        MarketAsset.EURUSD -> listOf(
            stringResource(R.string.label_prev_close) to MarketFormatters.formatAssetPrice(previousClose, asset),
            stringResource(R.string.label_chart_last) to MarketFormatters.formatAssetPrice(chartLastClose, asset),
            stringResource(R.string.label_pip_size) to MarketFormatters.formatPrice(asset.pipSize, asset.priceDecimals),
            stringResource(R.string.label_gbpusd) to MarketFormatters.formatAssetPrice(spot?.gbpUsd, MarketAsset.GBPUSD),
            stringResource(R.string.label_gbpjpy) to MarketFormatters.formatAssetPrice(spot?.gbpJpy, MarketAsset.GBPJPY),
            stringResource(R.string.label_eurusd) to MarketFormatters.formatAssetPrice(spot?.eurUsd, MarketAsset.EURUSD),
            stringResource(R.string.label_gold_spot) to MarketFormatters.formatUsd(spot?.priceUsdOz),
            stringResource(R.string.label_spot_basis) to MarketFormatters.formatSignedAssetPrice(basis, asset),
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("bullion_metrics_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(
                when {
                    asset == MarketAsset.BTC -> R.string.section_btc_metrics
                    asset.isForex -> R.string.section_fx_metrics
                    else -> R.string.section_gold_metrics
                }
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { (label, value) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevatedSurface)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                        )
                        Text(
                            text = value,
                            style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                if (pair.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
