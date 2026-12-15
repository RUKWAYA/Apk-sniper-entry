package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.NowPaymentsApiService
import com.example.data.remote.NowPaymentsCreateRequestDto
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.model.AdminConfig
import com.example.domain.model.NowPaymentCoin
import com.example.domain.model.NowPaymentOrder
import com.example.domain.model.PaymentDiagnosticsResult
import com.example.domain.model.SubscriptionPackage
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportChatMessage
import com.example.domain.model.SupportChatThread
import com.example.domain.model.UserSubscription
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class SubscriptionAndChatRepository(
    private val db: FirebaseFirestore,
    private val nowPaymentsApi: NowPaymentsApiService,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        nowPaymentsApi = NowPaymentsApiService.create(),
    )

    fun hasConfiguredNowPaymentsKey(): Boolean {
        val key = BuildConfig.NOWPAYMENTS_API_KEY.trim()
        return key.isNotEmpty() && key != DEFAULT_KEY_PLACEHOLDER
    }

    suspend fun checkIsAdmin(
        uid: String,
        email: String?,
        emailVerified: Boolean,
    ): Boolean {
        if (emailVerified && email.equals(AdminConfig.ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            val snap = db.collection(COL_ADMINS).document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun registerUserProfileAndStartTrial(
        uid: String,
        email: String,
        displayName: String,
        phoneNumber: String?,
        preferredPair: String?,
        termsAccepted: Boolean,
    ): Result<UserSubscription> {
        val docRef = db.collection(COL_SUBSCRIPTIONS).document(uid)
        val path = docRef.path
        return try {
            require(uid.isNotBlank()) { "Google account sign-in is required." }
            require(termsAccepted) { "Please accept the Sniper Entry service terms to register." }

            val existingSnap = docRef.get().await()
            val cleanEmail = email.trim().take(120)
            val cleanName = displayName.trim().ifEmpty {
                cleanEmail.substringBefore("@").ifEmpty { "Trader" }
            }.take(80)
            val cleanPhone = phoneNumber?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val cleanPair = preferredPair?.trim()?.takeIf { it.isNotEmpty() }?.take(24)

            if (!existingSnap.exists()) {
                val nowMillis = System.currentTimeMillis()
                val expiresAtMillis = nowMillis + AdminConfig.TRIAL_DURATION_MILLIS
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "planName" to "7-Day Free Trial",
                    "status" to SubscriptionStatus.TRIAL.name,
                    "trialDaysGranted" to AdminConfig.TRIAL_DURATION_DAYS,
                    "trialStartedAtMillis" to nowMillis,
                    "expiresAtMillis" to expiresAtMillis,
                    "blockedByAdmin" to false,
                    "phoneNumber" to cleanPhone,
                    "preferredPair" to cleanPair,
                    "termsAccepted" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
                val created = docRef.get().await()
                    .toObject(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserSubscription(
                        id = uid,
                        userId = uid,
                        email = cleanEmail,
                        displayName = cleanName,
                        trialStartedAtMillis = nowMillis,
                        expiresAtMillis = expiresAtMillis,
                        phoneNumber = cleanPhone,
                        preferredPair = cleanPair,
                        termsAccepted = true,
                    )
                return Result.success(created)
            }

            val existing = existingSnap.toObject(
                UserSubscription::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return Result.failure(IllegalStateException("Subscription record unreadable"))

            val profileUpdates = buildMap<String, Any> {
                if (existing.email != cleanEmail) put("email", cleanEmail)
                if (existing.displayName != cleanName) put("displayName", cleanName)
                if (cleanPhone != null && existing.phoneNumber != cleanPhone) put("phoneNumber", cleanPhone)
                if (cleanPair != null && existing.preferredPair != cleanPair) put("preferredPair", cleanPair)
                if (isNotEmpty()) put("updatedAt", FieldValue.serverTimestamp())
            }
            if (profileUpdates.isNotEmpty()) {
                docRef.update(profileUpdates).await()
            }
            Result.success(existing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    fun observeMySubscription(uid: String): Flow<UserSubscription?> {
        if (uid.isBlank() || uid == AutoTradeRepository.LOCAL_WORKSPACE_ID) {
            return flowOf(null)
        }
        val path = "$COL_SUBSCRIPTIONS/$uid"
        return flow {
            emitAll(
                db.collection(COL_SUBSCRIPTIONS).document(uid)
                    .snapshots()
                    .map { snap ->
                        if (!snap.exists()) null
                        else snap.toObject(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.GET, path) }
            )
        }
    }

    fun observeAllSubscriptions(): Flow<List<UserSubscription>> {
        return flow {
            emitAll(
                db.collection(COL_SUBSCRIPTIONS)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.trialStartedAtMillis }
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, COL_SUBSCRIPTIONS) }
            )
        }
    }

    fun observeMyChatThread(uid: String): Flow<SupportChatThread?> {
        if (uid.isBlank() || uid == AutoTradeRepository.LOCAL_WORKSPACE_ID) return flowOf(null)
        val path = "$COL_CHAT_THREADS/$uid"
        return flow {
            emitAll(
                db.collection(COL_CHAT_THREADS).document(uid)
                    .snapshots()
                    .map { snap ->
                        if (!snap.exists()) null
                        else snap.toObject(SupportChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.GET, path) }
            )
        }
    }

    fun observeAllChatThreads(): Flow<List<SupportChatThread>> {
        return flow {
            emitAll(
                db.collection(COL_CHAT_THREADS)
                    .orderBy("lastMessageAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SupportChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, COL_CHAT_THREADS) }
            )
        }
    }

    fun observeChatMessages(threadId: String): Flow<List<SupportChatMessage>> {
        if (threadId.isBlank() || threadId == AutoTradeRepository.LOCAL_WORKSPACE_ID) return flowOf(emptyList())
        val path = "$COL_CHAT_THREADS/$threadId/$COL_MESSAGES"
        return flow {
            emitAll(
                db.collection(COL_CHAT_THREADS).document(threadId).collection(COL_MESSAGES)
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .limitToLast(100)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SupportChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path) }
            )
        }
    }

    fun observeMyNowPayments(uid: String): Flow<List<NowPaymentOrder>> {
        if (uid.isBlank() || uid == AutoTradeRepository.LOCAL_WORKSPACE_ID) return flowOf(emptyList())
        return flow {
            emitAll(
                db.collection(COL_NOW_PAYMENTS)
                    .whereEqualTo("userId", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(NowPaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, COL_NOW_PAYMENTS) }
            )
        }
    }

    fun observeAllNowPayments(): Flow<List<NowPaymentOrder>> {
        return flow {
            emitAll(
                db.collection(COL_NOW_PAYMENTS)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(NowPaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, COL_NOW_PAYMENTS) }
            )
        }
    }

    suspend fun sendMessage(
        threadId: String,
        targetUserEmail: String,
        targetUserName: String,
        text: String,
        asAdmin: Boolean,
        senderUid: String,
        senderName: String,
        systemControlTag: String? = null,
    ): Result<Unit> {
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty"))

        val threadRef = db.collection(COL_CHAT_THREADS).document(threadId)
        val msgId = "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val msgRef = threadRef.collection(COL_MESSAGES).document(msgId)
        val path = msgRef.path

        return try {
            val threadSnap = threadRef.get().await()
            val role = when {
                asAdmin && systemControlTag != null -> "SYSTEM"
                asAdmin -> "ADMIN"
                else -> "USER"
            }
            val cleanTargetEmail = targetUserEmail.trim().take(120)
            val cleanTargetName = targetUserName.trim().ifEmpty {
                cleanTargetEmail.substringBefore("@").ifEmpty { "Trader" }
            }.take(80)
            val cleanSenderName = senderName.trim().ifEmpty {
                if (asAdmin) "Admin" else "Trader"
            }.take(80)

            db.runBatch { batch ->
                if (!threadSnap.exists()) {
                    val threadPayload = mapOf<String, Any?>(
                        "userId" to threadId,
                        "userEmail" to cleanTargetEmail,
                        "userName" to cleanTargetName,
                        "lastMessageText" to cleanText.take(500),
                        "lastSenderRole" to role,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadByAdmin" to if (asAdmin) 0 else 1,
                        "unreadByUser" to if (asAdmin) 1 else 0,
                        "chatLocked" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    batch.set(threadRef, threadPayload)
                } else {
                    val existing = threadSnap.toObject(SupportChatThread::class.java)
                    val updates = mutableMapOf<String, Any>(
                        "lastMessageText" to cleanText.take(500),
                        "lastSenderRole" to role,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (asAdmin) {
                        updates["unreadByUser"] = ((existing?.unreadByUser ?: 0) + 1).coerceAtMost(999)
                        updates["unreadByAdmin"] = 0
                    } else {
                        updates["unreadByAdmin"] = ((existing?.unreadByAdmin ?: 0) + 1).coerceAtMost(999)
                        if (cleanTargetEmail.isNotEmpty()) updates["userEmail"] = cleanTargetEmail
                        if (cleanTargetName.isNotEmpty()) updates["userName"] = cleanTargetName
                    }
                    batch.update(threadRef, updates)
                }

                val msgPayload = mapOf<String, Any?>(
                    "threadId" to threadId,
                    "senderId" to senderUid,
                    "senderName" to cleanSenderName,
                    "senderRole" to role,
                    "text" to cleanText,
                    "systemControlTag" to systemControlTag?.trim()?.take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                batch.set(msgRef, msgPayload)
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun markThreadRead(threadId: String, asAdmin: Boolean): Result<Unit> {
        val threadRef = db.collection(COL_CHAT_THREADS).document(threadId)
        return try {
            val snap = threadRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val field = if (asAdmin) "unreadByAdmin" else "unreadByUser"
            threadRef.update(
                mapOf(
                    field to 0,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, threadRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun adjustSubscriptionDays(
        targetUser: UserSubscription,
        deltaDays: Int,
        adminUid: String,
        adminEmail: String,
        reasonNote: String? = null,
    ): Result<Unit> {
        if (deltaDays == 0) return Result.success(Unit)
        val subRef = db.collection(COL_SUBSCRIPTIONS).document(targetUser.userId)
        val nowMillis = System.currentTimeMillis()
        val newExpiresAtMillis = UserSubscription.computeAdjustedExpiry(
            currentExpiresAtMillis = targetUser.expiresAtMillis,
            deltaDays = deltaDays,
            nowMillis = nowMillis,
        )
        val newStatus = when {
            targetUser.blockedByAdmin && deltaDays < 0 -> SubscriptionStatus.SUSPENDED.name
            newExpiresAtMillis <= nowMillis -> SubscriptionStatus.EXPIRED.name
            else -> SubscriptionStatus.ACTIVE.name
        }
        val newPlanName = when {
            deltaDays > 0 && newExpiresAtMillis - nowMillis >= 300L * AdminConfig.DAY_MILLIS -> "VIP Annual Access"
            deltaDays > 0 && newExpiresAtMillis - nowMillis >= 25L * AdminConfig.DAY_MILLIS -> "Pro Subscription"
            deltaDays > 0 -> "Admin Extended (+${deltaDays}d)"
            else -> targetUser.planName.ifBlank { "Subscription Adjusted" }
        }.take(60)

        val cleanNote = reasonNote?.trim()?.take(240)?.ifEmpty { null }
            ?: if (deltaDays > 0) "Admin added +$deltaDays day(s)." else "Admin reduced ${-deltaDays} day(s)."

        return try {
            val updates = mapOf<String, Any?>(
                "planName" to newPlanName,
                "status" to newStatus,
                "expiresAtMillis" to newExpiresAtMillis,
                "blockedByAdmin" to if (deltaDays > 0) false else targetUser.blockedByAdmin,
                "adminNote" to cleanNote,
                "lastUpdatedByAdminEmail" to adminEmail.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            subRef.update(updates).await()

            val tag = if (deltaDays > 0) "+$deltaDays DAYS" else "$deltaDays DAYS"
            sendMessage(
                threadId = targetUser.userId,
                targetUserEmail = targetUser.email,
                targetUserName = targetUser.displayName,
                text = cleanNote,
                asAdmin = true,
                senderUid = adminUid,
                senderName = "Admin",
                systemControlTag = tag,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun setUserBlocked(
        targetUser: UserSubscription,
        blocked: Boolean,
        adminUid: String,
        adminEmail: String,
        reasonNote: String? = null,
    ): Result<Unit> {
        val subRef = db.collection(COL_SUBSCRIPTIONS).document(targetUser.userId)
        val nowMillis = System.currentTimeMillis()
        val newStatus = when {
            blocked -> SubscriptionStatus.SUSPENDED.name
            targetUser.expiresAtMillis > nowMillis -> SubscriptionStatus.ACTIVE.name
            else -> SubscriptionStatus.EXPIRED.name
        }
        val cleanNote = reasonNote?.trim()?.take(240)?.ifEmpty { null }
            ?: if (blocked) "Access suspended by Admin." else "Access restored by Admin."

        return try {
            subRef.update(
                mapOf(
                    "blockedByAdmin" to blocked,
                    "status" to newStatus,
                    "adminNote" to cleanNote,
                    "lastUpdatedByAdminEmail" to adminEmail.take(120),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            sendMessage(
                threadId = targetUser.userId,
                targetUserEmail = targetUser.email,
                targetUserName = targetUser.displayName,
                text = cleanNote,
                asAdmin = true,
                senderUid = adminUid,
                senderName = "Admin",
                systemControlTag = if (blocked) "SUSPENDED" else "RESTORED",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, subRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun setChatLocked(
        threadId: String,
        targetUserEmail: String,
        targetUserName: String,
        locked: Boolean,
        adminUid: String,
    ): Result<Unit> {
        val threadRef = db.collection(COL_CHAT_THREADS).document(threadId)
        return try {
            val snap = threadRef.get().await()
            if (snap.exists()) {
                threadRef.update(
                    mapOf(
                        "chatLocked" to locked,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                sendMessage(
                    threadId = threadId,
                    targetUserEmail = targetUserEmail,
                    targetUserName = targetUserName,
                    text = if (locked) "Support chat locked by Admin." else "Support chat unlocked by Admin.",
                    asAdmin = true,
                    senderUid = adminUid,
                    senderName = "Admin",
                    systemControlTag = if (locked) "CHAT LOCKED" else "CHAT UNLOCKED",
                )
                if (locked) {
                    threadRef.update(mapOf("chatLocked" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, threadRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun createNowPaymentOrder(
        uid: String,
        email: String,
        pkg: SubscriptionPackage,
        coin: NowPaymentCoin,
    ): Result<NowPaymentOrder> {
        val apiKey = BuildConfig.NOWPAYMENTS_API_KEY.trim()
        if (!hasConfiguredNowPaymentsKey()) {
            return Result.failure(
                IllegalStateException(
                    "NOWPayments API key is not configured yet. Add NOWPAYMENTS_API_KEY in AI Studio Secrets, or request activation in Live Support Chat."
                )
            )
        }

        val orderId = "np_${uid.take(8)}_${System.currentTimeMillis()}"
        return try {
            val response = nowPaymentsApi.createPayment(
                apiKey = apiKey,
                request = NowPaymentsCreateRequestDto(
                    priceAmount = pkg.priceUsd,
                    priceCurrency = "usd",
                    payCurrency = coin.code,
                    orderId = orderId,
                    orderDescription = "Sniper Entry ${pkg.title} ($email)",
                    ipnCallbackUrl = AdminConfig.NOWPAYMENTS_IPN_URL,
                ),
            )
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string()?.take(240).orEmpty()
                return Result.failure(
                    IllegalStateException("NOWPayments error (${response.code()}): ${errBody.ifEmpty { response.message() }}")
                )
            }
            val dto = response.body()
                ?: return Result.failure(IllegalStateException("Empty response from NOWPayments"))

            val paymentId = dto.normalizedPaymentId()
                ?: return Result.failure(IllegalStateException("NOWPayments did not return a payment_id"))
            val payAddress = dto.payAddress?.trim()?.takeIf { it.isNotEmpty() }
                ?: return Result.failure(IllegalStateException("NOWPayments did not return a deposit address"))
            val payAmount = dto.payAmount ?: pkg.priceUsd
            val status = (dto.paymentStatus ?: "waiting").lowercase(Locale.US)
                .takeIf { it in ALLOWED_PAYMENT_STATUSES } ?: "waiting"

            val docId = "np_$paymentId"
            val docRef = db.collection(COL_NOW_PAYMENTS).document(docId)
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "userEmail" to email.trim().take(120),
                "packageId" to pkg.id,
                "packageName" to pkg.title.take(60),
                "packageDays" to pkg.durationDays,
                "priceUsd" to pkg.priceUsd,
                "payCurrency" to (dto.payCurrency ?: coin.code).lowercase(Locale.US).take(20),
                "payAmount" to payAmount,
                "payAddress" to payAddress.take(200),
                "invoiceUrl" to "https://nowpayments.io/payment/?iid=$paymentId",
                "orderId" to (dto.orderId ?: orderId).take(128),
                "nowPaymentId" to paymentId.take(64),
                "paymentStatus" to status,
                "creditedByAdmin" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()

            val saved = docRef.get().await()
                .toObject(NowPaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: NowPaymentOrder(
                    id = docId,
                    userId = uid,
                    userEmail = email,
                    packageId = pkg.id,
                    packageName = pkg.title,
                    packageDays = pkg.durationDays,
                    priceUsd = pkg.priceUsd,
                    payCurrency = coin.code,
                    payAmount = payAmount,
                    payAddress = payAddress,
                    orderId = orderId,
                    nowPaymentId = paymentId,
                    paymentStatus = status,
                    creditedByAdmin = false,
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "NOWPayments creation failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to create NOWPayments order", e))
        }
    }

    suspend fun refreshNowPaymentStatus(order: NowPaymentOrder): Result<String> {
        val apiKey = BuildConfig.NOWPAYMENTS_API_KEY.trim()
        if (!hasConfiguredNowPaymentsKey()) {
            return Result.failure(
                IllegalStateException("NOWPayments API key not configured. Ask Admin in Live Support Chat to verify payment #${order.nowPaymentId}.")
            )
        }
        val docRef = db.collection(COL_NOW_PAYMENTS).document(order.id)
        return try {
            val response = nowPaymentsApi.getPaymentStatus(apiKey, order.nowPaymentId)
            if (!response.isSuccessful) {
                return Result.failure(IllegalStateException("NOWPayments check failed (${response.code()})"))
            }
            val rawStatus = (response.body()?.paymentStatus ?: order.paymentStatus).lowercase(Locale.US)
            val status = rawStatus.takeIf { it in ALLOWED_PAYMENT_STATUSES } ?: order.paymentStatus
            docRef.update(
                mapOf(
                    "paymentStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun adminVerifyAndCreditNowPayment(
        order: NowPaymentOrder,
        targetUser: UserSubscription?,
        adminUid: String,
        adminEmail: String,
    ): Result<Unit> {
        if (order.creditedByAdmin) {
            return Result.failure(IllegalStateException("Payment #${order.nowPaymentId} was already credited."))
        }
        val payRef = db.collection(COL_NOW_PAYMENTS).document(order.id)
        val latestStatus = if (hasConfiguredNowPaymentsKey()) {
            refreshNowPaymentStatus(order).getOrDefault(order.paymentStatus)
        } else {
            order.paymentStatus
        }

        return try {
            payRef.update(
                mapOf(
                    "paymentStatus" to latestStatus,
                    "creditedByAdmin" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val subSnap = if (targetUser != null) null else db.collection(COL_SUBSCRIPTIONS).document(order.userId).get().await()
            val resolvedSub = targetUser ?: subSnap?.toObject(
                UserSubscription::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )

            if (resolvedSub != null) {
                adjustSubscriptionDays(
                    targetUser = resolvedSub,
                    deltaDays = order.packageDays,
                    adminUid = adminUid,
                    adminEmail = adminEmail,
                    reasonNote = "NOWPayments #${order.nowPaymentId} (${order.packageName}) approved: +${order.packageDays} days added.",
                )
            } else {
                val nowMillis = System.currentTimeMillis()
                db.collection(COL_SUBSCRIPTIONS).document(order.userId).set(
                    mapOf(
                        "userId" to order.userId,
                        "email" to order.userEmail.take(120),
                        "displayName" to order.userEmail.substringBefore("@").ifEmpty { "Trader" }.take(80),
                        "planName" to order.packageName.take(60),
                        "status" to SubscriptionStatus.ACTIVE.name,
                        "trialDaysGranted" to AdminConfig.TRIAL_DURATION_DAYS,
                        "trialStartedAtMillis" to nowMillis,
                        "expiresAtMillis" to (nowMillis + order.packageDays.toLong() * AdminConfig.DAY_MILLIS),
                        "blockedByAdmin" to false,
                        "adminNote" to "NOWPayments #${order.nowPaymentId} approved",
                        "lastUpdatedByAdminEmail" to adminEmail.take(120),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.UPDATE, payRef.path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun testNowPaymentsIntegration(coin: NowPaymentCoin): Result<PaymentDiagnosticsResult> {
        return try {
            val statusResponse = runCatching { nowPaymentsApi.getApiStatus() }.getOrNull()
            val apiReachable = statusResponse?.isSuccessful == true

            val keyConfigured = hasConfiguredNowPaymentsKey()
            var apiKeyAccepted = false
            var minFiatUsd: Double? = null
            var apiKeyError: String? = null

            if (keyConfigured) {
                val minResp = runCatching {
                    nowPaymentsApi.getMinAmount(
                        apiKey = BuildConfig.NOWPAYMENTS_API_KEY.trim(),
                        currencyFrom = "usd",
                        currencyTo = coin.code,
                    )
                }.getOrElse { err ->
                    apiKeyError = err.localizedMessage
                    null
                }
                if (minResp != null) {
                    apiKeyAccepted = minResp.isSuccessful
                    if (minResp.isSuccessful) {
                        minFiatUsd = minResp.body()?.fiatEquivalent
                    } else {
                        apiKeyError = "HTTP ${minResp.code()}"
                    }
                }
            }

            val webhookCode = withContext(Dispatchers.IO) {
                runCatching {
                    val client = OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(10, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder()
                        .url(AdminConfig.NOWPAYMENTS_IPN_URL)
                        .post("{}".toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { it.code }
                }.getOrNull()
            }
            // Deployed function returns 403 (missing HMAC sig) or 500 (missing secret); 404 means not yet deployed
            val webhookReachable = webhookCode == 403 || webhookCode == 400 || webhookCode == 500 || webhookCode == 200

            val summary = buildString {
                append(if (apiReachable) "NOWPayments API: LIVE" else "NOWPayments API: UNREACHABLE")
                append(" · ")
                append(
                    when {
                        !keyConfigured -> "API Key: NOT SET (add NOWPAYMENTS_API_KEY in Secrets)"
                        apiKeyAccepted -> "API Key: VERIFIED (${coin.label} ready)"
                        else -> "API Key: ERROR (${apiKeyError ?: "check key"})"
                    }
                )
                append(" · ")
                append(
                    when (webhookCode) {
                        403, 400, 200 -> "IPN Webhook: DEPLOYED & READY ($webhookCode)"
                        500 -> "IPN Webhook: DEPLOYED (needs NOWPAYMENTS_IPN_SECRET)"
                        404 -> "IPN Webhook: NOT DEPLOYED YET (run firebase deploy --only functions)"
                        null -> "IPN Webhook: OFFLINE / TIMEOUT"
                        else -> "IPN Webhook: HTTP $webhookCode"
                    }
                )
            }

            Result.success(
                PaymentDiagnosticsResult(
                    apiReachable = apiReachable,
                    apiKeyConfigured = keyConfigured,
                    apiKeyAccepted = apiKeyAccepted,
                    minFiatEquivalentUsd = minFiatUsd,
                    webhookReachable = webhookReachable,
                    webhookStatusCode = webhookCode,
                    summary = summary,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun logFlowErrorAndRethrow(
        error: Throwable,
        operationType: OperationType,
        path: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        handleFirestoreError(firestoreError ?: error, operationType, path)
        throw error
    }

    companion object {
        private const val TAG = "SubChatRepo"
        private const val DEFAULT_KEY_PLACEHOLDER = "NOWPAYMENTS_API_KEY_DEFAULT_VALUE"

        private const val COL_ADMINS = "admins"
        private const val COL_SUBSCRIPTIONS = "subscriptions"
        private const val COL_CHAT_THREADS = "chatThreads"
        private const val COL_MESSAGES = "messages"
        private const val COL_NOW_PAYMENTS = "nowPayments"

        private val ALLOWED_PAYMENT_STATUSES = setOf(
            "waiting", "confirming", "confirmed", "sending",
            "partially_paid", "finished", "failed", "refunded", "expired",
        )
    }
}
