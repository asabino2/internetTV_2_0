package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

enum class BannerActionIcon {
    INFO,
    STATS,
    AUDIO,
    SUBTITLE,
    TELETEXT,
    EPG,
    SETTINGS;

    fun localizedLabel(strings: AppStrings): String = when (this) {
        INFO -> strings.iconInfo
        STATS -> strings.iconStats
        AUDIO -> strings.iconAudio
        SUBTITLE -> strings.iconSubtitle
        TELETEXT -> strings.iconTeletext
        EPG -> strings.iconEpg
        SETTINGS -> strings.iconSettings
    }
}

/**
 * Retro 1990s DIRECTV 3D beveled icon tile matching the reference screenshots.
 */
@Composable
fun DirectvIconButtonTile(
    icon: BannerActionIcon,
    focused: Boolean,
    active: Boolean = false,
    enabled: Boolean = true,
    width: Dp = 52.dp,
    height: Dp = 46.dp,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        !enabled -> Color(0xFF666D76)
        focused -> RetroColors.FocusGold
        active -> Color(0xFF456D9E)
        else -> Color(0xFF7B838E)
    }

    val outerModifier = modifier
        .size(width = width, height = height)
        .then(
            if (focused && enabled) {
                Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
            } else {
                Modifier
            }
        )
        .background(bgColor)
        .then(
            if (!enabled) {
                Modifier.directvSunkenBevel(
                    thickness = 1.5.dp,
                    darkColor = Color(0xFF434A54),
                    lightColor = Color(0xFF8B929C),
                )
            } else if (active && !focused) {
                Modifier.directvSunkenBevel(thickness = 2.dp)
            } else {
                Modifier.directvRaisedBevel(
                    thickness = 2.dp,
                    lightColor = if (focused) Color(0xFFFFF4B8) else RetroColors.BevelLight,
                    darkColor = if (focused) RetroColors.FocusBorderDark else RetroColors.BevelDark,
                )
            }
        )

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center,
    ) {
        val iconModifier = Modifier
            .size(34.dp, 30.dp)
            .alpha(if (enabled) 1f else 0.34f)
        when (icon) {
            BannerActionIcon.INFO -> RetroInfoIcon(iconModifier)
            BannerActionIcon.STATS -> RetroStatsMeterIcon(iconModifier)
            BannerActionIcon.AUDIO -> RetroAudioIcon(iconModifier)
            BannerActionIcon.SUBTITLE -> RetroSubtitleCubeIcon(iconModifier)
            BannerActionIcon.TELETEXT -> RetroTeletextIcon(iconModifier)
            BannerActionIcon.EPG -> RetroEpgGridIcon(iconModifier)
            BannerActionIcon.SETTINGS -> RetroSettingsBoxIcon(iconModifier)
        }
    }
}

/**
 * Icon 1: Classic DIRECTV blue/black program info lines card (leftmost icon in images 1 & 2).
 */
@Composable
private fun RetroInfoIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Dark screen background
        drawRect(Color(0xFF101926), Offset(1f, 1f), Size(w - 2f, h - 2f))
        // Left vertical cyan/blue strip ("INFO" bar like DIRECTV reference)
        drawRect(Color(0xFF3E7BC4), Offset(2f, 2f), Size(w * 0.28f, h - 4f))
        // Tiny white marks on left strip
        val dotX = w * 0.14f
        for (i in 0..3) {
            val y = h * (0.20f + i * 0.19f)
            drawRect(Color(0xFFEAF2FF), Offset(dotX - 2.5f, y), Size(5f, 3f))
        }
        // Horizontal program info bars on right
        val barLeft = w * 0.36f
        val barWidth = w * 0.56f
        for (i in 0..3) {
            val y = h * (0.18f + i * 0.20f)
            val color = if (i == 0) Color(0xFFF0D259) else Color(0xFFD8E0EC)
            drawRect(color, Offset(barLeft, y), Size(if (i == 3) barWidth * 0.72f else barWidth, h * 0.11f))
        }
    }
}

/**
 * Icon 2: Retro late-90s DIRECTV signal & bitrate statistics meter icon.
 */
@Composable
private fun RetroStatsMeterIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Dark CRT monitor frame
        drawRect(Color(0xFF0E1D1B), Offset(1f, 1f), Size(w - 2f, h - 2f))
        // Subtle green gridlines
        drawLine(Color(0xFF1F423B), Offset(2f, h * 0.35f), Offset(w - 2f, h * 0.35f), strokeWidth = 1f)
        drawLine(Color(0xFF1F423B), Offset(2f, h * 0.65f), Offset(w - 2f, h * 0.65f), strokeWidth = 1f)

        // 4 ascending retro telemetry bars
        val barW = w * 0.14f
        val gap = w * 0.06f
        val startX = w * 0.12f
        val heights = listOf(0.32f, 0.56f, 0.44f, 0.78f)
        val colors = listOf(
            Color(0xFF39B56B),
            Color(0xFF4CC97E),
            Color(0xFF4FA8E8),
            Color(0xFFFBE168),
        )
        heights.forEachIndexed { idx, frac ->
            val bh = (h - 6f) * frac
            val x = startX + idx * (barW + gap)
            drawRect(
                color = colors[idx],
                topLeft = Offset(x, h - 3f - bh),
                size = Size(barW, bh),
            )
        }
        // Crisp bright signal trend line on top
        val linePath = Path().apply {
            moveTo(w * 0.12f, h * 0.56f)
            lineTo(w * 0.38f, h * 0.34f)
            lineTo(w * 0.60f, h * 0.46f)
            lineTo(w * 0.86f, h * 0.18f)
        }
        drawPath(linePath, Color(0xFFEAF7FF), style = Stroke(width = 1.8f, cap = StrokeCap.Round))
    }
}

/**
 * Icon 3: Classic DIRECTV speaker & sound waves icon (audio language selector).
 */
@Composable
private fun RetroAudioIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Deep blue/teal background tile like image 1's 2nd icon
        drawRect(Color(0xFF10243A), Offset(1f, 1f), Size(w - 2f, h - 2f))
        // Cyan highlight frame
        drawRect(Color(0xFF2E7BA8), Offset(3f, 3f), Size(w - 6f, h - 6f))
        // Speaker cone
        val speakerPath = Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.54f, h * 0.20f)
            lineTo(w * 0.54f, h * 0.80f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.62f)
            close()
        }
        drawPath(speakerPath, Color(0xFFEAF3FA))
        drawPath(speakerPath, Color(0xFF0C1520), style = Stroke(width = 1.5f))

        // Sound waves
        drawArc(
            color = Color(0xFFFBE168),
            startAngle = -50f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(w * 0.46f, h * 0.28f),
            size = Size(w * 0.26f, h * 0.44f),
            style = Stroke(width = 2.6f, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color(0xFFD6F1FF),
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.54f, h * 0.16f),
            size = Size(w * 0.34f, h * 0.68f),
            style = Stroke(width = 2.4f, cap = StrokeCap.Round),
        )
    }
}

/**
 * Icon 3: Classic DIRECTV 3D "ABC / CC" cube block icon (subtitle/caption language selector).
 */
@Composable
private fun RetroSubtitleCubeIcon(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Top face of 3D cube
            val topFace = Path().apply {
                moveTo(w * 0.50f, h * 0.06f)
                lineTo(w * 0.90f, h * 0.26f)
                lineTo(w * 0.50f, h * 0.46f)
                lineTo(w * 0.10f, h * 0.26f)
                close()
            }
            // Left face
            val leftFace = Path().apply {
                moveTo(w * 0.10f, h * 0.26f)
                lineTo(w * 0.50f, h * 0.46f)
                lineTo(w * 0.50f, h * 0.92f)
                lineTo(w * 0.10f, h * 0.72f)
                close()
            }
            // Right face
            val rightFace = Path().apply {
                moveTo(w * 0.90f, h * 0.26f)
                lineTo(w * 0.90f, h * 0.72f)
                lineTo(w * 0.50f, h * 0.92f)
                lineTo(w * 0.50f, h * 0.46f)
                close()
            }
            drawPath(topFace, Color(0xFFDCE3EC))
            drawPath(leftFace, Color(0xFF9EA7B5))
            drawPath(rightFace, Color(0xFF6B7482))

            drawPath(topFace, Color(0xFF141820), style = Stroke(1.4f))
            drawPath(leftFace, Color(0xFF141820), style = Stroke(1.4f))
            drawPath(rightFace, Color(0xFF141820), style = Stroke(1.4f))
        }
        Text(
            text = "CC",
            color = Color(0xFF0A0D12),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/**
 * Icon 5: Classic TV Teletext screen icon (black CRT lines + Red/Green/Yellow/Blue Fastext bars).
 */
@Composable
private fun RetroTeletextIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Dark CRT frame
        drawRect(Color(0xFF0B0E14), Offset(1f, 1f), Size(w - 2f, h - 2f))
        drawRect(Color(0xFF4F5A6A), Offset(1f, 1f), Size(w - 2f, h - 2f), style = Stroke(1.3f))
        // Top teletext header bar (yellow page number block + cyan title)
        drawRect(Color(0xFFFFEE20), Offset(3.5f, 3.5f), Size(w * 0.25f, h * 0.14f))
        drawRect(Color(0xFF20F0F8), Offset(w * 0.34f, 3.5f), Size(w * 0.56f, h * 0.14f))
        // Classic horizontal text lines
        val lineYs = listOf(0.32f, 0.48f, 0.64f)
        val lineWidths = listOf(0.78f, 0.64f, 0.72f)
        lineYs.forEachIndexed { idx, yFrac ->
            drawRect(
                color = if (idx == 0) Color(0xFFF4F7FA) else Color(0xFFC5D0DE),
                topLeft = Offset(3.5f, h * yFrac),
                size = Size((w - 7f) * lineWidths[idx], h * 0.09f),
            )
        }
        // Bottom 4 Fastext RGBY color bars
        val barColors = listOf(
            Color(0xFFFF2424),
            Color(0xFF18E830),
            Color(0xFFFFEE20),
            Color(0xFF2E6BFF),
        )
        val segW = (w - 9f) / 4f
        barColors.forEachIndexed { idx, c ->
            drawRect(
                color = c,
                topLeft = Offset(3f + idx * (segW + 1f), h * 0.80f),
                size = Size(segW, h * 0.13f),
            )
        }
    }
}

/**
 * Icon 6: Classic DIRECTV EPG Guide grid icon.
 */
@Composable
private fun RetroEpgGridIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Dark border frame
        drawRect(Color(0xFF132238), Offset(1f, 1f), Size(w - 2f, h - 2f))
        // Header strip
        drawRect(Color(0xFF28558F), Offset(2f, 2f), Size(w - 4f, h * 0.22f))

        // 3 rows of EPG cells
        val rowTops = listOf(0.28f, 0.52f, 0.76f)
        val rowH = h * 0.19f
        rowTops.forEachIndexed { idx, topFrac ->
            val y = h * topFrac
            // Channel stub
            drawRect(Color(0xFFC5CDD8), Offset(2f, y), Size(w * 0.24f, rowH))
            // Program blocks
            val block1Color = if (idx == 1) Color(0xFFEBC944) else Color(0xFF4772A8)
            val block2Color = if (idx == 0) Color(0xFF5D88BD) else Color(0xFF3A5E8C)
            val split = if (idx == 1) 0.68f else 0.56f
            drawRect(block1Color, Offset(w * 0.28f, y), Size(w * (split - 0.30f), rowH))
            drawRect(block2Color, Offset(w * split, y), Size(w * (0.96f - split), rowH))
        }
    }
}

/**
 * Icon 5: Classic DIRECTV brushed-steel receiver / settings icon (rightmost icon in images 1 & 2).
 */
@Composable
private fun RetroSettingsBoxIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Metallic receiver body
        drawRoundRect(
            color = Color(0xFF505966),
            topLeft = Offset(2f, h * 0.12f),
            size = Size(w - 4f, h * 0.76f),
            cornerRadius = CornerRadius(2f, 2f),
        )
        drawRect(Color(0xFF1A202A), Offset(2f, h * 0.12f), Size(w - 4f, h * 0.76f), style = Stroke(1.6f))
        // Top highlight bezel
        drawLine(Color(0xFFB8C1CC), Offset(3f, h * 0.16f), Offset(w - 3f, h * 0.16f), strokeWidth = 1.5f)
        // Front display screen
        drawRect(Color(0xFF15293F), Offset(w * 0.14f, h * 0.30f), Size(w * 0.48f, h * 0.36f))
        // Green power LED + white indicator
        drawCircle(Color(0xFF5CE072), radius = 3.2f, center = Offset(w * 0.78f, h * 0.38f))
        // Knob / slider lines
        drawRect(Color(0xFFD6DDE6), Offset(w * 0.70f, h * 0.56f), Size(w * 0.18f, h * 0.12f))
        // Signal bars inside mini screen
        drawRect(Color(0xFFEBC944), Offset(w * 0.20f, h * 0.48f), Size(w * 0.08f, h * 0.12f))
        drawRect(Color(0xFFEBC944), Offset(w * 0.32f, h * 0.42f), Size(w * 0.08f, h * 0.18f))
        drawRect(Color(0xFFEBC944), Offset(w * 0.44f, h * 0.36f), Size(w * 0.08f, h * 0.24f))
    }
}

/**
 * Tiny classic blue speaker badge shown in the DIRECTV banner next to the audio language (Image 1).
 */
@Composable
fun RetroMiniSpeakerIndicator(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp, 18.dp)) {
        val w = size.width
        val h = size.height
        val speakerPath = Path().apply {
            moveTo(w * 0.08f, h * 0.36f)
            lineTo(w * 0.30f, h * 0.36f)
            lineTo(w * 0.54f, h * 0.14f)
            lineTo(w * 0.54f, h * 0.86f)
            lineTo(w * 0.30f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
        }
        drawPath(speakerPath, Color(0xFF28558F))
        drawArc(
            color = Color(0xFF1F4578),
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.50f, h * 0.24f),
            size = Size(w * 0.26f, h * 0.52f),
            style = Stroke(width = 2f, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color(0xFF3E78BA),
            startAngle = -50f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(w * 0.60f, h * 0.12f),
            size = Size(w * 0.32f, h * 0.76f),
            style = Stroke(width = 1.8f, cap = StrokeCap.Round),
        )
    }
}
