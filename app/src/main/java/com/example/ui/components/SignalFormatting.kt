package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SignalAction
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.MarketColors

data class SignalPalette(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
    val icon: ImageVector,
)

fun SignalAction.palette(colors: MarketColors): SignalPalette = when (this) {
    SignalAction.STRONG_BUY, SignalAction.BUY -> SignalPalette(
        accent = colors.bullish,
        container = colors.bullishContainer,
        onContainer = colors.onBullishContainer,
        icon = Icons.AutoMirrored.Filled.TrendingUp,
    )
    SignalAction.STRONG_SELL, SignalAction.SELL -> SignalPalette(
        accent = colors.bearish,
        container = colors.bearishContainer,
        onContainer = colors.onBearishContainer,
        icon = Icons.AutoMirrored.Filled.TrendingDown,
    )
    SignalAction.NEUTRAL -> SignalPalette(
        accent = colors.neutral,
        container = colors.neutralContainer,
        onContainer = colors.neutral,
        icon = Icons.AutoMirrored.Filled.TrendingFlat,
    )
    SignalAction.UNAVAILABLE -> SignalPalette(
        accent = colors.textMuted,
        container = colors.elevatedSurface,
        onContainer = colors.textMuted,
        icon = Icons.Outlined.Remove,
    )
}

@Composable
fun SignalAction.labelText(): String = when (this) {
    SignalAction.STRONG_BUY -> stringResource(R.string.signal_strong_buy)
    SignalAction.BUY -> stringResource(R.string.signal_buy)
    SignalAction.NEUTRAL -> stringResource(R.string.signal_neutral)
    SignalAction.SELL -> stringResource(R.string.signal_sell)
    SignalAction.STRONG_SELL -> stringResource(R.string.signal_strong_sell)
    SignalAction.UNAVAILABLE -> stringResource(R.string.signal_unavailable)
}

@Composable
fun SignalBadgePill(
    action: SignalAction,
    modifier: Modifier = Modifier,
    prefix: String? = null,
    showIcon: Boolean = true,
    solidAccent: Boolean = false,
) {
    val colors = LocalMarketColors.current
    val palette = action.palette(colors)
    val bgColor = if (solidAccent && action != SignalAction.UNAVAILABLE) palette.accent else palette.container
    val fgColor = if (solidAccent && action != SignalAction.UNAVAILABLE) {
        if (colors.isDark && (action == SignalAction.BUY || action == SignalAction.STRONG_BUY || action == SignalAction.NEUTRAL)) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            Color.White
        }
    } else {
        palette.onContainer
    }
    val borderColor = if (solidAccent) Color.Transparent else palette.accent.copy(alpha = 0.45f)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (showIcon) {
            Icon(
                imageVector = palette.icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(14.dp),
            )
        }
        val label = action.labelText()
        Text(
            text = if (prefix != null) "$prefix · $label" else label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = fgColor,
            maxLines = 1,
        )
    }
}
