package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Obsidian Gold Terminal (Dark)
val ObsidianBg = Color(0xFF0B0F17)
val ObsidianSurface = Color(0xFF111824)
val ObsidianSurfaceElevated = Color(0xFF182232)
val ObsidianSurfaceHigh = Color(0xFF202D42)
val ObsidianBorder = Color(0xFF243249)
val ObsidianTextPrimary = Color(0xFFF3F6FB)
val ObsidianTextSecondary = Color(0xFF8FA1BC)
val ObsidianTextMuted = Color(0xFF637591)

val BullionGold = Color(0xFFE6B84C)
val BullionGoldBright = Color(0xFFF6D77E)
val BullionGoldDarkContainer = Color(0xFF2B2312)
val BullionGoldOnDarkContainer = Color(0xFFF6D77E)

val BitcoinAmberDark = Color(0xFFF7931A)
val BitcoinAmberContainerDark = Color(0xFF33200C)
val BitcoinAmberOnDarkContainer = Color(0xFFFFBC66)

val BullGreenDark = Color(0xFF0ECB81)
val BullGreenContainerDark = Color(0xFF0D2E23)
val OnBullGreenContainerDark = Color(0xFF42E6A4)
val BullVolumeDark = Color(0x400ECB81)

val BearRedDark = Color(0xFFF6465D)
val BearRedContainerDark = Color(0xFF36141D)
val OnBearRedContainerDark = Color(0xFFFF7587)
val BearVolumeDark = Color(0x40F6465D)

val NeutralDark = Color(0xFFD6A845)
val NeutralContainerDark = Color(0xFF272419)

val ChartCanvasDark = Color(0xFF0E141F)
val ChartGridDark = Color(0xFF1C273A)
val CrosshairDark = Color(0xFF9CB0CE)

// Editorial Financial Broadsheet (Light)
val IvoryBg = Color(0xFFF3F5F9)
val IvorySurface = Color(0xFFFFFFFF)
val IvorySurfaceElevated = Color(0xFFEEF2F7)
val IvorySurfaceHigh = Color(0xFFE2E8F1)
val IvoryBorder = Color(0xFFD6DFEB)
val IvoryTextPrimary = Color(0xFF101828)
val IvoryTextSecondary = Color(0xFF4F5E74)
val IvoryTextMuted = Color(0xFF728197)

val BurnishedGold = Color(0xFF9E7008)
val BurnishedGoldBright = Color(0xFFC8961E)
val BurnishedGoldLightContainer = Color(0xFFFCF2D6)
val BurnishedGoldOnLightContainer = Color(0xFF6D4B00)

val BitcoinAmberLight = Color(0xFFC86D00)
val BitcoinAmberContainerLight = Color(0xFFFFF1DF)
val BitcoinAmberOnLightContainer = Color(0xFF8A4B00)

val BullGreenLight = Color(0xFF008F57)
val BullGreenContainerLight = Color(0xFFE4F6EE)
val OnBullGreenContainerLight = Color(0xFF006B41)
val BullVolumeLight = Color(0x38008F57)

val BearRedLight = Color(0xFFD6283F)
val BearRedContainerLight = Color(0xFFFCE9EC)
val OnBearRedContainerLight = Color(0xFFA61B2E)
val BearVolumeLight = Color(0x38D6283F)

val NeutralLight = Color(0xFF9A6F0A)
val NeutralContainerLight = Color(0xFFF8F0DA)

val ChartCanvasLight = Color(0xFFFAFBFE)
val ChartGridLight = Color(0xFFE4EAF2)
val CrosshairLight = Color(0xFF475569)

// Distinct Moving Average Line Accents
val Ema9ColorDark = Color(0xFFF5C451)
val Ema20ColorDark = Color(0xFF38BDF8)
val Ema50ColorDark = Color(0xFFFB7185)

val Ema9ColorLight = Color(0xFFC28200)
val Ema20ColorLight = Color(0xFF0284C7)
val Ema50ColorLight = Color(0xFFE11D48)

@Immutable
data class MarketColors(
    val bullish: Color,
    val bullishContainer: Color,
    val onBullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val onBearishContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val goldAccent: Color,
    val goldBright: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val btcAccent: Color,
    val btcContainer: Color,
    val onBtcContainer: Color,
    val chartBackground: Color,
    val chartGrid: Color,
    val chartAxisText: Color,
    val crosshairLine: Color,
    val crosshairBadgeBg: Color,
    val crosshairBadgeText: Color,
    val ema9: Color,
    val ema20: Color,
    val ema50: Color,
    val volumeBull: Color,
    val volumeBear: Color,
    val cardBorder: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val textMuted: Color,
    val isDark: Boolean,
)

val DarkMarketColors = MarketColors(
    bullish = BullGreenDark,
    bullishContainer = BullGreenContainerDark,
    onBullishContainer = OnBullGreenContainerDark,
    bearish = BearRedDark,
    bearishContainer = BearRedContainerDark,
    onBearishContainer = OnBearRedContainerDark,
    neutral = NeutralDark,
    neutralContainer = NeutralContainerDark,
    goldAccent = BullionGold,
    goldBright = BullionGoldBright,
    goldContainer = BullionGoldDarkContainer,
    onGoldContainer = BullionGoldOnDarkContainer,
    btcAccent = BitcoinAmberDark,
    btcContainer = BitcoinAmberContainerDark,
    onBtcContainer = BitcoinAmberOnDarkContainer,
    chartBackground = ChartCanvasDark,
    chartGrid = ChartGridDark,
    chartAxisText = ObsidianTextSecondary,
    crosshairLine = CrosshairDark,
    crosshairBadgeBg = ObsidianSurfaceHigh,
    crosshairBadgeText = ObsidianTextPrimary,
    ema9 = Ema9ColorDark,
    ema20 = Ema20ColorDark,
    ema50 = Ema50ColorDark,
    volumeBull = BullVolumeDark,
    volumeBear = BearVolumeDark,
    cardBorder = ObsidianBorder,
    cardSurface = ObsidianSurface,
    elevatedSurface = ObsidianSurfaceElevated,
    textMuted = ObsidianTextMuted,
    isDark = true,
)

val LightMarketColors = MarketColors(
    bullish = BullGreenLight,
    bullishContainer = BullGreenContainerLight,
    onBullishContainer = OnBullGreenContainerLight,
    bearish = BearRedLight,
    bearishContainer = BearRedContainerLight,
    onBearishContainer = OnBearRedContainerLight,
    neutral = NeutralLight,
    neutralContainer = NeutralContainerLight,
    goldAccent = BurnishedGold,
    goldBright = BurnishedGoldBright,
    goldContainer = BurnishedGoldLightContainer,
    onGoldContainer = BurnishedGoldOnLightContainer,
    btcAccent = BitcoinAmberLight,
    btcContainer = BitcoinAmberContainerLight,
    onBtcContainer = BitcoinAmberOnLightContainer,
    chartBackground = ChartCanvasLight,
    chartGrid = ChartGridLight,
    chartAxisText = IvoryTextSecondary,
    crosshairLine = CrosshairLight,
    crosshairBadgeBg = IvoryTextPrimary,
    crosshairBadgeText = IvorySurface,
    ema9 = Ema9ColorLight,
    ema20 = Ema20ColorLight,
    ema50 = Ema50ColorLight,
    volumeBull = BullVolumeLight,
    volumeBear = BearVolumeLight,
    cardBorder = IvoryBorder,
    cardSurface = IvorySurface,
    elevatedSurface = IvorySurfaceElevated,
    textMuted = IvoryTextMuted,
    isDark = false,
)

val LocalMarketColors = staticCompositionLocalOf { DarkMarketColors }
