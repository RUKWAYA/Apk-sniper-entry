package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.repository.AutoTradeRepository
import com.example.domain.model.AccountCreationInput
import com.example.domain.model.AccountMode
import com.example.domain.model.StopLossMode
import com.example.domain.model.TradingAccount
import com.example.domain.model.TradingPlatform
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketTextStyles

private data class BrokerPreset(
    val name: String,
    val mt4DemoServer: String,
    val mt4RealServer: String,
    val mt5DemoServer: String,
    val mt5RealServer: String,
) {
    fun serverFor(platform: TradingPlatform, mode: AccountMode): String = when (platform) {
        TradingPlatform.MT4 -> if (mode == AccountMode.REAL) mt4RealServer else mt4DemoServer
        TradingPlatform.MT5 -> if (mode == AccountMode.REAL) mt5RealServer else mt5DemoServer
    }
}

private val QuickBrokerPresets = listOf(
    BrokerPreset("Exness", "Exness-Trial", "Exness-Real", "Exness-MT5Trial", "Exness-MT5Real"),
    BrokerPreset("Deriv", "Deriv-Demo", "Deriv-Server", "Deriv-Demo", "Deriv-Server"),
    BrokerPreset("XM", "XMGlobal-Demo", "XMGlobal-Real", "XMGlobal-MT5", "XMGlobal-MT5 2"),
    BrokerPreset("FBS", "FBS-Demo", "FBS-Real", "FBS-Demo", "FBS-Real"),
    BrokerPreset("Weltrade", "Weltrade-Demo", "Weltrade-Live", "Weltrade-Demo", "Weltrade-Live"),
    BrokerPreset("Headway", "Headway-Demo", "Headway-Real", "Headway-Demo", "Headway-Real"),
)

@Composable
fun AddBrokerAccountDialog(
    onDismiss: () -> Unit,
    onCreateAccount: (AccountCreationInput) -> Unit,
) {
    val colors = LocalMarketColors.current
    var platform by remember { mutableStateOf(TradingPlatform.MT5) }
    var brokerName by remember { mutableStateOf("") }
    var brokerServer by remember { mutableStateOf("") }
    var accountLogin by remember { mutableStateOf("") }
    var brokerPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var requestedMode by remember { mutableStateOf(AccountMode.DEMO) }
    var realConfirmed by remember { mutableStateOf(false) }
    var autoTradingOnLink by remember { mutableStateOf(true) }
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var lotSizeInput by remember { mutableStateOf("0.01") }
    var maxPositionsInput by remember { mutableStateOf("2") }
    var slMode by remember { mutableStateOf(StopLossMode.PIPS) }
    var slPipsInput by remember { mutableStateOf("30") }
    var tpPipsInput by remember { mutableStateOf("60") }
    var bridgeUrlInput by remember { mutableStateOf(TradingAccount.DEFAULT_BRIDGE_URL) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = {
            Text(
                text = "Quick Connect MT4 / MT5",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "No login needed. Pick MT4 or MT5, enter your broker server and account number, then attach the EA to confirm live connection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )

                // Platform toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TradingPlatform.entries.forEach { item ->
                        val selected = platform == item
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dialog_platform_${item.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.goldAccent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    platform = item
                                    QuickBrokerPresets.firstOrNull {
                                        it.name.equals(brokerName.trim(), ignoreCase = true)
                                    }?.let { preset ->
                                        brokerServer = preset.serverFor(item, requestedMode)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // 1-tap quick broker presets
                Text(
                    text = "Quick Broker Presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickBrokerPresets.forEach { preset ->
                        val selected = brokerName.trim().equals(preset.name, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.goldAccent else colors.cardBorder,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    brokerName = preset.name
                                    brokerServer = preset.serverFor(platform, requestedMode)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = brokerName,
                    onValueChange = { brokerName = it },
                    label = { Text("Broker Name") },
                    placeholder = { Text("e.g. Exness, Deriv, ICMarkets") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_broker_name_input"),
                )
                OutlinedTextField(
                    value = brokerServer,
                    onValueChange = { brokerServer = it },
                    label = { Text("Broker Server") },
                    placeholder = { Text("e.g. Exness-MT5Trial") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_broker_server_input"),
                )
                OutlinedTextField(
                    value = accountLogin,
                    onValueChange = { accountLogin = it },
                    label = { Text("MT4 / MT5 Account Login") },
                    placeholder = { Text("Account number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_account_login_input"),
                )

                // DEMO vs REAL Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccountMode.entries.forEach { mode ->
                        val selected = requestedMode == mode
                        val accent = if (mode == AccountMode.REAL) colors.bearish else colors.bullish
                        val bg = if (selected) accent.copy(alpha = 0.16f) else colors.elevatedSurface
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dialog_mode_${mode.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    requestedMode = mode
                                    if (mode == AccountMode.DEMO) realConfirmed = false
                                    QuickBrokerPresets.firstOrNull {
                                        it.name.equals(brokerName.trim(), ignoreCase = true)
                                    }?.let { preset ->
                                        brokerServer = preset.serverFor(platform, mode)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${mode.label} MODE",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (requestedMode == AccountMode.REAL) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bearishContainer)
                            .border(1.dp, colors.bearish.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable { realConfirmed = !realConfirmed }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = realConfirmed,
                            onCheckedChange = { realConfirmed = it },
                            modifier = Modifier.testTag("dialog_real_confirm_checkbox"),
                        )
                        Text(
                            text = "I confirm LIVE REAL-MONEY auto-trading execution on this broker account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBearishContainer,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    ) {
                        Text(
                            text = "Auto-Trade on Signal Flow",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Executes BUY / SELL signals automatically once linked",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                    Switch(
                        checked = autoTradingOnLink,
                        onCheckedChange = { autoTradingOnLink = it },
                        modifier = Modifier.testTag("dialog_auto_trade_switch"),
                    )
                }

                // Optional Password & Risk collapsible section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
                        .clickable { showAdvancedOptions = !showAdvancedOptions }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("dialog_toggle_optional_settings"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Password & Risk Options (Optional)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = if (showAdvancedOptions) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = "Toggle optional settings",
                        tint = colors.textMuted,
                    )
                }

                if (showAdvancedOptions) {
                    OutlinedTextField(
                        value = brokerPassword,
                        onValueChange = { brokerPassword = it },
                        label = { Text("Trading Password (Optional · Keystore)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password visibility",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_broker_password_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = lotSizeInput,
                            onValueChange = { lotSizeInput = it },
                            label = { Text("Lot Size") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_lot_size_input"),
                        )
                        OutlinedTextField(
                            value = maxPositionsInput,
                            onValueChange = { maxPositionsInput = it },
                            label = { Text("Max Open") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_max_open_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = slPipsInput,
                            onValueChange = { slPipsInput = it },
                            label = { Text("Stop Loss (pips)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_sl_pips_input"),
                        )
                        OutlinedTextField(
                            value = tpPipsInput,
                            onValueChange = { tpPipsInput = it },
                            label = { Text("Take Profit (pips)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_tp_pips_input"),
                        )
                    }

                    OutlinedTextField(
                        value = bridgeUrlInput,
                        onValueChange = { bridgeUrlInput = it },
                        label = { Text("EA Cloud Bridge URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_bridge_url_input"),
                    )
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.bearish,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lot = lotSizeInput.toDoubleOrNull()
                    val maxOpen = maxPositionsInput.toIntOrNull()
                    val slPips = slPipsInput.toDoubleOrNull()
                    val tpPips = tpPipsInput.toDoubleOrNull()
                    when {
                        brokerName.isBlank() -> validationError = "Enter your broker name."
                        brokerServer.isBlank() -> validationError = "Enter your MT4/MT5 broker server."
                        accountLogin.isBlank() -> validationError = "Enter your MT4/MT5 account login."
                        requestedMode == AccountMode.REAL && !realConfirmed ->
                            validationError = "Confirm REAL live-money mode before saving."
                        lot == null || lot !in 0.01..100.0 ->
                            validationError = "Lot size must be between 0.01 and 100.0."
                        maxOpen == null || maxOpen !in 1..50 ->
                            validationError = "Max open positions must be between 1 and 50."
                        slPips == null || slPips < 1.0 ->
                            validationError = "Mandatory Stop Loss must be at least 1 pip."
                        tpPips == null || tpPips < 0.0 ->
                            validationError = "Take Profit pips cannot be negative."
                        bridgeUrlInput.trim().isNotEmpty() &&
                            !bridgeUrlInput.trim().startsWith("https://") &&
                            !bridgeUrlInput.trim().startsWith("http://") ->
                            validationError = "Bridge URL must start with https:// or http://"
                        else -> {
                            validationError = null
                            onCreateAccount(
                                AccountCreationInput(
                                    platform = platform,
                                    brokerName = brokerName.trim(),
                                    brokerServer = brokerServer.trim(),
                                    accountLogin = accountLogin.trim(),
                                    brokerPassword = brokerPassword,
                                    requestedMode = requestedMode,
                                    realModeConfirmed = requestedMode == AccountMode.REAL && realConfirmed,
                                    autoTradingEnabled = autoTradingOnLink,
                                    lotSize = lot,
                                    maxOpenPositions = maxOpen,
                                    stopLossMode = slMode,
                                    stopLossPips = slPips,
                                    takeProfitPips = tpPips,
                                    bridgeUrl = bridgeUrlInput.trim(),
                                )
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldAccent,
                    contentColor = colors.onGoldContainer,
                ),
                modifier = Modifier.testTag("dialog_create_account_submit"),
            ) {
                Text("Save & Connect", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_create_account_cancel"),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ReconnectAccountDialog(
    account: TradingAccount,
    onDismiss: () -> Unit,
    onConfirmReconnect: (String) -> Unit,
) {
    val colors = LocalMarketColors.current
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = {
            Text("Reconnect ${account.brokerName} (${account.platform})")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Rotate your EA pairing token for login ${account.accountLogin} on ${account.brokerServer}. Password is optional if already saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Broker Password (Optional)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle password visibility",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reconnect_password_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReconnect(password) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldAccent,
                    contentColor = colors.onGoldContainer,
                ),
                modifier = Modifier.testTag("reconnect_confirm_button"),
            ) {
                Text("Rotate Token & Reconnect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ConfirmRealModeDialog(
    account: TradingAccount,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalMarketColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = colors.bearish,
            )
        },
        title = { Text("Confirm REAL Live-Money Mode") },
        text = {
            Text(
                text = "You are switching ${account.brokerName} (${account.accountLogin}) from DEMO to REAL MODE. Once Auto Trading is turned ON, live orders with real capital can execute on ${account.brokerServer}.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bearish,
                    contentColor = colors.onBearishContainer,
                ),
                modifier = Modifier.testTag("confirm_real_mode_button"),
            ) {
                Text("Confirm REAL Mode", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_real_mode_button"),
            ) {
                Text("Keep DEMO")
            }
        },
    )
}

@Composable
fun ConfirmCloseAllDialog(
    account: TradingAccount,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = LocalMarketColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = colors.bearish,
            )
        },
        title = { Text("Emergency Close All Positions?") },
        text = {
            Text(
                text = "This immediately pauses Auto Trading and commands the ${account.platform} EA on ${account.brokerName} (${account.accountLogin}) to close every open position.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.bearish,
                    contentColor = colors.onBearishContainer,
                ),
                modifier = Modifier.testTag("confirm_emergency_close_all_button"),
            ) {
                Text("CLOSE ALL NOW", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun EaSetupAndExportDialog(
    userId: String,
    account: TradingAccount,
    eaToken: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalMarketColors.current
    var copiedLabel by remember { mutableStateOf<String?>(null) }
    val isLocalMode = userId == AutoTradeRepository.LOCAL_WORKSPACE_ID

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = {
            Text(
                text = "${account.platform} Expert Advisor Setup",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "1. In ${account.platform} Terminal -> Tools -> Options -> Expert Advisors, enable 'Allow WebRequest for listed URL' and add your Bridge URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )

                CopyableCredentialRow(
                    label = "Cloud Bridge URL",
                    value = account.bridgeUrl,
                    testTag = "copy_bridge_url_button",
                    onCopied = { copiedLabel = "Bridge URL copied" },
                )
                CopyableCredentialRow(
                    label = "User ID (InpUserId)",
                    value = if (isLocalMode) {
                        "Local Mode — tap Cloud in header to get remote User ID"
                    } else {
                        userId
                    },
                    canCopy = !isLocalMode,
                    testTag = "copy_user_id_button",
                    onCopied = { copiedLabel = "User ID copied" },
                )
                CopyableCredentialRow(
                    label = "Account ID (InpAccountId)",
                    value = account.id,
                    testTag = "copy_account_id_button",
                    onCopied = { copiedLabel = "Account ID copied" },
                )
                CopyableCredentialRow(
                    label = "EA Pairing Token (InpEaToken)",
                    value = eaToken ?: "Rotate via Reconnect to issue a new token on this device",
                    canCopy = eaToken != null,
                    testTag = "copy_ea_token_button",
                    onCopied = { copiedLabel = "EA Pairing Token copied" },
                )

                HorizontalDivider(color = colors.cardBorder)

                Text(
                    text = "2. Export & compile the ${account.platform} Expert Advisor on your terminal (MetaEditor):",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )

                val eaAssetName = if (account.platform == "MT4") "ea/SniperEntry_MT4.mq4" else "ea/SniperEntry_MT5.mq5"
                val eaFileLabel = if (account.platform == "MT4") "SniperEntry_MT4.mq4" else "SniperEntry_MT5.mq5"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val code = readBundledEaAsset(context, eaAssetName)
                            copyTextToClipboard(context, eaFileLabel, code)
                            copiedLabel = "$eaFileLabel copied"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_ea_source_button"),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy $eaFileLabel")
                    }
                    Button(
                        onClick = {
                            val code = readBundledEaAsset(context, eaAssetName)
                            shareEaSource(context, eaFileLabel, code)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.goldAccent,
                            contentColor = colors.onGoldContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_ea_source_button"),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share EA")
                    }
                }

                copiedLabel?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.bullish,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("ea_setup_done_button")) {
                Text("Done")
            }
        },
    )
}

@Composable
private fun CopyableCredentialRow(
    label: String,
    value: String,
    testTag: String,
    canCopy: Boolean = true,
    onCopied: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
            Text(
                text = value,
                style = MarketTextStyles.monoSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (canCopy) {
            IconButton(
                onClick = {
                    copyTextToClipboard(context, label, value)
                    onCopied()
                },
                modifier = Modifier.testTag(testTag),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = colors.goldAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun readBundledEaAsset(context: Context, assetPath: String): String =
    runCatching {
        context.assets.open(assetPath).bufferedReader().use { it.readText() }
    }.getOrElse { "// Failed to load bundled EA template: ${it.localizedMessage}" }

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareEaSource(context: Context, fileName: String, content: String) {
    val launched = runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Sniper Entry Expert Advisor: $fileName")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Export $fileName"))
    }.isSuccess
    if (!launched) {
        copyTextToClipboard(context, fileName, content)
    }
}
