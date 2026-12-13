package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ChartOverlays
import com.example.domain.model.GoldCandle
import com.example.domain.model.MarketAsset
import com.example.domain.model.Timeframe
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MIN_VISIBLE_BARS = 14f
private const val MAX_VISIBLE_BARS_CAP = 260f
private const val RIGHT_BREATHING_BARS = 3.0f

@Composable
fun InteractiveCandlestickCard(
    asset: MarketAsset,
    timeframe: Timeframe,
    candles: List<GoldCandle>,
    ema9: List<Double?>,
    ema20: List<Double?>,
    ema50: List<Double?>,
    liveSpotPrice: Double?,
    spotVsChartBasis: Double?,
    overlays: ChartOverlays,
    isLoading: Boolean,
    isExpanded: Boolean,
    showExpandButton: Boolean,
    chartHeight: Dp,
    onToggleEma9: () -> Unit,
    onToggleEma20: () -> Unit,
    onToggleEma50: () -> Unit,
    onToggleVolume: () -> Unit,
    onToggleExpand: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val textMeasurer = rememberTextMeasurer()

    var visibleBars by remember(asset, timeframe) { mutableFloatStateOf(timeframe.defaultVisibleBars.toFloat()) }
    var rightEdgeIndex by remember(asset, timeframe) { mutableFloatStateOf(Float.NaN) }
    var previousCandleCount by remember(asset, timeframe) { mutableIntStateOf(0) }
    var crosshairIndex by remember(asset, timeframe) { mutableStateOf<Int?>(null) }
    var crosshairYRatio by remember(asset, timeframe) { mutableStateOf<Float?>(null) }
    var crosshairModeLocked by remember(asset, timeframe) { mutableStateOf(false) }

    val maxVisibleBars = remember(candles.size) {
        max(MIN_VISIBLE_BARS, min(MAX_VISIBLE_BARS_CAP, (candles.size + RIGHT_BREATHING_BARS).coerceAtLeast(36f)))
    }

    LaunchedEffect(candles.size, asset, timeframe) {
        if (candles.isEmpty()) {
            previousCandleCount = 0
            rightEdgeIndex = Float.NaN
            crosshairIndex = null
            return@LaunchedEffect
        }
        val latestAnchor = (candles.size - 1) + RIGHT_BREATHING_BARS
        if (rightEdgeIndex.isNaN() || previousCandleCount == 0) {
            visibleBars = timeframe.defaultVisibleBars.toFloat()
                .coerceIn(MIN_VISIBLE_BARS, max(MIN_VISIBLE_BARS, min(maxVisibleBars, candles.size.toFloat() + RIGHT_BREATHING_BARS)))
            rightEdgeIndex = latestAnchor
        } else {
            val prevAnchor = (previousCandleCount - 1) + RIGHT_BREATHING_BARS
            val wasPinnedNearRight = rightEdgeIndex >= prevAnchor - 2.5f
            if (wasPinnedNearRight) {
                rightEdgeIndex = latestAnchor
            } else {
                val delta = candles.size - previousCandleCount
                rightEdgeIndex = (rightEdgeIndex + delta).coerceIn(MIN_VISIBLE_BARS * 0.45f, latestAnchor)
            }
        }
        previousCandleCount = candles.size
        crosshairIndex = crosshairIndex?.coerceIn(0, candles.lastIndex)
    }

    val effectiveRightEdge = if (rightEdgeIndex.isNaN()) {
        (candles.size - 1).coerceAtLeast(0) + RIGHT_BREATHING_BARS
    } else {
        rightEdgeIndex
    }
    val effectiveVisibleBars = visibleBars.coerceIn(MIN_VISIBLE_BARS, maxVisibleBars)
    val latestAnchor = (candles.size - 1).coerceAtLeast(0) + RIGHT_BREATHING_BARS
    val isScrolledBack = candles.isNotEmpty() && effectiveRightEdge < latestAnchor - 3.0f

    val zoomByFactor: (Float, Float) -> Unit = { factor, anchorRatio ->
        if (candles.isNotEmpty()) {
            val clampedAnchor = anchorRatio.coerceIn(0f, 1f)
            val oldVisible = effectiveVisibleBars
            val newVisible = (oldVisible / factor).coerceIn(MIN_VISIBLE_BARS, maxVisibleBars)
            val leftOld = effectiveRightEdge - oldVisible
            val anchorBar = leftOld + clampedAnchor * oldVisible
            val newLeft = anchorBar - clampedAnchor * newVisible
            val minRight = min(latestAnchor, max(4f, newVisible * 0.25f))
            visibleBars = newVisible
            rightEdgeIndex = (newLeft + newVisible).coerceIn(minRight, latestAnchor)
        }
    }

    val resetViewport: () -> Unit = {
        if (candles.isNotEmpty()) {
            visibleBars = timeframe.defaultVisibleBars.toFloat()
                .coerceIn(MIN_VISIBLE_BARS, max(MIN_VISIBLE_BARS, min(maxVisibleBars, candles.size.toFloat() + RIGHT_BREATHING_BARS)))
            rightEdgeIndex = latestAnchor
            crosshairIndex = null
            crosshairYRatio = null
            crosshairModeLocked = false
        }
    }

    val activeCandle = crosshairIndex?.let { candles.getOrNull(it) } ?: candles.lastOrNull()
    val isInspecting = crosshairIndex != null && candles.getOrNull(crosshairIndex!!) != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp)),
    ) {
        // Toolbar: Overlays on left, chart action controls on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayToggleChip(
                    label = stringResource(R.string.overlay_ema9),
                    dotColor = colors.ema9,
                    selected = overlays.showEma9,
                    onClick = onToggleEma9,
                    testTag = "toggle_ema9_chip",
                )
                OverlayToggleChip(
                    label = stringResource(R.string.overlay_ema20),
                    dotColor = colors.ema20,
                    selected = overlays.showEma20,
                    onClick = onToggleEma20,
                    testTag = "toggle_ema20_chip",
                )
                OverlayToggleChip(
                    label = stringResource(R.string.overlay_ema50),
                    dotColor = colors.ema50,
                    selected = overlays.showEma50,
                    onClick = onToggleEma50,
                    testTag = "toggle_ema50_chip",
                )
                OverlayToggleChip(
                    label = stringResource(R.string.overlay_volume),
                    dotColor = colors.bullish,
                    selected = overlays.showVolume,
                    onClick = onToggleVolume,
                    testTag = "toggle_volume_chip",
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        crosshairModeLocked = !crosshairModeLocked
                        if (!crosshairModeLocked) {
                            crosshairIndex = null
                            crosshairYRatio = null
                        } else if (candles.isNotEmpty() && crosshairIndex == null) {
                            crosshairIndex = floor(effectiveRightEdge - effectiveVisibleBars * 0.35f)
                                .toInt()
                                .coerceIn(0, candles.lastIndex)
                        }
                    },
                    modifier = Modifier.testTag("chart_crosshair_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = stringResource(R.string.cd_toggle_crosshair),
                        tint = if (crosshairModeLocked || isInspecting) {
                            colors.goldAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = { zoomByFactor(0.76f, 0.85f) },
                    modifier = Modifier.testTag("chart_zoom_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = stringResource(R.string.cd_zoom_out),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = { zoomByFactor(1.32f, 0.85f) },
                    modifier = Modifier.testTag("chart_zoom_in_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_zoom_in),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = resetViewport,
                    modifier = Modifier.testTag("chart_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = stringResource(R.string.cd_reset_chart),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (showExpandButton) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.testTag("chart_expand_button"),
                    ) {
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Outlined.CloseFullscreen
                            } else {
                                Icons.Outlined.OpenInFull
                            },
                            contentDescription = stringResource(R.string.cd_fullscreen_chart),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.7f), thickness = 1.dp)

        // OHLCV HUD Bar
        OhlcvHudBar(
            asset = asset,
            candle = activeCandle,
            timeframe = timeframe,
            isInspecting = isInspecting,
            crosshairModeLocked = crosshairModeLocked,
            onClearCrosshair = {
                crosshairIndex = null
                crosshairYRatio = null
                crosshairModeLocked = false
            },
        )

        // Main Chart Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .background(colors.chartBackground)
                .testTag("candlestick_chart_canvas"),
        ) {
            when {
                candles.isNotEmpty() -> {
                    val latestCandles by rememberUpdatedState(candles)
                    val latestVisible by rememberUpdatedState(effectiveVisibleBars)
                    val latestRight by rememberUpdatedState(effectiveRightEdge)
                    val latestAnchorState by rememberUpdatedState(latestAnchor)
                    val latestLocked by rememberUpdatedState(crosshairModeLocked)
                    val latestZoom by rememberUpdatedState(zoomByFactor)

                    var lastTapTimeMs by remember { mutableStateOf(0L) }
                    val axisWidthPxState = remember { mutableFloatStateOf(0f) }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            // Mouse wheel zoom & hover crosshair for desktop / tablet / ChromeOS
                            .pointerInput(asset, timeframe) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val plotWidth = (size.width - axisWidthPxState.floatValue).coerceAtLeast(1f)
                                        val pos = event.changes.firstOrNull()?.position ?: continue
                                        when (event.type) {
                                            PointerEventType.Scroll -> {
                                                val deltaY = event.changes.first().scrollDelta.y
                                                if (deltaY != 0f) {
                                                    val factor = if (deltaY < 0f) 1.16f else 0.86f
                                                    latestZoom(factor, (pos.x / plotWidth).coerceIn(0f, 1f))
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                            PointerEventType.Move -> {
                                                val isPressed = event.changes.any { it.pressed }
                                                if (!isPressed && !latestLocked && pos.x <= plotWidth && latestCandles.isNotEmpty()) {
                                                    val leftEdge = latestRight - latestVisible
                                                    val idx = (leftEdge + (pos.x / plotWidth) * latestVisible)
                                                        .roundToInt()
                                                        .coerceIn(0, latestCandles.lastIndex)
                                                    crosshairIndex = idx
                                                    crosshairYRatio = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                }
                                            }
                                            PointerEventType.Exit -> {
                                                if (!latestLocked) {
                                                    crosshairIndex = null
                                                    crosshairYRatio = null
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            // Touch gestures: horizontal pan, pinch-to-zoom, long-press crosshair, double-tap reset
                            .pointerInput(asset, timeframe) {
                                val touchSlop = viewConfiguration.touchSlop
                                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                                val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis

                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downTime = System.currentTimeMillis()
                                    val startPos = down.position
                                    var prevPos = startPos
                                    var mode = GestureMode.UNDECIDED
                                    val plotWidth = (size.width - axisWidthPxState.floatValue).coerceAtLeast(1f)

                                    fun updateCrosshair(position: Offset) {
                                        val list = latestCandles
                                        if (list.isEmpty()) return
                                        val leftEdge = latestRight - latestVisible
                                        val barIdx = (leftEdge + (position.x / plotWidth) * latestVisible)
                                            .roundToInt()
                                            .coerceIn(0, list.lastIndex)
                                        crosshairIndex = barIdx
                                        crosshairYRatio = (position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    }

                                    if (latestLocked) {
                                        mode = GestureMode.CROSSHAIR
                                        updateCrosshair(startPos)
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) {
                                            if (mode == GestureMode.UNDECIDED) {
                                                val elapsed = System.currentTimeMillis() - downTime
                                                if (elapsed < 260L) {
                                                    if (downTime - lastTapTimeMs < doubleTapTimeoutMs) {
                                                        resetViewport()
                                                        lastTapTimeMs = 0L
                                                    } else {
                                                        lastTapTimeMs = downTime
                                                    }
                                                }
                                            }
                                            break
                                        }

                                        if (pressed.size >= 2) {
                                            mode = GestureMode.ZOOM
                                            val zoom = event.calculateZoom()
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            if (zoom.isFinite() && abs(zoom - 1f) > 0.002f) {
                                                latestZoom(zoom, (centroid.x / plotWidth).coerceIn(0f, 1f))
                                            }
                                            event.changes.forEach { it.consume() }
                                            continue
                                        }

                                        val change = pressed.first()
                                        val curPos = change.position
                                        val totalDx = curPos.x - startPos.x
                                        val totalDy = curPos.y - startPos.y

                                        if (mode == GestureMode.UNDECIDED) {
                                            val heldMs = System.currentTimeMillis() - downTime
                                            if (heldMs >= longPressTimeoutMs && abs(totalDx) < touchSlop * 1.4f && abs(totalDy) < touchSlop * 1.4f) {
                                                mode = GestureMode.CROSSHAIR
                                                crosshairModeLocked = true
                                                updateCrosshair(curPos)
                                                change.consume()
                                            } else if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy) * 0.9f) {
                                                mode = GestureMode.PAN
                                                change.consume()
                                            } else if (abs(totalDy) > touchSlop * 1.3f && abs(totalDy) > abs(totalDx) * 1.35f) {
                                                // Yield cleanly to parent vertical scroll container
                                                break
                                            }
                                        }

                                        when (mode) {
                                            GestureMode.PAN -> {
                                                val stepDx = curPos.x - prevPos.x
                                                val barsDelta = (stepDx / plotWidth) * latestVisible
                                                val minRight = min(latestAnchorState, max(4f, latestVisible * 0.25f))
                                                rightEdgeIndex = (latestRight - barsDelta)
                                                    .coerceIn(minRight, latestAnchorState)
                                                change.consume()
                                            }
                                            GestureMode.CROSSHAIR -> {
                                                updateCrosshair(curPos)
                                                change.consume()
                                            }
                                            else -> Unit
                                        }
                                        prevPos = curPos
                                    }
                                }
                            },
                    ) {
                        val axisWidth = 80.dp.toPx()
                        axisWidthPxState.floatValue = axisWidth
                        val xAxisHeight = 26.dp.toPx()
                        val topPadding = 12.dp.toPx()
                        val plotWidth = (size.width - axisWidth).coerceAtLeast(1f)
                        val plotBottom = (size.height - xAxisHeight).coerceAtLeast(topPadding + 20f)

                        drawCandlestickChart(
                            asset = asset,
                            candles = candles,
                            ema9 = ema9,
                            ema20 = ema20,
                            ema50 = ema50,
                            liveSpotPrice = liveSpotPrice,
                            overlays = overlays,
                            timeframe = timeframe,
                            visibleBars = effectiveVisibleBars,
                            rightEdgeIndex = effectiveRightEdge,
                            crosshairIndex = crosshairIndex,
                            crosshairYRatio = crosshairYRatio,
                            plotWidth = plotWidth,
                            topPadding = topPadding,
                            plotBottom = plotBottom,
                            axisWidth = axisWidth,
                            xAxisHeight = xAxisHeight,
                            colors = colors,
                            textMeasurer = textMeasurer,
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isScrolledBack,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(150)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 82.dp, bottom = 36.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .testTag("jump_to_latest_button")
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.goldContainer.copy(alpha = 0.95f))
                                .border(1.dp, colors.goldAccent, RoundedCornerShape(999.dp))
                                .clickable {
                                    rightEdgeIndex = latestAnchor
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.label_latest),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.onGoldContainer,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.LastPage,
                                contentDescription = null,
                                tint = colors.onGoldContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                isLoading -> {
                    ChartLoadingPlaceholder(pairLabel = asset.pairLabel, colors = colors)
                }

                else -> {
                    ChartEmptyErrorState(
                        pairLabel = asset.pairLabel,
                        onRetry = onRetry,
                        colors = colors,
                    )
                }
            }
        }

        // Subtle footer with real candle count, H4 resampling notice, and Spot vs Chart basis
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardSurface)
                .border(0.dp, Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val leftNote = when {
                timeframe.isResampledFromH1 -> stringResource(R.string.label_resampled_h4)
                crosshairModeLocked || isInspecting -> stringResource(R.string.label_crosshair_active)
                else -> stringResource(R.string.label_crosshair_hint)
            }
            Text(
                text = leftNote,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = colors.textMuted,
                modifier = Modifier.weight(1f),
            )
            if (candles.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                val basisText = spotVsChartBasis?.let {
                    " · ${stringResource(R.string.label_spot_basis)} ${MarketFormatters.formatSignedAssetPrice(it, asset)}"
                }.orEmpty()
                Text(
                    text = "${candles.size} bars$basisText",
                    style = MarketTextStyles.monoMicro,
                    color = colors.textMuted,
                )
            }
        }
    }
}

private enum class GestureMode {
    UNDECIDED,
    PAN,
    ZOOM,
    CROSSHAIR,
}

@Composable
private fun OverlayToggleChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) dotColor.copy(alpha = 0.14f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) dotColor.copy(alpha = 0.55f) else colors.cardBorder,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (selected) dotColor else colors.textMuted.copy(alpha = 0.5f)),
        )
        Text(
            text = label,
            style = MarketTextStyles.monoMicro.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onSurface else colors.textMuted,
        )
    }
}

@Composable
private fun OhlcvHudBar(
    asset: MarketAsset,
    candle: GoldCandle?,
    timeframe: Timeframe,
    isInspecting: Boolean,
    crosshairModeLocked: Boolean,
    onClearCrosshair: () -> Unit,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isInspecting) colors.elevatedSurface else colors.chartBackground)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (candle == null) {
            Text(
                text = "O —  H —  L —  C —",
                style = MarketTextStyles.monoSmall,
                color = colors.textMuted,
            )
        } else {
            val candleColor = if (candle.isBullish) colors.bullish else colors.bearish
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = MarketFormatters.formatCrosshairTimestamp(candle.timestampSec, timeframe),
                        style = MarketTextStyles.monoMicro,
                        color = if (isInspecting) colors.goldAccent else colors.textMuted,
                    )
                    Text(
                        text = MarketFormatters.formatSignedPercent(candle.changePercent),
                        style = MarketTextStyles.monoMicro.copy(fontWeight = FontWeight.Bold),
                        color = candleColor,
                    )
                    if (candle.volume > 0.0) {
                        Text(
                            text = "V ${MarketFormatters.formatVolume(candle.volume)}",
                            style = MarketTextStyles.monoMicro,
                            color = colors.textMuted,
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OhlcDatum("O", candle.open, asset.priceDecimals, candleColor, colors.textMuted)
                    OhlcDatum("H", candle.high, asset.priceDecimals, candleColor, colors.textMuted)
                    OhlcDatum("L", candle.low, asset.priceDecimals, candleColor, colors.textMuted)
                    OhlcDatum("C", candle.close, asset.priceDecimals, candleColor, colors.textMuted)
                }
            }
            if (isInspecting || crosshairModeLocked) {
                Box(
                    modifier = Modifier
                        .testTag("clear_crosshair_button")
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.cardSurface)
                        .border(1.dp, colors.cardBorder, CircleShape)
                        .clickable(onClick = onClearCrosshair),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_crosshair),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OhlcDatum(
    key: String,
    value: Double,
    decimals: Int,
    valueColor: Color,
    keyColor: Color,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = key, style = MarketTextStyles.monoSmall, color = keyColor)
        Text(
            text = MarketFormatters.formatPrice(value, decimals),
            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
        )
    }
}

private fun DrawScope.drawCandlestickChart(
    asset: MarketAsset,
    candles: List<GoldCandle>,
    ema9: List<Double?>,
    ema20: List<Double?>,
    ema50: List<Double?>,
    liveSpotPrice: Double?,
    overlays: ChartOverlays,
    timeframe: Timeframe,
    visibleBars: Float,
    rightEdgeIndex: Float,
    crosshairIndex: Int?,
    crosshairYRatio: Float?,
    plotWidth: Float,
    topPadding: Float,
    plotBottom: Float,
    axisWidth: Float,
    xAxisHeight: Float,
    colors: MarketColors,
    textMeasurer: TextMeasurer,
) {
    val leftEdgeIndex = rightEdgeIndex - visibleBars
    val startIdx = floor(leftEdgeIndex).toInt().coerceIn(0, candles.lastIndex)
    val endIdx = ceil(rightEdgeIndex).toInt().coerceIn(0, candles.lastIndex)
    if (startIdx > endIdx) return

    var minPrice = Double.POSITIVE_INFINITY
    var maxPrice = Double.NEGATIVE_INFINITY
    var maxVolume = 0.0

    for (i in startIdx..endIdx) {
        val c = candles[i]
        if (c.low < minPrice) minPrice = c.low
        if (c.high > maxPrice) maxPrice = c.high
        if (c.volume > maxVolume) maxVolume = c.volume
        if (overlays.showEma9) ema9.getOrNull(i)?.let {
            if (it < minPrice) minPrice = it
            if (it > maxPrice) maxPrice = it
        }
        if (overlays.showEma20) ema20.getOrNull(i)?.let {
            if (it < minPrice) minPrice = it
            if (it > maxPrice) maxPrice = it
        }
        if (overlays.showEma50) ema50.getOrNull(i)?.let {
            if (it < minPrice) minPrice = it
            if (it > maxPrice) maxPrice = it
        }
    }

    if (!minPrice.isFinite() || !maxPrice.isFinite()) return
    val rawSpan = (maxPrice - minPrice)
        .coerceAtLeast(maxPrice * 0.0005)
        .coerceAtLeast(asset.pipSize * 4.0)
    val pad = rawSpan * 0.11
    val scaleMin = minPrice - pad
    val scaleMax = maxPrice + pad
    val scaleSpan = (scaleMax - scaleMin).coerceAtLeast(asset.pipSize)

    val drawVolume = overlays.showVolume && maxVolume > 0.0
    val totalPlotHeight = (plotBottom - topPadding).coerceAtLeast(24f)
    val volumeZoneHeight = if (drawVolume) totalPlotHeight * 0.18f else 0f
    val priceBottom = plotBottom - if (drawVolume) volumeZoneHeight + 6.dp.toPx() else 0f
    val priceHeight = (priceBottom - topPadding).coerceAtLeast(20f)

    fun indexToX(index: Float): Float = ((index - leftEdgeIndex) / visibleBars) * plotWidth
    fun priceToY(price: Double): Float {
        val norm = ((price - scaleMin) / scaleSpan).toFloat()
        return priceBottom - norm * priceHeight
    }

    val barStepPx = plotWidth / visibleBars
    val bodyWidthPx = (barStepPx * 0.68f).coerceIn(1.8f, 22.dp.toPx())
    val wickStrokePx = (barStepPx * 0.11f).coerceIn(1.dp.toPx(), 2.2.dp.toPx())
    val dashGrid = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
    val axisTextStyle: TextStyle = MarketTextStyles.monoMicro.copy(color = colors.chartAxisText, fontSize = 9.8.sp)

    // Separator lines for axes
    drawLine(
        color = colors.chartGrid,
        start = Offset(plotWidth, 0f),
        end = Offset(plotWidth, size.height),
        strokeWidth = 1.dp.toPx(),
    )
    drawLine(
        color = colors.chartGrid,
        start = Offset(0f, plotBottom),
        end = Offset(size.width, plotBottom),
        strokeWidth = 1.dp.toPx(),
    )

    // Horizontal price gridlines + right Y-axis labels
    val gridRows = 5
    for (step in 0..gridRows) {
        val ratio = step.toFloat() / gridRows.toFloat()
        val price = scaleMax - ratio * scaleSpan
        val y = topPadding + ratio * priceHeight
        drawLine(
            color = colors.chartGrid,
            start = Offset(0f, y),
            end = Offset(plotWidth, y),
            strokeWidth = 1f,
            pathEffect = dashGrid,
        )
        val label = MarketFormatters.formatPrice(price, asset.priceDecimals)
        val measured = textMeasurer.measure(label, style = axisTextStyle)
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                x = plotWidth + 6.dp.toPx(),
                y = (y - measured.size.height / 2f).coerceIn(2f, plotBottom - measured.size.height - 2f),
            ),
        )
    }

    // Vertical time gridlines + bottom X-axis ticks
    val desiredTimeTicks = (plotWidth / 96.dp.toPx()).toInt().coerceIn(3, 7)
    val indexStep = max(1, ceil(visibleBars / desiredTimeTicks).toInt())
    val firstTickIdx = ((startIdx / indexStep) * indexStep).coerceAtLeast(0)
    var lastLabelRight = -100f
    var tickIdx = firstTickIdx
    while (tickIdx <= endIdx) {
        val x = indexToX(tickIdx.toFloat())
        if (x in 6f..(plotWidth - 6f)) {
            drawLine(
                color = colors.chartGrid.copy(alpha = 0.65f),
                start = Offset(x, 0f),
                end = Offset(x, plotBottom),
                strokeWidth = 1f,
                pathEffect = dashGrid,
            )
            val label = MarketFormatters.formatAxisTimestamp(candles[tickIdx].timestampSec, timeframe)
            val measured = textMeasurer.measure(label, style = axisTextStyle)
            val labelLeft = (x - measured.size.width / 2f).coerceIn(4f, plotWidth - measured.size.width - 4f)
            if (labelLeft > lastLabelRight + 10.dp.toPx()) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelLeft, plotBottom + (xAxisHeight - measured.size.height) / 2f),
                )
                lastLabelRight = labelLeft + measured.size.width
            }
        }
        tickIdx += indexStep
    }

    // Plot interior clipped strictly inside plot bounds
    clipRect(left = 0f, top = 0f, right = plotWidth, bottom = plotBottom) {
        // Highlight hovered/selected candle column softly
        crosshairIndex?.let { sel ->
            if (sel in startIdx..endIdx) {
                val cx = indexToX(sel.toFloat())
                val colW = max(bodyWidthPx + 4f, barStepPx)
                drawRect(
                    color = colors.goldAccent.copy(alpha = 0.08f),
                    topLeft = Offset(cx - colW / 2f, 0f),
                    size = Size(colW, plotBottom),
                )
            }
        }

        // Volume histogram bars
        if (drawVolume) {
            for (i in startIdx..endIdx) {
                val c = candles[i]
                if (c.volume <= 0.0) continue
                val x = indexToX(i.toFloat())
                val h = ((c.volume / maxVolume).toFloat() * volumeZoneHeight).coerceAtLeast(1.5f)
                drawRect(
                    color = if (c.isBullish) colors.volumeBull else colors.volumeBear,
                    topLeft = Offset(x - bodyWidthPx / 2f, plotBottom - h),
                    size = Size(bodyWidthPx, h),
                )
            }
        }

        // Candlesticks
        val cornerPx = if (bodyWidthPx >= 5f) 1.2.dp.toPx() else 0f
        for (i in startIdx..endIdx) {
            val c = candles[i]
            val x = indexToX(i.toFloat())
            val candleColor = if (c.isBullish) colors.bullish else colors.bearish
            val highY = priceToY(c.high)
            val lowY = priceToY(c.low)
            val openY = priceToY(c.open)
            val closeY = priceToY(c.close)

            drawLine(
                color = candleColor,
                start = Offset(x, highY),
                end = Offset(x, lowY),
                strokeWidth = wickStrokePx,
                cap = StrokeCap.Round,
            )

            val topY = min(openY, closeY)
            val rawHeight = abs(closeY - openY)
            val bodyHeight = max(rawHeight, 1.3.dp.toPx())
            if (cornerPx > 0f && bodyHeight > cornerPx * 2f) {
                drawRoundRect(
                    color = candleColor,
                    topLeft = Offset(x - bodyWidthPx / 2f, topY),
                    size = Size(bodyWidthPx, bodyHeight),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            } else {
                drawRect(
                    color = candleColor,
                    topLeft = Offset(x - bodyWidthPx / 2f, topY),
                    size = Size(bodyWidthPx, bodyHeight),
                )
            }
        }

        // EMA overlay curves
        if (overlays.showEma9) {
            drawEmaLine(ema9, startIdx, endIdx, ::indexToX, ::priceToY, colors.ema9)
        }
        if (overlays.showEma20) {
            drawEmaLine(ema20, startIdx, endIdx, ::indexToX, ::priceToY, colors.ema20)
        }
        if (overlays.showEma50) {
            drawEmaLine(ema50, startIdx, endIdx, ::indexToX, ::priceToY, colors.ema50)
        }

        // Subtle dotted live spot reference line if within visible price window
        if (liveSpotPrice != null && liveSpotPrice in scaleMin..scaleMax) {
            val spotY = priceToY(liveSpotPrice)
            drawLine(
                color = colors.goldAccent.copy(alpha = 0.65f),
                start = Offset(0f, spotY),
                end = Offset(plotWidth, spotY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 6f), 0f),
            )
        }

        // Latest candle close reference line
        val lastCandle = candles.last()
        val lastColor = if (lastCandle.isBullish) colors.bullish else colors.bearish
        val lastY = priceToY(lastCandle.close).coerceIn(topPadding, priceBottom)
        drawLine(
            color = lastColor.copy(alpha = 0.8f),
            start = Offset(0f, lastY),
            end = Offset(plotWidth, lastY),
            strokeWidth = 1.1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
        )
    }

    // Y-axis badge for last candle close
    val lastCandle = candles.last()
    val lastColor = if (lastCandle.isBullish) colors.bullish else colors.bearish
    val lastY = priceToY(lastCandle.close).coerceIn(topPadding + 8f, priceBottom - 8f)
    drawAxisPricePill(
        text = MarketFormatters.formatPrice(lastCandle.close, asset.priceDecimals),
        centerY = lastY,
        plotWidth = plotWidth,
        axisWidth = axisWidth,
        plotBottom = plotBottom,
        bgColor = lastColor,
        textColor = Color.White,
        textMeasurer = textMeasurer,
    )

    // Crosshair lines & dynamic axis pills
    val selIdx = crosshairIndex
    if (selIdx != null && selIdx in candles.indices) {
        val cx = indexToX(selIdx.toFloat())
        if (cx in 0f..plotWidth) {
            val selectedCandle = candles[selIdx]
            val cy = if (crosshairYRatio != null) {
                (crosshairYRatio * size.height).coerceIn(topPadding, priceBottom)
            } else {
                priceToY(selectedCandle.close).coerceIn(topPadding, priceBottom)
            }
            val cursorPrice = (scaleMax - ((cy - topPadding) / priceHeight) * scaleSpan)
                .coerceIn(scaleMin, scaleMax)
            val crosshairDash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)

            drawLine(
                color = colors.crosshairLine.copy(alpha = 0.85f),
                start = Offset(cx, 0f),
                end = Offset(cx, plotBottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = crosshairDash,
            )
            drawLine(
                color = colors.crosshairLine.copy(alpha = 0.85f),
                start = Offset(0f, cy),
                end = Offset(plotWidth, cy),
                strokeWidth = 1.dp.toPx(),
                pathEffect = crosshairDash,
            )
            drawCircle(
                color = colors.goldAccent,
                radius = 4.dp.toPx(),
                center = Offset(cx, priceToY(selectedCandle.close).coerceIn(topPadding, priceBottom)),
            )

            drawAxisPricePill(
                text = MarketFormatters.formatPrice(cursorPrice, asset.priceDecimals),
                centerY = cy,
                plotWidth = plotWidth,
                axisWidth = axisWidth,
                plotBottom = plotBottom,
                bgColor = colors.crosshairBadgeBg,
                textColor = colors.crosshairBadgeText,
                textMeasurer = textMeasurer,
            )

            val dateLabel = MarketFormatters.formatAxisTimestamp(selectedCandle.timestampSec, timeframe)
            val measuredDate = textMeasurer.measure(
                text = dateLabel,
                style = MarketTextStyles.monoMicro.copy(
                    color = colors.crosshairBadgeText,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            val pillW = measuredDate.size.width + 12.dp.toPx()
            val pillH = measuredDate.size.height + 6.dp.toPx()
            val pillLeft = (cx - pillW / 2f).coerceIn(2f, plotWidth - pillW - 2f)
            val pillTop = plotBottom + (xAxisHeight - pillH) / 2f
            drawRoundRect(
                color = colors.crosshairBadgeBg,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawText(
                textLayoutResult = measuredDate,
                topLeft = Offset(pillLeft + 6.dp.toPx(), pillTop + 3.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawEmaLine(
    series: List<Double?>,
    startIdx: Int,
    endIdx: Int,
    indexToX: (Float) -> Float,
    priceToY: (Double) -> Float,
    color: Color,
) {
    if (series.isEmpty()) return
    val from = (startIdx - 1).coerceAtLeast(0)
    val to = (endIdx + 1).coerceAtMost(series.lastIndex)
    val path = Path()
    var started = false
    for (i in from..to) {
        val value = series[i] ?: continue
        val x = indexToX(i.toFloat())
        val y = priceToY(value)
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    if (started) {
        drawPath(
            path = path,
            color = color.copy(alpha = 0.9f),
            style = Stroke(
                width = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

private fun DrawScope.drawAxisPricePill(
    text: String,
    centerY: Float,
    plotWidth: Float,
    axisWidth: Float,
    plotBottom: Float,
    bgColor: Color,
    textColor: Color,
    textMeasurer: TextMeasurer,
) {
    val measured = textMeasurer.measure(
        text = text,
        style = MarketTextStyles.monoMicro.copy(
            color = textColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
    val pillH = measured.size.height + 6.dp.toPx()
    val pillW = (axisWidth - 6.dp.toPx()).coerceAtLeast(measured.size.width + 8.dp.toPx())
    val pillTop = (centerY - pillH / 2f).coerceIn(2f, plotBottom - pillH - 2f)
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(plotWidth + 3.dp.toPx(), pillTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            x = plotWidth + 3.dp.toPx() + (pillW - measured.size.width) / 2f,
            y = pillTop + (pillH - measured.size.height) / 2f,
        ),
    )
}

@Composable
private fun ChartLoadingPlaceholder(
    pairLabel: String,
    colors: MarketColors,
) {
    val transition = rememberInfiniteTransition(label = "chart_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton_alpha",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CandlestickChart,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(38.dp),
            )
            Text(
                text = stringResource(R.string.loading_chart, pairLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
private fun ChartEmptyErrorState(
    pairLabel: String,
    onRetry: () -> Unit,
    colors: MarketColors,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.elevatedSurface)
                .border(1.dp, colors.cardBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.CandlestickChart,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.error_no_chart_data, pairLabel),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.error_no_chart_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.goldAccent,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
            modifier = Modifier.testTag("retry_chart_button"),
        ) {
            Text(
                text = stringResource(R.string.label_retry),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
