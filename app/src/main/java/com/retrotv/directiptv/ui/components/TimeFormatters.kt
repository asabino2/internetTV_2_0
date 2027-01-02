package com.retrotv.directiptv.ui.components

import com.retrotv.directiptv.i18n.AppStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatters {

    fun formatHourMinute(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = SimpleDateFormat("HH:mm", locale)
        return sdf.format(Date(epochMs))
    }

    /**
     * Early-2000s Sky UK time format: "1.31pm" for English locales, "13:31" for 24h locales.
     */
    fun formatSkyTime(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        return if (locale.language.equals("en", ignoreCase = true)) {
            SimpleDateFormat("h.mma", Locale.US)
                .format(Date(epochMs))
                .lowercase(Locale.US)
        } else {
            formatHourMinute(epochMs, locale)
        }
    }

    /**
     * Early-2000s Sky UK Search & Scan / Guide header date-time: e.g. "1.31pm Tue 13" or "13:31 Ter 13".
     */
    fun formatSkyDateTime(epochMs: Long, locale: Locale = Locale.getDefault()): String {
        val timePart = formatSkyTime(epochMs, locale)
        val dayShort = SimpleDateFormat("EEE", locale)
            .format(Date(epochMs))
            .replace(".", "")
            .replaceFirstChar { it.titlecase(locale) }
            .take(4)
        val dayNum = SimpleDateFormat("d", locale).format(Date(epochMs))
        return "$timePart $dayShort $dayNum"
    }

    /**
     * Sky UK EPG day header: "Today" (localized) when same day as [nowMs], otherwise "Wed 14".
     */
    fun formatSkyEpgDay(epochMs: Long, nowMs: Long, strings: AppStrings): String {
        val locale = strings.language.locale
        val targetCal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val isSameDay = targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
        if (isSameDay) return strings.skyEpgTodayLabel
        val dayShort = SimpleDateFormat("EEE", locale)
            .format(Date(epochMs))
            .replace(".", "")
            .replaceFirstChar { it.titlecase(locale) }
            .take(4)
        val dayNum = SimpleDateFormat("d", locale).format(Date(epochMs))
        return "$dayShort $dayNum"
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
