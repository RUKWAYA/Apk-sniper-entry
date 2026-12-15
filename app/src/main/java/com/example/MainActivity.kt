package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.GoldMarketScreen
import com.example.ui.GoldMarketViewModel
import com.example.ui.theme.IgicwacoinTheme
import com.example.ui.theme.LocalMarketColors
import com.example.util.StartupCrashGuard

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupCrashGuard.install(applicationContext)
        super.onCreate(savedInstanceState)

        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            )
        }

        val previousCrash = StartupCrashGuard.consumeLastCrash(applicationContext)
        val initialViewModelResult = runCatching {
            ViewModelProvider(
                this,
                GoldMarketViewModel.factory(application),
            )[GoldMarketViewModel::class.java]
        }
        val initialCrashReport = previousCrash ?: initialViewModelResult.exceptionOrNull()?.let { err ->
            StartupCrashGuard.formatThrowable(Thread.currentThread().name, err)
        }

        setContent {
            var activeCrashReport by remember { mutableStateOf(initialCrashReport) }
            var currentViewModel by remember { mutableStateOf(initialViewModelResult.getOrNull()) }

            if (activeCrashReport != null || currentViewModel == null) {
                IgicwacoinTheme(darkTheme = true) {
                    StartupRecoveryScreen(
                        crashDetails = activeCrashReport ?: "Unable to initialize terminal state.",
                        onRetryLaunch = {
                            val retryVm = runCatching {
                                ViewModelProvider(
                                    this@MainActivity,
                                    GoldMarketViewModel.factory(application),
                                )[GoldMarketViewModel::class.java]
                            }
                            if (retryVm.isSuccess) {
                                currentViewModel = retryVm.getOrNull()
                                activeCrashReport = null
                            } else {
                                activeCrashReport = retryVm.exceptionOrNull()?.let { err ->
                                    StartupCrashGuard.formatThrowable(Thread.currentThread().name, err)
                                }
                            }
                        },
                        onClearCacheAndRetry = {
                            StartupCrashGuard.clearLocalCaches(applicationContext)
                            val retryVm = runCatching {
                                ViewModelProvider(
                                    this@MainActivity,
                                    GoldMarketViewModel.factory(application),
                                )[GoldMarketViewModel::class.java]
                            }
                            if (retryVm.isSuccess) {
                                currentViewModel = retryVm.getOrNull()
                                activeCrashReport = null
                            } else {
                                activeCrashReport = retryVm.exceptionOrNull()?.let { err ->
                                    StartupCrashGuard.formatThrowable(Thread.currentThread().name, err)
                                }
                            }
                        },
                    )
                }
                return@setContent
            }

            val vm = currentViewModel!!
            val uiState by vm.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isDarkTheme) {
                runCatching {
                    val style = if (uiState.isDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = style,
                        navigationBarStyle = style,
                    )
                }
            }

            IgicwacoinTheme(darkTheme = uiState.isDarkTheme) {
                GoldMarketScreen(
                    state = uiState,
                    viewModel = vm,
                )
            }
        }
    }
}

@Composable
private fun StartupRecoveryScreen(
    crashDetails: String,
    onRetryLaunch: () -> Unit,
    onClearCacheAndRetry: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalMarketColors.current
    var copiedNotice by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.cardSurface)
                .border(1.dp, colors.bearish.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(20.dp)
                .testTag("startup_recovery_card"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Sniper Entry Safe Recovery",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.goldAccent,
            )
            Text(
                text = "A previous launch stopped unexpectedly on this device. You can copy the diagnostic report below or tap Retry Launch to open the app.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.elevatedSurface)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = crashDetails,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (copiedNotice) {
                Text(
                    text = "Crash diagnostics copied to clipboard.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.bullish,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("SniperEntryCrash", crashDetails))
                        copiedNotice = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_crash_diagnostics_button"),
                ) {
                    Text("Copy Report")
                }
                OutlinedButton(
                    onClick = onClearCacheAndRetry,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("clear_cache_retry_button"),
                ) {
                    Text("Reset Cache")
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onRetryLaunch,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.goldAccent,
                    contentColor = colors.onGoldContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("retry_launch_button"),
            ) {
                Text("Retry Launch", fontWeight = FontWeight.Bold)
            }
        }
    }
}
