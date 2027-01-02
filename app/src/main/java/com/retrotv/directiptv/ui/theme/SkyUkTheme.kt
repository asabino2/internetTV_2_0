package com.retrotv.directiptv.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.R

/**
 * Authentic early-2000s Sky Digital (SKY UK / OpenTV Sky Guide) On-Screen Display palette.
 */
object SkyUkColors {
    // Full-screen luminous sky-blue cloud gradient
    val BackdropTopLeft = Color(0xFF4F9CF5)
    val BackdropMid = Color(0xFF88C4FC)
    val BackdropGlow = Color(0xFFD6ECFF)
    val BackdropBottomRight = Color(0xFFF3F8FF)

    // Vivid Sky Digital header & footer blue
    val HeaderBlueLeft = Color(0xFF005ED9)
    val HeaderBlueMid = Color(0xFF0C82F8)
    val HeaderBlueRight = Color(0xFF046EE8)
    val HeaderStripeDark = Color(0xFF00329E)
    val FooterLightBand = Color(0xFF4EA6FF)

    // Deep royal Sky blue bars (menu rows, EPG cells, Search & Scan middle band)
    val RoyalBlue = Color(0xFF0028B5)
    val RoyalBlueBright = Color(0xFF0538DC)
    val RoyalBlueDark = Color(0xFF001B7D)
    val RoyalBlueAlt = Color(0xFF0231C8)
    val RoyalBlueEdge = Color(0xFF001356)

    // Search & Scan banner white top/bottom strips
    val BannerWhiteTop = Color(0xFFF7FAFF)
    val BannerWhiteBottom = Color(0xFFDFEAFA)
    val BannerHeaderText = Color(0xFF163D8F)
    val BannerTimeText = Color(0xFF285AA8)
    val BannerNextText = Color(0xFFA0DAFF)

    // Iconic Sky Digital Yellow focus highlight bar
    val FocusYellowTop = Color(0xFFFFE43A)
    val FocusYellowMid = Color(0xFFFFCC00)
    val FocusYellowBottom = Color(0xFFF2AE00)
    val FocusYellowBorder = Color(0xFFFFF5B5)
    val FocusTextDark = Color(0xFF081433)

    // Text & divider colors
    val TextWhite = Color(0xFFFFFFFF)
    val TextIceBlue = Color(0xFFBCE2FF)
    val TextNavy = Color(0xFF04257A)
    val DividerWhite = Color(0xE6FFFFFF)
    val DividerLightBlue = Color(0xFF88BDF5)

    // Orange-gold diamond arrow indicator (Search & Scan footer)
    val DiamondOuter = Color(0xFFF59300)
    val DiamondInner = Color(0xFFFFE45C)

    // Classic Sky UK 4-color interactive / legend dots
    val KeyRed = Color(0xFFE02020)
    val KeyGreen = Color(0xFF22B844)
    val KeyYellow = Color(0xFFFFD014)
    val KeyBlue = Color(0xFF0038C8)

    // Error / Alert red
    val AlertRed = Color(0xFFB81824)
    val InputBg = Color(0xFFF7FBFF)
    val CardSurface = Color(0xD9EAF4FF)
}

val SkyRoyalRowBrush: Brush
    get() = Brush.verticalGradient(
        colors = listOf(
            SkyUkColors.RoyalBlueBright,
            SkyUkColors.RoyalBlue,
            SkyUkColors.RoyalBlueDark,
        )
    )

val SkyRoyalBannerBrush: Brush
    get() = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF001FA8),
            Color(0xFF0034DC),
            Color(0xFF0048F4),
            Color(0xFF0030CC),
            Color(0xFF001B98),
        )
    )

val SkyYellowHighlightBrush: Brush
    get() = Brush.verticalGradient(
        colors = listOf(
            SkyUkColors.FocusYellowTop,
            SkyUkColors.FocusYellowMid,
            SkyUkColors.FocusYellowBottom,
        )
    )

val SkyWhiteStripBrush: Brush
    get() = Brush.verticalGradient(
        colors = listOf(
            SkyUkColors.BannerWhiteTop,
            Color(0xFFEEF4FC),
            SkyUkColors.BannerWhiteBottom,
        )
    )

/**
 * Full-screen early-2000s Sky Digital sky-blue cloud/light-wave background canvas.
 */
@Composable
fun SkyUkBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        SkyUkColors.BackdropTopLeft,
                        SkyUkColors.BackdropMid,
                        SkyUkColors.BackdropGlow,
                        SkyUkColors.BackdropBottomRight,
                    )
                )
            ),
    ) {
        // Subtle diagonal cloud light streaks & soft orbital curve
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft diagonal luminous cloud sweep
            val cloudPath = Path().apply {
                moveTo(0f, h * 0.72f)
                lineTo(w, h * 0.12f)
                lineTo(w, h * 0.56f)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = cloudPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x38FFFFFF),
                        Color(0x52FFFFFF),
                        Color(0x18FFFFFF),
                    )
                ),
            )

            // Secondary subtle glow sweep
            val upperStreak = Path().apply {
                moveTo(w * 0.18f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.24f)
                lineTo(w * 0.35f, h * 0.44f)
                close()
            }
            drawPath(
                path = upperStreak,
                color = Color(0x22FFFFFF),
            )
        }
        content()
    }
}

/**
 * Authentic early-2000s Sky Digital top header bar with the white left brand box,
 * vivid azure-blue banner, sweeping curved orbital arc lines, and vertical deep-blue accent stripe.
 */
@Composable
fun SkyUkHeaderBar(
    brandSubLabel: String,
    height: Dp = 94.dp,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left white brand box (matching the "sky guide" corner box in Images 2 & 3)
            Column(
                modifier = Modifier
                    .width(156.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFF3F7FD),
                                Color(0xFFE3ECF8),
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "Internet TV Neo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(44.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = brandSubLabel,
                    color = Color(0xFFC45B1A),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Right vivid Sky Digital blue banner with curved orbital arcs
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                SkyUkColors.HeaderBlueLeft,
                                SkyUkColors.HeaderBlueMid,
                                SkyUkColors.HeaderBlueRight,
                            )
                        )
                    ),
            ) {
                // Iconic sweeping orbital arcs + right-side dark vertical stripe
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Right-side deep cobalt accent bar (like Images 2 & 3)
                    drawRect(
                        color = SkyUkColors.HeaderStripeDark,
                        topLeft = Offset(w - 58f, 0f),
                        size = Size(14f, h),
                    )
                    drawRect(
                        color = Color(0x5575BFFF),
                        topLeft = Offset(w - 44f, 0f),
                        size = Size(44f, h),
                    )

                    // Curved sweeping orbital arc 1
                    drawArc(
                        color = Color(0x7099D6FF),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(w * 0.22f, h * 0.08f),
                        size = Size(w * 0.82f, h * 2.4f),
                        style = Stroke(width = 2.4f),
                    )
                    // Curved sweeping orbital arc 2
                    drawArc(
                        color = Color(0x45FFFFFF),
                        startAngle = 205f,
                        sweepAngle = 125f,
                        useCenter = false,
                        topLeft = Offset(w * 0.34f, h * 0.26f),
                        size = Size(w * 0.72f, h * 2.1f),
                        style = Stroke(width = 1.6f),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 34.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }

        // Crisp white horizontal divider + subtle sky shadow below header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x66003099)),
        )
    }
}

/**
 * Authentic early-2000s Sky Digital bottom footer bar with orbital arcs and optional yellow SELECT pill.
 */
@Composable
fun SkyUkFooterBar(
    height: Dp = 50.dp,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color(0xBBFFFFFF)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF005BD4),
                            Color(0xFF0C80F2),
                            Color(0xFF0064DF),
                        )
                    )
                ),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // Lighter top ribbon inside footer (like Image 2)
                drawRect(
                    color = Color(0x4580C8FF),
                    topLeft = Offset(w * 0.14f, 0f),
                    size = Size(w * 0.80f, h * 0.56f),
                )
                // Right vertical deep blue accent edge
                drawRect(
                    color = SkyUkColors.HeaderStripeDark,
                    topLeft = Offset(w - 54f, 0f),
                    size = Size(12f, h),
                )
                // Bottom sweeping orbital arc
                drawArc(
                    color = Color(0x66A8DCFF),
                    startAngle = 15f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.04f, -h * 1.4f),
                    size = Size(w * 0.44f, h * 2.5f),
                    style = Stroke(width = 2.0f),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * Sky Digital orange-gold directional diamond indicator from the Search & Scan banner footer (Image 1).
 */
@Composable
fun SkyDiamondIndicator(
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val outer = Path().apply {
            moveTo(w * 0.5f, 1f)
            lineTo(w - 1f, h * 0.5f)
            lineTo(w * 0.5f, h - 1f)
            lineTo(1f, h * 0.5f)
            close()
        }
        val inner = Path().apply {
            moveTo(w * 0.5f, h * 0.24f)
            lineTo(w * 0.76f, h * 0.5f)
            lineTo(w * 0.5f, h * 0.76f)
            lineTo(w * 0.24f, h * 0.5f)
            close()
        }
        drawPath(outer, SkyUkColors.DiamondOuter)
        drawPath(inner, SkyUkColors.DiamondInner)
    }
}

/**
 * Classic yellow boxed keycap badge (e.g. "SELECT") seen in the bottom bar of Image 3.
 */
@Composable
fun SkySelectBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(SkyYellowHighlightBrush)
            .border(1.5.dp, Color.White)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = SkyUkColors.FocusTextDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
        )
    }
}

/**
 * Compact colored square dot used in Sky UK EPG bottom legend (Red, Green, Yellow, Blue).
 */
@Composable
fun SkyColorKeyDot(
    color: Color,
    size: Dp = 13.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color)
            .border(1.dp, Color(0x88001A5C)),
    )
}
