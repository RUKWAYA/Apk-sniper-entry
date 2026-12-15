package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.repository.AutoTradeRepository
import com.example.data.repository.SubscriptionAndChatRepository
import com.example.domain.model.MobileSectionTab
import com.example.domain.model.NowPaymentCoin
import com.example.domain.model.SubscriptionPackage
import com.example.ui.components.AdminControlConsoleSheet
import com.example.ui.components.AssetSwitcherBar
import com.example.ui.components.AutoTradeDashboardSection
import com.example.ui.components.BullionMetricsCard
import com.example.ui.components.CompleteProfileRegistrationScreen
import com.example.ui.components.FeedStatusBanner
import com.example.ui.components.HeroPriceStrip
import com.example.ui.components.InteractiveCandlestickCard
import com.example.ui.components.LiveSupportChatSheet
import com.example.ui.components.MarketRangesCard
import com.example.ui.components.PendingRegistrationDraft
import com.example.ui.components.PerformanceStripCard
import com.example.ui.components.RecommendedIbBrokersCard
import com.example.ui.components.RegistrationAuthScreen
import com.example.ui.components.RegistrationVerificationLoadingScreen
import com.example.ui.components.RiskManagementCard
import com.example.ui.components.SubscriptionAccessGateCard
import com.example.ui.components.SubscriptionAndNowPaymentsSheet
import com.example.ui.components.SubscriptionSupportBar
import com.example.ui.components.TechnicalSignalCard
import com.example.ui.components.TerminalTopBar
import com.example.ui.components.TimeframeSelectorBar
import com.example.ui.components.authStateFlow
import com.example.data.remote.FirebaseSafety
import com.example.ui.theme.LocalMarketColors
import kotlinx.coroutines.flow.flowOf

@Composable
fun GoldMarketScreen(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalMarketColors.current

    val context = LocalContext.current
    val firebaseAuth = remember(context) { FirebaseSafety.authOrNull(context) }
    val firestoreDb = remember(context, firebaseAuth) {
        if (firebaseAuth != null) FirebaseSafety.firestoreOrNull(context) else null
    }
    val isFirebaseConfigured = remember(context, firebaseAuth, firestoreDb) {
        firebaseAuth != null && firestoreDb != null && FirebaseSafety.hasWebClientId(context)
    }
    val authUser by remember(firebaseAuth) {
        firebaseAuth?.authStateFlow() ?: flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = runCatching { firebaseAuth?.currentUser }.getOrNull())
    val signedInUser = authUser
    var pendingRegistrationDraft by remember { mutableStateOf<PendingRegistrationDraft?>(null) }

    if (signedInUser == null || firestoreDb == null) {
        RegistrationAuthScreen(
            isDarkTheme = state.isDarkTheme,
            onToggleTheme = viewModel::toggleTheme,
            onPendingRegistrationSet = { draft -> pendingRegistrationDraft = draft },
            onAuthSuccess = {},
            isFirebaseConfigured = isFirebaseConfigured,
            modifier = modifier,
        )
        return
    }

    val workspaceId = signedInUser.uid
    val subChatViewModel = key(workspaceId, signedInUser.email, signedInUser.isEmailVerified) {
        viewModel<SubscriptionAndChatViewModel>(
            key = "sub_chat_${workspaceId}_${signedInUser.isEmailVerified}",
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SubscriptionAndChatViewModel(
                        repository = SubscriptionAndChatRepository(context.applicationContext),
                        userId = workspaceId,
                        userEmail = signedInUser.email.orEmpty(),
                        userDisplayName = signedInUser.displayName.orEmpty(),
                        emailVerified = signedInUser.isEmailVerified,
                    ) as T
            },
        )
    }
    val subChatState by subChatViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(
        workspaceId,
        subChatState.isAdminCheckComplete,
        subChatState.isSubscriptionLoaded,
        subChatState.needsProfileRegistration,
        pendingRegistrationDraft,
    ) {
        val draft = pendingRegistrationDraft ?: return@LaunchedEffect
        if (!subChatState.isAdminCheckComplete || !subChatState.isSubscriptionLoaded) return@LaunchedEffect
        if (subChatState.needsProfileRegistration) {
            pendingRegistrationDraft = null
            subChatViewModel.completeRegistration(
                displayName = draft.displayName,
                phoneNumber = draft.phoneNumber,
                preferredPair = draft.preferredPair,
                termsAccepted = draft.termsAccepted,
            )
        } else {
            pendingRegistrationDraft = null
        }
    }

    if (!subChatState.isAdminCheckComplete || !subChatState.isSubscriptionLoaded || pendingRegistrationDraft != null) {
        RegistrationVerificationLoadingScreen(
            email = signedInUser.email.orEmpty(),
            modifier = modifier,
        )
        return
    }

    if (subChatState.needsProfileRegistration) {
        CompleteProfileRegistrationScreen(
            state = subChatState,
            onCompleteRegistration = subChatViewModel::completeRegistration,
            onClearFeedback = subChatViewModel::clearFeedback,
            modifier = modifier,
        )
        return
    }

    val autoViewModel = key(workspaceId) {
        viewModel<AutoTradeViewModel>(
            key = "auto_trade_$workspaceId",
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AutoTradeViewModel(
                        repository = AutoTradeRepository(context.applicationContext),
                        currentUserId = workspaceId,
                    ) as T
            },
        )
    }
    val autoState by autoViewModel.uiState.collectAsStateWithLifecycle()

    var showSubscriptionSheet by remember { mutableStateOf(false) }
    var showLiveChatSheet by remember { mutableStateOf(false) }
    var showAdminConsoleSheet by remember { mutableStateOf(false) }

    // Pause automatic polling cleanly whenever the app moves to the background or access is locked
    LaunchedEffect(lifecycleOwner, workspaceId, subChatState.hasActiveAccess) {
        if (!subChatState.hasActiveAccess) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.pollSpotWhileActive()
        }
    }
    LaunchedEffect(lifecycleOwner, workspaceId, state.selectedAsset, state.selectedTimeframe, subChatState.hasActiveAccess) {
        if (!subChatState.hasActiveAccess) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.pollChartWhileActive(state.selectedAsset, state.selectedTimeframe)
        }
    }

    // Automatic 4-Timeframe Signal Flow Dispatcher: requires M1, M5, M15, and H1 to tell the same story
    val liveRefPrice = state.activeSpotPrice ?: state.candles.lastOrNull()?.close
    val autoEligibleSignature = remember(autoState.accounts) {
        autoState.accounts
            .filter { it.isSignalFlowEligible() }
            .joinToString(",") { "${it.id}:${it.requestedMode}:${it.realModeConfirmed}" }
    }
    LaunchedEffect(
        workspaceId,
        state.selectedAsset,
        state.multiTimeframeConsensus.alignedDirection,
        state.multiTimeframeConsensus.latestBarTimestampSec,
        autoEligibleSignature,
        subChatState.hasActiveAccess,
    ) {
        autoViewModel.evaluateAndDispatchSignalFlow(
            asset = state.selectedAsset,
            consensus = state.multiTimeframeConsensus,
            referencePrice = liveRefPrice,
            atr14 = state.atr14,
            accounts = autoState.accounts,
            isSubscriptionActive = subChatState.hasActiveAccess,
        )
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
                    SubscriptionSupportBar(
                        subState = subChatState,
                        onOpenSubscription = { showSubscriptionSheet = true },
                        onOpenLiveChat = { showLiveChatSheet = true },
                        onOpenAdminConsole = { showAdminConsoleSheet = true },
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
                            val servicesLocked = !subChatState.hasActiveAccess
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.CHART,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.CHART) },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            servicesLocked -> Icons.Outlined.Lock
                                            state.selectedMobileTab == MobileSectionTab.CHART -> Icons.Filled.CandlestickChart
                                            else -> Icons.Outlined.CandlestickChart
                                        },
                                        contentDescription = stringResource(R.string.tab_overview),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_overview),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_chart"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.TECHNICALS,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.TECHNICALS) },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            servicesLocked -> Icons.Outlined.Lock
                                            state.selectedMobileTab == MobileSectionTab.TECHNICALS -> Icons.Filled.Speed
                                            else -> Icons.Outlined.Speed
                                        },
                                        contentDescription = stringResource(R.string.tab_technicals),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_technicals),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_technicals"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.RISK,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.RISK) },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            servicesLocked -> Icons.Outlined.Lock
                                            state.selectedMobileTab == MobileSectionTab.RISK -> Icons.Filled.Shield
                                            else -> Icons.Outlined.Shield
                                        },
                                        contentDescription = stringResource(R.string.tab_risk),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_risk),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_risk"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.STATS,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.STATS) },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            servicesLocked -> Icons.Outlined.Lock
                                            state.selectedMobileTab == MobileSectionTab.STATS -> Icons.Filled.Analytics
                                            else -> Icons.Outlined.Analytics
                                        },
                                        contentDescription = stringResource(R.string.tab_markets),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_markets),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_stats"),
                            )
                            NavigationBarItem(
                                selected = state.selectedMobileTab == MobileSectionTab.AUTO_TRADE,
                                onClick = { viewModel.selectMobileTab(MobileSectionTab.AUTO_TRADE) },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            servicesLocked -> Icons.Outlined.Lock
                                            state.selectedMobileTab == MobileSectionTab.AUTO_TRADE -> Icons.Filled.Bolt
                                            else -> Icons.Outlined.Bolt
                                        },
                                        contentDescription = stringResource(R.string.tab_auto_trade),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.tab_auto_trade),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = itemColors,
                                modifier = Modifier.testTag("nav_tab_auto_trade"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            when {
                !subChatState.hasActiveAccess -> {
                    val lockedLabel = if (isCompactPhone) {
                        when (state.selectedMobileTab) {
                            MobileSectionTab.CHART -> "Live Charts Service"
                            MobileSectionTab.TECHNICALS -> "4-TF Signals Service"
                            MobileSectionTab.RISK -> "Risk Sizer Service"
                            MobileSectionTab.STATS -> "Market Stats Service"
                            MobileSectionTab.AUTO_TRADE -> "MT4 / MT5 Auto-Trading"
                        }
                    } else {
                        "All Trading Services"
                    }
                    LockedServicesPaywallView(
                        subChatState = subChatState,
                        lockedServiceName = lockedLabel,
                        onCreateOrder = subChatViewModel::createNowPaymentOrder,
                        onOpenSubscriptionSheet = { showSubscriptionSheet = true },
                        onOpenLiveChat = { showLiveChatSheet = true },
                        contentPadding = innerPadding,
                    )
                }

                isExpandedDesktop -> {
                    ExpandedTerminalLayout(
                        state = state,
                        viewModel = viewModel,
                        autoState = autoState,
                        autoViewModel = autoViewModel,
                        subChatState = subChatState,
                        onCreateOrder = subChatViewModel::createNowPaymentOrder,
                        onOpenSubscriptionSheet = { showSubscriptionSheet = true },
                        onOpenLiveChat = { showLiveChatSheet = true },
                        isCloudSignedIn = true,
                        userEmail = if (subChatState.isAdmin) "Verified Administrator" else signedInUser.email,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }

                isMediumTablet -> {
                    MediumTabletLayout(
                        state = state,
                        viewModel = viewModel,
                        autoState = autoState,
                        autoViewModel = autoViewModel,
                        subChatState = subChatState,
                        onCreateOrder = subChatViewModel::createNowPaymentOrder,
                        onOpenSubscriptionSheet = { showSubscriptionSheet = true },
                        onOpenLiveChat = { showLiveChatSheet = true },
                        isCloudSignedIn = true,
                        userEmail = if (subChatState.isAdmin) "Verified Administrator" else signedInUser.email,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }

                else -> {
                    CompactPhoneLayout(
                        state = state,
                        viewModel = viewModel,
                        autoState = autoState,
                        autoViewModel = autoViewModel,
                        subChatState = subChatState,
                        onCreateOrder = subChatViewModel::createNowPaymentOrder,
                        onOpenSubscriptionSheet = { showSubscriptionSheet = true },
                        onOpenLiveChat = { showLiveChatSheet = true },
                        isCloudSignedIn = true,
                        userEmail = if (subChatState.isAdmin) "Verified Administrator" else signedInUser.email,
                        viewportHeight = height,
                        contentPadding = innerPadding,
                    )
                }
            }
        }

        if (showSubscriptionSheet) {
            SubscriptionAndNowPaymentsSheet(
                state = subChatState,
                onDismiss = { showSubscriptionSheet = false },
                onCreateOrder = subChatViewModel::createNowPaymentOrder,
                onRefreshOrderStatus = subChatViewModel::refreshNowPaymentStatus,
                onNotifyAdminOrder = subChatViewModel::notifyAdminAboutPayment,
                onTestPaymentConnection = subChatViewModel::runPaymentDiagnostics,
                onOpenLiveChat = { showLiveChatSheet = true },
                onOpenAdminConsole = { showAdminConsoleSheet = true },
                onClearFeedback = subChatViewModel::clearFeedback,
            )
        }

        if (showLiveChatSheet) {
            LiveSupportChatSheet(
                state = subChatState,
                onDismiss = { showLiveChatSheet = false },
                onSendMessage = subChatViewModel::sendUserMessage,
                onMarkRead = subChatViewModel::markMyChatRead,
            )
        }

        if (showAdminConsoleSheet && subChatState.isAdmin) {
            AdminControlConsoleSheet(
                state = subChatState,
                onDismiss = { showAdminConsoleSheet = false },
                onSelectChatUser = subChatViewModel::selectAdminChatUser,
                onAdjustDays = subChatViewModel::adminAdjustDays,
                onSetBlocked = subChatViewModel::adminSetUserBlocked,
                onSetChatLocked = subChatViewModel::adminSetChatLocked,
                onSendAdminReply = subChatViewModel::sendAdminMessage,
                onRefreshPaymentStatus = subChatViewModel::refreshNowPaymentStatus,
                onApproveAndCreditPayment = subChatViewModel::adminVerifyAndCreditNowPayment,
                onTestPaymentConnection = subChatViewModel::runPaymentDiagnostics,
                onClearFeedback = subChatViewModel::clearFeedback,
            )
        }
    }
}

@Composable
private fun LockedServicesPaywallView(
    subChatState: SubscriptionChatUiState,
    lockedServiceName: String,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onOpenSubscriptionSheet: () -> Unit,
    onOpenLiveChat: () -> Unit,
    contentPadding: PaddingValues,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("locked_services_paywall_view"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SubscriptionAccessGateCard(
                state = subChatState,
                onCreateOrder = onCreateOrder,
                onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                onOpenLiveChat = onOpenLiveChat,
                lockedServiceName = lockedServiceName,
            )
            AttributionFooter()
        }
    }
}

@Composable
private fun ExpandedTerminalLayout(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    autoState: AutoTradeUiState,
    autoViewModel: AutoTradeViewModel,
    subChatState: SubscriptionChatUiState,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onOpenSubscriptionSheet: () -> Unit,
    onOpenLiveChat: () -> Unit,
    isCloudSignedIn: Boolean,
    userEmail: String?,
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
                    asset = state.selectedAsset,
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
                if (subChatState.hasActiveAccess) {
                    TechnicalSignalCard(
                        timeframe = state.selectedTimeframe,
                        summary = state.technicalSummary,
                        isTableExpanded = state.isIndicatorsTableExpanded,
                        onToggleTable = viewModel::toggleIndicatorsTableExpanded,
                    )
                    RiskManagementCardSection(state = state, viewModel = viewModel)
                    AutoTradeSectionHost(
                        state = state,
                        autoState = autoState,
                        autoViewModel = autoViewModel,
                        isSubscriptionActive = subChatState.hasActiveAccess,
                        isCloudSignedIn = isCloudSignedIn,
                        userEmail = userEmail,
                    )
                } else {
                    SubscriptionAccessGateCard(
                        state = subChatState,
                        onCreateOrder = onCreateOrder,
                        onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                        onOpenLiveChat = onOpenLiveChat,
                    )
                }
                RecommendedIbBrokersCard()
                MarketRangesCard(
                    history = state.history,
                    currentSpot = state.activeSpotPrice,
                    asset = state.selectedAsset,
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
    autoState: AutoTradeUiState,
    autoViewModel: AutoTradeViewModel,
    subChatState: SubscriptionChatUiState,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onOpenSubscriptionSheet: () -> Unit,
    onOpenLiveChat: () -> Unit,
    isCloudSignedIn: Boolean,
    userEmail: String?,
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
                asset = state.selectedAsset,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (subChatState.hasActiveAccess) {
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
                            asset = state.selectedAsset,
                        )
                        BullionMetricsCard(
                            asset = state.selectedAsset,
                            spot = state.spotQuote,
                            previousClose = state.previousClose,
                            chartLastClose = state.candles.lastOrNull()?.close,
                        )
                    }
                }
                RiskManagementCardSection(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                AutoTradeSectionHost(
                    state = state,
                    autoState = autoState,
                    autoViewModel = autoViewModel,
                    isSubscriptionActive = subChatState.hasActiveAccess,
                    isCloudSignedIn = isCloudSignedIn,
                    userEmail = userEmail,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                SubscriptionAccessGateCard(
                    state = subChatState,
                    onCreateOrder = onCreateOrder,
                    onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                    onOpenLiveChat = onOpenLiveChat,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            RecommendedIbBrokersCard(
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            AttributionFooter(modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun CompactPhoneLayout(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    autoState: AutoTradeUiState,
    autoViewModel: AutoTradeViewModel,
    subChatState: SubscriptionChatUiState,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onOpenSubscriptionSheet: () -> Unit,
    onOpenLiveChat: () -> Unit,
    isCloudSignedIn: Boolean,
    userEmail: String?,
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
                val armedCount = autoState.accounts.count { it.autoTradingEnabled && !it.riskLimitHalted }
                AutoTradeQuickEntryStrip(
                    armedAccountsCount = armedCount,
                    totalAccountsCount = autoState.accounts.size,
                    onOpenAutoTrade = { viewModel.selectMobileTab(MobileSectionTab.AUTO_TRADE) },
                    modifier = Modifier.padding(horizontal = 16.dp),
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
                    stretchColumns = false,
                    asset = state.selectedAsset,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                if (subChatState.hasActiveAccess) {
                    TechnicalSignalCard(
                        timeframe = state.selectedTimeframe,
                        summary = state.technicalSummary,
                        isTableExpanded = state.isIndicatorsTableExpanded,
                        onToggleTable = viewModel::toggleIndicatorsTableExpanded,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    SubscriptionAccessGateCard(
                        state = subChatState,
                        onCreateOrder = onCreateOrder,
                        onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                        onOpenLiveChat = onOpenLiveChat,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            MobileSectionTab.TECHNICALS -> {
                if (subChatState.hasActiveAccess) {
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
                        asset = state.selectedAsset,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    SubscriptionAccessGateCard(
                        state = subChatState,
                        onCreateOrder = onCreateOrder,
                        onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                        onOpenLiveChat = onOpenLiveChat,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            MobileSectionTab.RISK -> {
                if (subChatState.hasActiveAccess) {
                    RiskManagementCardSection(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    SubscriptionAccessGateCard(
                        state = subChatState,
                        onCreateOrder = onCreateOrder,
                        onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                        onOpenLiveChat = onOpenLiveChat,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            MobileSectionTab.STATS -> {
                PerformanceStripCard(
                    metrics = state.performanceMetrics,
                    stretchColumns = false,
                    asset = state.selectedAsset,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                MarketRangesCard(
                    history = state.history,
                    currentSpot = state.activeSpotPrice,
                    asset = state.selectedAsset,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                BullionMetricsCard(
                    asset = state.selectedAsset,
                    spot = state.spotQuote,
                    previousClose = state.previousClose,
                    chartLastClose = state.candles.lastOrNull()?.close,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                RecommendedIbBrokersCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            MobileSectionTab.AUTO_TRADE -> {
                if (subChatState.hasActiveAccess) {
                    AutoTradeSectionHost(
                        state = state,
                        autoState = autoState,
                        autoViewModel = autoViewModel,
                        isSubscriptionActive = subChatState.hasActiveAccess,
                        isCloudSignedIn = isCloudSignedIn,
                        userEmail = userEmail,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    SubscriptionAccessGateCard(
                        state = subChatState,
                        onCreateOrder = onCreateOrder,
                        onOpenSubscriptionSheet = onOpenSubscriptionSheet,
                        onOpenLiveChat = onOpenLiveChat,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                RecommendedIbBrokersCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        AttributionFooter(modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun AutoTradeQuickEntryStrip(
    armedAccountsCount: Int,
    totalAccountsCount: Int,
    onOpenAutoTrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("auto_trade_quick_entry_strip")
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardSurface)
            .border(1.dp, colors.goldAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenAutoTrade)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.goldContainer)
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.5f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bolt,
                    contentDescription = null,
                    tint = colors.onGoldContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.section_auto_trade),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        armedAccountsCount > 0 -> "$armedAccountsCount account(s) armed · Auto-trading on signal flow"
                        totalAccountsCount > 0 -> "$totalAccountsCount account(s) linked · Tap to arm Auto Trading"
                        else -> "Connect MT4 & MT5 · Synced to your account"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (armedAccountsCount > 0) colors.bullish else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = stringResource(R.string.section_auto_trade),
            tint = colors.goldAccent,
        )
    }
}

@Composable
private fun AutoTradeSectionHost(
    state: GoldMarketUiState,
    autoState: AutoTradeUiState,
    autoViewModel: AutoTradeViewModel,
    isSubscriptionActive: Boolean,
    isCloudSignedIn: Boolean,
    userEmail: String?,
    modifier: Modifier = Modifier,
) {
    AutoTradeDashboardSection(
        autoState = autoState,
        isCloudSignedIn = isCloudSignedIn,
        userEmail = userEmail,
        activeAsset = state.selectedAsset,
        multiTimeframeConsensus = state.multiTimeframeConsensus,
        activeSpotPrice = state.activeSpotPrice ?: state.candles.lastOrNull()?.close,
        atr14 = state.atr14,
        getSavedEaToken = autoViewModel::getSavedEaToken,
        onSelectAccount = autoViewModel::selectAccount,
        onCreateAccount = autoViewModel::createAccount,
        onSaveProtection = autoViewModel::saveProtectionSettings,
        onToggleAutoTrading = autoViewModel::toggleAutoTrading,
        onRequestModeSwitch = autoViewModel::requestModeSwitch,
        onConfirmRealMode = autoViewModel::confirmRealModeSwitch,
        onDismissRealMode = autoViewModel::dismissRealModeDialog,
        onDisconnectAccount = autoViewModel::disconnectAccount,
        onReconnectAccount = autoViewModel::reconnectAccount,
        onDeleteAccount = autoViewModel::deleteAccount,
        onPublishLiveSignal = { asset, consensus, px, atr ->
            autoViewModel.publishLiveSignal(asset, consensus, px, atr, isSubscriptionActive)
        },
        onEmergencyCloseAll = autoViewModel::emergencyCloseAll,
        onDismissCredentialsDialog = autoViewModel::dismissCredentialsDialog,
        onClearBanner = autoViewModel::clearBanner,
        modifier = modifier,
    )
}

@Composable
private fun RiskManagementCardSection(
    state: GoldMarketUiState,
    viewModel: GoldMarketViewModel,
    modifier: Modifier = Modifier,
) {
    RiskManagementCard(
        asset = state.selectedAsset,
        input = state.riskInput,
        result = state.riskResult,
        liveSpotPrice = state.activeSpotPrice ?: state.candles.lastOrNull()?.close,
        atr14 = state.atr14,
        onAccountBalanceChange = viewModel::updateAccountBalance,
        onRiskPercentChange = viewModel::updateRiskPercent,
        onDirectionChange = viewModel::updateRiskDirection,
        onSyncSignal = viewModel::syncRiskFromTechnicalSignal,
        onEntryChange = viewModel::updateEntryPrice,
        onUseLiveEntry = viewModel::useLiveEntryPrice,
        onStopLossChange = viewModel::updateStopLossPrice,
        onApplySlDistance = viewModel::applyStopLossDistance,
        onTakeProfitChange = viewModel::updateTakeProfitPrice,
        onApplyRewardRatio = viewModel::applyRewardRatio,
        onLeverageChange = viewModel::updateRiskLeverage,
        modifier = modifier,
    )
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
