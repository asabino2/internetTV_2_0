package com.retrotv.directiptv.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Authentic 2003 SKY Latin America (SKY Brasil / SKY México / OpenTV) OSD & Menu palette.
 */
object SkyLaColors {
    // Swirling deep sapphire-to-midnight OpenTV wave background (Image 2)
    val WaveTopBright = Color(0xFF0A78E6)
    val WaveMidBlue = Color(0xFF0545A6)
    val WaveDeepNavy = Color(0xFF02205C)
    val WaveBottomMidnight = Color(0xFF01133B)

    // Deep OpenTV cobalt-navy OSD / message / panel surfaces (Image 1, Image 2 & Video)
    val OsdNavy = Color(0xEB05337A)
    val OsdNavySolid = Color(0xFF05337A)
    val OsdNavyDark = Color(0xFF03235A)
    val OsdNavyDeep = Color(0xFF021A46)
    val OsdPanelSurface = Color(0xCC063782)
    val OsdPanelBorder = Color(0xFF2264BC)
    val OsdBevelLight = Color(0xFFD8ECFF)
    val OsdBevelDark = Color(0xFF01102E)

    // Signature SKY Latin America 2003 Amber-Gold / Yellow-Orange accents
    val AmberGold = Color(0xFFF5A623)
    val AmberGoldBright = Color(0xFFFFC845)
    val FocusTextGold = Color(0xFFFFE28A)
    val FocusRowBg = Color(0xFF02225A)
    val FocusRowBorder = Color(0xFFE6F3FF)

    // Text colors
    val TextWhite = Color(0xFFFFFFFF)
    val TextIceBlue = Color(0xFF9AC9FA)
    val TextMutedBlue = Color(0xFF7EB4EC)

    // Alert / Error
    val AlertRed = Color(0xFF9E1B24)
    val InputBg = Color(0xFF031E50)
}

val SkyLaOsdBrush: Brush
    get() = Brush.verticalGradient(
        colors = listOf(
            Color(0xF0083C8C),
            Color(0xF2053178),
            Color(0xF503255E),
        )
    )

val SkyLaPanelBrush: Brush
    get() = Brush.verticalGradient(
        colors = listOf(
            Color(0xE6083E8E),
            Color(0xE6053175),
        )
    )

/**
 * Full-screen swirling sapphire-to-midnight SKY Latin America 2003 (OpenTV) wave backdrop (Image 2).
 */
@Composable
fun SkyLaBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        SkyLaColors.WaveTopBright,
                        SkyLaColors.WaveMidBlue,
                        SkyLaColors.WaveDeepNavy,
                        SkyLaColors.WaveBottomMidnight,
                    )
                )
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Iconic luminous top-left sweeping sky wave
            val topWave = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.72f, 0f)
                quadraticTo(w * 0.42f, h * 0.24f, 0f, h * 0.42f)
                close()
            }
            drawPath(
                path = topWave,
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x6640B8FF),
                        Color(0x281878E8),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.18f, h * 0.10f),
                    radius = w * 0.65f,
                ),
            )

            // Secondary sweeping satin-blue mid-screen ribbon wave
            val midWave = Path().apply {
                moveTo(0f, h * 0.34f)
                quadraticTo(w * 0.48f, h * 0.14f, w, h * 0.40f)
                lineTo(w, h * 0.68f)
                quadraticTo(w * 0.52f, h * 0.44f, 0f, h * 0.62f)
                close()
            }
            drawPath(
                path = midWave,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0x22000E36),
                        Color(0x381A82F0),
                        Color(0x18001548),
                    )
                ),
            )

            // Subtle sweeping arc highlight
            drawArc(
                color = Color(0x3370C4FF),
                startAngle = 195f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(-w * 0.12f, h * 0.18f),
                size = Size(w * 1.24f, h * 0.92f),
                style = Stroke(width = 3.5f),
            )
        }
        content()
    }
}

/**
 * Signature SKY Latin America 2003 golden-amber circle ring indicator (`◯`), used in the OSD left column
 * and focused menu selection bar (Video & Image 2).
 */
@Composable
fun SkyLaGoldRing(
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeW = this.size.minDimension * 0.24f
        drawCircle(
            color = SkyLaColors.OsdNavyDeep,
            radius = this.size.minDimension / 2f - strokeW / 2f,
        )
        drawCircle(
            color = SkyLaColors.AmberGoldBright,
            radius = this.size.minDimension / 2f - strokeW / 2f,
            style = Stroke(width = strokeW),
        )
    }
}

/**
 * Signature SKY Latin America 2003 amber-gold directional triangle (`▲`, `▼`, `◄`, `►`).
 */
@Composable
fun SkyLaTriangle(
    direction: SkyLaArrowDir,
    size: Dp = 12.dp,
    color: Color = SkyLaColors.AmberGold,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            when (direction) {
                SkyLaArrowDir.UP -> {
                    moveTo(w * 0.5f, h * 0.12f)
                    lineTo(w * 0.90f, h * 0.88f)
                    lineTo(w * 0.10f, h * 0.88f)
                    close()
                }
                SkyLaArrowDir.DOWN -> {
                    moveTo(w * 0.10f, h * 0.12f)
                    lineTo(w * 0.90f, h * 0.12f)
                    lineTo(w * 0.5f, h * 0.88f)
                    close()
                }
                SkyLaArrowDir.LEFT -> {
                    moveTo(w * 0.86f, h * 0.12f)
                    lineTo(w * 0.86f, h * 0.88f)
                    lineTo(w * 0.14f, h * 0.50f)
                    close()
                }
                SkyLaArrowDir.RIGHT -> {
                    moveTo(w * 0.14f, h * 0.12f)
                    lineTo(w * 0.86f, h * 0.50f)
                    lineTo(w * 0.14f, h * 0.88f)
                    close()
                }
            }
        }
        drawPath(path, color)
    }
}

enum class SkyLaArrowDir { UP, DOWN, LEFT, RIGHT }

/**
 * Signature SKY Latin America 2003 golden-amber circular badge with "+" (`⊕ Sinopsis`) or "?" (`? Ayuda`).
 */
@Composable
fun SkyLaActionCircleBadge(
    symbol: String,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        SkyLaColors.AmberGoldBright,
                        SkyLaColors.AmberGold,
                        Color(0xFFC87A08),
                    )
                )
            )
            .border(1.dp, Color(0xCCFFEBB3), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            color = SkyLaColors.OsdNavyDeep,
            fontSize = if (size >= 22.dp) 14.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/**
 * Authentic white circular rating badge from the SKY Latin America 2003 OSD banner (e.g. `PG13`, `PG`, `L`).
 */
@Composable
fun SkyLaRatingCircle(
    rating: String,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier,
) {
    val compact = rating.trim()
        .uppercase()
        .let { r ->
            when {
                r.length <= 4 -> r
                r.contains("18") -> "18"
                r.contains("16") -> "16"
                r.contains("14") -> "14"
                r.contains("13") -> "PG13"
                r.contains("12") -> "12"
                r.contains("10") -> "10"
                r.contains("PG") -> "PG"
                r.contains("TV") -> r.take(4)
                else -> "L"
            }
        }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.5.dp, Color(0xFF9AC9FA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = compact,
            color = SkyLaColors.OsdNavyDeep,
            fontSize = if (compact.length >= 4) 10.sp else 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

/**
 * Iconic top-row rounded-square icon tile from Image 2 (deep navy rounded box with crisp white 2dp outline).
 */
@Composable
fun SkyLaTopIconTile(
    kind: SkyLaMenuIconKind,
    active: Boolean,
    size: Dp = 62.dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                if (active) {
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0E56BD), Color(0xFF042A6E))
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF063888), Color(0xFF032158))
                    )
                }
            )
            .border(
                width = if (active) 2.5.dp else 2.dp,
                color = if (active) SkyLaColors.AmberGoldBright else Color.White,
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            SkyLaMenuIconKind.MAIL -> {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRect(Color.White, Offset(0f, h * 0.16f), Size(w, h * 0.68f))
                    val flap = Path().apply {
                        moveTo(0f, h * 0.16f)
                        lineTo(w * 0.5f, h * 0.56f)
                        lineTo(w, h * 0.16f)
                    }
                    drawPath(flap, SkyLaColors.OsdNavySolid, style = Stroke(width = 3.2f))
                }
            }
            SkyLaMenuIconKind.CHANNEL -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    SkyLaTriangle(SkyLaArrowDir.UP, size = 14.dp, color = SkyLaColors.AmberGoldBright)
                    Text(
                        text = "TV",
                        color = SkyLaColors.TextWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    SkyLaTriangle(SkyLaArrowDir.DOWN, size = 14.dp, color = SkyLaColors.AmberGoldBright)
                }
            }
            SkyLaMenuIconKind.WRENCH -> {
                Canvas(modifier = Modifier.size(size * 0.58f)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawLine(
                        color = Color.White,
                        start = Offset(w * 0.25f, h * 0.25f),
                        end = Offset(w * 0.80f, h * 0.80f),
                        strokeWidth = w * 0.22f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(Color.White, radius = w * 0.24f, center = Offset(w * 0.28f, h * 0.28f))
                    drawCircle(SkyLaColors.OsdNavySolid, radius = w * 0.11f, center = Offset(w * 0.20f, h * 0.20f))
                }
            }
            SkyLaMenuIconKind.HELP -> {
                Text(
                    text = "?",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            SkyLaMenuIconKind.BRAND -> {
                Text(
                    text = "NEO",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                )
            }
            SkyLaMenuIconKind.SATELLITE -> {
                Canvas(modifier = Modifier.size(size * 0.58f)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawArc(
                        color = Color.White,
                        startAngle = 25f,
                        sweepAngle = 155f,
                        useCenter = false,
                        topLeft = Offset(w * 0.10f, h * 0.12f),
                        size = Size(w * 0.68f, h * 0.62f),
                        style = Stroke(width = 5.5f, cap = StrokeCap.Round),
                    )
                    drawLine(Color.White, Offset(w * 0.44f, h * 0.44f), Offset(w * 0.72f, h * 0.20f), strokeWidth = 3.2f)
                    drawCircle(SkyLaColors.AmberGoldBright, radius = 4f, center = Offset(w * 0.74f, h * 0.18f))
                    drawLine(Color.White, Offset(w * 0.36f, h * 0.66f), Offset(w * 0.22f, h * 0.90f), strokeWidth = 4f)
                    drawLine(Color.White, Offset(w * 0.36f, h * 0.66f), Offset(w * 0.54f, h * 0.90f), strokeWidth = 4f)
                }
            }
        }
    }
}

enum class SkyLaMenuIconKind { MAIL, CHANNEL, WRENCH, HELP, BRAND, SATELLITE }

/**
 * Iconic bottom-right italicized white watermark matching the `SKY` corner logo in Image 2.
 */
@Composable
fun SkyLaBrandWatermark(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "NEO",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            letterSpacing = 1.sp,
        )
        Text(
            text = "TV",
            color = SkyLaColors.AmberGoldBright,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
        )
    }
}
