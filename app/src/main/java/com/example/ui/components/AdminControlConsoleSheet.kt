package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AdminConfig
import com.example.domain.model.NowPaymentCoin
import com.example.domain.model.NowPaymentOrder
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportChatThread
import com.example.domain.model.UserSubscription
import com.example.ui.AdminSubFilter
import com.example.ui.SubscriptionChatUiState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import java.util.Locale

private enum class AdminConsoleTab {
    USERS,
    CHATS,
    PAYMENTS,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminControlConsoleSheet(
    state: SubscriptionChatUiState,
    onDismiss: () -> Unit,
    onSelectChatUser: (String?) -> Unit,
    onAdjustDays: (UserSubscription, Int, String?) -> Unit,
    onSetBlocked: (UserSubscription, Boolean, String?) -> Unit,
    onSetChatLocked: (String, String, String, Boolean) -> Unit,
    onSendAdminReply: (String, String, String, String) -> Unit,
    onRefreshPaymentStatus: (NowPaymentOrder) -> Unit,
    onApproveAndCreditPayment: (NowPaymentOrder, UserSubscription?) -> Unit,
    onTestPaymentConnection: (NowPaymentCoin) -> Unit,
    onClearFeedback: () -> Unit,
) {
    if (!state.isAdmin) return

    var activeTab by remember { mutableStateOf(AdminConsoleTab.USERS) }
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AdminSubFilter.ALL) }
    var customDaysTarget by remember { mutableStateOf<UserSubscription?>(null) }

    BackHandler {
        if (activeTab == AdminConsoleTab.CHATS && state.selectedAdminThreadId != null) {
            onSelectChatUser(null)
        } else {
            onDismiss()
        }
    }

    val colors = LocalMarketColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AdminPanelSettings,
                        contentDescription = null,
                        tint = colors.goldAccent,
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.title_admin_console),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${state.allSubscriptions.size} users · ${state.unreadUserChatCount} unread msgs",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_admin_console_button"),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close_sheet))
                }
            }

            state.feedbackMessage?.let { msg ->
                val tint = if (state.feedbackIsError) colors.bearish else colors.bullish
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.14f))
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
                    TextButton(onClick = onClearFeedback) { Text("OK") }
                }
            }

            // Tab Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AdminTabChip(
                    selected = activeTab == AdminConsoleTab.USERS,
                    label = "Users (${state.allSubscriptions.size})",
                    icon = Icons.Outlined.People,
                    onClick = { activeTab = AdminConsoleTab.USERS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tab_users"),
                )
                AdminTabChip(
                    selected = activeTab == AdminConsoleTab.CHATS,
                    label = if (state.unreadUserChatCount > 0) "Chats (${state.unreadUserChatCount})" else "Chats",
                    icon = Icons.AutoMirrored.Outlined.Chat,
                    onClick = { activeTab = AdminConsoleTab.CHATS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tab_chats"),
                )
                val pendingPayCount = state.allNowPayments.count { !it.creditedByAdmin }
                AdminTabChip(
                    selected = activeTab == AdminConsoleTab.PAYMENTS,
                    label = if (pendingPayCount > 0) "Pay ($pendingPayCount)" else "Pay",
                    icon = Icons.Outlined.CurrencyBitcoin,
                    onClick = { activeTab = AdminConsoleTab.PAYMENTS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_tab_payments"),
                )
            }

            HorizontalDivider(color = colors.cardBorder)

            when (activeTab) {
                AdminConsoleTab.USERS -> {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search email, name or UID…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_user_search_input"),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AdminSubFilter.entries.forEach { f ->
                            val selected = filter == f
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                    .border(
                                        1.dp,
                                        if (selected) colors.goldAccent else colors.cardBorder,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { filter = f }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = f.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    val filtered = remember(state.allSubscriptions, searchQuery, filter, state.nowMillis) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        state.allSubscriptions.filter { sub ->
                            val matchesSearch = q.isEmpty() ||
                                sub.email.lowercase(Locale.US).contains(q) ||
                                sub.displayName.lowercase(Locale.US).contains(q) ||
                                sub.userId.lowercase(Locale.US).contains(q)
                            val eff = sub.effectiveStatus(state.nowMillis)
                            val matchesFilter = when (filter) {
                                AdminSubFilter.ALL -> true
                                AdminSubFilter.TRIAL -> eff == SubscriptionStatus.TRIAL
                                AdminSubFilter.ACTIVE -> eff == SubscriptionStatus.ACTIVE
                                AdminSubFilter.EXPIRED -> eff == SubscriptionStatus.EXPIRED
                                AdminSubFilter.SUSPENDED -> eff == SubscriptionStatus.SUSPENDED
                            }
                            matchesSearch && matchesFilter
                        }
                    }

                    if (filtered.isEmpty()) {
                        Text(
                            text = "No matching user subscriptions found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    } else {
                        filtered.forEach { sub ->
                            AdminUserSubscriptionCard(
                                sub = sub,
                                nowMillis = state.nowMillis,
                                isSubmitting = state.isSubmitting,
                                onAddDays = { d -> onAdjustDays(sub, d, null) },
                                onCustomDays = { customDaysTarget = sub },
                                onToggleBlock = { onSetBlocked(sub, !sub.blockedByAdmin, null) },
                                onOpenChat = {
                                    onSelectChatUser(sub.userId)
                                    activeTab = AdminConsoleTab.CHATS
                                },
                            )
                        }
                    }
                }

                AdminConsoleTab.CHATS -> {
                    val selectedId = state.selectedAdminThreadId
                    if (selectedId == null) {
                        if (state.allChatThreads.isEmpty()) {
                            Text(
                                text = "No support chat threads yet. Chats appear automatically when users write or when you adjust a user's days.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                            )
                        } else {
                            state.allChatThreads.forEach { thread ->
                                val linkedSub = state.allSubscriptions.firstOrNull { it.userId == thread.userId }
                                AdminThreadInboxCard(
                                    thread = thread,
                                    linkedSub = linkedSub,
                                    nowMillis = state.nowMillis,
                                    onClick = { onSelectChatUser(thread.userId) },
                                )
                            }
                        }
                    } else {
                        AdminLiveChatConversationPane(
                            state = state,
                            targetUid = selectedId,
                            onBackToInbox = { onSelectChatUser(null) },
                            onAdjustDays = onAdjustDays,
                            onCustomDays = { sub -> customDaysTarget = sub },
                            onSetBlocked = onSetBlocked,
                            onSetChatLocked = onSetChatLocked,
                            onSendAdminReply = onSendAdminReply,
                        )
                    }
                }

                AdminConsoleTab.PAYMENTS -> {
                    IpnWebhookEndpointCard(
                        state = state,
                        onTestPaymentConnection = onTestPaymentConnection,
                    )
                    if (state.allNowPayments.isEmpty()) {
                        Text(
                            text = "No NOWPayments orders recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    } else {
                        state.allNowPayments.forEach { order ->
                            val targetSub = state.allSubscriptions.firstOrNull { it.userId == order.userId }
                            AdminNowPaymentCard(
                                order = order,
                                isSubmitting = state.isSubmitting,
                                onRefreshStatus = { onRefreshPaymentStatus(order) },
                                onApproveAndCredit = { onApproveAndCreditPayment(order, targetSub) },
                                onOpenUserChat = {
                                    onSelectChatUser(order.userId)
                                    activeTab = AdminConsoleTab.CHATS
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    customDaysTarget?.let { target ->
        CustomDaysAdjustDialog(
            targetUser = target,
            onDismiss = { customDaysTarget = null },
            onConfirm = { delta, note ->
                customDaysTarget = null
                onAdjustDays(target, delta, note)
            },
        )
    }
}

@Composable
private fun AdminTabChip(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.goldContainer else colors.elevatedSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.goldAccent else colors.cardBorder,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.onGoldContainer else colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUserSubscriptionCard(
    sub: UserSubscription,
    nowMillis: Long,
    isSubmitting: Boolean,
    onAddDays: (Int) -> Unit,
    onCustomDays: () -> Unit,
    onToggleBlock: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val colors = LocalMarketColors.current
    val effStatus = sub.effectiveStatus(nowMillis)
    val badgeColor = when (effStatus) {
        SubscriptionStatus.ACTIVE, SubscriptionStatus.TRIAL -> colors.bullish
        SubscriptionStatus.EXPIRED -> colors.neutral
        SubscriptionStatus.SUSPENDED -> colors.bearish
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, badgeColor.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sub.displayName.ifBlank { sub.email.ifBlank { sub.userId } },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${sub.email} · ${sub.planName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val regDetails = listOfNotNull(
                    sub.preferredPair?.takeIf { it.isNotBlank() }?.let { "Pair: $it" },
                    sub.phoneNumber?.takeIf { it.isNotBlank() }?.let { "Tel: $it" },
                ).joinToString(" · ")
                if (regDetails.isNotEmpty()) {
                    Text(
                        text = regDetails,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.goldAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = effStatus.name,
                    style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = badgeColor,
                )
                Text(
                    text = sub.formatCountdown(nowMillis),
                    style = MarketTextStyles.monoSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(1, 7, 30).forEach { days ->
                DayAdjustPill(
                    label = "+${days}d",
                    positive = true,
                    enabled = !isSubmitting,
                    onClick = { onAddDays(days) },
                )
            }
            listOf(-1, -7).forEach { days ->
                DayAdjustPill(
                    label = "${days}d",
                    positive = false,
                    enabled = !isSubmitting,
                    onClick = { onAddDays(days) },
                )
            }
            DayAdjustPill(
                label = "Custom",
                positive = true,
                enabled = !isSubmitting,
                onClick = onCustomDays,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onToggleBlock,
                enabled = !isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (sub.blockedByAdmin) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                    contentDescription = null,
                    tint = if (sub.blockedByAdmin) colors.bullish else colors.bearish,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (sub.blockedByAdmin) "Restore" else "Suspend", maxLines = 1)
            }
            Button(
                onClick = onOpenChat,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldContainer,
                    contentColor = colors.onGoldContainer,
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Live Chat", maxLines = 1)
            }
        }
    }
}

@Composable
private fun DayAdjustPill(
    label: String,
    positive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalMarketColors.current
    val tint = if (positive) colors.bullish else colors.bearish
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
        )
    }
}

@Composable
private fun AdminThreadInboxCard(
    thread: SupportChatThread,
    linkedSub: UserSubscription?,
    nowMillis: Long,
    onClick: () -> Unit,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(
                1.dp,
                if (thread.unreadByAdmin > 0) colors.goldAccent else colors.cardBorder,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = thread.userName.ifBlank { thread.userEmail.ifBlank { thread.userId } },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                linkedSub?.let {
                    Text(
                        text = it.formatCountdown(nowMillis),
                        style = MarketTextStyles.monoSmall,
                        color = colors.goldAccent,
                    )
                }
            }
            Text(
                text = thread.lastMessageText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (thread.unreadByAdmin > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.goldAccent)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = thread.unreadByAdmin.toString(),
                    style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onGoldContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminLiveChatConversationPane(
    state: SubscriptionChatUiState,
    targetUid: String,
    onBackToInbox: () -> Unit,
    onAdjustDays: (UserSubscription, Int, String?) -> Unit,
    onCustomDays: (UserSubscription) -> Unit,
    onSetBlocked: (UserSubscription, Boolean, String?) -> Unit,
    onSetChatLocked: (String, String, String, Boolean) -> Unit,
    onSendAdminReply: (String, String, String, String) -> Unit,
) {
    val colors = LocalMarketColors.current
    val thread = state.selectedAdminThread
    val sub = state.selectedAdminSubscription
    val targetEmail = sub?.email ?: thread?.userEmail.orEmpty()
    val targetName = sub?.displayName ?: thread?.userName ?: targetEmail.ifEmpty { targetUid }
    val isLocked = thread?.chatLocked == true
    var replyDraft by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                IconButton(onClick = onBackToInbox) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to chat inbox")
                }
                Column {
                    Text(
                        text = targetName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            if (targetEmail.isNotBlank()) append(targetEmail)
                            if (sub != null) append(" · ${sub.formatCountdown(state.nowMillis)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.goldAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = { onSetChatLocked(targetUid, targetEmail, targetName, !isLocked) },
                modifier = Modifier.testTag("admin_toggle_chat_lock_button"),
            ) {
                Icon(
                    imageVector = if (isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = if (isLocked) "Unlock user chat" else "Lock user chat",
                    tint = if (isLocked) colors.bearish else colors.textMuted,
                )
            }
        }

        // Inline Live Chat User Control Bar
        if (sub != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.elevatedSurface)
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Quick User Control (${sub.effectiveStatus(state.nowMillis).name})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(1, 7, 30).forEach { d ->
                        DayAdjustPill("+${d}d", positive = true, enabled = !state.isSubmitting) {
                            onAdjustDays(sub, d, null)
                        }
                    }
                    listOf(-1, -7).forEach { d ->
                        DayAdjustPill("${d}d", positive = false, enabled = !state.isSubmitting) {
                            onAdjustDays(sub, d, null)
                        }
                    }
                    DayAdjustPill("Custom", positive = true, enabled = !state.isSubmitting) {
                        onCustomDays(sub)
                    }
                    DayAdjustPill(
                        label = if (sub.blockedByAdmin) "Restore" else "Suspend",
                        positive = sub.blockedByAdmin,
                        enabled = !state.isSubmitting,
                    ) {
                        onSetBlocked(sub, !sub.blockedByAdmin, null)
                    }
                }
            }
        }

        ChatMessageList(
            messages = state.selectedAdminMessages,
            emptyHint = "No messages yet. Send an Admin reply or use the Quick User Control bar above.",
            viewerIsAdmin = true,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 300.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = replyDraft,
                onValueChange = { replyDraft = it },
                placeholder = { Text("Reply as Admin…") },
                maxLines = 3,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_chat_input"),
            )
            IconButton(
                onClick = {
                    val text = replyDraft.trim()
                    if (text.isNotEmpty()) {
                        replyDraft = ""
                        onSendAdminReply(targetUid, targetEmail, targetName, text)
                    }
                },
                enabled = replyDraft.isNotBlank() && !state.isSubmitting,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (replyDraft.isNotBlank()) colors.goldAccent else colors.elevatedSurface)
                    .testTag("admin_chat_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = stringResource(R.string.cd_send_chat_message),
                    tint = if (replyDraft.isNotBlank()) colors.onGoldContainer else colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun AdminNowPaymentCard(
    order: NowPaymentOrder,
    isSubmitting: Boolean,
    onRefreshStatus: () -> Unit,
    onApproveAndCredit: () -> Unit,
    onOpenUserChat: () -> Unit,
) {
    val colors = LocalMarketColors.current
    val tint = if (order.creditedByAdmin) colors.bullish else colors.goldAccent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${order.userEmail.ifBlank { order.userId }} · #${order.nowPaymentId}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (order.creditedByAdmin) "CREDITED" else order.paymentStatus.uppercase(Locale.US),
                style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = tint,
            )
        }
        Text(
            text = "${order.packageName} (+${order.packageDays}d) · ${order.payAmount} ${order.payCurrency.uppercase(Locale.US)} ($${order.priceUsd})",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onRefreshStatus,
                enabled = !isSubmitting,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Verify API")
            }
            if (!order.creditedByAdmin) {
                Button(
                    onClick = onApproveAndCredit,
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.goldAccent,
                        contentColor = colors.onGoldContainer,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text("Approve +${order.packageDays}d", maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onOpenUserChat,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "Open chat with user", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CustomDaysAdjustDialog(
    targetUser: UserSubscription,
    onDismiss: () -> Unit,
    onConfirm: (Int, String?) -> Unit,
) {
    var daysInput by remember { mutableStateOf("7") }
    var isAddMode by remember { mutableStateOf(true) }
    var noteInput by remember { mutableStateOf("") }
    var stepChoice by remember { mutableIntStateOf(7) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Days · ${targetUser.email.ifBlank { targetUser.userId }}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { isAddMode = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (isAddMode) "✓ Add Days" else "Add Days")
                    }
                    OutlinedButton(
                        onClick = { isAddMode = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (!isAddMode) "✓ Reduce Days" else "Reduce Days")
                    }
                }
                OutlinedTextField(
                    value = daysInput,
                    onValueChange = { raw ->
                        daysInput = raw.filter { it.isDigit() }.take(4)
                        stepChoice = daysInput.toIntOrNull() ?: 0
                    },
                    label = { Text("Number of days") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Admin note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = daysInput.toIntOrNull()?.coerceIn(1, 3650) ?: return@Button
                    val signed = if (isAddMode) count else -count
                    onConfirm(signed, noteInput.trim().ifEmpty { null })
                },
                enabled = (daysInput.toIntOrNull() ?: 0) > 0,
            ) {
                Text(if (isAddMode) "Add +${stepChoice}d" else "Reduce -${stepChoice}d")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun IpnWebhookEndpointCard(
    state: SubscriptionChatUiState,
    onTestPaymentConnection: (NowPaymentCoin) -> Unit,
) {
    val colors = LocalMarketColors.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, colors.goldAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Firebase NOWPayments IPN Webhook URL",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.goldAccent,
        )
        Text(
            text = "Paste this URL in NOWPayments Dashboard -> Payment Settings -> IPN Callback URL:",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = AdminConfig.NOWPAYMENTS_IPN_URL,
                style = MarketTextStyles.monoSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("NOWPayments IPN URL", AdminConfig.NOWPAYMENTS_IPN_URL))
                    copied = true
                },
                modifier = Modifier.testTag("copy_ipn_webhook_url_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy IPN Webhook URL",
                    tint = colors.goldAccent,
                )
            }
        }
        if (copied) {
            Text(
                text = "Copied IPN Webhook URL to clipboard.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.bullish,
            )
        }
        OutlinedButton(
            onClick = { onTestPaymentConnection(NowPaymentCoin.USDT_TRC20) },
            enabled = !state.isTestingPayment && !state.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("admin_test_payment_webhook_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.NetworkCheck,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (state.isTestingPayment) {
                    "Testing NOWPayments & IPN…"
                } else {
                    "Test NOWPayments & IPN Webhook"
                },
                fontWeight = FontWeight.SemiBold,
            )
        }
        state.paymentDiagnostics?.let { diag ->
            PaymentDiagnosticsCard(
                diag = diag,
                selectedCoin = NowPaymentCoin.USDT_TRC20,
            )
        }
    }
}

