package com.retrotv.directiptv.ui.components

import com.retrotv.directiptv.i18n.AppStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatters {

    fun formatHourMinute(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = SimpleDateFormat("HH:mm", locale)
        return sdf.format(Date(epochMs))
    }

    /**
     * Late-90s DIRECTV date format localized to the active app language, e.g. "sáb 20/04/02" or "Sat 20/04/02".
     */
    fun formatDirectvDate(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        val dayShort = SimpleDateFormat("EEE", locale)
            .format(Date(epochMs))
            .replace(".", "")
            .take(4)
        val dateNum = SimpleDateFormat("dd/MM/yy", locale).format(Date(epochMs))
        return "$dayShort $dateNum"
    }

    fun formatEpgDayHeader(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        val dayShort = SimpleDateFormat("EEE", locale)
            .format(Date(epochMs))
            .replace(".", "")
            .take(4)
        val dateNum = SimpleDateFormat("dd/MM", locale).format(Date(epochMs))
        return "$dayShort $dateNum"
    }

    fun formatTimeRange(startMs: Long, endMs: Long, strings: AppStrings): String {
        val locale = strings.language.locale
        return "${formatHourMinute(startMs, locale)} ${strings.timeRangeSeparator} ${formatHourMinute(endMs, locale)}"
    }
}
