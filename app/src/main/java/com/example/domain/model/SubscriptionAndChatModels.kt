package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

object AdminConfig {
    const val ADMIN_EMAIL = "forexdoublesniper@gmail.com"
    const val TRIAL_DURATION_DAYS = 7
    const val DAY_MILLIS = 24L * 60L * 60L * 1_000L
    const val TRIAL_DURATION_MILLIS = TRIAL_DURATION_DAYS * DAY_MILLIS
    const val NOWPAYMENTS_IPN_URL = "https://us-central1-gen-lang-client-0405371355.cloudfunctions.net/nowPaymentsIpn"
}

enum class SubscriptionStatus {
    TRIAL,
    ACTIVE,
    EXPIRED,
    SUSPENDED,
}

enum class SubscriptionPackage(
    val id: String,
    val title: String,
    val durationDays: Int,
    val priceUsd: Double,
    val tagline: String,
) {
    PRO_30D(
        id = "PRO_30D",
        title = "Sniper Pro · 1 Month (30 Days)",
        durationDays = 30,
        priceUsd = 20.0,
        tagline = "$20 / month · Full 4-TF Auto-Trading, 5 Pairs & Live EA Sync",
    ),
    PRO_60D(
        id = "PRO_60D",
        title = "Sniper Pro · 2 Months (60 Days)",
        durationDays = 60,
        priceUsd = 40.0,
        tagline = "$40 for 2 months · Continuous EA Sync & Risk Protection",
    ),
    PRO_90D(
        id = "PRO_90D",
        title = "Sniper Pro · 3 Months (90 Days)",
        durationDays = 90,
        priceUsd = 60.0,
        tagline = "$60 for 3 months · Priority Signals & Risk Protection Engine",
    ),
    VIP_365D(
        id = "VIP_365D",
        title = "Sniper VIP · 12 Months (365 Days)",
        durationDays = 365,
        priceUsd = 240.0,
        tagline = "$240 / year · Unlimited MT4/MT5 & Direct Admin Support",
    ),
    ;

    companion object {
        fun fromId(id: String): SubscriptionPackage? = entries.firstOrNull { it.id == id }
    }
}

enum class NowPaymentCoin(
    val code: String,
    val label: String,
) {
    USDT_TRC20("usdttrc20", "USDT (TRC20)"),
    USDT_BEP20("usdtbep20", "USDT (BEP20)"),
    BTC("btc", "Bitcoin (BTC)"),
    ETH("eth", "Ethereum (ETH)"),
    LTC("ltc", "Litecoin (LTC)"),
    SOL("sol", "Solana (SOL)"),
    TRX("trx", "TRON (TRX)"),
}

data class PaymentDiagnosticsResult(
    val apiReachable: Boolean,
    val apiKeyConfigured: Boolean,
    val apiKeyAccepted: Boolean,
    val minFiatEquivalentUsd: Double? = null,
    val webhookReachable: Boolean,
    val webhookStatusCode: Int? = null,
    val summary: String,
)

@Keep
@IgnoreExtraProperties
data class UserSubscription(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val planName: String = "7-Day Free Trial",
    val status: String = SubscriptionStatus.TRIAL.name,
    val trialDaysGranted: Int = AdminConfig.TRIAL_DURATION_DAYS,
    val trialStartedAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    val blockedByAdmin: Boolean = false,
    val phoneNumber: String? = null,
    val preferredPair: String? = null,
    val termsAccepted: Boolean? = null,
    val adminNote: String? = null,
    val lastUpdatedByAdminEmail: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun effectiveStatus(nowMillis: Long): SubscriptionStatus {
        if (blockedByAdmin || status.equals(SubscriptionStatus.SUSPENDED.name, ignoreCase = true)) {
            return SubscriptionStatus.SUSPENDED
        }
        if (expiresAtMillis > 0L && nowMillis >= expiresAtMillis) {
            return SubscriptionStatus.EXPIRED
        }
        if (status.equals(SubscriptionStatus.EXPIRED.name, ignoreCase = true)) {
            return SubscriptionStatus.EXPIRED
        }
        if (status.equals(SubscriptionStatus.ACTIVE.name, ignoreCase = true)) {
            return SubscriptionStatus.ACTIVE
        }
        return SubscriptionStatus.TRIAL
    }

    fun hasActiveAccess(nowMillis: Long): Boolean {
        val eff = effectiveStatus(nowMillis)
        return eff == SubscriptionStatus.TRIAL || eff == SubscriptionStatus.ACTIVE
    }

    fun remainingMillis(nowMillis: Long): Long =
        (expiresAtMillis - nowMillis).coerceAtLeast(0L)

    fun remainingDaysCeil(nowMillis: Long): Int {
        val rem = remainingMillis(nowMillis)
        if (rem <= 0L) return 0
        return ((rem + AdminConfig.DAY_MILLIS - 1L) / AdminConfig.DAY_MILLIS).toInt()
    }

    fun formatCountdown(nowMillis: Long): String {
        return when (effectiveStatus(nowMillis)) {
            SubscriptionStatus.SUSPENDED -> "Suspended"
            SubscriptionStatus.EXPIRED -> "Expired"
            SubscriptionStatus.TRIAL, SubscriptionStatus.ACTIVE -> {
                val rem = remainingMillis(nowMillis)
                if (rem <= 0L) {
                    "Expired"
                } else {
                    val totalHours = rem / (60L * 60L * 1_000L)
                    val days = totalHours / 24L
                    val hours = totalHours % 24L
                    val mins = (rem / (60L * 1_000L)) % 60L
                    when {
                        days >= 1L -> "${days}d ${hours}h left"
                        totalHours >= 1L -> "${totalHours}h ${mins}m left"
                        else -> "${mins.coerceAtLeast(1L)}m left"
                    }
                }
            }
        }
    }

    companion object {
        fun computeAdjustedExpiry(
            currentExpiresAtMillis: Long,
            deltaDays: Int,
            nowMillis: Long,
        ): Long {
            val deltaMillis = deltaDays.toLong() * AdminConfig.DAY_MILLIS
            return if (deltaDays >= 0) {
                val base = maxOf(currentExpiresAtMillis, nowMillis)
                base + deltaMillis
            } else {
                (currentExpiresAtMillis + deltaMillis).coerceAtLeast(0L)
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SupportChatThread(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val lastMessageText: String = "",
    val lastSenderRole: String = "USER",
    val lastMessageAt: Timestamp? = null,
    val unreadByAdmin: Int = 0,
    val unreadByUser: Int = 0,
    val chatLocked: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SupportChatMessage(
    @DocumentId
    val id: String = "",
    val threadId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "USER",
    val text: String = "",
    val systemControlTag: String? = null,
    val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NowPaymentOrder(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val packageId: String = SubscriptionPackage.PRO_30D.id,
    val packageName: String = SubscriptionPackage.PRO_30D.title,
    val packageDays: Int = SubscriptionPackage.PRO_30D.durationDays,
    val priceUsd: Double = SubscriptionPackage.PRO_30D.priceUsd,
    val payCurrency: String = NowPaymentCoin.USDT_TRC20.code,
    val payAmount: Double = 0.0,
    val payAddress: String = "",
    val invoiceUrl: String? = null,
    val orderId: String = "",
    val nowPaymentId: String = "",
    val paymentStatus: String = "waiting",
    val creditedByAdmin: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun checkConfirmedOrFinished(): Boolean =
        paymentStatus.lowercase(Locale.US) in setOf("confirmed", "sending", "finished")

    fun checkTerminalFailure(): Boolean =
        paymentStatus.lowercase(Locale.US) in setOf("failed", "refunded", "expired")
}
