package com.example.util

import com.example.domain.model.Timeframe
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object MarketFormatters {

    fun formatPrice(value: Double?, decimals: Int = 2): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%,.${decimals}f", value)

    fun formatAssetPrice(value: Double?, asset: com.example.domain.model.MarketAsset): String =
        if (value == null || !value.isFinite()) "—"
        else when (asset) {
            com.example.domain.model.MarketAsset.XAU,
            com.example.domain.model.MarketAsset.BTC -> formatUsd(value)
            com.example.domain.model.MarketAsset.GBPUSD,
            com.example.domain.model.MarketAsset.EURUSD -> String.format(Locale.US, "%.5f", value)
            com.example.domain.model.MarketAsset.GBPJPY -> String.format(Locale.US, "%.3f", value)
        }

    fun formatSignedAssetPrice(value: Double?, asset: com.example.domain.model.MarketAsset): String =
        if (value == null || !value.isFinite()) "—"
        else {
            val d = asset.priceDecimals
            if (value >= 0.0) String.format(Locale.US, "+%,.${d}f", value)
            else String.format(Locale.US, "-%,.${d}f", abs(value))
        }

    fun formatUsd(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "$%,.2f", value)

    fun formatSignedPrice(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else if (value >= 0.0) String.format(Locale.US, "+%,.2f", value)
        else String.format(Locale.US, "-%,.2f", abs(value))

    fun formatSignedPercent(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%+.2f%%", value)

    fun formatRatio(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%.2fx", value)

    fun formatGoldOz(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%,.2f oz", value)

    fun formatGoldKg(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%,.3f kg", value)

    fun formatPercentPlain(value: Double?): String =
        if (value == null || !value.isFinite()) "—"
        else String.format(Locale.US, "%.2f%%", value)

    fun formatCompactUsd(value: Double?): String {
        if (value == null || !value.isFinite() || value <= 0.0) return "—"
        return when {
            value >= 1_000_000_000_000.0 -> String.format(Locale.US, "$%.2fT", value / 1_000_000_000_000.0)
            value >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", value / 1_000_000_000.0)
            value >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", value / 1_000_000.0)
            else -> formatUsd(value)
        }
    }

    fun formatVolume(volume: Double): String {
        if (!volume.isFinite() || volume <= 0.0) return "—"
        return when {
            volume >= 1_000_000_000_000.0 -> String.format(Locale.US, "%.2fT", volume / 1_000_000_000_000.0)
            volume >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fB", volume / 1_000_000_000.0)
            volume >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", volume / 1_000_000.0)
            volume >= 1_000.0 -> String.format(Locale.US, "%.1fK", volume / 1_000.0)
            else -> String.format(Locale.US, "%.0f", volume)
        }
    }

    fun formatAxisTimestamp(epochSec: Long, timeframe: Timeframe): String {
        val pattern = when (timeframe) {
            Timeframe.M1 -> "HH:mm"
            Timeframe.M5, Timeframe.M15 -> "dd MMM HH:mm"
            Timeframe.M30, Timeframe.H1, Timeframe.H4 -> "dd MMM HH:mm"
            Timeframe.D1, Timeframe.W1 -> "dd MMM ''yy"
            Timeframe.MN1 -> "MMM yyyy"
        }
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return sdf.format(Date(epochSec * 1_000L))
    }

    fun formatCrosshairTimestamp(epochSec: Long, timeframe: Timeframe): String {
        val pattern = when (timeframe) {
            Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30, Timeframe.H1, Timeframe.H4 ->
                "dd MMM yyyy · HH:mm"
            Timeframe.D1, Timeframe.W1 -> "dd MMM yyyy"
            Timeframe.MN1 -> "MMM yyyy"
        }
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return sdf.format(Date(epochSec * 1_000L))
    }

    fun formatIsoClockTime(iso: String?): String? {
        val millis = parseIsoUtcMillis(iso) ?: return null
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return sdf.format(Date(millis))
    }

    fun formatRelativeAge(epochMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (epochMillis == null || epochMillis <= 0L) return "—"
        val diffSec = ((nowMillis - epochMillis) / 1_000L).coerceAtLeast(0L)
        return when {
            diffSec < 5L -> "just now"
            diffSec < 60L -> "${diffSec}s ago"
            diffSec < 3_600L -> "${diffSec / 60L}m ago"
            diffSec < 86_400L -> "${diffSec / 3_600L}h ago"
            else -> "${diffSec / 86_400L}d ago"
        }
    }

    fun parseIsoUtcMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = sdf.parse(iso.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next ISO pattern
            }
        }
        return null
    }
}
