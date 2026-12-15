package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DataFreshnessStatus
import com.example.domain.model.FeedBanner
import com.example.domain.model.MarketAsset
import com.example.domain.model.PerformancePeriod
import com.example.domain.model.PriceFlashDirection
import com.example.domain.model.SpotQuote
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.Timeframe
import com.example.ui.GoldMarketUiState
import com.example.ui.SubscriptionChatUiState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters

@Composable
fun TerminalTopBar(
    state: GoldMarketUiState,
    onRefresh: () -> Unit,
    onToggleAutoRefresh: () -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "live_indicator")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "refresh_spin",
    )

    val (statusLabel, statusColor, showPulse) = when {
        state.spotQuote == null && !state.isInitialSpotLoading ->
            Triple(stringResource(R.string.status_offline), colors.textMuted, false)
        state.banner is FeedBanner.NetworkUsingCache || state.banner is FeedBanner.RateLimited ->
            Triple(stringResource(R.string.status_cached), colors.neutral, false)
        state.spotQuote?.dataState?.status == DataFreshnessStatus.STALE ->
            Triple(stringResource(R.string.status_stale), colors.neutral, false)
        !state.isAutoRefreshEnabled ->
            Triple(stringResource(R.string.status_auto_paused), colors.neutral, false)
        else ->
            Triple(stringResource(R.string.status_live), colors.bullish, true)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_gold_emblem),
                contentDescription = stringResource(R.string.cd_brand_logo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.brand_wordmark),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                    ),
                    color = colors.goldAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.2.sp,
                    ),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusColor.copy(alpha = 0.14f))
                    .border(1.dp, statusColor.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(if (showPulse) pulseAlpha else 1f)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                    color = statusColor,
                )
            }

            IconButton(
                onClick = onToggleAutoRefresh,
                modifier = Modifier.testTag("toggle_auto_refresh_button"),
            ) {
                Icon(
                    imageVector = if (state.isAutoRefreshEnabled) {
                        Icons.Outlined.PauseCircleOutline
                    } else {
                        Icons.Outlined.PlayCircleOutline
                    },
                    contentDescription = stringResource(R.string.cd_toggle_auto_refresh),
                    tint = if (state.isAutoRefreshEnabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        colors.goldAccent
                    },
                )
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("refresh_market_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.cd_refresh),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(if (state.isRefreshing) spinAngle else 0f),
                )
            }

            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("toggle_theme_button"),
            ) {
                Icon(
                    imageVector = if (state.isDarkTheme) {
                        Icons.Outlined.LightMode
                    } else {
                        Icons.Outlined.DarkMode
                    },
                    contentDescription = stringResource(R.string.cd_toggle_theme),
                    tint = colors.goldAccent,
                )
            }
        }
    }
}

@Composable
fun SubscriptionSupportBar(
    subState: SubscriptionChatUiState,
    onOpenSubscription: () -> Unit,
    onOpenLiveChat: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val sub = subState.mySubscription
    val effStatus = sub?.effectiveStatus(subState.nowMillis) ?: SubscriptionStatus.TRIAL
    val planTint = when {
        subState.isAdmin -> colors.goldAccent
        effStatus == SubscriptionStatus.TRIAL || effStatus == SubscriptionStatus.ACTIVE -> colors.bullish
        else -> colors.bearish
    }
    val planLabel = when {
        subState.isAdmin -> "Admin Mode"
        sub == null -> stringResource(R.string.label_subscription_trial)
        effStatus == SubscriptionStatus.TRIAL -> "Trial · ${sub.formatCountdown(subState.nowMillis)}"
        effStatus == SubscriptionStatus.ACTIVE -> "Pro · ${sub.formatCountdown(subState.nowMillis)}"
        effStatus == SubscriptionStatus.SUSPENDED -> "Suspended"
        else -> "Expired · Renew"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("open_subscription_button")
                .clip(RoundedCornerShape(10.dp))
                .background(planTint.copy(alpha = 0.13f))
                .border(1.dp, planTint.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenSubscription)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WorkspacePremium,
                contentDescription = stringResource(R.string.cd_open_subscription),
                tint = planTint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = planLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = planTint,
                maxLines = 1,
            )
        }

        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("open_live_chat_button")
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardSurface)
                .border(
                    1.dp,
                    if (subState.unreadUserChatCount > 0) colors.goldAccent else colors.cardBorder,
                    RoundedCornerShape(10.dp),
                )
                .clickable(onClick = onOpenLiveChat)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Chat,
                contentDescription = stringResource(R.string.cd_open_live_chat),
                tint = colors.goldAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.label_live_chat),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (!subState.isAdmin && subState.unreadUserChatCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.goldAccent)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = subState.unreadUserChatCount.toString(),
                        style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onGoldContainer,
                    )
                }
            }
        }

        if (subState.isAdmin) {
            val pendingActions = subState.unreadUserChatCount + subState.allNowPayments.count { !it.creditedByAdmin }
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_admin_console_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.goldContainer)
                    .border(1.dp, colors.goldAccent, RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenAdminConsole)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AdminPanelSettings,
                    contentDescription = stringResource(R.string.cd_open_admin_console),
                    tint = colors.onGoldContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (pendingActions > 0) {
                        "${stringResource(R.string.label_admin_console)} ($pendingActions)"
                    } else {
                        stringResource(R.string.label_admin_console)
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onGoldContainer,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AssetSwitcherBar(
    selectedAsset: MarketAsset,
    spotQuote: SpotQuote?,
    onSelectAsset: (MarketAsset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MarketAsset.entries.forEach { asset ->
            val selected = asset == selectedAsset
            val (accent, container, onContainer) = when {
                asset == MarketAsset.BTC -> Triple(colors.btcAccent, colors.btcContainer, colors.onBtcContainer)
                asset.isForex -> Triple(
                    colors.ema20,
                    colors.ema20.copy(alpha = 0.16f),
                    MaterialTheme.colorScheme.onSurface,
                )
                else -> Triple(colors.goldAccent, colors.goldContainer, colors.onGoldContainer)
            }
            val bgColor by animateColorAsState(
                targetValue = if (selected) container else colors.cardSurface,
                animationSpec = tween(180),
                label = "asset_bg_${asset.name}",
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) accent else colors.cardBorder,
                animationSpec = tween(180),
                label = "asset_border_${asset.name}",
            )
            val livePrice = spotQuote?.priceFor(asset)

            Row(
                modifier = Modifier
                    .testTag("asset_tab_${asset.name.lowercase()}")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelectAsset(asset) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) accent else accent.copy(alpha = 0.45f)),
                )
                Text(
                    text = asset.pairLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    ),
                    color = if (selected) onContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = livePrice?.let { MarketFormatters.formatAssetPrice(it, asset) }
                        ?: stringResource(R.string.label_not_available),
                    style = MarketTextStyles.monoSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroPriceStrip(
    state: GoldMarketUiState,
    isCompact: Boolean,
    onRetry: () -> Unit,
    onSignalClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val (assetAccent, assetContainer, assetOnContainer) = when {
        state.selectedAsset == MarketAsset.BTC ->
            Triple(colors.btcAccent, colors.btcContainer, colors.onBtcContainer)
        state.selectedAsset.isForex -> Triple(
            colors.ema20,
            colors.ema20.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.onSurface,
        )
        else -> Triple(colors.goldAccent, colors.goldContainer, colors.onGoldContainer)
    }
    val activePrice = state.activeSpotPrice
    val dayMetric = state.performanceMetrics.firstOrNull { it.period == PerformancePeriod.DAY }
    val changeAbs = dayMetric?.changeAbsolute
    val changePct = dayMetric?.changePercent
    val isPositive = (changePct ?: 0.0) >= 0.0

    val flashBg by animateColorAsState(
        targetValue = when (state.priceFlash) {
            PriceFlashDirection.UP -> colors.bullish.copy(alpha = 0.24f)
            PriceFlashDirection.DOWN -> colors.bearish.copy(alpha = 0.24f)
            PriceFlashDirection.NONE -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 280),
        label = "spot_price_flash",
    )

    val glowColor = assetAccent.copy(alpha = if (colors.isDark) 0.10f else 0.06f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(size.width * 0.14f, 0f),
                        radius = size.width * 0.65f,
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.14f, 0f),
                )
            }
            .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(assetContainer)
                            .border(1.dp, assetAccent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = state.selectedAsset.pairLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = assetOnContainer,
                        )
                    }
                    Text(
                        text = state.selectedAsset.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                SignalBadgePill(
                    action = state.technicalSummary.action,
                    prefix = state.selectedTimeframe.label,
                    solidAccent = true,
                    modifier = Modifier
                        .testTag("hero_signal_badge")
                        .then(
                            if (onSignalClick != null) {
                                Modifier.clickable(onClick = onSignalClick)
                            } else {
                                Modifier
                            }
                        ),
                )
            }

            when {
                activePrice != null && state.spotQuote != null -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = MarketFormatters.formatAssetPrice(activePrice, state.selectedAsset),
                            style = if (isCompact) MarketTextStyles.monoHeroCompact else MarketTextStyles.monoHero,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("live_spot_price_text")
                                .clip(RoundedCornerShape(8.dp))
                                .background(flashBg)
                                .padding(horizontal = if (state.priceFlash == PriceFlashDirection.NONE) 0.dp else 6.dp),
                        )

                        if (changeAbs != null && changePct != null) {
                            val tint = if (isPositive) colors.bullish else colors.bearish
                            val tintBg = if (isPositive) colors.bullishContainer else colors.bearishContainer
                            val onTintBg = if (isPositive) colors.onBullishContainer else colors.onBearishContainer
                            Row(
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .testTag("daily_change_badge")
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tintBg)
                                    .border(1.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (isPositive) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "${MarketFormatters.formatSignedAssetPrice(changeAbs, state.selectedAsset)} (${MarketFormatters.formatSignedPercent(changePct)})",
                                    style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.Bold),
                                    color = onTintBg,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val clockLabel = MarketFormatters.formatIsoClockTime(
                            state.spotQuote.priceAsOfIso ?: state.spotQuote.updatedAtIso
                        )
                        val relAge = MarketFormatters.formatRelativeAge(
                            state.spotQuote.fetchedAtMillis,
                            state.nowMillis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            val unitLabel = state.selectedAsset.quoteUnit
                            Text(
                                text = buildString {
                                    append(unitLabel)
                                    if (clockLabel != null) append(" · $clockLabel")
                                    append(" · synced $relAge")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                            )
                        }
                    }
                }

                state.isInitialSpotLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(170.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.elevatedSurface),
                        )
                        Text(
                            text = stringResource(R.string.loading_spot),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = colors.bearish,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.error_no_spot_data),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(
                            onClick = onRetry,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.goldAccent),
                            modifier = Modifier.testTag("retry_spot_button"),
                        ) {
                            Text(text = stringResource(R.string.label_retry))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimeframeSelectorBar(
    selectedTimeframe: Timeframe,
    onSelect: (Timeframe) -> Unit,
    modifier: Modifier = Modifier,
    selectedAsset: MarketAsset = MarketAsset.XAU,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    val colors = LocalMarketColors.current
    val (activeBorder, activeBg, activeText) = when {
        selectedAsset == MarketAsset.BTC ->
            Triple(colors.btcAccent, colors.btcContainer, colors.onBtcContainer)
        selectedAsset.isForex -> Triple(
            colors.ema20,
            colors.ema20.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.onSurface,
        )
        else -> Triple(colors.goldAccent, colors.goldContainer, colors.onGoldContainer)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Timeframe.entries.forEach { timeframe ->
            val selected = timeframe == selectedTimeframe
            val bgColor by animateColorAsState(
                targetValue = if (selected) activeBg else colors.cardSurface,
                animationSpec = tween(160),
                label = "tf_bg_${timeframe.name}",
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) activeBorder else colors.cardBorder,
                animationSpec = tween(160),
                label = "tf_border_${timeframe.name}",
            )
            val textColor = if (selected) {
                activeText
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .testTag("timeframe_button_${timeframe.label.lowercase()}")
                    .minimumInteractiveComponentSize()
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelect(timeframe) }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = timeframe.label,
                    style = MarketTextStyles.monoMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = textColor,
                )
            }
        }
    }
}

@Composable
fun FeedStatusBanner(
    banner: FeedBanner,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    AnimatedVisibility(visible = banner !is FeedBanner.None, modifier = modifier) {
        val (icon, text, tint, showRetry) = when (banner) {
            is FeedBanner.RateLimited -> Quad(
                Icons.Outlined.HourglassTop,
                "${stringResource(R.string.error_rate_limited)} (${banner.retryAfterSeconds}s)",
                colors.neutral,
                false,
            )
            FeedBanner.UpstreamUnavailable -> Quad(
                Icons.Outlined.WarningAmber,
                stringResource(R.string.error_upstream_unavailable),
                colors.bearish,
                true,
            )
            is FeedBanner.StaleFeed -> Quad(
                Icons.Outlined.Schedule,
                buildString {
                    append("Feed paused or stale")
                    if (banner.asOfLabel != null) append(" (last quote ${banner.asOfLabel})")
                    append(" — displaying verified XAUS rate.")
                },
                colors.neutral,
                true,
            )
            FeedBanner.NetworkUsingCache -> Quad(
                Icons.Outlined.CloudOff,
                stringResource(R.string.error_network_cached),
                colors.neutral,
                true,
            )
            FeedBanner.None -> return@AnimatedVisibility
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.12f))
                .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (showRetry) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = tint),
                    modifier = Modifier.testTag("banner_retry_button"),
                ) {
                    Text(
                        text = stringResource(R.string.label_retry),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(6.dp))
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
