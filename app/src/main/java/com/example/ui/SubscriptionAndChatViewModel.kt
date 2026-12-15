package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AutoTradeRepository
import com.example.data.repository.SubscriptionAndChatRepository
import com.example.domain.model.AdminConfig
import com.example.domain.model.NowPaymentCoin
import com.example.domain.model.NowPaymentOrder
import com.example.domain.model.PaymentDiagnosticsResult
import com.example.domain.model.SubscriptionPackage
import com.example.domain.model.SupportChatMessage
import com.example.domain.model.SupportChatThread
import com.example.domain.model.UserSubscription
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AdminSubFilter(val label: String) {
    ALL("All"),
    TRIAL("Trial"),
    ACTIVE("Active"),
    EXPIRED("Expired"),
    SUSPENDED("Blocked"),
}

private sealed interface SubscriptionLoadState {
    data object Loading : SubscriptionLoadState
    data class Loaded(val sub: UserSubscription?) : SubscriptionLoadState
}

data class SubscriptionChatUiState(
    val userId: String = "",
    val userEmail: String = "",
    val userDisplayName: String = "",
    val isSignedIn: Boolean = false,
    val isAdmin: Boolean = false,
    val isAdminCheckComplete: Boolean = false,
    val isSubscriptionLoaded: Boolean = false,
    val isNowPaymentsKeyConfigured: Boolean = false,
    val mySubscription: UserSubscription? = null,
    val myChatThread: SupportChatThread? = null,
    val myMessages: List<SupportChatMessage> = emptyList(),
    val myNowPayments: List<NowPaymentOrder> = emptyList(),
    val allSubscriptions: List<UserSubscription> = emptyList(),
    val allChatThreads: List<SupportChatThread> = emptyList(),
    val allNowPayments: List<NowPaymentOrder> = emptyList(),
    val selectedAdminThreadId: String? = null,
    val selectedAdminMessages: List<SupportChatMessage> = emptyList(),
    val paymentDiagnostics: PaymentDiagnosticsResult? = null,
    val isTestingPayment: Boolean = false,
    val isSubmitting: Boolean = false,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
) {
    val needsProfileRegistration: Boolean
        get() = isSignedIn && isAdminCheckComplete && isSubscriptionLoaded && !isAdmin && mySubscription == null

    val hasActiveAccess: Boolean
        get() = isSignedIn && (isAdmin || (mySubscription?.hasActiveAccess(nowMillis) == true))

    val unreadUserChatCount: Int
        get() = if (isAdmin) {
            allChatThreads.sumOf { it.unreadByAdmin }
        } else {
            myChatThread?.unreadByUser ?: 0
        }

    val selectedAdminThread: SupportChatThread?
        get() = allChatThreads.firstOrNull { it.userId == selectedAdminThreadId }

    val selectedAdminSubscription: UserSubscription?
        get() = allSubscriptions.firstOrNull { it.userId == selectedAdminThreadId }
}

private data class LocalSubChatControl(
    val isAdmin: Boolean = false,
    val isAdminCheckComplete: Boolean = false,
    val selectedAdminThreadId: String? = null,
    val paymentDiagnostics: PaymentDiagnosticsResult? = null,
    val isTestingPayment: Boolean = false,
    val isSubmitting: Boolean = false,
    val feedbackMessage: String? = null,
    val feedbackIsError: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionAndChatViewModel(
    private val repository: SubscriptionAndChatRepository,
    private val userId: String,
    private val userEmail: String,
    private val userDisplayName: String,
    private val emailVerified: Boolean,
) : ViewModel() {

    private val isSignedIn: Boolean = userId.isNotBlank() && userId != AutoTradeRepository.LOCAL_WORKSPACE_ID

    private val localControl = MutableStateFlow(
        LocalSubChatControl(
            isAdmin = isSignedIn && emailVerified && userEmail.equals(AdminConfig.ADMIN_EMAIL, ignoreCase = true),
            isAdminCheckComplete = !isSignedIn || (emailVerified && userEmail.equals(AdminConfig.ADMIN_EMAIL, ignoreCase = true)),
        )
    )

    private val mySubStream: StateFlow<SubscriptionLoadState> = repository.observeMySubscription(userId)
        .map<UserSubscription?, SubscriptionLoadState> { SubscriptionLoadState.Loaded(it) }
        .catch { err -> handleStreamError("subscription", err); emit(SubscriptionLoadState.Loaded(null)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SubscriptionLoadState.Loading)

    private val myThreadStream = repository.observeMyChatThread(userId)
        .catch { err -> handleStreamError("chatThread", err); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val myMessagesStream = repository.observeChatMessages(userId)
        .catch { err -> handleStreamError("messages", err); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val myNowPaymentsStream = repository.observeMyNowPayments(userId)
        .catch { err -> handleStreamError("myNowPayments", err); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val allSubsStream = localControl
        .flatMapLatest { ctrl ->
            if (ctrl.isAdmin) {
                repository.observeAllSubscriptions()
                    .catch { err -> handleStreamError("allSubscriptions", err); emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val allThreadsStream = localControl
        .flatMapLatest { ctrl ->
            if (ctrl.isAdmin) {
                repository.observeAllChatThreads()
                    .catch { err -> handleStreamError("allThreads", err); emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val allNowPaymentsStream = localControl
        .flatMapLatest { ctrl ->
            if (ctrl.isAdmin) {
                repository.observeAllNowPayments()
                    .catch { err -> handleStreamError("allNowPayments", err); emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val adminSelectedMessagesStream = localControl
        .flatMapLatest { ctrl ->
            val targetId = ctrl.selectedAdminThreadId
            if (ctrl.isAdmin && !targetId.isNullOrBlank()) {
                repository.observeChatMessages(targetId)
                    .catch { err -> handleStreamError("adminMessages", err); emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val userStreams = combine(
        mySubStream,
        myThreadStream,
        myMessagesStream,
        myNowPaymentsStream,
    ) { sub, thread, msgs, payments ->
        UserStreamsBundle(sub, thread, msgs, payments)
    }

    private val adminStreams = combine(
        allSubsStream,
        allThreadsStream,
        allNowPaymentsStream,
        adminSelectedMessagesStream,
    ) { subs, threads, payments, selMsgs ->
        AdminStreamsBundle(subs, threads, payments, selMsgs)
    }

    val uiState: StateFlow<SubscriptionChatUiState> = combine(
        localControl,
        userStreams,
        adminStreams,
    ) { ctrl, userB, adminB ->
        val loadedSub = (userB.subState as? SubscriptionLoadState.Loaded)?.sub
        SubscriptionChatUiState(
            userId = userId,
            userEmail = userEmail,
            userDisplayName = userDisplayName,
            isSignedIn = isSignedIn,
            isAdmin = ctrl.isAdmin,
            isAdminCheckComplete = ctrl.isAdminCheckComplete,
            isSubscriptionLoaded = userB.subState is SubscriptionLoadState.Loaded,
            isNowPaymentsKeyConfigured = repository.hasConfiguredNowPaymentsKey(),
            mySubscription = loadedSub,
            myChatThread = userB.thread,
            myMessages = userB.messages,
            myNowPayments = userB.payments,
            allSubscriptions = adminB.subs,
            allChatThreads = adminB.threads,
            allNowPayments = adminB.payments,
            selectedAdminThreadId = ctrl.selectedAdminThreadId,
            selectedAdminMessages = adminB.selectedMessages,
            paymentDiagnostics = ctrl.paymentDiagnostics,
            isTestingPayment = ctrl.isTestingPayment,
            isSubmitting = ctrl.isSubmitting,
            feedbackMessage = ctrl.feedbackMessage,
            feedbackIsError = ctrl.feedbackIsError,
            nowMillis = ctrl.nowMillis,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SubscriptionChatUiState(
            userId = userId,
            userEmail = userEmail,
            userDisplayName = userDisplayName,
            isSignedIn = isSignedIn,
            isAdmin = localControl.value.isAdmin,
            isAdminCheckComplete = localControl.value.isAdminCheckComplete,
            isSubscriptionLoaded = !isSignedIn,
            isNowPaymentsKeyConfigured = repository.hasConfiguredNowPaymentsKey(),
        ),
    )

    init {
        if (isSignedIn) {
            viewModelScope.launch {
                val adminConfirmed = repository.checkIsAdmin(userId, userEmail, emailVerified)
                localControl.value = localControl.value.copy(
                    isAdmin = adminConfirmed,
                    isAdminCheckComplete = true,
                )
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                localControl.value = localControl.value.copy(nowMillis = System.currentTimeMillis())
            }
        }
    }

    fun completeRegistration(
        displayName: String,
        phoneNumber: String,
        preferredPair: String,
        termsAccepted: Boolean,
    ) {
        if (!isSignedIn) {
            setFeedback("Please sign in with Google first.", isError = true)
            return
        }
        if (displayName.trim().isEmpty()) {
            setFeedback("Please enter your full name or trader name to register.", isError = true)
            return
        }
        if (!termsAccepted) {
            setFeedback("Please accept the Sniper Entry service terms to continue.", isError = true)
            return
        }
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.registerUserProfileAndStartTrial(
                uid = userId,
                email = userEmail,
                displayName = displayName,
                phoneNumber = phoneNumber,
                preferredPair = preferredPair,
                termsAccepted = termsAccepted,
            ).onSuccess {
                setFeedback("Registration complete! Your 7-day free trial is now active.", isError = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to complete registration", isError = true)
            }
        }
    }

    fun runPaymentDiagnostics(coin: NowPaymentCoin) {
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isTestingPayment = true, feedbackMessage = null)
            repository.testNowPaymentsIntegration(coin)
                .onSuccess { diag ->
                    localControl.value = localControl.value.copy(
                        isTestingPayment = false,
                        paymentDiagnostics = diag,
                        feedbackMessage = diag.summary,
                        feedbackIsError = !diag.apiReachable || !diag.apiKeyAccepted || !diag.webhookReachable,
                    )
                }
                .onFailure { err ->
                    localControl.value = localControl.value.copy(
                        isTestingPayment = false,
                        feedbackMessage = err.localizedMessage ?: "Payment diagnostic failed",
                        feedbackIsError = true,
                    )
                }
        }
    }

    fun sendUserMessage(text: String) {
        if (!isSignedIn) {
            setFeedback("Sign in with Google first to message Live Support.", isError = true)
            return
        }
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.sendMessage(
                threadId = userId,
                targetUserEmail = userEmail,
                targetUserName = userDisplayName,
                text = text,
                asAdmin = false,
                senderUid = userId,
                senderName = userDisplayName.ifBlank { userEmail.substringBefore("@").ifEmpty { "Trader" } },
            ).onSuccess {
                localControl.value = localControl.value.copy(isSubmitting = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to send message", isError = true)
            }
        }
    }

    fun markMyChatRead() {
        if (!isSignedIn) return
        viewModelScope.launch {
            repository.markThreadRead(userId, asAdmin = false)
        }
    }

    fun selectAdminChatUser(targetUid: String?) {
        localControl.value = localControl.value.copy(selectedAdminThreadId = targetUid)
        if (!targetUid.isNullOrBlank()) {
            viewModelScope.launch {
                repository.markThreadRead(targetUid, asAdmin = true)
            }
        }
    }

    fun sendAdminMessage(targetUid: String, targetEmail: String, targetName: String, text: String) {
        if (!localControl.value.isAdmin) return
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.sendMessage(
                threadId = targetUid,
                targetUserEmail = targetEmail,
                targetUserName = targetName,
                text = text,
                asAdmin = true,
                senderUid = userId,
                senderName = "Admin",
            ).onSuccess {
                localControl.value = localControl.value.copy(isSubmitting = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to send admin reply", isError = true)
            }
        }
    }

    fun adminAdjustDays(targetUser: UserSubscription, deltaDays: Int, reasonNote: String? = null) {
        if (!localControl.value.isAdmin) return
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.adjustSubscriptionDays(
                targetUser = targetUser,
                deltaDays = deltaDays,
                adminUid = userId,
                adminEmail = userEmail,
                reasonNote = reasonNote,
            ).onSuccess {
                val label = if (deltaDays > 0) "Added +$deltaDays day(s)" else "Reduced ${-deltaDays} day(s)"
                setFeedback("$label for ${targetUser.email.ifEmpty { targetUser.userId }}.", isError = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to adjust subscription days", isError = true)
            }
        }
    }

    fun adminSetUserBlocked(targetUser: UserSubscription, blocked: Boolean, reasonNote: String? = null) {
        if (!localControl.value.isAdmin) return
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.setUserBlocked(
                targetUser = targetUser,
                blocked = blocked,
                adminUid = userId,
                adminEmail = userEmail,
                reasonNote = reasonNote,
            ).onSuccess {
                val msg = if (blocked) "User access suspended." else "User access restored."
                setFeedback(msg, isError = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to update user status", isError = true)
            }
        }
    }

    fun adminSetChatLocked(threadId: String, targetEmail: String, targetName: String, locked: Boolean) {
        if (!localControl.value.isAdmin) return
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.setChatLocked(
                threadId = threadId,
                targetUserEmail = targetEmail,
                targetUserName = targetName,
                locked = locked,
                adminUid = userId,
            ).onSuccess {
                setFeedback(if (locked) "Chat locked." else "Chat unlocked.", isError = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to update chat lock", isError = true)
            }
        }
    }

    fun createNowPaymentOrder(pkg: SubscriptionPackage, coin: NowPaymentCoin) {
        if (!isSignedIn) {
            setFeedback("Sign in with Google to generate a NOWPayments crypto invoice.", isError = true)
            return
        }
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.createNowPaymentOrder(userId, userEmail, pkg, coin)
                .onSuccess { order ->
                    setFeedback(
                        "NOWPayments invoice #${order.nowPaymentId} created. Send ${order.payAmount} ${order.payCurrency.uppercase()} to complete.",
                        isError = false,
                    )
                }
                .onFailure { err ->
                    setFeedback(err.localizedMessage ?: "NOWPayments request failed", isError = true)
                }
        }
    }

    fun refreshNowPaymentStatus(order: NowPaymentOrder) {
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.refreshNowPaymentStatus(order)
                .onSuccess { status ->
                    setFeedback("NOWPayments #${order.nowPaymentId} status: ${status.uppercase()}", isError = false)
                }
                .onFailure { err ->
                    setFeedback(err.localizedMessage ?: "Failed to refresh NOWPayments status", isError = true)
                }
        }
    }

    fun notifyAdminAboutPayment(order: NowPaymentOrder) {
        sendUserMessage(
            "Hello Admin, I created NOWPayments order #${order.nowPaymentId} for ${order.packageName} " +
                "(${order.payAmount} ${order.payCurrency.uppercase()}, status: ${order.paymentStatus}). Please verify and activate."
        )
    }

    fun adminVerifyAndCreditNowPayment(order: NowPaymentOrder, targetUser: UserSubscription?) {
        if (!localControl.value.isAdmin) return
        viewModelScope.launch {
            localControl.value = localControl.value.copy(isSubmitting = true, feedbackMessage = null)
            repository.adminVerifyAndCreditNowPayment(
                order = order,
                targetUser = targetUser,
                adminUid = userId,
                adminEmail = userEmail,
            ).onSuccess {
                setFeedback("Approved NOWPayments #${order.nowPaymentId} (+${order.packageDays} days credited).", isError = false)
            }.onFailure { err ->
                setFeedback(err.localizedMessage ?: "Failed to credit payment", isError = true)
            }
        }
    }

    fun clearFeedback() {
        localControl.value = localControl.value.copy(feedbackMessage = null)
    }

    private fun setFeedback(message: String, isError: Boolean) {
        localControl.value = localControl.value.copy(
            isSubmitting = false,
            feedbackMessage = message,
            feedbackIsError = isError,
        )
    }

    private fun handleStreamError(label: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error ($label)", firestoreError ?: error)
    }

    private data class UserStreamsBundle(
        val subState: SubscriptionLoadState,
        val thread: SupportChatThread?,
        val messages: List<SupportChatMessage>,
        val payments: List<NowPaymentOrder>,
    )

    private data class AdminStreamsBundle(
        val subs: List<UserSubscription>,
        val threads: List<SupportChatThread>,
        val payments: List<NowPaymentOrder>,
        val selectedMessages: List<SupportChatMessage>,
    )

    private companion object {
        const val TAG = "SubChatVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
