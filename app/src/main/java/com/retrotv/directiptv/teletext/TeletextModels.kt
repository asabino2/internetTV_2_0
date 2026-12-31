package com.retrotv.directiptv.teletext

import androidx.compose.ui.graphics.Color

enum class TeletextZoomMode {
    NORMAL,
    TOP_HALF,
    BOTTOM_HALF,
}

/**
 * Standard 8-color ETS 300 706 Level 1 Teletext CRT palette.
 */
object TeletextPalette {
    const val BLACK = 0
    const val RED = 1
    const val GREEN = 2
    const val YELLOW = 3
    const val BLUE = 4
    const val MAGENTA = 5
    const val CYAN = 6
    const val WHITE = 7

    val colors: Array<Color> = arrayOf(
        Color(0xFF000000), // 0 Black
        Color(0xFFFF2424), // 1 Red
        Color(0xFF18E830), // 2 Green
        Color(0xFFFFEE20), // 3 Yellow
        Color(0xFF2E6BFF), // 4 Blue
        Color(0xFFFF38FF), // 5 Magenta
        Color(0xFF20F0F8), // 6 Cyan
        Color(0xFFF6F8FA), // 7 White
    )

    fun colorOf(index: Int): Color = colors[index.coerceIn(0, 7)]
}

/**
 * One character / mosaic cell on the 40x25 Teletext screen.
 */
data class TeletextCell(
    val char: Char = ' ',
    val fg: Int = TeletextPalette.WHITE,
    val bg: Int = TeletextPalette.BLACK,
    val isMosaic: Boolean = false,
    val mosaicBits: Int = 0,
    val isSeparatedMosaic: Boolean = false,
    val isDoubleHeight: Boolean = false,
    val isFlash: Boolean = false,
    val isConcealed: Boolean = false,
    val isBoxed: Boolean = false,
)

/**
 * Decoded ETS 300 706 Teletext page (Row 0 header + Rows 1..23 body + Row 24 Fastext).
 */
data class TeletextPage(
    val pageNumber: Int,
    val subpageCode: Int,
    val headerText: String,
    val rows: List<List<TeletextCell>>,
    val fastextLinks: List<Int?>,
    val indexPage: Int? = null,
    val isNewsflash: Boolean = false,
    val isSubtitle: Boolean = false,
    val suppressHeader: Boolean = false,
    val inhibitDisplay: Boolean = false,
    val nationalOption: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Immutable snapshot consumed by Compose UI and MainViewModel.
 */
data class TeletextUiSnapshot(
    val hasTeletext: Boolean = false,
    val initialPage: Int = 100,
    val languageCode: String? = null,
    val serviceName: String? = null,
    val liveHeaderText: String = "",
    val requestedPageNumber: Int = 100,
    val digitBuffer: String = "",
    val currentPage: TeletextPage? = null,
    val availablePageNumbers: List<Int> = emptyList(),
    val availableSubpages: List<Int> = emptyList(),
    val activeSubpageIndex: Int = 0,
    val isReveal: Boolean = false,
    val isHold: Boolean = false,
    val isTransparentMix: Boolean = false,
    val zoomMode: TeletextZoomMode = TeletextZoomMode.NORMAL,
    val receivedPacketCount: Long = 0L,
)
