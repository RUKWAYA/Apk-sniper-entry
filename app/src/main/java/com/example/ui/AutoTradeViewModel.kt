package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AutoTradeRepository
import com.example.domain.model.AccountCreationInput
import com.example.domain.model.AccountMode
import com.example.domain.model.CreatedAccountCredentials
import com.example.domain.model.EaCommandRecord
import com.example.domain.model.MarketAsset
import com.example.domain.model.MultiTimeframeConsensus
import com.example.domain.model.OpenPositionRecord
import com.example.domain.model.ProtectionUpdateInput
import com.example.domain.model.SignalAction
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.domain.model.TradeDirection
import com.example.domain.model.TradeExecutionRecord
import com.example.domain.model.TradeSignalRecord
import com.example.domain.model.TradingAccount
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FirestoreStreamState<out T> {
    data object Loading : FirestoreStreamState<Nothing>
    data class Success<T>(val data: T) : FirestoreStreamState<T>
    data class Error(val message: String) : FirestoreStreamState<Nothing>
}

data class AutoTradeUiState(
    val currentUserId: String = "",
    val accountsState: FirestoreStreamState<List<TradingAccount>> = FirestoreStreamState.Loading,
    val selectedAccountId: String? = null,
    val signals: List<TradeSignalRecord> = emptyList(),
    val openPositions: List<OpenPositionRecord> = emptyList(),
    val executions: List<TradeExecutionRecord> = emptyList(),
    val commands: List<EaCommandRecord> = emptyList(),
    val isSubmitting: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusIsError: Boolean = false,
    val newlyCreatedCredentials: CreatedAccountCredentials? = null,
    val pendingRealConfirmAccountId: String? = null,
    val lastAutoSignalKey: String? = null,
    val nowMillis: Long = System.currentTimeMillis(),
) {
    val accounts: List<TradingAccount>
        get() = (accountsState as? FirestoreStreamState.Success)?.data.orEmpty()

    val selectedAccount: TradingAccount?
        get() = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
}

private data class LocalActionState(
    val selectedAccountId: String? = null,
    val isSubmitting: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusIsError: Boolean = false,
    val newlyCreatedCredentials: CreatedAccountCredentials? = null,
    val pendingRealConfirmAccountId: String? = null,
    val lastAutoSignalKey: String? = null,
    val nowMillis: Long = System.currentTimeMillis(),
)

class AutoTradeViewModel(
    private val repository: AutoTradeRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val localState = MutableStateFlow(LocalActionState())

    private val accountsStream: StateFlow<FirestoreStreamState<List<TradingAccount>>> =
        repository.observeAccounts(currentUserId)
            .map<List<TradingAccount>, FirestoreStreamState<List<TradingAccount>>> {
                FirestoreStreamState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Failed observing trading accounts", root)
                emit(FirestoreStreamState.Error(root.message ?: "Failed to load broker accounts"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = FirestoreStreamState.Loading,
            )

    private val signalsStream = repository.observeSignals(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing trade signals", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val positionsStream = repository.observeOpenPositions(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing open positions", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val executionsStream = repository.observeExecutions(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing execution history", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val commandsStream = repository.observeCommands(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed observing EA commands", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val uiState: StateFlow<AutoTradeUiState> = combine(
        accountsStream,
        signalsStream,
        positionsStream,
        executionsStream,
        combine(commandsStream, localState) { cmds, local -> cmds to local },
    ) { accState, sigs, pos, execs, (cmds, local) ->
        AutoTradeUiState(
            currentUserId = currentUserId,
            accountsState = accState,
            selectedAccountId = local.selectedAccountId,
            signals = sigs,
            openPositions = pos,
            executions = execs,
            commands = cmds,
            isSubmitting = local.isSubmitting,
            statusBannerMessage = local.statusBannerMessage,
            statusIsError = local.statusIsError,
            newlyCreatedCredentials = local.newlyCreatedCredentials,
            pendingRealConfirmAccountId = local.pendingRealConfirmAccountId,
            lastAutoSignalKey = local.lastAutoSignalKey,
            nowMillis = local.nowMillis,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = AutoTradeUiState(currentUserId = currentUserId),
    )

    init {
        if (currentUserId != AutoTradeRepository.LOCAL_WORKSPACE_ID) {
            viewModelScope.launch {
                repository.syncLocalAccountsToCloudIfNeeded()
                    .onSuccess { migrated ->
                        if (migrated > 0) {
                            localState.value = localState.value.copy(
                                statusBannerMessage = "Synced $migrated local MT4/MT5 account(s) to Cloud Bridge.",
                                statusIsError = false,
                            )
                        }
                    }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                localState.value = localState.value.copy(nowMillis = System.currentTimeMillis())
            }
        }
    }

    fun selectAccount(accountId: String) {
        localState.value = localState.value.copy(selectedAccountId = accountId)
    }

    fun getSavedEaToken(accountId: String): String? = repository.getSavedEaToken(accountId)

    fun createAccount(input: AccountCreationInput) {
        viewModelScope.launch {
            localState.value = localState.value.copy(isSubmitting = true, statusBannerMessage = null)
            repository.createTradingAccount(input)
                .onSuccess { creds ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        selectedAccountId = creds.accountId,
                        newlyCreatedCredentials = creds,
                        statusBannerMessage = "Account saved. Attach the MT4/MT5 EA to your terminal to confirm live connection.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = err.localizedMessage ?: "Failed to add broker account",
                        statusIsError = true,
                    )
                }
        }
    }

    fun saveProtectionSettings(accountId: String, settings: ProtectionUpdateInput) {
        viewModelScope.launch {
            localState.value = localState.value.copy(isSubmitting = true)
            repository.updateProtectionSettings(accountId, settings)
                .onSuccess {
                    val destination = if (currentUserId == AutoTradeRepository.LOCAL_WORKSPACE_ID) {
                        "device"
                    } else {
                        "cloud"
                    }
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = "Risk & trailing protection saved to $destination.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = err.localizedMessage ?: "Failed to update settings",
                        statusIsError = true,
                    )
                }
        }
    }

    fun toggleAutoTrading(account: TradingAccount, enabled: Boolean) {
        if (enabled && account.riskLimitHalted) {
            localState.value = localState.value.copy(
                statusBannerMessage = account.riskHaltReason ?: "Risk limit reached. Reset limits before re-enabling auto trading.",
                statusIsError = true,
            )
            return
        }
        val settings = ProtectionUpdateInput(
            autoTradingEnabled = enabled,
            lotSize = account.lotSize,
            maxOpenPositions = account.maxOpenPositions.toInt(),
            stopLossMode = account.stopLossModeEnum(),
            stopLossPips = account.stopLossPips,
            stopLossPriceDistance = account.stopLossPriceDistance,
            takeProfitPips = account.takeProfitPips,
            requireStopLoss = account.requireStopLoss,
            trailingEnabled = account.trailingEnabled,
            trailingActivationPips = account.trailingActivationPips,
            trailingDistancePips = account.trailingDistancePips,
            trailingStepPips = account.trailingStepPips,
            breakEvenEnabled = account.breakEvenEnabled,
            breakEvenTriggerPips = account.breakEvenTriggerPips,
            breakEvenLockPips = account.breakEvenLockPips,
            profitLockEnabled = account.profitLockEnabled,
            profitLockTriggerUsd = account.profitLockTriggerUsd,
            profitLockPercent = account.profitLockPercent,
            partialCloseEnabled = account.partialCloseEnabled,
            partialCloseTriggerPips = account.partialCloseTriggerPips,
            partialClosePercent = account.partialClosePercent,
            maxDailyLossPercent = account.maxDailyLossPercent,
            maxDrawdownPercent = account.maxDrawdownPercent,
            riskLimitHalted = account.riskLimitHalted,
            bridgeUrl = account.bridgeUrl,
        )
        saveProtectionSettings(account.id, settings)
    }

    fun requestModeSwitch(account: TradingAccount, targetMode: AccountMode) {
        if (targetMode == AccountMode.REAL) {
            localState.value = localState.value.copy(pendingRealConfirmAccountId = account.id)
            return
        }
        viewModelScope.launch {
            repository.switchAccountMode(account.id, AccountMode.DEMO, explicitUserConfirmedReal = false)
                .onSuccess {
                    localState.value = localState.value.copy(
                        statusBannerMessage = "Switched to DEMO mode (Auto Trading paused for safety).",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        statusBannerMessage = err.localizedMessage ?: "Failed to switch mode",
                        statusIsError = true,
                    )
                }
        }
    }

    fun confirmRealModeSwitch() {
        val accountId = localState.value.pendingRealConfirmAccountId ?: return
        localState.value = localState.value.copy(pendingRealConfirmAccountId = null, isSubmitting = true)
        viewModelScope.launch {
            repository.switchAccountMode(accountId, AccountMode.REAL, explicitUserConfirmedReal = true)
                .onSuccess {
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = "REAL mode confirmed. Re-enable Auto Trading when ready.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = err.localizedMessage ?: "Failed to switch to REAL mode",
                        statusIsError = true,
                    )
                }
        }
    }

    fun dismissRealModeDialog() {
        localState.value = localState.value.copy(pendingRealConfirmAccountId = null)
    }

    fun disconnectAccount(accountId: String) {
        viewModelScope.launch {
            repository.disconnectAccount(accountId)
                .onSuccess {
                    localState.value = localState.value.copy(
                        statusBannerMessage = "Account disconnected and auto-trading halted.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        statusBannerMessage = err.localizedMessage ?: "Failed to disconnect",
                        statusIsError = true,
                    )
                }
        }
    }

    fun reconnectAccount(account: TradingAccount, brokerPassword: String) {
        viewModelScope.launch {
            localState.value = localState.value.copy(isSubmitting = true)
            repository.reconnectAccount(account.id, account.accountLogin, account.brokerServer, brokerPassword)
                .onSuccess { token ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        newlyCreatedCredentials = CreatedAccountCredentials(account.id, token),
                        statusBannerMessage = "Reconnect queued with fresh EA pairing token.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = err.localizedMessage ?: "Reconnect failed",
                        statusIsError = true,
                    )
                }
        }
    }

    private var lastAutoDispatchedKey: String? = null

    fun evaluateAndDispatchSignalFlow(
        asset: MarketAsset,
        consensus: MultiTimeframeConsensus,
        referencePrice: Double?,
        atr14: Double?,
        accounts: List<TradingAccount>,
        isSubscriptionActive: Boolean = true,
    ) {
        if (!isSubscriptionActive) return
        val hasEligibleAccount = accounts.any { it.isSignalFlowEligible() }
        if (!hasEligibleAccount) return

        val aligned = consensus.alignedDirection ?: return
        val direction = aligned.name
        val ts = consensus.latestBarTimestampSec?.takeIf { it > 0L } ?: return
        val px = referencePrice?.takeIf { it > 0.0 } ?: return

        val deterministicKey = "SIG_${asset.name}_4TF_${ts}_$direction"
        if (lastAutoDispatchedKey == deterministicKey) return
        lastAutoDispatchedKey = deterministicKey

        val consensusSummary = TechnicalSummary.unavailable().copy(
            action = consensus.decisionAction,
            score = consensus.averageScore,
        )

        viewModelScope.launch {
            repository.publishSignalForAutoTrade(
                asset = asset,
                timeframe = Timeframe.M5,
                summary = consensusSummary,
                candleTimestampSec = ts,
                referencePrice = px,
                atr14 = atr14,
                timeframeTagOverride = "4TF",
                timeframeLabelOverride = "1m·5m·15m·1h",
            )
                .onSuccess { sigId ->
                    localState.value = localState.value.copy(
                        lastAutoSignalKey = sigId,
                        statusBannerMessage = "4-TF confirmed $direction ${asset.pairLabel} (1m·5m·15m·1h) — auto-queued for EA.",
                        statusIsError = false,
                    )
                }
                .onFailure {
                    if (lastAutoDispatchedKey == deterministicKey) {
                        lastAutoDispatchedKey = null
                    }
                }
        }
    }

    fun publishLiveSignal(
        asset: MarketAsset,
        consensus: MultiTimeframeConsensus,
        referencePrice: Double,
        atr14: Double?,
        isSubscriptionActive: Boolean = true,
    ) {
        if (!isSubscriptionActive) {
            localState.value = localState.value.copy(
                statusBannerMessage = "Subscription expired or suspended. Renew via NOWPayments or contact Admin in Live Chat.",
                statusIsError = true,
            )
            return
        }
        val aligned = consensus.alignedDirection
        val ts = consensus.latestBarTimestampSec
        if (aligned == null || ts == null || ts <= 0L) {
            localState.value = localState.value.copy(
                statusBannerMessage = "Wait until 1m, 5m, 15m, and 1h all agree on BUY or SELL.",
                statusIsError = true,
            )
            return
        }
        val consensusSummary = TechnicalSummary.unavailable().copy(
            action = consensus.decisionAction,
            score = consensus.averageScore,
        )
        viewModelScope.launch {
            localState.value = localState.value.copy(isSubmitting = true)
            repository.publishSignalForAutoTrade(
                asset = asset,
                timeframe = Timeframe.M5,
                summary = consensusSummary,
                candleTimestampSec = ts,
                referencePrice = referencePrice,
                atr14 = atr14,
                timeframeTagOverride = "4TF",
                timeframeLabelOverride = "1m·5m·15m·1h",
            )
                .onSuccess { sigId ->
                    lastAutoDispatchedKey = sigId
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        lastAutoSignalKey = sigId,
                        statusBannerMessage = "4-TF ${aligned.name} signal $sigId queued for MT4/MT5 EA execution.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        isSubmitting = false,
                        statusBannerMessage = err.localizedMessage ?: "Could not publish signal",
                        statusIsError = true,
                    )
                }
        }
    }

    fun emergencyCloseAll(accountId: String) {
        viewModelScope.launch {
            repository.sendEmergencyCloseAll(accountId)
                .onSuccess {
                    localState.value = localState.value.copy(
                        statusBannerMessage = "EMERGENCY CLOSE-ALL sent to EA and Auto Trading paused.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        statusBannerMessage = err.localizedMessage ?: "Failed to queue Close-All",
                        statusIsError = true,
                    )
                }
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccount(accountId)
                .onSuccess {
                    localState.value = localState.value.copy(
                        selectedAccountId = null,
                        statusBannerMessage = "Trading account removed.",
                        statusIsError = false,
                    )
                }
                .onFailure { err ->
                    localState.value = localState.value.copy(
                        statusBannerMessage = err.localizedMessage ?: "Failed to remove account",
                        statusIsError = true,
                    )
                }
        }
    }

    fun dismissCredentialsDialog() {
        localState.value = localState.value.copy(newlyCreatedCredentials = null)
    }

    fun clearBanner() {
        localState.value = localState.value.copy(statusBannerMessage = null)
    }

    private companion object {
        const val TAG = "AutoTradeVM"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
