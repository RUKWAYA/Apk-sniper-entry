package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.remote.FirebaseSafety
import com.example.domain.model.AdminConfig
import com.example.domain.model.MarketAsset
import com.example.ui.SubscriptionChatUiState
import com.example.ui.theme.LocalMarketColors

data class PendingRegistrationDraft(
    val displayName: String,
    val phoneNumber: String,
    val preferredPair: String,
    val termsAccepted: Boolean,
)

private enum class AuthScreenTab {
    REGISTER,
    SIGN_IN,
}

@Composable
fun RegistrationAuthScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onPendingRegistrationSet: (PendingRegistrationDraft?) -> Unit,
    onAuthSuccess: () -> Unit,
    isFirebaseConfigured: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalMarketColors.current
    val credentialManager = remember(context) { FirebaseSafety.credentialManagerOrNull(context) }

    var activeTab by remember { mutableStateOf(AuthScreenTab.REGISTER) }
    var isCheckingAutoSignIn by remember(isFirebaseConfigured) { mutableStateOf(isFirebaseConfigured) }
    var isSubmittingRegister by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    // Register form fields visible immediately before sign-in
    var traderName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var preferredPair by remember { mutableStateOf(MarketAsset.XAU.pairLabel) }
    var termsAccepted by remember { mutableStateOf(true) }

    LaunchedEffect(isFirebaseConfigured) {
        if (!isFirebaseConfigured) {
            isCheckingAutoSignIn = false
            return@LaunchedEffect
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope,
        )
    }

    val glowColor = colors.goldAccent.copy(alpha = if (colors.isDark) 0.14f else 0.08f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.14f),
                        radius = size.width * 0.9f,
                    ),
                    radius = size.width * 0.9f,
                    center = Offset(size.width * 0.5f, size.height * 0.14f),
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_gold_emblem),
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, colors.goldAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.brand_wordmark),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.0.sp,
                            ),
                            color = colors.goldAccent,
                        )
                        Text(
                            text = stringResource(R.string.brand_subtitle),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                            color = colors.textMuted,
                        )
                    }
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("auth_toggle_theme_button"),
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = colors.goldAccent,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("registration_gate_card")
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.cardSurface)
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.42f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(colors.goldContainer)
                        .border(1.dp, colors.goldAccent.copy(alpha = 0.55f), RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.onGoldContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.title_register_to_access),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = stringResource(R.string.subtitle_register_to_access),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                )

                HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.7f))

                // Two options: 1) Register Form (new trader)  2) Sign In / Admin
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AuthTabPill(
                        selected = activeTab == AuthScreenTab.REGISTER,
                        label = stringResource(R.string.tab_register_new),
                        onClick = {
                            activeTab = AuthScreenTab.REGISTER
                            authError = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_register"),
                    )
                    AuthTabPill(
                        selected = activeTab == AuthScreenTab.SIGN_IN,
                        label = stringResource(R.string.tab_sign_in_existing),
                        onClick = {
                            activeTab = AuthScreenTab.SIGN_IN
                            authError = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_sign_in"),
                    )
                }

                if (!isFirebaseConfigured) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("firebase_missing_config_banner")
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bearishContainer)
                            .border(1.dp, colors.bearish.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "Firebase config missing in this APK build (google-services.json was not bundled). Add GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets and rebuild to activate Google Sign-In.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBearishContainer,
                        )
                    }
                }

                if (isCheckingAutoSignIn) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = colors.goldAccent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Checking registered Google session…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }

                if (activeTab == AuthScreenTab.REGISTER) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("landing_register_form"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = traderName,
                            onValueChange = {
                                traderName = it.take(80)
                                authError = null
                            },
                            label = { Text("Full Name / Trader Name *") },
                            placeholder = { Text("Enter your trader name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("landing_register_name_input"),
                        )

                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it.take(40) },
                            label = { Text("Phone or WhatsApp (Optional)") },
                            placeholder = { Text("+250 7xx xxx xxx") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("landing_register_phone_input"),
                        )

                        Text(
                            text = "Primary Market Focus",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MarketAsset.entries.forEach { asset ->
                                val selected = preferredPair == asset.pairLabel
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("landing_reg_pair_${asset.name.lowercase()}")
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) colors.goldAccent else colors.cardBorder,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable { preferredPair = asset.pairLabel }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = asset.pairLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.elevatedSurface)
                                .clickable { termsAccepted = !termsAccepted }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = termsAccepted,
                                onCheckedChange = { termsAccepted = it },
                                colors = CheckboxDefaults.colors(checkedColor = colors.goldAccent),
                                modifier = Modifier.testTag("landing_register_terms_checkbox"),
                            )
                            Text(
                                text = "I agree to Sniper Entry terms & activate my 7-day trial ($20/mo or $40/2-mo after trial).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Button(
                            onClick = {
                                if (traderName.trim().isEmpty()) {
                                    authError = "Please enter your Full Name or Trader Name to register."
                                    return@Button
                                }
                                if (!termsAccepted) {
                                    authError = "Please accept the service terms to continue."
                                    return@Button
                                }
                                authError = null
                                isSubmittingRegister = true
                                val draft = PendingRegistrationDraft(
                                    displayName = traderName.trim(),
                                    phoneNumber = phoneNumber.trim(),
                                    preferredPair = preferredPair,
                                    termsAccepted = termsAccepted,
                                )
                                onPendingRegistrationSet(draft)
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSubmittingRegister = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isSubmittingRegister = false
                                        onPendingRegistrationSet(null)
                                        authError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isSubmittingRegister = false
                                        onPendingRegistrationSet(null)
                                    },
                                )
                            },
                            enabled = !isSubmittingRegister,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.goldAccent,
                                contentColor = colors.onGoldContainer,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("register_form_submit_button"),
                        ) {
                            if (isSubmittingRegister) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = colors.onGoldContainer,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verifying Google Account…", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.cta_submit_register_form),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Text(
                            text = "Your form links with Google Sign-In to protect your 7-day trial, NOWPayments orders, and Live Support Chat.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("landing_sign_in_panel"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ServiceHighlightRow(
                            icon = Icons.Outlined.CandlestickChart,
                            title = "5 Live Markets & 4-Timeframe Engine",
                            subtitle = "XAU/USD, BTC/USD, GBP/USD, GBP/JPY, EUR/USD with 1m·5m·15m·1h alignment",
                        )
                        ServiceHighlightRow(
                            icon = Icons.Outlined.Bolt,
                            title = "MT4 & MT5 Auto-Trading Cloud",
                            subtitle = "Stop Loss, Forward Trailing Stop, Break-Even & Daily Drawdown Protection",
                        )
                        ServiceHighlightRow(
                            icon = Icons.Outlined.CurrencyBitcoin,
                            title = "7-Day Free Trial + \$20/mo & \$40/2mo Plans",
                            subtitle = "NOWPayments crypto checkout & Live Admin Support",
                        )

                        GoogleSignInButton(
                            onAuthSuccess = {
                                authError = null
                                onPendingRegistrationSet(null)
                                onAuthSuccess()
                            },
                            onAuthError = { msg -> authError = msg },
                            buttonText = stringResource(R.string.cta_register_with_google),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                authError?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bearishContainer)
                            .border(1.dp, colors.bearish.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBearishContainer,
                        )
                    }
                }
            }

            if (activeTab == AuthScreenTab.SIGN_IN) {
                AdminGoogleLoginCard(
                    onAuthSuccess = {
                        authError = null
                        onPendingRegistrationSet(null)
                        onAuthSuccess()
                    },
                    onAuthError = { msg -> authError = msg },
                )
            }
        }
    }
}

@Composable
private fun AuthTabPill(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMarketColors.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) colors.goldAccent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (selected) colors.onGoldContainer else colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdminGoogleLoginCard(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalMarketColors.current
    val credentialManager = remember(context) { FirebaseSafety.credentialManagerOrNull(context) }
    var isAdminLoading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_login_card")
            .clip(RoundedCornerShape(18.dp))
            .background(colors.elevatedSurface)
            .border(1.dp, colors.goldAccent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AdminPanelSettings,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.title_admin_login_card),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.goldAccent,
            )
        }
        Text(
            text = stringResource(R.string.subtitle_admin_login_card),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
        OutlinedButton(
            onClick = {
                isAdminLoading = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isAdminLoading = false
                        onAuthSuccess()
                    },
                    onAuthError = { msg ->
                        isAdminLoading = false
                        onAuthError(msg)
                    },
                    scope = scope,
                    onAuthCancelled = { isAdminLoading = false },
                )
            },
            enabled = !isAdminLoading,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("admin_google_login_button"),
        ) {
            if (isAdminLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.goldAccent,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Opening Google Sign-In…", fontWeight = FontWeight.SemiBold)
            } else {
                Icon(
                    imageVector = Icons.Outlined.AdminPanelSettings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.cta_admin_google_login),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ServiceHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    val colors = LocalMarketColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.elevatedSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.goldAccent,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
fun RegistrationVerificationLoadingScreen(
    email: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalMarketColors.current
    val credentialManager = remember(context) { FirebaseSafety.credentialManagerOrNull(context) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(
                color = colors.goldAccent,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "Verifying Your Registration…",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            val visibleEmail = when {
                email.isBlank() -> ""
                email.equals(AdminConfig.ADMIN_EMAIL, ignoreCase = true) -> "Administrator Account"
                else -> email
            }
            if (visibleEmail.isNotBlank()) {
                Text(
                    text = visibleEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.goldAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = { signOutFromCloud(credentialManager, scope) },
                modifier = Modifier.testTag("loading_sign_out_button"),
            ) {
                Text("Use another Google account")
            }
        }
    }
}

@Composable
fun CompleteProfileRegistrationScreen(
    state: SubscriptionChatUiState,
    onCompleteRegistration: (displayName: String, phoneNumber: String, preferredPair: String, termsAccepted: Boolean) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalMarketColors.current
    val credentialManager = remember(context) { FirebaseSafety.credentialManagerOrNull(context) }

    var traderName by remember(state.userId) {
        mutableStateOf(
            state.userDisplayName.ifBlank {
                state.userEmail.substringBefore("@").ifBlank { "" }
            }
        )
    }
    var phoneNumber by remember(state.userId) { mutableStateOf("") }
    var preferredPair by remember(state.userId) { mutableStateOf(MarketAsset.XAU.pairLabel) }
    var termsAccepted by remember(state.userId) { mutableStateOf(true) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("complete_registration_card")
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.cardSurface)
                    .border(1.dp, colors.goldAccent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.goldContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = colors.onGoldContainer,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.title_complete_registration),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = state.userEmail.ifBlank { state.userId },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.goldAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = "Register your trader profile to unlock live signals, 4-TF auto-trading, and activate your 7-Day Free Trial (then \$20/month or \$40 for 2 months).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )

                OutlinedTextField(
                    value = traderName,
                    onValueChange = { traderName = it.take(80) },
                    label = { Text("Full Name / Trader Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("registration_name_input"),
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it.take(40) },
                    label = { Text("Phone or WhatsApp (Optional)") },
                    placeholder = { Text("+250 7xx xxx xxx") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("registration_phone_input"),
                )

                Text(
                    text = "Primary Market Focus",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarketAsset.entries.forEach { asset ->
                        val selected = preferredPair == asset.pairLabel
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reg_pair_${asset.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.goldContainer else colors.elevatedSurface)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) colors.goldAccent else colors.cardBorder,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { preferredPair = asset.pairLabel }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = asset.pairLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) colors.onGoldContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.elevatedSurface)
                        .clickable { termsAccepted = !termsAccepted }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = termsAccepted,
                        onCheckedChange = { termsAccepted = it },
                        colors = CheckboxDefaults.colors(checkedColor = colors.goldAccent),
                        modifier = Modifier.testTag("registration_terms_checkbox"),
                    )
                    Text(
                        text = "I register my Sniper Entry account and agree to the service terms & trading risk disclosure.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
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

                Button(
                    onClick = {
                        onCompleteRegistration(
                            traderName,
                            phoneNumber,
                            preferredPair,
                            termsAccepted,
                        )
                    },
                    enabled = !state.isSubmitting && traderName.isNotBlank() && termsAccepted,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.goldAccent,
                        contentColor = colors.onGoldContainer,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("complete_registration_button"),
                ) {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = colors.onGoldContainer,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.cta_complete_registration),
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedButton(
                    onClick = { signOutFromCloud(credentialManager, scope) },
                    enabled = !state.isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("registration_switch_account_button"),
                ) {
                    Text("Switch Google Account")
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
