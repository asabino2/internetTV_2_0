package com.retrotv.directiptv.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.AppStrings
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.teletext.TeletextCell
import com.retrotv.directiptv.teletext.TeletextPage
import com.retrotv.directiptv.teletext.TeletextPalette
import com.retrotv.directiptv.teletext.TeletextUiSnapshot
import com.retrotv.directiptv.teletext.TeletextZoomMode
import com.retrotv.directiptv.ui.theme.AppTheme
import com.retrotv.directiptv.ui.theme.LocalAppTheme
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.SkyLaColors
import com.retrotv.directiptv.ui.theme.SkyLaOsdBrush
import com.retrotv.directiptv.ui.theme.SkyRoyalRowBrush
import com.retrotv.directiptv.ui.theme.SkyUkColors
import com.retrotv.directiptv.ui.theme.SkyYellowHighlightBrush
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel
import kotlinx.coroutines.delay

enum class TeletextToolbarAction {
    FASTEXT_RED,
    FASTEXT_GREEN,
    FASTEXT_YELLOW,
    FASTEXT_BLUE,
    KEYPAD,
    INDEX,
    SUBPAGE_PREV,
    SUBPAGE_NEXT,
    HOLD,
    REVEAL,
    MIX,
    ZOOM,
    CLOSE,
}

/**
 * Fullscreen authentic 40x25 ETS 300 706 CRT Teletext viewer with:
 * - Full 8-color alpha & 2x3 mosaic (contiguous + separated) rendering
 * - Double-height characters, flashing text, conceal/reveal
 * - Fastext (Red/Green/Yellow/Blue) links, Index 100, Subpage stepping
 * - Hold (freeze), Mix (transparent over live TV), Zoom (Normal / Top 2x / Bottom 2x)
 * - Direct 0-9 page entry AND an on-screen D-pad keypad for minimalist Android TV remotes
 */
@Composable
fun TeletextFullscreenOverlay(
    snapshot: TeletextUiSnapshot,
    focusedToolbarIndex: Int,
    isKeypadOpen: Boolean,
    focusedKeypadIndex: Int,
    onToolbarAction: (TeletextToolbarAction) -> Unit,
    onKeypadDigitClick: (Int) -> Unit,
    onCloseKeypad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current

    // Classic 1 Hz Teletext flash blink phase
    var flashVisible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(550L)
            flashVisible = !flashVisible
        }
    }

    val backdropColor = if (snapshot.isTransparentMix) {
        Color(0x55000000)
    } else {
        Color(0xFF000000)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(backdropColor),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            // 1. Authentic 40x25 Teletext Screen Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (snapshot.isTransparentMix) Color.Transparent else Color.Black),
            ) {
                TeletextCrtGridCanvas(
                    snapshot = snapshot,
                    flashVisible = flashVisible,
                    strings = strings,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Classic Compact Bottom Teletext Control Bar (D-pad Left/Right + OK or direct remote keys)
            TeletextControlBar(
                snapshot = snapshot,
                focusedIndex = focusedToolbarIndex,
                strings = strings,
                onAction = onToolbarAction,
            )
        }

        // 3. Optional On-Screen 3-Digit Page Keypad (for minimalist D-pad-only Android TV remotes)
        if (isKeypadOpen) {
            TeletextKeypadPopup(
                snapshot = snapshot,
                focusedKeyIndex = focusedKeypadIndex,
                strings = strings,
                onDigit = onKeypadDigitClick,
                onDismiss = onCloseKeypad,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
    }
}

@Composable
private fun TeletextCrtGridCanvas(
    snapshot: TeletextUiSnapshot,
    flashVisible: Boolean,
    strings: AppStrings,
    modifier: Modifier = Modifier,
) {
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val page = snapshot.currentPage
    val isTransparentMix = snapshot.isTransparentMix
    val isReveal = snapshot.isReveal

    // Determine visible row window based on Zoom mode
    val (startRow, rowCount) = when (snapshot.zoomMode) {
        TeletextZoomMode.NORMAL -> 0 to 25
        TeletextZoomMode.TOP_HALF -> 0 to 13
        TeletextZoomMode.BOTTOM_HALF -> 12 to 13
    }

    Canvas(modifier = modifier) {
        val totalW = size.width
        val totalH = size.height
        if (totalW <= 0f || totalH <= 0f) return@Canvas

        val cellW = totalW / 40f
        val cellH = totalH / rowCount.toFloat()

        // Configure monospace paint to fit cleanly inside each 40-column cell
        textPaint.textSize = (cellH * 0.84f).coerceAtLeast(8f)
        val measuredW = textPaint.measureText("M").coerceAtLeast(1f)
        val targetCharW = cellW * 0.86f
        textPaint.textScaleX = (targetCharW / measuredW).coerceIn(0.45f, 1.35f)
        val fm = textPaint.fontMetrics
        val baselineOffset = (cellH - fm.ascent - fm.descent) / 2f

        for (visualIdx in 0 until rowCount) {
            val rowIdx = startRow + visualIdx
            if (rowIdx !in 0..24) continue
            val yTop = visualIdx * cellH

            if (rowIdx == 0) {
                // Row 0: Classic live Teletext header bar (Page status + live broadcast header & clock)
                drawHeaderRow(
                    snapshot = snapshot,
                    yTop = yTop,
                    cellW = cellW,
                    cellH = cellH,
                    baselineOffset = baselineOffset,
                    flashVisible = flashVisible,
                    textPaint = textPaint,
                )
                continue
            }

            if (page == null) {
                // Searching indicator centered on screen while carousel cycles to requested page
                if (rowIdx == 11) {
                    drawCenteredBannerRow(
                        text = strings.formatTeletextSearching(snapshot.requestedPageNumber),
                        yTop = yTop,
                        cellW = cellW,
                        cellH = cellH,
                        baselineOffset = baselineOffset,
                        bgColor = Color(0xFF102A60),
                        fgColor = TeletextPalette.colorOf(TeletextPalette.YELLOW),
                        textPaint = textPaint,
                    )
                } else if (rowIdx == 13 && snapshot.availablePageNumbers.isNotEmpty()) {
                    val cachedHint = strings.formatTeletextCachedCount(snapshot.availablePageNumbers.size)
                    drawCenteredBannerRow(
                        text = cachedHint,
                        yTop = yTop,
                        cellW = cellW,
                        cellH = cellH,
                        baselineOffset = baselineOffset,
                        bgColor = Color(0xFF0A1424),
                        fgColor = TeletextPalette.colorOf(TeletextPalette.CYAN),
                        textPaint = textPaint,
                    )
                }
                continue
            }

            val rowCells = page.rows.getOrNull(rowIdx) ?: continue
            // If this row was suppressed by double-height on the row above (rowIdx - 1), skip drawing over it
            val prevRow = if (rowIdx in 2..23) page.rows.getOrNull(rowIdx - 1) else null
            val prevWasDoubleHeight = prevRow?.any { it.isDoubleHeight } == true
            if (prevWasDoubleHeight) continue

            drawTeletextDataRow(
                rowCells = rowCells,
                yTop = yTop,
                cellW = cellW,
                cellH = cellH,
                baselineOffset = baselineOffset,
                isTransparentMix = isTransparentMix,
                isReveal = isReveal,
                flashVisible = flashVisible,
                allowDoubleHeight = rowIdx in 1..22 && (visualIdx + 1) < rowCount,
                textPaint = textPaint,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeaderRow(
    snapshot: TeletextUiSnapshot,
    yTop: Float,
    cellW: Float,
    cellH: Float,
    baselineOffset: Float,
    flashVisible: Boolean,
    textPaint: Paint,
) {
    // Solid header bar strip for crisp legibility even in transparent mix mode
    drawRect(
        color = Color(0xDD000000),
        topLeft = Offset(0f, yTop),
        size = Size(cellW * 40f, cellH),
    )

    val pageSlotText = when {
        snapshot.isHold -> "HOLD"
        snapshot.digitBuffer.isNotEmpty() -> "P" + snapshot.digitBuffer.padEnd(3, '-')
        else -> "P${snapshot.requestedPageNumber}"
    }
    val pageSlotColor = when {
        snapshot.isHold -> TeletextPalette.colorOf(TeletextPalette.RED)
        snapshot.digitBuffer.isNotEmpty() -> TeletextPalette.colorOf(TeletextPalette.GREEN)
        snapshot.currentPage == null && !flashVisible -> TeletextPalette.colorOf(TeletextPalette.WHITE)
        snapshot.currentPage == null -> TeletextPalette.colorOf(TeletextPalette.YELLOW)
        else -> TeletextPalette.colorOf(TeletextPalette.YELLOW)
    }

    val subStr = if (snapshot.availableSubpages.size > 1) {
        "${snapshot.activeSubpageIndex + 1}/${snapshot.availableSubpages.size}"
    } else {
        ""
    }
    val leftBanner = (pageSlotText + " " + subStr).padEnd(8, ' ').take(8)
    val liveHeader = snapshot.liveHeaderText.ifBlank {
        snapshot.currentPage?.headerText.orEmpty()
    }.padEnd(32, ' ').take(32)

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        textPaint.color = pageSlotColor.toArgb()
        for (col in 0 until 8) {
            val ch = leftBanner[col]
            if (ch != ' ') {
                nc.drawText(ch.toString(), (col + 0.5f) * cellW, yTop + baselineOffset, textPaint)
            }
        }
        for (i in 0 until 32) {
            val col = 8 + i
            val ch = liveHeader[i]
            if (ch != ' ') {
                // Classic yellow clock on last 8 columns, white on title
                textPaint.color = if (col >= 32) {
                    TeletextPalette.colorOf(TeletextPalette.YELLOW).toArgb()
                } else {
                    TeletextPalette.colorOf(TeletextPalette.WHITE).toArgb()
                }
                nc.drawText(ch.toString(), (col + 0.5f) * cellW, yTop + baselineOffset, textPaint)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCenteredBannerRow(
    text: String,
    yTop: Float,
    cellW: Float,
    cellH: Float,
    baselineOffset: Float,
    bgColor: Color,
    fgColor: Color,
    textPaint: Paint,
) {
    val trimmed = text.take(38)
    val startCol = ((40 - trimmed.length) / 2).coerceAtLeast(1)
    drawRect(
        color = bgColor,
        topLeft = Offset((startCol - 1) * cellW, yTop),
        size = Size((trimmed.length + 2) * cellW, cellH),
    )
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        textPaint.color = fgColor.toArgb()
        for (i in trimmed.indices) {
            val ch = trimmed[i]
            if (ch != ' ') {
                nc.drawText(ch.toString(), (startCol + i + 0.5f) * cellW, yTop + baselineOffset, textPaint)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTeletextDataRow(
    rowCells: List<TeletextCell>,
    yTop: Float,
    cellW: Float,
    cellH: Float,
    baselineOffset: Float,
    isTransparentMix: Boolean,
    isReveal: Boolean,
    flashVisible: Boolean,
    allowDoubleHeight: Boolean,
    textPaint: Paint,
) {
    val rowHasDoubleHeight = allowDoubleHeight && rowCells.any { it.isDoubleHeight }
    val bgHeight = if (rowHasDoubleHeight) cellH * 2f else cellH

    // Pass 1: Draw cell backgrounds
    for (col in 0 until minOf(40, rowCells.size)) {
        val cell = rowCells[col]
        if (isTransparentMix && cell.bg == TeletextPalette.BLACK && !cell.isBoxed) {
            continue
        }
        val bgColor = if (isTransparentMix && cell.bg == TeletextPalette.BLACK) {
            Color(0xB8000000)
        } else {
            TeletextPalette.colorOf(cell.bg)
        }
        drawRect(
            color = bgColor,
            topLeft = Offset(col * cellW, yTop),
            size = Size(cellW + 0.5f, bgHeight + 0.5f),
        )
    }

    // Pass 2: Draw foreground mosaics & text
    for (col in 0 until minOf(40, rowCells.size)) {
        val cell = rowCells[col]
        if (cell.isConcealed && !isReveal) continue
        if (cell.isFlash && !flashVisible) continue

        val fgColor = TeletextPalette.colorOf(cell.fg)
        val effectiveH = if (cell.isDoubleHeight && allowDoubleHeight) cellH * 2f else cellH
        val xLeft = col * cellW

        if (cell.isMosaic) {
            drawMosaicCell(
                bits = cell.mosaicBits,
                separated = cell.isSeparatedMosaic,
                xLeft = xLeft,
                yTop = yTop,
                cellW = cellW,
                cellH = effectiveH,
                color = fgColor,
            )
        } else if (cell.char != ' ') {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                textPaint.color = fgColor.toArgb()
                if (cell.isDoubleHeight && allowDoubleHeight) {
                    nc.save()
                    nc.translate(0f, yTop)
                    nc.scale(1f, 2f)
                    nc.drawText(cell.char.toString(), xLeft + cellW * 0.5f, baselineOffset, textPaint)
                    nc.restore()
                } else {
                    nc.drawText(cell.char.toString(), xLeft + cellW * 0.5f, yTop + baselineOffset, textPaint)
                }
            }
        }
    }
}

/**
 * Draws an ETS 300 706 2x3 mosaic block graphic (contiguous or separated).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMosaicCell(
    bits: Int,
    separated: Boolean,
    xLeft: Float,
    yTop: Float,
    cellW: Float,
    cellH: Float,
    color: Color,
) {
    if (bits == 0) return
    val subW = cellW / 2f
    val subH = cellH / 3f
    val padX = if (separated) (subW * 0.16f).coerceAtLeast(1f) else 0f
    val padY = if (separated) (subH * 0.16f).coerceAtLeast(1f) else 0f

    for (row in 0 until 3) {
        for (col in 0 until 2) {
            val bitIdx = row * 2 + col
            if ((bits and (1 shl bitIdx)) != 0) {
                drawRect(
                    color = color,
                    topLeft = Offset(xLeft + col * subW + padX, yTop + row * subH + padY),
                    size = Size(
                        (subW - padX * 2f + if (separated) 0f else 0.6f).coerceAtLeast(1f),
                        (subH - padY * 2f + if (separated) 0f else 0.6f).coerceAtLeast(1f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun TeletextControlBar(
    snapshot: TeletextUiSnapshot,
    focusedIndex: Int,
    strings: AppStrings,
    onAction: (TeletextToolbarAction) -> Unit,
) {
    val actions = TeletextToolbarAction.entries
    val safeFocus = focusedIndex.coerceIn(0, actions.lastIndex)
    val links = snapshot.currentPage?.fastextLinks ?: listOf(null, null, null, null)
    val theme = LocalAppTheme.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .border(1.5.dp, Color.White)
                        .background(SkyUkColors.HeaderBlueLeft)
                    AppTheme.SKY_LA_2003 -> Modifier
                        .border(1.5.dp, SkyLaColors.OsdPanelBorder)
                        .background(SkyLaOsdBrush)
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(Color(0xEE101620))
                        .directvRaisedBevel(thickness = 1.5.dp)
                }
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 4 Classic Fastext Color Buttons
        val fastextMeta = listOf(
            Triple(TeletextToolbarAction.FASTEXT_RED, Color(0xFFD62828), links.getOrNull(0)),
            Triple(TeletextToolbarAction.FASTEXT_GREEN, Color(0xFF1F9D3A), links.getOrNull(1)),
            Triple(TeletextToolbarAction.FASTEXT_YELLOW, Color(0xFFD4B516), links.getOrNull(2)),
            Triple(TeletextToolbarAction.FASTEXT_BLUE, Color(0xFF235AD1), links.getOrNull(3)),
        )
        fastextMeta.forEach { (action, dotColor, targetPage) ->
            val idx = action.ordinal
            val label = targetPage?.toString() ?: "•••"
            TeletextBarButton(
                label = label,
                dotColor = dotColor,
                focused = idx == safeFocus,
                active = false,
                onClick = { onAction(action) },
            )
        }

        Spacer(modifier = Modifier.width(3.dp))

        // Keypad (for entering 100..899 on minimalist remotes)
        TeletextBarButton(
            label = "123",
            focused = TeletextToolbarAction.KEYPAD.ordinal == safeFocus,
            active = snapshot.digitBuffer.isNotEmpty(),
            onClick = { onAction(TeletextToolbarAction.KEYPAD) },
        )

        // Index (Page 100)
        TeletextBarButton(
            label = "${strings.teletextIndexBtn} ${snapshot.initialPage}",
            focused = TeletextToolbarAction.INDEX.ordinal == safeFocus,
            active = false,
            onClick = { onAction(TeletextToolbarAction.INDEX) },
        )

        // Subpage navigation
        val subCount = snapshot.availableSubpages.size
        val subLabelPrev = if (subCount > 1) "◄ ${snapshot.activeSubpageIndex + 1}/$subCount" else "◄ Sub"
        TeletextBarButton(
            label = subLabelPrev,
            focused = TeletextToolbarAction.SUBPAGE_PREV.ordinal == safeFocus,
            active = subCount > 1,
            onClick = { onAction(TeletextToolbarAction.SUBPAGE_PREV) },
        )
        TeletextBarButton(
            label = "Sub ►",
            focused = TeletextToolbarAction.SUBPAGE_NEXT.ordinal == safeFocus,
            active = subCount > 1,
            onClick = { onAction(TeletextToolbarAction.SUBPAGE_NEXT) },
        )

        // Classic TV Teletext toggles: Hold, Reveal, Mix, Zoom, Exit
        TeletextBarButton(
            label = strings.teletextHoldBtn,
            focused = TeletextToolbarAction.HOLD.ordinal == safeFocus,
            active = snapshot.isHold,
            onClick = { onAction(TeletextToolbarAction.HOLD) },
        )
        TeletextBarButton(
            label = strings.teletextRevealBtn,
            focused = TeletextToolbarAction.REVEAL.ordinal == safeFocus,
            active = snapshot.isReveal,
            onClick = { onAction(TeletextToolbarAction.REVEAL) },
        )
        TeletextBarButton(
            label = strings.teletextMixBtn,
            focused = TeletextToolbarAction.MIX.ordinal == safeFocus,
            active = snapshot.isTransparentMix,
            onClick = { onAction(TeletextToolbarAction.MIX) },
        )
        val zoomLabel = when (snapshot.zoomMode) {
            TeletextZoomMode.NORMAL -> "${strings.teletextZoomBtn} 1x"
            TeletextZoomMode.TOP_HALF -> "${strings.teletextZoomBtn} ▲"
            TeletextZoomMode.BOTTOM_HALF -> "${strings.teletextZoomBtn} ▼"
        }
        TeletextBarButton(
            label = zoomLabel,
            focused = TeletextToolbarAction.ZOOM.ordinal == safeFocus,
            active = snapshot.zoomMode != TeletextZoomMode.NORMAL,
            onClick = { onAction(TeletextToolbarAction.ZOOM) },
        )

        Spacer(modifier = Modifier.weight(1f))

        // Compact hint showing ▲▼ page step
        Text(
            text = strings.teletextHintShort,
            color = Color(0xFFB5C2D2),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        TeletextBarButton(
            label = strings.teletextExitBtn,
            focused = TeletextToolbarAction.CLOSE.ordinal == safeFocus,
            active = false,
            onClick = { onAction(TeletextToolbarAction.CLOSE) },
        )
    }
}

@Composable
private fun TeletextBarButton(
    label: String,
    focused: Boolean,
    active: Boolean,
    dotColor: Color? = null,
    onClick: () -> Unit,
) {
    val theme = LocalAppTheme.current
    val bg = when (theme) {
        AppTheme.SKY_UK_2000S -> when {
            focused -> SkyUkColors.FocusYellowMid
            active -> SkyUkColors.HeaderBlueMid
            else -> SkyUkColors.RoyalBlue
        }
        AppTheme.SKY_LA_2003 -> when {
            focused -> SkyLaColors.FocusRowBg
            active -> Color(0xFF0A4CA8)
            else -> SkyLaColors.OsdNavyDark
        }
        AppTheme.DIRECTV_90S -> when {
            focused -> RetroColors.FocusGold
            active -> Color(0xFF28558F)
            else -> Color(0xFF242E3D)
        }
    }
    val fg = when {
        focused -> when (theme) {
            AppTheme.SKY_UK_2000S -> SkyUkColors.FocusTextDark
            AppTheme.SKY_LA_2003 -> SkyLaColors.FocusTextGold
            AppTheme.DIRECTV_90S -> Color(0xFF0A0D12)
        }
        else -> Color(0xFFF0F4FA)
    }

    Row(
        modifier = Modifier
            .then(
                when {
                    focused -> Modifier.border(
                        2.dp,
                        when (theme) {
                            AppTheme.SKY_UK_2000S -> Color.White
                            AppTheme.SKY_LA_2003 -> SkyLaColors.FocusRowBorder
                            AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                        }
                    )
                    theme == AppTheme.SKY_UK_2000S -> Modifier.border(1.dp, Color(0x99FFFFFF))
                    theme == AppTheme.SKY_LA_2003 -> Modifier.border(1.dp, SkyLaColors.OsdPanelBorder)
                    else -> Modifier
                }
            )
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(dotColor)
                    .border(1.dp, Color(0xCC000000)),
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

/**
 * Retro on-screen numeric keypad for entering 3-digit Teletext pages (100..899)
 * using only a TV D-pad remote.
 * Key indices 0..11 map to: 1, 2, 3, 4, 5, 6, 7, 8, 9, CLR(9), 0(10), CLOSE(11).
 */
@Composable
private fun TeletextKeypadPopup(
    snapshot: TeletextUiSnapshot,
    focusedKeyIndex: Int,
    strings: AppStrings,
    onDigit: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "CLR", "0", "✕")
    val safeFocus = focusedKeyIndex.coerceIn(0, 11)
    val theme = LocalAppTheme.current

    Column(
        modifier = modifier
            .width(280.dp)
            .then(
                when (theme) {
                    AppTheme.SKY_UK_2000S -> Modifier
                        .border(2.dp, Color.White)
                        .background(SkyUkColors.BackdropMid)
                        .padding(5.dp)
                    AppTheme.SKY_LA_2003 -> Modifier
                        .border(1.5.dp, SkyLaColors.OsdBevelLight)
                        .background(SkyLaOsdBrush)
                        .padding(5.dp)
                    AppTheme.DIRECTV_90S -> Modifier
                        .background(RetroColors.PanelGrey)
                        .directvRaisedBevel(thickness = 2.5.dp)
                        .padding(5.dp)
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when (theme) {
                        AppTheme.SKY_UK_2000S -> SkyUkColors.HeaderBlueLeft
                        AppTheme.SKY_LA_2003 -> SkyLaColors.OsdNavyDeep
                        AppTheme.DIRECTV_90S -> RetroColors.DirectvNavy
                    }
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                text = strings.teletextKeypadTitle,
                color = when (theme) {
                    AppTheme.SKY_UK_2000S -> SkyUkColors.FocusYellowTop
                    AppTheme.SKY_LA_2003 -> SkyLaColors.AmberGoldBright
                    AppTheme.DIRECTV_90S -> RetroColors.FocusGoldBright
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .background(Color(0xFF0A0D12))
                .directvSunkenBevel(thickness = 2.dp)
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val display = if (snapshot.digitBuffer.isNotEmpty()) {
                "P " + snapshot.digitBuffer.padEnd(3, '_')
            } else {
                "P ${snapshot.requestedPageNumber}"
            }
            Text(
                text = display,
                color = TeletextPalette.colorOf(TeletextPalette.YELLOW),
                fontFamily = FontFamily.Monospace,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        for (row in 0 until 4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (col in 0 until 3) {
                    val idx = row * 3 + col
                    val focused = idx == safeFocus
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .then(
                                when (theme) {
                                    AppTheme.SKY_UK_2000S -> Modifier
                                        .background(if (focused) SkyYellowHighlightBrush else SkyRoyalRowBrush)
                                        .border(if (focused) 2.dp else 1.dp, Color.White)
                                    AppTheme.SKY_LA_2003 -> Modifier
                                        .background(if (focused) SkyLaColors.FocusRowBg else SkyLaColors.OsdNavyDark)
                                        .border(
                                            if (focused) 2.dp else 1.dp,
                                            if (focused) SkyLaColors.FocusRowBorder else SkyLaColors.OsdPanelBorder,
                                        )
                                    AppTheme.DIRECTV_90S -> Modifier
                                        .then(if (focused) Modifier.border(2.dp, RetroColors.FocusGoldBright) else Modifier)
                                        .background(if (focused) RetroColors.FocusGold else RetroColors.DirectvNavy)
                                        .directvRaisedBevel(thickness = 1.5.dp)
                                }
                            )
                            .clickable {
                                when (idx) {
                                    in 0..8 -> onDigit(idx + 1)
                                    9 -> onDigit(-1) // clear
                                    10 -> onDigit(0)
                                    11 -> onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = labels[idx],
                            color = if (focused) {
                                if (theme == AppTheme.SKY_LA_2003) SkyLaColors.FocusTextGold else Color(0xFF0A0D12)
                            } else Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
