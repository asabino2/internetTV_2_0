package com.retrotv.directiptv.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Authentic late-1990s DIRECTV (Brasil / Hughes / RCA IRD) On-Screen Display color palette.
 */
object RetroColors {
    // Classic translucent CRT grey OSD banner (Image 1 & Image 2)
    val BannerSurface = Color(0xD8979FA8)
    val BannerExpandedSurface = Color(0xDF868E98)

    // Opaque / deep OSD panels (EPG, Dialogs, Settings)
    val PanelGrey = Color(0xF08B939E)
    val PanelGreyDark = Color(0xF5737B86)
    val PanelLightGrey = Color(0xFFB5BDC7)

    // 3D Windows-95 / DIRECTV metallic bevels
    val BevelLight = Color(0xFFE3E8EF)
    val BevelMidLight = Color(0xFFC2C9D2)
    val BevelDark = Color(0xFF2D343E)
    val BevelBlack = Color(0xFF0C0F14)

    // Channel logo box (solid CRT black)
    val LogoBoxBlack = Color(0xFF07090D)
    val LogoFallbackText = Color(0xFFDCE1E8)

    // Text colors
    val TextBlack = Color(0xFF0B0D12)
    val TextDark = Color(0xFF1A2029)
    val TextWhite = Color(0xFFF2F5F9)
    val TextMutedLight = Color(0xFFD0D8E4)

    // Classic DIRECTV Navy / Cobalt EPG grid colors
    val DirectvNavy = Color(0xFF1A3761)
    val DirectvNavyDark = Color(0xFF102542)
    val EpgCellBlue = Color(0xFF365682)
    val EpgCellBlueAlt = Color(0xFF426594)
    val EpgChannelCell = Color(0xFF9EA7B3)
    val EpgChannelCellFocused = Color(0xFF274A7A)

    // Iconic DIRECTV Focus Golden-Yellow Highlight
    val FocusGold = Color(0xFFEBC944)
    val FocusGoldBright = Color(0xFFFBE168)
    val FocusBorderDark = Color(0xFF6B5308)

    // Status & Accent colors
    val LiveIndicatorRed = Color(0xFFE03E3E)
    val SubtitleBadgeGreen = Color(0xFF2E8B57)
    val InputBackground = Color(0xFFE6EBF2)
}

/**
 * Draws a classic 1990s raised 3D beveled border (bright top/left, dark bottom/right).
 */
fun Modifier.directvRaisedBevel(
    thickness: Dp = 2.dp,
    lightColor: Color = RetroColors.BevelLight,
    darkColor: Color = RetroColors.BevelDark,
): Modifier = this.drawBehind {
    val px = thickness.toPx()
    val w = size.width
    val h = size.height

    // Top highlight
    drawLine(lightColor, Offset(0f, px / 2f), Offset(w, px / 2f), strokeWidth = px)
    // Left highlight
    drawLine(lightColor, Offset(px / 2f, 0f), Offset(px / 2f, h), strokeWidth = px)
    // Bottom shadow
    drawLine(darkColor, Offset(0f, h - px / 2f), Offset(w, h - px / 2f), strokeWidth = px)
    // Right shadow
    drawLine(darkColor, Offset(w - px / 2f, 0f), Offset(w - px / 2f, h), strokeWidth = px)
}

/**
 * Draws a classic 1990s sunken/inset 3D beveled border (dark top/left, bright bottom/right).
 */
fun Modifier.directvSunkenBevel(
    thickness: Dp = 2.dp,
    darkColor: Color = RetroColors.BevelDark,
    lightColor: Color = RetroColors.BevelLight,
): Modifier = this.drawBehind {
    val px = thickness.toPx()
    val w = size.width
    val h = size.height

    // Top shadow
    drawLine(darkColor, Offset(0f, px / 2f), Offset(w, px / 2f), strokeWidth = px)
    // Left shadow
    drawLine(darkColor, Offset(px / 2f, 0f), Offset(px / 2f, h), strokeWidth = px)
    // Bottom highlight
    drawLine(lightColor, Offset(0f, h - px / 2f), Offset(w, h - px / 2f), strokeWidth = px)
    // Right highlight
    drawLine(lightColor, Offset(w - px / 2f, 0f), Offset(w - px / 2f, h), strokeWidth = px)
}
