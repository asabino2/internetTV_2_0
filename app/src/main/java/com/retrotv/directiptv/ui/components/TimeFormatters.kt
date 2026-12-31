package com.retrotv.directiptv.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatters {
    private val ptBr = Locale("pt", "BR")

    fun formatHourMinute(epochMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm", ptBr)
        return sdf.format(Date(epochMs))
    }

    /**
     * Matches exact late-90s DIRECTV Brasil date format from the reference screenshots:
     * e.g. "sáb 20/04/02"
     */
    fun formatDirectvDate(epochMs: Long): String {
        val dayShort = SimpleDateFormat("EEE", ptBr)
            .format(Date(epochMs))
            .replace(".", "")
            .lowercase(ptBr)
            .take(3)
        val dateNum = SimpleDateFormat("dd/MM/yy", ptBr).format(Date(epochMs))
        return "$dayShort $dateNum"
    }

    fun formatEpgDayHeader(epochMs: Long): String {
        val dayShort = SimpleDateFormat("EEE", ptBr)
            .format(Date(epochMs))
            .replace(".", "")
            .lowercase(ptBr)
            .take(3)
        val dateNum = SimpleDateFormat("dd/MM", ptBr).format(Date(epochMs))
        return "$dayShort $dateNum"
    }

    fun formatTimeRange(startMs: Long, endMs: Long): String {
        return "${formatHourMinute(startMs)} para ${formatHourMinute(endMs)}"
    }
}
