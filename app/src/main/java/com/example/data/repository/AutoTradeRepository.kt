package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.security.SecureCredentialVault
import com.example.domain.model.AccountCreationInput
import com.example.domain.model.AccountMode
import com.example.domain.model.CreatedAccountCredentials
import com.example.domain.model.EaCommandRecord
import com.example.domain.model.MarketAsset
import com.example.domain.model.OpenPositionRecord
import com.example.domain.model.ProtectionUpdateInput
import com.example.domain.model.SignalAction
import com.example.domain.model.TechnicalSummary
import com.example.domain.model.Timeframe
import com.example.domain.model.TradeExecutionRecord
import com.example.domain.model.TradeSignalRecord
import com.example.domain.model.TradingAccount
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AutoTradeRepository(
    private val db: FirebaseFirestore,
    private val vault: SecureCredentialVault,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        vault = SecureCredentialVault(context.applicationContext),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In is required before accessing broker auto-trading.")

    fun getSavedEaToken(accountId: String): String? = vault.getEaToken(accountId)

    fun hasSavedBrokerPassword(accountId: String): Boolean = vault.hasSavedPassword(accountId)

    fun observeAccounts(userId: String): Flow<List<TradingAccount>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/tradingAccounts"
        emitAll(
            db.collection("users").document(userId).collection("tradingAccounts")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(TradingAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, userId) }
        )
    }

    fun observeSignals(userId: String): Flow<List<TradeSignalRecord>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/tradeSignals"
        emitAll(
            db.collection("users").document(userId).collection("tradeSignals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snap -> snap.toObjects(TradeSignalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, userId) }
        )
    }

    fun observeOpenPositions(userId: String): Flow<List<OpenPositionRecord>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/openPositions"
        emitAll(
            db.collection("users").document(userId).collection("openPositions")
                .snapshots()
                .map { snap -> snap.toObjects(OpenPositionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, userId) }
        )
    }

    fun observeExecutions(userId: String): Flow<List<TradeExecutionRecord>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/tradeExecutions"
        emitAll(
            db.collection("users").document(userId).collection("tradeExecutions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snap -> snap.toObjects(TradeExecutionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, userId) }
        )
    }

    fun observeCommands(userId: String): Flow<List<EaCommandRecord>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/eaCommands"
        emitAll(
            db.collection("users").document(userId).collection("eaCommands")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snap -> snap.toObjects(EaCommandRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowErrorAndRethrow(error, OperationType.LIST, path, userId) }
        )
    }

    suspend fun createTradingAccount(input: AccountCreationInput): Result<CreatedAccountCredentials> {
        var docPath = "users/unauthenticated/tradingAccounts"
        return try {
            val uid = requireUserId()
            val cleanBroker = input.brokerName.trim().take(60)
            val cleanServer = input.brokerServer.trim().take(80)
            val cleanLogin = input.accountLogin.trim().take(32)
            require(cleanBroker.isNotEmpty()) { "Broker name is required" }
            require(cleanServer.isNotEmpty()) { "Broker server is required" }
            require(cleanLogin.isNotEmpty()) { "Account login is required" }
            require(input.brokerPassword.isNotBlank()) { "Trading/investor password is required" }
            if (input.requestedMode == AccountMode.REAL) {
                require(input.realModeConfirmed) { "Explicit user confirmation is required for REAL mode" }
            }

            val accountId = "acc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val rawEaToken = vault.generateEaPairingToken()
            val tokenHash = vault.sha256Prefixed(rawEaToken)
            val fingerprint = vault.computeCredentialFingerprint(cleanLogin, cleanServer, input.brokerPassword)

            vault.storeAccountSecrets(accountId, input.brokerPassword, rawEaToken)

            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "platform" to input.platform.name,
                "brokerName" to cleanBroker,
                "brokerServer" to cleanServer,
                "accountLogin" to cleanLogin,
                "requestedMode" to input.requestedMode.name,
                "detectedAccountType" to "UNKNOWN",
                "realModeConfirmed" to (input.requestedMode == AccountMode.REAL && input.realModeConfirmed),
                "eaConfirmedConnected" to false,
                "eaStatus" to "AWAITING_EA",
                "accountCurrency" to "USD",
                "balance" to 0.0,
                "equity" to 0.0,
                "freeMargin" to 0.0,
                "dailyPnl" to 0.0,
                "monthlyPnl" to 0.0,
                "drawdownPercent" to 0.0,
                "autoTradingEnabled" to false,
                "riskLimitHalted" to false,
                "lotSize" to input.lotSize.coerceIn(0.01, 100.0),
                "maxOpenPositions" to input.maxOpenPositions.coerceIn(1, 50).toLong(),
                "stopLossMode" to input.stopLossMode.name,
                "stopLossPips" to input.stopLossPips.coerceAtLeast(1.0),
                "stopLossPriceDistance" to 5.0,
                "takeProfitPips" to input.takeProfitPips.coerceAtLeast(0.0),
                "requireStopLoss" to true,
                "trailingEnabled" to true,
                "trailingActivationPips" to 15.0,
                "trailingDistancePips" to 12.0,
                "trailingStepPips" to 3.0,
                "breakEvenEnabled" to true,
                "breakEvenTriggerPips" to 12.0,
                "breakEvenLockPips" to 2.0,
                "profitLockEnabled" to true,
                "profitLockTriggerUsd" to 25.0,
                "profitLockPercent" to 50.0,
                "partialCloseEnabled" to false,
                "partialCloseTriggerPips" to 25.0,
                "partialClosePercent" to 50.0,
                "maxDailyLossPercent" to 3.0,
                "maxDrawdownPercent" to 10.0,
                "bridgeUrl" to input.bridgeUrl.trim().ifEmpty { TradingAccount.DEFAULT_BRIDGE_URL }.take(300),
                "pairingTokenHash" to tokenHash,
                "credentialFingerprint" to fingerprint,
                "allowedSymbols" to listOf("XAUUSD", "BTCUSD"),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            docRef.set(payload).await()
            Result.success(CreatedAccountCredentials(accountId = accountId, rawEaToken = rawEaToken))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProtectionSettings(accountId: String, settings: ProtectionUpdateInput): Result<Unit> {
        var docPath = "users/unauthenticated/tradingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path

            val updates = buildMap<String, Any?> {
                put("autoTradingEnabled", settings.autoTradingEnabled && !settings.riskLimitHalted)
                put("riskLimitHalted", settings.riskLimitHalted)
                if (settings.clearRiskHaltReason) {
                    put("riskHaltReason", null)
                }
                put("lotSize", settings.lotSize.coerceIn(0.01, 100.0))
                put("maxOpenPositions", settings.maxOpenPositions.coerceIn(1, 50).toLong())
                put("stopLossMode", settings.stopLossMode.name)
                put("stopLossPips", settings.stopLossPips.coerceAtLeast(0.0))
                put("stopLossPriceDistance", settings.stopLossPriceDistance.coerceAtLeast(0.0))
                put("takeProfitPips", settings.takeProfitPips.coerceAtLeast(0.0))
                put("requireStopLoss", settings.requireStopLoss)
                put("trailingEnabled", settings.trailingEnabled)
                put("trailingActivationPips", settings.trailingActivationPips.coerceAtLeast(0.0))
                put("trailingDistancePips", settings.trailingDistancePips.coerceAtLeast(0.0))
                put("trailingStepPips", settings.trailingStepPips.coerceAtLeast(0.0))
                put("breakEvenEnabled", settings.breakEvenEnabled)
                put("breakEvenTriggerPips", settings.breakEvenTriggerPips.coerceAtLeast(0.0))
                put("breakEvenLockPips", settings.breakEvenLockPips.coerceAtLeast(0.0))
                put("profitLockEnabled", settings.profitLockEnabled)
                put("profitLockTriggerUsd", settings.profitLockTriggerUsd.coerceAtLeast(0.0))
                put("profitLockPercent", settings.profitLockPercent.coerceIn(0.0, 100.0))
                put("partialCloseEnabled", settings.partialCloseEnabled)
                put("partialCloseTriggerPips", settings.partialCloseTriggerPips.coerceAtLeast(0.0))
                put("partialClosePercent", settings.partialClosePercent.coerceIn(1.0, 100.0))
                put("maxDailyLossPercent", settings.maxDailyLossPercent.coerceIn(0.1, 100.0))
                put("maxDrawdownPercent", settings.maxDrawdownPercent.coerceIn(0.1, 100.0))
                put("bridgeUrl", settings.bridgeUrl.trim().ifEmpty { TradingAccount.DEFAULT_BRIDGE_URL }.take(300))
                put("updatedAt", FieldValue.serverTimestamp())
            }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun switchAccountMode(
        accountId: String,
        targetMode: AccountMode,
        explicitUserConfirmedReal: Boolean,
    ): Result<Unit> {
        var docPath = "users/unauthenticated/tradingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            if (targetMode == AccountMode.REAL) {
                require(explicitUserConfirmedReal) { "User must explicitly confirm live REAL trading mode." }
            }
            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "requestedMode" to targetMode.name,
                    "realModeConfirmed" to (targetMode == AccountMode.REAL && explicitUserConfirmedReal),
                    "autoTradingEnabled" to false, // Safety: require re-enabling auto-trade after mode switch
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun disconnectAccount(accountId: String): Result<Unit> {
        var docPath = "users/unauthenticated/tradingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "eaConfirmedConnected" to false,
                    "eaStatus" to "DISCONNECTED",
                    "autoTradingEnabled" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            vault.clearBrokerPasswordOnly(accountId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reconnectAccount(
        accountId: String,
        accountLogin: String,
        brokerServer: String,
        brokerPassword: String,
    ): Result<String> {
        var docPath = "users/unauthenticated/tradingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            require(brokerPassword.isNotBlank()) { "Enter broker password to reconnect" }
            val newToken = vault.generateEaPairingToken()
            val tokenHash = vault.sha256Prefixed(newToken)
            val fingerprint = vault.computeCredentialFingerprint(accountLogin, brokerServer, brokerPassword)
            vault.storeAccountSecrets(accountId, brokerPassword, newToken)

            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "eaConfirmedConnected" to false,
                    "eaStatus" to "RECONNECTING",
                    "autoTradingEnabled" to false,
                    "pairingTokenHash" to tokenHash,
                    "credentialFingerprint" to fingerprint,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(newToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun publishSignalForAutoTrade(
        asset: MarketAsset,
        timeframe: Timeframe,
        summary: TechnicalSummary,
        candleTimestampSec: Long,
        referencePrice: Double,
        atr14: Double?,
    ): Result<String> {
        var docPath = "users/unauthenticated/tradeSignals"
        return try {
            val uid = requireUserId()
            val direction = when (summary.action) {
                SignalAction.BUY, SignalAction.STRONG_BUY -> "BUY"
                SignalAction.SELL, SignalAction.STRONG_SELL -> "SELL"
                else -> return Result.failure(IllegalStateException("Current signal is ${summary.action.name}; wait for BUY or SELL."))
            }
            require(referencePrice > 0.0) { "Live reference price unavailable" }

            // Deterministic idempotent Signal ID prevents duplicate trade execution
            val signalId = "SIG_${asset.name}_${timeframe.name}_${candleTimestampSec}_$direction"
            val docRef = db.collection("users").document(uid).collection("tradeSignals").document(signalId)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(signalId)
            }

            val slDist = atr14?.takeIf { it > 0.0 }?.times(1.5) ?: (referencePrice * 0.005)
            val suggestedSl = if (direction == "BUY") (referencePrice - slDist).coerceAtLeast(0.01) else referencePrice + slDist
            val suggestedTp = if (direction == "BUY") referencePrice + slDist * 2.0 else (referencePrice - slDist * 2.0).coerceAtLeast(0.01)

            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "signalKey" to signalId,
                "asset" to asset.name,
                "symbolHint" to if (asset == MarketAsset.XAU) "XAUUSD" else "BTCUSD",
                "timeframe" to timeframe.label,
                "direction" to direction,
                "signalAction" to summary.action.name,
                "referencePrice" to referencePrice,
                "suggestedStopLoss" to suggestedSl,
                "suggestedTakeProfit" to suggestedTp,
                "atr14" to atr14,
                "confidenceScore" to summary.score.toDouble().coerceIn(-1.0, 1.0),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(signalId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendEmergencyCloseAll(accountId: String): Result<Unit> {
        var docPath = "users/unauthenticated/eaCommands"
        return try {
            val uid = requireUserId()
            require(accountId.isNotBlank())
            val cmdId = "cmd_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val cmdRef = db.collection("users").document(uid).collection("eaCommands").document(cmdId)
            val accRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = cmdRef.path

            // Pause auto trading immediately and queue emergency CLOSE_ALL for EA
            db.runBatch { batch ->
                batch.update(
                    accRef,
                    mapOf(
                        "autoTradingEnabled" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.set(
                    cmdRef,
                    mapOf(
                        "userId" to uid,
                        "accountId" to accountId,
                        "commandType" to "CLOSE_ALL",
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> {
        var docPath = "users/unauthenticated/tradingAccounts/$accountId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tradingAccounts").document(accountId)
            docPath = docRef.path
            docRef.delete().await()
            vault.clearAccountSecrets(accountId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun logFlowErrorAndRethrow(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
