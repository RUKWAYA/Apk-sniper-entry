package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SupportChatMessage
import com.example.ui.SubscriptionChatUiState
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveSupportChatSheet(
    state: SubscriptionChatUiState,
    onDismiss: () -> Unit,
    onSendMessage: (String) -> Unit,
    onMarkRead: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val colors = LocalMarketColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.myMessages.size) {
        onMarkRead()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        imageVector = Icons.AutoMirrored.Outlined.Chat,
                        contentDescription = null,
                        tint = colors.goldAccent,
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.title_live_support_chat),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Direct line with Sniper Entry Admin",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_live_chat_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            HorizontalDivider(color = colors.cardBorder)

            if (!state.isSignedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.elevatedSurface)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Sign in with Google to chat live with Admin, request extra trial days, or verify NOWPayments upgrades.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                    )
                    GoogleSignInButton(
                        onAuthSuccess = { authError = null },
                        onAuthError = { authError = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    authError?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.bearish)
                    }
                }
            } else {
                ChatMessageList(
                    messages = state.myMessages,
                    emptyHint = "Ask Admin about your 7-day trial, NOWPayments activation, or MT4/MT5 EA setup.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 380.dp),
                )

                val isLocked = state.myChatThread?.chatLocked == true
                if (isLocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bearishContainer)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.bearish, modifier = Modifier.size(18.dp))
                        Text(
                            text = "This chat thread is currently locked by Admin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("Message Admin…") },
                            maxLines = 3,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("user_chat_input"),
                        )
                        IconButton(
                            onClick = {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    draft = ""
                                    onSendMessage(text)
                                }
                            },
                            enabled = draft.isNotBlank() && !state.isSubmitting,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (draft.isNotBlank()) colors.goldAccent else colors.elevatedSurface)
                                .testTag("chat_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = stringResource(R.string.cd_send_chat_message),
                                tint = if (draft.isNotBlank()) colors.onGoldContainer else colors.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatMessageList(
    messages: List<SupportChatMessage>,
    emptyHint: String,
    modifier: Modifier = Modifier,
    viewerIsAdmin: Boolean = false,
) {
    val colors = LocalMarketColors.current
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (messages.isEmpty()) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.elevatedSurface)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(messages, key = { it.id.ifEmpty { "${it.senderId}_${it.text.hashCode()}" } }) { msg ->
            if (!msg.systemControlTag.isNullOrBlank()) {
                SystemControlTimelineBubble(msg)
            } else {
                val fromMe = if (viewerIsAdmin) msg.senderRole != "USER" else msg.senderRole == "USER"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (fromMe) colors.goldContainer else colors.cardSurface)
                            .border(
                                1.dp,
                                if (fromMe) colors.goldAccent.copy(alpha = 0.45f) else colors.cardBorder,
                                RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (msg.senderRole == "ADMIN") colors.goldAccent else colors.textMuted,
                            )
                            val timeStr = msg.createdAt?.toDate()?.let { formatChatTime(it) }.orEmpty()
                            if (timeStr.isNotEmpty()) {
                                Text(
                                    text = timeStr,
                                    style = MarketTextStyles.monoSmall,
                                    color = colors.textMuted,
                                )
                            }
                        }
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (fromMe) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemControlTimelineBubble(msg: SupportChatMessage) {
    val colors = LocalMarketColors.current
    val tag = msg.systemControlTag.orEmpty()
    val tint = when {
        tag.contains("SUSPEND", ignoreCase = true) || tag.startsWith("-") -> colors.bearish
        else -> colors.bullish
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = tag,
            style = MarketTextStyles.monoSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = tint,
        )
        Text(
            text = msg.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

private fun formatChatTime(date: Date): String =
    SimpleDateFormat("HH:mm", Locale.US).format(date)
