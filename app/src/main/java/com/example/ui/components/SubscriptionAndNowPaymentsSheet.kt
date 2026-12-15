package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.domain.model.NowPaymentCoin
import com.example.domain.model.NowPaymentOrder
import com.example.domain.model.PaymentDiagnosticsResult
import com.example.domain.model.SubscriptionPackage
import com.example.domain.model.SubscriptionStatus
import com.example.ui.SubscriptionChatUiState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionAndNowPaymentsSheet(
    state: SubscriptionChatUiState,
    onDismiss: () -> Unit,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onRefreshOrderStatus: (NowPaymentOrder) -> Unit,
    onNotifyAdminOrder: (NowPaymentOrder) -> Unit,
    onTestPaymentConnection: (NowPaymentCoin) -> Unit,
    onOpenLiveChat: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onClearFeedback: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val colors = LocalMarketColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPkg by remember { mutableStateOf(SubscriptionPackage.PRO_30D) }
    var selectedCoin by remember { mutableStateOf(NowPaymentCoin.USDT_TRC20) }
    var localToast by remember { mutableStateOf<String?>(null) }

    val sub = state.mySubscription
    val effStatus = sub?.effectiveStatus(state.nowMillis) ?: SubscriptionStatus.EXPIRED
    val countdown = sub?.formatCountdown(state.nowMillis) ?: "Expired"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
                        imageVector = Icons.Outlined.WorkspacePremium,
                        contentDescription = null,
                        tint = colors.goldAccent,
                    )
                    Text(
                        text = stringResource(R.string.title_subscription_plans),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_subscription_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            // Status / Trial / Account card
            val statusTint = when {
                state.isAdmin -> colors.goldAccent
                effStatus == SubscriptionStatus.TRIAL || effStatus == SubscriptionStatus.ACTIVE -> colors.bullish
                else -> colors.bearish
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.elevatedSurface)
                    .border(1.dp, statusTint.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                state.isAdmin -> "Admin Master Account"
                                else -> sub?.planName ?: "7-Day Free Trial"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                state.isAdmin -> "Verified Administrator"
                                state.isSignedIn -> state.userEmail.ifBlank { state.userDisplayName }
                                else -> "Registration required · Sign in with Google to activate trial & payments"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusTint.copy(alpha = 0.16f))
                            .border(1.dp, statusTint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (state.isAdmin) "ADMIN" else countdown,
                            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusTint,
                        )
                    }
                }

                sub?.adminNote?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = "Admin note: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.goldAccent,
                    )
                }

                if (!state.isSignedIn) {
                    GoogleSignInButton(
                        onAuthSuccess = { localToast = "Signed in — 7-day cloud trial synced." },
                        onAuthError = { msg -> localToast = msg },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.isAdmin) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenAdminConsole()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.goldAccent,
                                    contentColor = colors.onGoldContainer,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("sheet_open_admin_console_button"),
                            ) {
                                Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Admin Console", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { signOutFromCloud(credentialManager, scope) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("subscription_sign_out_button"),
                        ) {
                            Text("Sign Out", maxLines = 1)
                        }
                    }
                }
            }

            (localToast ?: state.feedbackMessage)?.let { msg ->
                val isErr = localToast == null && state.feedbackIsError
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background((if (isErr) colors.bearish else colors.bullish).copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        localToast = null
                        onClearFeedback()
                    }) {
                        Text("OK")
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder)

            // NOWPayments Package Picker
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CurrencyBitcoin,
                    contentDescription = null,
                    tint = colors.btcAccent,
                )
                Text(
                    text = stringResource(R.string.title_nowpayments_checkout),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            SubscriptionPackage.entries.forEach { pkg ->
                val isSelected = pkg == selectedPkg
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("package_${pkg.id.lowercase(Locale.US)}")
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.goldContainer else colors.elevatedSurface)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.goldAccent else colors.cardBorder,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { selectedPkg = pkg }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = pkg.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = pkg.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) colors.onGoldContainer.copy(alpha = 0.85f) else colors.textMuted,
                        )
                    }
                    Text(
                        text = "$${pkg.priceUsd.toInt()}",
                        style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isSelected) colors.onGoldContainer else colors.goldAccent,
                    )
                }
            }

            Text(
                text = "Select Cryptocurrency",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NowPaymentCoin.entries.forEach { coin ->
                    val chosen = coin == selectedCoin
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("coin_${coin.code}")
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chosen) colors.btcContainer else colors.elevatedSurface)
                            .border(
                                width = if (chosen) 1.5.dp else 1.dp,
                                color = if (chosen) colors.btcAccent else colors.cardBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { selectedCoin = coin }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = coin.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (chosen) colors.onBtcContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (!state.isNowPaymentsKeyConfigured) {
                Text(
                    text = "Note: NOWPAYMENTS_API_KEY is not configured in Secrets yet. Plans are $20/mo and $40/2-mo — message Admin in Live Support Chat or run the connection test below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.neutral,
                )
            }

            Button(
                onClick = { onCreateOrder(selectedPkg, selectedCoin) },
                enabled = !state.isSubmitting && state.isSignedIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldAccent,
                    contentColor = colors.onGoldContainer,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("create_nowpayment_button"),
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.onGoldContainer,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "Pay $${selectedPkg.priceUsd.toInt()} via NOWPayments (${selectedCoin.label})",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = { onTestPaymentConnection(selectedCoin) },
                enabled = !state.isTestingPayment && !state.isSubmitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("test_payment_connection_button"),
            ) {
                if (state.isTestingPayment) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.goldAccent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing NOWPayments & IPN Webhook…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.label_test_payment_connection),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            state.paymentDiagnostics?.let { diag ->
                PaymentDiagnosticsCard(diag = diag, selectedCoin = selectedCoin)
            }

            // Recent / Active NOWPayments invoices
            if (state.myNowPayments.isNotEmpty()) {
                Text(
                    text = "Your NOWPayments Orders",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                state.myNowPayments.take(5).forEach { order ->
                    NowPaymentOrderCard(
                        order = order,
                        isSubmitting = state.isSubmitting,
                        onCopyAddress = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("NOWPayments Address", order.payAddress))
                            localToast = "Copied ${order.payCurrency.uppercase()} deposit address."
                        },
                        onOpenInvoice = {
                            val url = order.invoiceUrl ?: return@NowPaymentOrderCard
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onRefreshStatus = { onRefreshOrderStatus(order) },
                        onNotifyAdmin = {
                            onNotifyAdminOrder(order)
                            onDismiss()
                            onOpenLiveChat()
                        },
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenLiveChat()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("subscription_open_live_chat_button"),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Live Support Chat with Admin", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowPaymentOrderCard(
    order: NowPaymentOrder,
    isSubmitting: Boolean,
    onCopyAddress: () -> Unit,
    onOpenInvoice: () -> Unit,
    onRefreshStatus: () -> Unit,
    onNotifyAdmin: () -> Unit,
) {
    val colors = LocalMarketColors.current
    val statusColor = when {
        order.creditedByAdmin || order.checkConfirmedOrFinished() -> colors.bullish
        order.checkTerminalFailure() -> colors.bearish
        else -> colors.goldAccent
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${order.packageName} (#${order.nowPaymentId})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (order.creditedByAdmin) "CREDITED" else order.paymentStatus.uppercase(Locale.US),
                style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                color = statusColor,
            )
        }
        Text(
            text = "Send exact: ${order.payAmount} ${order.payCurrency.uppercase(Locale.US)} ($${order.priceUsd})",
            style = MarketTextStyles.monoMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.goldAccent,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = order.payAddress,
                style = MarketTextStyles.monoSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCopyAddress) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_address),
                    tint = colors.goldAccent,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = onRefreshStatus,
                enabled = !isSubmitting,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Check Status")
            }
            if (!order.invoiceUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = onOpenInvoice,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open Invoice")
                }
            }
            if (!order.creditedByAdmin) {
                Button(
                    onClick = onNotifyAdmin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.goldContainer,
                        contentColor = colors.onGoldContainer,
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Notify Admin")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionAccessGateCard(
    state: SubscriptionChatUiState,
    onCreateOrder: (SubscriptionPackage, NowPaymentCoin) -> Unit,
    onOpenSubscriptionSheet: () -> Unit,
    onOpenLiveChat: () -> Unit,
    modifier: Modifier = Modifier,
    lockedServiceName: String? = null,
) {
    val colors = LocalMarketColors.current
    val sub = state.mySubscription
    val status = sub?.effectiveStatus(state.nowMillis) ?: SubscriptionStatus.EXPIRED
    val isSuspended = status == SubscriptionStatus.SUSPENDED
    val message = if (isSuspended) {
        stringResource(R.string.msg_account_suspended_gate)
    } else {
        stringResource(R.string.msg_trial_expired_gate)
    }

    var selectedPkg by remember { mutableStateOf(SubscriptionPackage.PRO_30D) }
    var selectedCoin by remember { mutableStateOf(NowPaymentCoin.USDT_TRC20) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subscription_access_gate_card")
            .clip(RoundedCornerShape(18.dp))
            .background(colors.cardSurface)
            .border(1.5.dp, colors.bearish.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.bearishContainer)
                .border(1.5.dp, colors.bearish.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = stringResource(R.string.cd_services_locked_padlock),
                tint = colors.bearish,
                modifier = Modifier.size(30.dp),
            )
        }

        Text(
            text = when {
                isSuspended -> "Account Suspended — Services Locked"
                !lockedServiceName.isNullOrBlank() -> "$lockedServiceName Locked — Pay to Continue"
                else -> "7-Day Trial Expired — Pay to Unlock"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )

        // Padlock status strip showing all closed services
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "Live Charts",
                "4-TF Signals",
                "Risk Sizer",
                "Market Stats",
                "MT4/MT5 Auto-Trade",
            ).forEach { service ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.bearishContainer.copy(alpha = 0.7f))
                        .border(1.dp, colors.bearish.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.bearish,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = service,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onBearishContainer,
                    )
                }
            }
        }

        sub?.adminNote?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                text = "Admin Note: $note",
                style = MaterialTheme.typography.labelMedium,
                color = colors.goldAccent,
                textAlign = TextAlign.Center,
            )
        }

        if (!isSuspended) {
            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.7f))

            Text(
                text = stringResource(R.string.title_select_subscription_package),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.goldAccent,
                modifier = Modifier.fillMaxWidth(),
            )

            SubscriptionPackage.entries.forEach { pkg ->
                val isSelected = pkg == selectedPkg
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("gate_package_${pkg.id.lowercase(Locale.US)}")
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.goldContainer else colors.elevatedSurface)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.goldAccent else colors.cardBorder,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { selectedPkg = pkg }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = pkg.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = pkg.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) colors.onGoldContainer.copy(alpha = 0.85f) else colors.textMuted,
                        )
                    }
                    Text(
                        text = "$${pkg.priceUsd.toInt()}",
                        style = MarketTextStyles.monoLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (isSelected) colors.onGoldContainer else colors.goldAccent,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NowPaymentCoin.entries.forEach { coin ->
                    val chosen = coin == selectedCoin
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gate_coin_${coin.code}")
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chosen) colors.btcContainer else colors.elevatedSurface)
                            .border(
                                width = if (chosen) 1.5.dp else 1.dp,
                                color = if (chosen) colors.btcAccent else colors.cardBorder,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { selectedCoin = coin }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = coin.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (chosen) colors.onBtcContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onCreateOrder(selectedPkg, selectedCoin)
                    onOpenSubscriptionSheet()
                },
                enabled = !state.isSubmitting && state.isSignedIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldAccent,
                    contentColor = colors.onGoldContainer,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("gate_pay_now_selected_package_button"),
            ) {
                Icon(Icons.Outlined.CurrencyBitcoin, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Pay $${selectedPkg.priceUsd.toInt()} via NOWPayments (${selectedCoin.label})",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onOpenSubscriptionSheet,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("gate_renew_nowpayments_button"),
            ) {
                Text("Packages & Invoices", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onOpenLiveChat,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("gate_live_chat_button"),
            ) {
                Text("Live Chat Admin", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
fun PaymentDiagnosticsCard(
    diag: PaymentDiagnosticsResult,
    selectedCoin: NowPaymentCoin,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    val allOk = diag.apiReachable && diag.apiKeyAccepted && diag.webhookReachable
    val borderTint = if (allOk) colors.bullish else colors.neutral

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_diagnostics_card")
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, borderTint.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Live Payment & Webhook Diagnostics (${selectedCoin.label})",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        DiagnosticStatusRow("NOWPayments API (/v1/status)", if (diag.apiReachable) "ONLINE" else "OFFLINE", diag.apiReachable)
        DiagnosticStatusRow(
            "API Key & Min Amount",
            when {
                !diag.apiKeyConfigured -> "KEY MISSING"
                diag.apiKeyAccepted && diag.minFiatEquivalentUsd != null ->
                    String.format(Locale.US, "OK (Min $%.2f · Plans $20/$40)", diag.minFiatEquivalentUsd)
                diag.apiKeyAccepted -> "ACCEPTED"
                else -> "REJECTED"
            },
            diag.apiKeyAccepted,
        )
        DiagnosticStatusRow(
            "Firebase IPN Webhook",
            when {
                diag.webhookReachable -> "READY (HTTP ${diag.webhookStatusCode ?: 200})"
                diag.webhookStatusCode != null -> "HTTP ${diag.webhookStatusCode}"
                else -> "UNREACHABLE"
            },
            diag.webhookReachable,
        )
        Text(
            text = diag.summary,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun DiagnosticStatusRow(
    label: String,
    status: String,
    ok: Boolean,
) {
    val colors = LocalMarketColors.current
    val tint = if (ok) colors.bullish else colors.bearish
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = status,
            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
        )
    }
}
