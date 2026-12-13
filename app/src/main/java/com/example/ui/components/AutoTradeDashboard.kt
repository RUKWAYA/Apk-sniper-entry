package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.domain.model.AccountCreationInput
import com.example.domain.model.AccountMode
import com.example.domain.model.EaConnectionStatus
import com.example.domain.model.MarketAsset
import com.example.domain.model.MultiTimeframeConsensus
import com.example.domain.model.ProtectionUpdateInput
import com.example.domain.model.SignalAction
import com.example.domain.model.TradeDirection
import com.example.domain.model.TradingAccount
import com.example.ui.AutoTradeUiState
import com.example.ui.FirestoreStreamState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import com.example.util.MarketFormatters
import java.util.Locale

@Composable
fun AutoTradeDashboardSection(
    autoState: AutoTradeUiState,
    isCloudSignedIn: Boolean,
    userEmail: String?,
    activeAsset: MarketAsset,
    multiTimeframeConsensus: MultiTimeframeConsensus,
    activeSpotPrice: Double?,
    atr14: Double?,
    getSavedEaToken: (String) -> String?,
    onSelectAccount: (String) -> Unit,
    onCreateAccount: (AccountCreationInput) -> Unit,
    onSaveProtection: (String, ProtectionUpdateInput) -> Unit,
    onToggleAutoTrading: (TradingAccount, Boolean) -> Unit,
    onRequestModeSwitch: (TradingAccount, AccountMode) -> Unit,
    onConfirmRealMode: () -> Unit,
    onDismissRealMode: () -> Unit,
    onDisconnectAccount: (String) -> Unit,
    onReconnectAccount: (TradingAccount, String) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onPublishLiveSignal: (MarketAsset, MultiTimeframeConsensus, Double, Double?) -> Unit,
    onEmergencyCloseAll: (String) -> Unit,
    onDismissCredentialsDialog: () -> Unit,
    onClearBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val colors = LocalMarketColors.current

    var showAddDialog by remember { mutableStateOf(false) }
    var showEaSetupAccount by remember { mutableStateOf<TradingAccount?>(null) }
    var showReconnectAccount by remember { mutableStateOf<TradingAccount?>(null) }
    var showCloseAllConfirmAccount by remember { mutableStateOf<TradingAccount?>(null) }
    var authFeedback by remember { mutableStateOf<String?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }

    val selectedAccount = autoState.selectedAccount

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_trade_dashboard_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cloud Account Header + Add Broker Account + Sign Out
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.section_auto_trade),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isCloudSignedIn) {
                            "Cloud Sync · ${userEmail ?: "Google Connected"}"
                        } else {
                            stringResource(R.string.auto_trade_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_broker_account_icon_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.label_add_broker_account),
                            tint = colors.goldAccent,
                        )
                    }
                    if (isCloudSignedIn) {
                        IconButton(
                            onClick = { signOutFromCloud(credentialManager, scope) },
                            modifier = Modifier.testTag("cloud_sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = "Sign out of cloud sync",
                                tint = colors.textMuted,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                isSigningIn = true
                                authFeedback = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        authFeedback = null
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authFeedback = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { isSigningIn = false },
                                )
                            },
                            enabled = !isSigningIn,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("optional_cloud_sync_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = "Optional Cloud Sync",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSigningIn) "Syncing…" else "Cloud", maxLines = 1)
                        }
                    }
                }
            }

            authFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.bearish,
                )
            }

            // Action / Error Banner
            autoState.statusBannerMessage?.let { msg ->
                val bannerTint = if (autoState.statusIsError) colors.bearish else colors.bullish
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerTint.copy(alpha = 0.14f))
                        .border(1.dp, bannerTint.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClearBanner) {
                        Icon(Icons.Outlined.Close, contentDescription = "Dismiss message", tint = bannerTint)
                    }
                }
            }

            when (val accState = autoState.accountsState) {
                FirestoreStreamState.Loading -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = colors.goldAccent, strokeWidth = 2.dp)
                        Text("Syncing broker accounts…", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                    }
                }

                is FirestoreStreamState.Error -> {
                    Text(
                        text = accState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.bearish,
                    )
                }

                is FirestoreStreamState.Success -> {
                    if (accState.data.isEmpty()) {
                        Text(
                            text = "Connect your MT4 or MT5 account in seconds — no login required. Pick your broker, enter your account number, and attach the EA.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.goldAccent,
                                contentColor = colors.onGoldContainer,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("add_first_broker_button"),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connect MT4 / MT5 (No Login)", fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyAssetToClipboard(context, "SniperEntry_MT4.mq4", "ea/SniperEntry_MT4.mq4")
                                    authFeedback = "Copied SniperEntry_MT4.mq4 to clipboard"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_copy_mt4_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy MT4 EA", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    copyAssetToClipboard(context, "SniperEntry_MT5.mq5", "ea/SniperEntry_MT5.mq5")
                                    authFeedback = "Copied SniperEntry_MT5.mq5 to clipboard"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_copy_mt5_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy MT5 EA", maxLines = 1)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            accState.data.forEach { acc ->
                                val selected = acc.id == selectedAccount?.id
                                val connStatus = acc.effectiveConnectionStatus(autoState.nowMillis)
                                val dotColor = when (connStatus) {
                                    EaConnectionStatus.CONNECTED -> colors.bullish
                                    EaConnectionStatus.ERROR -> colors.bearish
                                    EaConnectionStatus.DISCONNECTED -> colors.textMuted
                                    else -> colors.neutral
                                }
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("select_account_${acc.id}")
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.goldAccent else colors.cardBorder,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable { onSelectAccount(acc.id) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                    Text(
                                        text = "${acc.platform} · ${acc.brokerName} (${acc.accountLogin})",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Account Dashboard
        if (selectedAccount != null) {
            val eaStatus = selectedAccount.effectiveConnectionStatus(autoState.nowMillis)
            val statusColor = when (eaStatus) {
                EaConnectionStatus.CONNECTED -> colors.bullish
                EaConnectionStatus.ERROR -> colors.bearish
                EaConnectionStatus.DISCONNECTED -> colors.textMuted
                else -> colors.neutral
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.cardSurface)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
                    .testTag("selected_account_telemetry_card"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedAccount.brokerName} · ${selectedAccount.platform}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${selectedAccount.brokerServer} · Login ${selectedAccount.accountLogin}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                    StatusChip(
                        label = eaStatus.label,
                        accent = statusColor,
                        modifier = Modifier.testTag("ea_connection_status_badge"),
                    )
                }

                if (eaStatus != EaConnectionStatus.CONNECTED) {
                    val hint = selectedAccount.eaErrorMessage
                        ?: if (!isCloudSignedIn) {
                            "Saved on this device (No Login Mode). Broker stays 'Awaiting EA Confirmation' until the ${selectedAccount.platform} EA connects via Cloud Sync."
                        } else {
                            "Broker is not reported as connected until the ${selectedAccount.platform} Expert Advisor authenticates and confirms via live heartbeat."
                        }
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.neutral,
                    )
                }

                if (selectedAccount.hasModeMismatch()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bearishContainer)
                            .border(1.dp, colors.bearish.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.bearish)
                        Text(
                            text = "MODE MISMATCH: Active mode is ${selectedAccount.requestedMode}, but terminal reported ${selectedAccount.detectedAccountType}. Live orders are blocked until aligned.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBearishContainer,
                        )
                    }
                }

                // DEMO vs REAL Mode Switcher & Detected Terminal Type
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountMode.entries.forEach { mode ->
                        val active = selectedAccount.requestedModeEnum() == mode
                        val accent = if (mode == AccountMode.REAL) colors.bearish else colors.bullish
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("switch_mode_${mode.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) accent.copy(alpha = 0.16f) else colors.elevatedSurface)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) accent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    if (!active) onRequestModeSwitch(selectedAccount, mode)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${mode.label} MODE",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (active) accent else colors.textMuted,
                            )
                        }
                    }
                }

                Text(
                    text = "Detected Terminal Type: ${selectedAccount.detectedTypeEnum().label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                )

                // Balance, Equity, Free Margin, Daily & Monthly PnL
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryCell("Balance (${selectedAccount.accountCurrency})", MarketFormatters.formatUsd(selectedAccount.balance), Modifier.weight(1f))
                    TelemetryCell("Equity", MarketFormatters.formatUsd(selectedAccount.equity), Modifier.weight(1f))
                    TelemetryCell("Free Margin", MarketFormatters.formatUsd(selectedAccount.freeMargin), Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryCell(
                        "Daily P/L",
                        (if (selectedAccount.dailyPnl >= 0) "+" else "") + MarketFormatters.formatUsd(selectedAccount.dailyPnl),
                        Modifier.weight(1f),
                        valueColor = if (selectedAccount.dailyPnl >= 0) colors.bullish else colors.bearish,
                    )
                    TelemetryCell(
                        "Monthly P/L",
                        (if (selectedAccount.monthlyPnl >= 0) "+" else "") + MarketFormatters.formatUsd(selectedAccount.monthlyPnl),
                        Modifier.weight(1f),
                        valueColor = if (selectedAccount.monthlyPnl >= 0) colors.bullish else colors.bearish,
                    )
                    TelemetryCell(
                        "Drawdown",
                        String.format(Locale.US, "%.2f%%", selectedAccount.drawdownPercent),
                        Modifier.weight(1f),
                        valueColor = if (selectedAccount.drawdownPercent >= selectedAccount.maxDrawdownPercent * 0.8) colors.bearish else MaterialTheme.colorScheme.onSurface,
                    )
                }

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.6f))

                // Master Auto Trading ON/OFF
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedAccount.autoTradingEnabled) "Auto Trading: ON" else "Auto Trading: OFF",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selectedAccount.autoTradingEnabled) colors.bullish else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (selectedAccount.riskLimitHalted) {
                                selectedAccount.riskHaltReason ?: "Halted by risk guard"
                            } else {
                                "Executes valid BUY/SELL signals with mandatory SL protection"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedAccount.riskLimitHalted) colors.bearish else colors.textMuted,
                        )
                    }
                    Switch(
                        checked = selectedAccount.autoTradingEnabled,
                        onCheckedChange = { enabled -> onToggleAutoTrading(selectedAccount, enabled) },
                        modifier = Modifier.testTag("master_auto_trading_switch"),
                    )
                }

                // 4-Timeframe Alignment Check (1m, 5m, 15m, 1h must agree on BUY or SELL)
                val alignedDirection = multiTimeframeConsensus.alignedDirection
                val isActionableSignal = multiTimeframeConsensus.isAligned && (activeSpotPrice ?: 0.0) > 0.0
                val signalFlowActive = selectedAccount.isSignalFlowEligible()
                val flowAccent = when {
                    !signalFlowActive -> colors.textMuted
                    alignedDirection == TradeDirection.BUY -> colors.bullish
                    alignedDirection == TradeDirection.SELL -> colors.bearish
                    else -> colors.goldAccent
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(flowAccent.copy(alpha = 0.12f))
                        .border(1.dp, flowAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("signal_flow_status_banner"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = when {
                            !signalFlowActive -> "Signal Flow: PAUSED · Turn Auto Trading ON to trade signals"
                            alignedDirection != null ->
                                "4-TF Signal Flow: ALL ${alignedDirection.name} (${activeAsset.pairLabel}) · Auto-Trading"
                            else -> "4-TF Entry Guard: Checking 1m · 5m · 15m · 1h alignment"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = flowAccent,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        multiTimeframeConsensus.checks.forEach { check ->
                            val pillColor = when (check.direction) {
                                TradeDirection.BUY -> colors.bullish
                                TradeDirection.SELL -> colors.bearish
                                null -> colors.textMuted
                            }
                            val verdictText = when {
                                check.direction == TradeDirection.BUY -> "BUY"
                                check.direction == TradeDirection.SELL -> "SELL"
                                check.action == SignalAction.NEUTRAL -> "MIX"
                                else -> "..."
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(pillColor.copy(alpha = 0.14f))
                                    .border(1.dp, pillColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = check.timeframe.apiInterval.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                )
                                Text(
                                    text = verdictText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = pillColor,
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (activeSpotPrice != null) {
                            onPublishLiveSignal(
                                activeAsset,
                                multiTimeframeConsensus,
                                activeSpotPrice,
                                atr14,
                            )
                        }
                    },
                    enabled = isActionableSignal && !autoState.isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.goldAccent,
                        contentColor = colors.onGoldContainer,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("queue_live_signal_ea_button"),
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isActionableSignal && alignedDirection != null) {
                            "Sync 4-TF ${alignedDirection.name}: ${activeAsset.pairLabel}"
                        } else {
                            "Waiting for 1m · 5m · 15m · 1h Confirmation"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Emergency Close All + Account Actions
                Button(
                    onClick = { showCloseAllConfirmAccount = selectedAccount },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.bearish,
                        contentColor = colors.onBearishContainer,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("emergency_close_all_button"),
                ) {
                    Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.label_emergency_close_all), fontWeight = FontWeight.ExtraBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showEaSetupAccount = selectedAccount },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_ea_files_dialog_button"),
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.label_ea_files_token), maxLines = 1)
                    }
                    if (eaStatus == EaConnectionStatus.DISCONNECTED) {
                        OutlinedButton(
                            onClick = { showReconnectAccount = selectedAccount },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reconnect_account_button"),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.label_reconnect), maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onDisconnectAccount(selectedAccount.id) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("disconnect_account_button"),
                        ) {
                            Icon(Icons.Outlined.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.label_disconnect), maxLines = 1)
                        }
                    }
                }

                TextButton(
                    onClick = { onDeleteAccount(selectedAccount.id) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("delete_account_button"),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.bearish, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Remove Account", color = colors.bearish)
                }
            }

            AutoTradeProtectionSection(
                account = selectedAccount,
                isSubmitting = autoState.isSubmitting,
                onSaveProtection = onSaveProtection,
            )

            val accountPositions = autoState.openPositions.filter { it.accountId == selectedAccount.id }
            val accountExecutions = autoState.executions.filter { it.accountId == selectedAccount.id }
            val accountCommands = autoState.commands.filter { it.accountId == selectedAccount.id }

            AutoTradeOrdersAndHistorySection(
                openPositions = accountPositions,
                executions = accountExecutions,
                signals = autoState.signals,
                commands = accountCommands,
            )
        }
    }

    if (showAddDialog) {
        AddBrokerAccountDialog(
            onDismiss = { showAddDialog = false },
            onCreateAccount = { input ->
                showAddDialog = false
                onCreateAccount(input)
            },
        )
    }

    showReconnectAccount?.let { acc ->
        ReconnectAccountDialog(
            account = acc,
            onDismiss = { showReconnectAccount = null },
            onConfirmReconnect = { pwd ->
                showReconnectAccount = null
                onReconnectAccount(acc, pwd)
            },
        )
    }

    showCloseAllConfirmAccount?.let { acc ->
        ConfirmCloseAllDialog(
            account = acc,
            onDismiss = { showCloseAllConfirmAccount = null },
            onConfirm = {
                showCloseAllConfirmAccount = null
                onEmergencyCloseAll(acc.id)
            },
        )
    }

    autoState.pendingRealConfirmAccountId?.let { targetId ->
        autoState.accounts.firstOrNull { it.id == targetId }?.let { acc ->
            ConfirmRealModeDialog(
                account = acc,
                onDismiss = onDismissRealMode,
                onConfirm = onConfirmRealMode,
            )
        }
    }

    val tokenDialogAccount = showEaSetupAccount ?: autoState.newlyCreatedCredentials?.let { creds ->
        autoState.accounts.firstOrNull { it.id == creds.accountId }
    }
    if (tokenDialogAccount != null) {
        val rawToken = autoState.newlyCreatedCredentials
            ?.takeIf { it.accountId == tokenDialogAccount.id }
            ?.rawEaToken
            ?: getSavedEaToken(tokenDialogAccount.id)
        EaSetupAndExportDialog(
            userId = autoState.currentUserId,
            account = tokenDialogAccount,
            eaToken = rawToken,
            onDismiss = {
                showEaSetupAccount = null
                onDismissCredentialsDialog()
            },
        )
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    val colors = LocalMarketColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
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

private fun copyAssetToClipboard(context: Context, label: String, assetPath: String) {
    val code = runCatching {
        context.assets.open(assetPath).bufferedReader().use { it.readText() }
    }.getOrElse { "// Failed to load $label" }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, code))
}
