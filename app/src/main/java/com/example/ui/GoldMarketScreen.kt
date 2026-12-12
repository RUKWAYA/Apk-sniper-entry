package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.domain.model.MobileSectionTab
import com.example.ui.components.AssetSwitcherBar
import com.example.ui.components.BullionMetricsCard
import com.example.ui.components.FeedStatusBanner
import com.example.ui.components.HeroPriceStrip
import com.example.ui.components.InteractiveCandlestickCard
import com.example.ui.components.MarketRangesCard
import com.example.ui.components.PerformanceStripCard
import com.example.ui.components.TechnicalSignalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.components.TimeframeSelectorBar
import com.example.ui.theme.LocalMarketColors

@Composable
fun GoldMarketScreen(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalMarketColors.current

    // Pause automatic polling cleanly whenever the app moves to the background
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.pollSpotWhileActive()
        }
    }
    LaunchedEffect(lifecycleOwner, state.selectedAsset, state.selectedTimeframe) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.pollChartWhileActive(state.selectedAsset, state.selectedTimeframe)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val width = maxWidth
        val height = maxHeight
        val isExpandedDesktop = width >= 960.dp
        val isMediumTablet = width in 600.dp..<960.dp
        val isCompactPhone = width < 600.dp

        if (isCompactPhone && state.selectedMobileTab != MobileSectionTab.CHART) {
            BackHandler {
                viewModel.selectMobileTab(MobileSectionTab.CHART)
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    TerminalTopBar(
                        state = state,
                        onRefresh = viewModel::refreshAll,
                        onToggleAutoRefresh = viewModel::toggleAutoRefresh,
                        onToggleTheme = viewModel::toggleTheme,
                    )
                    HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f), thickness = 1.dp)
                }
            },
            bottomBar = {
                if (isCompactPhone) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)
                        NavigationBar(
                            containerColor = colors.cardSurface,
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp,
                        ) {
                            val itemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.onGoldContainer,
                                selectedTextColor = colors.goldAccent,
                                indicatorColor = colors.goldContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.CHART,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.CHART) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedMobileTab == MobileSectionTab.CHART) {
                                            Icons.Filled.CandlestickChart
                                        } else {
                                            Icons.Outlined.CandlestickChart
                                        },
                                        contentDescription = stringResource(R.string.tab_overview),
                                    )
                                },
                                label = { Text(text = stringResource(R.string.tab_overview)) },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_chart"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.TECHNICALS,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.TECHNICALS) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedMobileTab == MobileSectionTab.TECHNICALS) {
                                            Icons.Filled.Speed
                                        } else {
                                            Icons.Outlined.Speed
                                        },
                                        contentDescription = stringResource(R.string.tab_technicals),
                                    )
                                },
                                label = { Text(text = stringResource(R.string.tab_technicals)) },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_technicals"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.STATS,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.STATS) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedMobileTab == MobileSectionTab.STATS) {
                                            Icons.Filled.Analytics
                                        } else {
                                            Icons.Outlined.Analytics
                                        },
                                        contentDescription = stringResource(R.string.tab_markets),
                                    )
                                },
                                label = { Text(text = stringResource(R.string.tab_markets)) },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_stats"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            when {
                isExpandedDesktop -> {
                    ExpandedTerminalLayout(
                        state = state,
                        viewModel = viewModel,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }

                isMediumTablet -> {
                    MediumTabletLayout(
                        state = state,
                        viewModel = viewModel,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }

                else -> {
                    CompactPhoneLayout(
                        state = state,
                        viewModel = viewModel,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedTerminalLayout(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    viewportHeight: Dp,
    contentPadding: PaddingValues,
) {
    val chartHeight = (viewportHeight - 365.dp).coerceIn(320.dp, 620.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FeedStatusBanner(banner = state.banner, onRetry = viewModel::refreshAll)

        AssetSwitcherBar(
            selectedAsset = state.selectedAsset,
            spotQuote = state.spotQuote,
            onSelectAsset = viewModel::selectAsset,
        )

        HeroPriceStrip(
            state = state,
            isCompact = false,
            onRetry = viewModel::refreshAll,
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Left primary trading workspace
            Column(
                modifier = Modifier
                    .weight(1.65f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TimeframeSelectorBar(
                    selectedTimeframe = state.selectedTimeframe,
                    selectedAsset = state.selectedAsset,
                    onSelect = viewModel::selectTimeframe,
                    contentPadding = PaddingValues(0.dp),
                )
                InteractiveCandlestickCard(
                    asset = state.selectedAsset,
                    timeframe = state.selectedTimeframe,
                    candles = state.candles,
                    ema9 = state.ema9,
                    ema20 = state.ema20,
                    ema50 = state.ema50,
                    liveSpotPrice = state.activeSpotPrice,
                    spotVsChartBasis = state.spotVsChartBasis,
                    overlays = state.overlays,
                    isLoading = state.isChartLoading,
                    isExpanded = false,
                    showExpandButton = false,
                    chartHeight = chartHeight,
                    onToggleEma9 = viewModel::toggleEma9,
                    onToggleEma20 = viewModel::toggleEma20,
                    onToggleEma50 = viewModel::toggleEma50,
                    onToggleVolume = viewModel::toggleVolume,
                    onToggleExpand = viewModel::toggleChartExpanded,
                    onRetry = viewModel::refreshAll,
                )
                PerformanceStripCard(
                    metrics = state.performanceMetrics,
                    stretchColumns = true,
                )
                AttributionFooter()
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Right supporting pane: Buy/Sell gauge, indicators, ranges, cross metrics
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TechnicalSignalCard(
                    timeframe = state.selectedTimeframe,
                    summary = state.technicalSummary,
                    isTableExpanded = state.isIndicatorsTableExpanded,
                    onToggleTable = viewModel::toggleIndicatorsTableExpanded,
                )
                MarketRangesCard(
                    history = state.history,
                    currentSpot = state.activeSpotPrice,
                )
                BullionMetricsCard(
                    asset = state.selectedAsset,
                    spot = state.spotQuote,
                    previousClose = state.previousClose,
                    chartLastClose = state.candles.lastOrNull()?.close,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MediumTabletLayout(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    viewportHeight: Dp,
    contentPadding: PaddingValues,
) {
    val chartHeight = if (state.isChartExpanded) {
        (viewportHeight * 0.62f).coerceIn(420.dp, 640.dp)
    } else {
        (viewportHeight * 0.42f).coerceIn(320.dp, 460.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 900.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FeedStatusBanner(banner = state.banner, onRetry = viewModel::refreshAll)
            AssetSwitcherBar(
                selectedAsset = state.selectedAsset,
                spotQuote = state.spotQuote,
                onSelectAsset = viewModel::selectAsset,
            )
            HeroPriceStrip(
                state = state,
                isCompact = false,
                onRetry = viewModel::refreshAll,
            )
            TimeframeSelectorBar(
                selectedTimeframe = state.selectedTimeframe,
                selectedAsset = state.selectedAsset,
                onSelect = viewModel::selectTimeframe,
            )
            InteractiveCandlestickCard(
                asset = state.selectedAsset,
                timeframe = state.selectedTimeframe,
                candles = state.candles,
                ema9 = state.ema9,
                ema20 = state.ema20,
                ema50 = state.ema50,
                liveSpotPrice = state.activeSpotPrice,
                spotVsChartBasis = state.spotVsChartBasis,
                overlays = state.overlays,
                isLoading = state.isChartLoading,
                isExpanded = state.isChartExpanded,
                showExpandButton = true,
                chartHeight = chartHeight,
                onToggleEma9 = viewModel::toggleEma9,
                onToggleEma20 = viewModel::toggleEma20,
                onToggleEma50 = viewModel::toggleEma50,
                onToggleVolume = viewModel::toggleVolume,
                onToggleExpand = viewModel::toggleChartExpanded,
                onRetry = viewModel::refreshAll,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            PerformanceStripCard(
                metrics = state.performanceMetrics,
                stretchColumns = true,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                TechnicalSignalCard(
                    timeframe = state.selectedTimeframe,
                    summary = state.technicalSummary,
                    isTableExpanded = state.isIndicatorsTableExpanded,
                    onToggleTable = viewModel::toggleIndicatorsTableExpanded,
                    modifier = Modifier.weight(1f),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MarketRangesCard(
                        history = state.history,
                        currentSpot = state.activeSpotPrice,
                    )
                    BullionMetricsCard(
                        asset = state.selectedAsset,
                        spot = state.spotQuote,
                        previousClose = state.previousClose,
                        chartLastClose = state.candles.lastOrNull()?.close,
                    )
                }
            }
            AttributionFooter(modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun CompactPhoneLayout(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    viewportHeight: Dp,
    contentPadding: PaddingValues,
) {
    val chartHeight = if (state.isChartExpanded) {
        (viewportHeight * 0.58f).coerceIn(380.dp, 540.dp)
    } else {
        (viewportHeight * 0.40f).coerceIn(290.dp, 390.dp)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(top = 10.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FeedStatusBanner(banner = state.banner, onRetry = viewModel::refreshAll)

        AssetSwitcherBar(
            selectedAsset = state.selectedAsset,
            spotQuote = state.spotQuote,
            onSelectAsset = viewModel::selectAsset,
        )

        HeroPriceStrip(
            state = state,
            isCompact = true,
            onRetry = viewModel::refreshAll,
            onSignalClick = { viewModel.selectMobileTab(MobileSectionTab.TECHNICALS) },
        )

        TimeframeSelectorBar(
            selectedTimeframe = state.selectedTimeframe,
            selectedAsset = state.selectedAsset,
            onSelect = viewModel::selectTimeframe,
        )

        when (state.selectedMobileTab) {
            MobileSectionTab.CHART -> {
                InteractiveCandlestickCard(
                    asset = state.selectedAsset,
                    timeframe = state.selectedTimeframe,
                    candles = state.candles,
                    ema9 = state.ema9,
                    ema20 = state.ema20,
                    ema50 = state.ema50,
                    liveSpotPrice = state.activeSpotPrice,
                    spotVsChartBasis = state.spotVsChartBasis,
                    overlays = state.overlays,
                    isLoading = state.isChartLoading,
                    isExpanded = state.isChartExpanded,
                    showExpandButton = true,
                    chartHeight = chartHeight,
                    onToggleEma9 = viewModel::toggleEma9,
                    onToggleEma20 = viewModel::toggleEma20,
                    onToggleEma50 = viewModel::toggleEma50,
                    onToggleVolume = viewModel::toggleVolume,
                    onToggleExpand = viewModel::toggleChartExpanded,
                    onRetry = viewModel::refreshAll,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                PerformanceStripCard(
                    metrics = state.performanceMetrics,
                    stretchColumns = false,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                TechnicalSignalCard(
                    timeframe = state.selectedTimeframe,
                    summary = state.technicalSummary,
                    isTableExpanded = state.isIndicatorsTableExpanded,
                    onToggleTable = viewModel::toggleIndicatorsTableExpanded,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            MobileSectionTab.TECHNICALS -> {
                TechnicalSignalCard(
                    timeframe = state.selectedTimeframe,
                    summary = state.technicalSummary,
                    isTableExpanded = true,
                    onToggleTable = {},
                    alwaysShowTable = true,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                PerformanceStripCard(
                    metrics = state.performanceMetrics,
                    stretchColumns = false,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            MobileSectionTab.STATS -> {
                PerformanceStripCard(
                    metrics = state.performanceMetrics,
                    stretchColumns = false,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                MarketRangesCard(
                    history = state.history,
                    currentSpot = state.activeSpotPrice,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                BullionMetricsCard(
                    asset = state.selectedAsset,
                    spot = state.spotQuote,
                    previousClose = state.previousClose,
                    chartLastClose = state.candles.lastOrNull()?.close,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        AttributionFooter(modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun AttributionFooter(modifier: Modifier = Modifier) {
    val colors = LocalMarketColors.current
    Text(
        text = stringResource(R.string.source_attribution),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textMuted,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}
