package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TradingPlatform(val label: String) {
    MT4("MT4"),
    MT5("MT5");

    companion object {
        fun fromRaw(raw: String?): TradingPlatform =
            entries.firstOrNull { it.name == raw } ?: MT5
    }
}

enum class AccountMode(val label: String) {
    DEMO("DEMO"),
    REAL("REAL");

    companion object {
        fun fromRaw(raw: String?): AccountMode =
            entries.firstOrNull { it.name == raw } ?: DEMO
    }
}

enum class DetectedAccountType(val label: String) {
    UNKNOWN("Unverified (Awaiting EA)"),
    DEMO("DEMO"),
    REAL("REAL");

    companion object {
        fun fromRaw(raw: String?): DetectedAccountType =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class EaConnectionStatus(val label: String) {
    AWAITING_EA("Awaiting EA Confirmation"),
    CONNECTED("EA Connected"),
    DISCONNECTED("Disconnected"),
    RECONNECTING("Reconnecting…"),
    ERROR("EA Error");

    companion object {
        fun fromRaw(raw: String?): EaConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: AWAITING_EA
    }
}

enum class StopLossMode(val label: String) {
    PIPS("Fixed Pips"),
    PRICE("Price Distance"),
    ATR("Signal / ATR");

    companion object {
        fun fromRaw(raw: String?): StopLossMode =
            entries.firstOrNull { it.name == raw } ?: PIPS
    }
}

enum class TrailingState {
    ARMED,
    TRAILING,
    BREAKEVEN,
    PROFIT_LOCKED,
    OFF;

    companion object {
        fun fromRaw(raw: String?): TrailingState =
            entries.firstOrNull { it.name == raw } ?: ARMED
    }
}

enum class ExecutionStatus {
    FILLED,
    CLOSED,
    REJECTED,
    DUPLICATE_SKIPPED,
    RISK_BLOCKED;

    companion object {
        fun fromRaw(raw: String?): ExecutionStatus =
            entries.firstOrNull { it.name == raw } ?: FILLED
    }
}

@Keep
@IgnoreExtraProperties
data class TradingAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "MT5",
    val brokerName: String = "",
    val brokerServer: String = "",
    val accountLogin: String = "",
    val requestedMode: String = "DEMO",
    val detectedAccountType: String = "UNKNOWN",
    val realModeConfirmed: Boolean = false,
    val eaConfirmedConnected: Boolean = false,
    val eaStatus: String = "AWAITING_EA",
    val eaErrorMessage: String? = null,
    val eaTerminalBuild: String? = null,
    val accountCurrency: String = "USD",
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val freeMargin: Double = 0.0,
    val dailyPnl: Double = 0.0,
    val monthlyPnl: Double = 0.0,
    val drawdownPercent: Double = 0.0,
    val autoTradingEnabled: Boolean = false,
    val riskLimitHalted: Boolean = false,
    val riskHaltReason: String? = null,
    val lotSize: Double = 0.01,
    val maxOpenPositions: Long = 2L,
    val stopLossMode: String = "PIPS",
    val stopLossPips: Double = 30.0,
    val stopLossPriceDistance: Double = 5.0,
    val takeProfitPips: Double = 60.0,
    val requireStopLoss: Boolean = true,
    val trailingEnabled: Boolean = true,
    val trailingActivationPips: Double = 15.0,
    val trailingDistancePips: Double = 12.0,
    val trailingStepPips: Double = 3.0,
    val breakEvenEnabled: Boolean = true,
    val breakEvenTriggerPips: Double = 12.0,
    val breakEvenLockPips: Double = 2.0,
    val profitLockEnabled: Boolean = true,
    val profitLockTriggerUsd: Double = 25.0,
    val profitLockPercent: Double = 50.0,
    val partialCloseEnabled: Boolean = false,
    val partialCloseTriggerPips: Double = 25.0,
    val partialClosePercent: Double = 50.0,
    val maxDailyLossPercent: Double = 3.0,
    val maxDrawdownPercent: Double = 10.0,
    val bridgeUrl: String = DEFAULT_BRIDGE_URL,
    val pairingTokenHash: String = "",
    val credentialFingerprint: String = "",
    val allowedSymbols: List<String> = listOf("XAUUSD", "BTCUSD", "GBPUSD", "GBPJPY", "EURUSD"),
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun platformEnum(): TradingPlatform = TradingPlatform.fromRaw(platform)
    fun requestedModeEnum(): AccountMode = AccountMode.fromRaw(requestedMode)
    fun detectedTypeEnum(): DetectedAccountType = DetectedAccountType.fromRaw(detectedAccountType)
    fun stopLossModeEnum(): StopLossMode = StopLossMode.fromRaw(stopLossMode)

    /**
     * Never claim "Connected" unless the EA has actively confirmed via heartbeat within the last 45s.
     */
    fun effectiveConnectionStatus(nowMillis: Long): EaConnectionStatus {
        val rawStatus = EaConnectionStatus.fromRaw(eaStatus)
        if (rawStatus == EaConnectionStatus.DISCONNECTED) return EaConnectionStatus.DISCONNECTED
        if (rawStatus == EaConnectionStatus.ERROR) return EaConnectionStatus.ERROR
        if (!eaConfirmedConnected || lastHeartbeatAt == null) {
            return if (rawStatus == EaConnectionStatus.RECONNECTING) {
                EaConnectionStatus.RECONNECTING
            } else {
                EaConnectionStatus.AWAITING_EA
            }
        }
        val ageMs = nowMillis - lastHeartbeatAt.toDate().time
        return if (ageMs <= HEARTBEAT_FRESH_MS && rawStatus == EaConnectionStatus.CONNECTED) {
            EaConnectionStatus.CONNECTED
        } else {
            EaConnectionStatus.RECONNECTING
        }
    }

    fun hasModeMismatch(): Boolean {
        val detected = detectedTypeEnum()
        if (detected == DetectedAccountType.UNKNOWN) return false
        return detected.name != requestedModeEnum().name
    }

    fun isSignalFlowEligible(): Boolean =
        autoTradingEnabled &&
            !riskLimitHalted &&
            eaStatus != EaConnectionStatus.DISCONNECTED.name &&
            (requestedMode != AccountMode.REAL.name || realModeConfirmed)

    companion object {
        const val HEARTBEAT_FRESH_MS = 45_000L
        const val DEFAULT_BRIDGE_URL =
            "https://us-central1-gen-lang-client-0405371355.cloudfunctions.net/eaBridge"
    }
}

@Keep
@IgnoreExtraProperties
data class TradeSignalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val signalKey: String = "",
    val asset: String = "XAU",
    val symbolHint: String = "XAUUSD",
    val timeframe: String = "M15",
    val direction: String = "BUY",
    val signalAction: String = "BUY",
    val referencePrice: Double = 0.0,
    val suggestedStopLoss: Double? = null,
    val suggestedTakeProfit: Double? = null,
    val atr14: Double? = null,
    val confidenceScore: Double = 0.0,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class OpenPositionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val platform: String = "MT5",
    val ticket: String = "",
    val signalId: String? = null,
    val symbol: String = "XAUUSD",
    val direction: String = "BUY",
    val lots: Double = 0.01,
    val entryPrice: Double = 0.0,
    val currentPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val floatingProfit: Double = 0.0,
    val trailingStatus: String = "ARMED",
    val partialClosed: Boolean = false,
    val openedAtIso: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun trailingStateEnum(): TrailingState = TrailingState.fromRaw(trailingStatus)
}

@Keep
@IgnoreExtraProperties
data class TradeExecutionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val platform: String = "MT5",
    val brokerName: String = "",
    val accountMode: String = "DEMO",
    val signalId: String = "",
    val ticket: String = "",
    val symbol: String = "XAUUSD",
    val direction: String = "BUY",
    val lots: Double = 0.01,
    val entryPrice: Double = 0.0,
    val closePrice: Double? = null,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val profitUsd: Double = 0.0,
    val status: String = "FILLED",
    val note: String? = null,
    val closedAtIso: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun executionStatusEnum(): ExecutionStatus = ExecutionStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class EaCommandRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val commandType: String = "CLOSE_ALL",
    val status: String = "PENDING",
    val resultMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class AccountCreationInput(
    val platform: TradingPlatform,
    val brokerName: String,
    val brokerServer: String,
    val accountLogin: String,
    val brokerPassword: String,
    val requestedMode: AccountMode,
    val realModeConfirmed: Boolean,
    val autoTradingEnabled: Boolean = true,
    val lotSize: Double,
    val maxOpenPositions: Int,
    val stopLossMode: StopLossMode,
    val stopLossPips: Double,
    val takeProfitPips: Double,
    val bridgeUrl: String,
)

data class ProtectionUpdateInput(
    val autoTradingEnabled: Boolean,
    val lotSize: Double,
    val maxOpenPositions: Int,
    val stopLossMode: StopLossMode,
    val stopLossPips: Double,
    val stopLossPriceDistance: Double,
    val takeProfitPips: Double,
    val requireStopLoss: Boolean,
    val trailingEnabled: Boolean,
    val trailingActivationPips: Double,
    val trailingDistancePips: Double,
    val trailingStepPips: Double,
    val breakEvenEnabled: Boolean,
    val breakEvenTriggerPips: Double,
    val breakEvenLockPips: Double,
    val profitLockEnabled: Boolean,
    val profitLockTriggerUsd: Double,
    val profitLockPercent: Double,
    val partialCloseEnabled: Boolean,
    val partialCloseTriggerPips: Double,
    val partialClosePercent: Double,
    val maxDailyLossPercent: Double,
    val maxDrawdownPercent: Double,
    val riskLimitHalted: Boolean = false,
    val clearRiskHaltReason: Boolean = false,
    val bridgeUrl: String = TradingAccount.DEFAULT_BRIDGE_URL,
)

data class CreatedAccountCredentials(
    val accountId: String,
    val rawEaToken: String,
)
