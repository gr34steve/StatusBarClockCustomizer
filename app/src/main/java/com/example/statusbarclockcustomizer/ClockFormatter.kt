package com.example.statusbarclockcustomizer

import android.content.Context
import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Time formatting shared by the SystemUI hook and the Settings UI live preview.
 *
 * Keep the clock text and the accessibility description on the same rules so
 * what the preview shows matches what the status bar renders.
 */
object ClockFormatter {

    /** Whether the chosen time-format preference should display 24-hour time. */
    fun is24Hour(context: Context, timeFormat: String): Boolean {
        return when (timeFormat) {
            ClockPrefs.FORMAT_24H -> true
            ClockPrefs.FORMAT_12H -> false
            else -> DateFormat.is24HourFormat(context)
        }
    }

    /**
     * Format the current time with optional seconds.
     *
     * @param oneUiAmPmMode For One UI clocks: whether Samsung's own clock text currently
     *   includes an AM/PM marker. Used only when [amPmPref] is "auto" and the text is not an
     *   accessibility description.
     * @param forAccessibility Keep AM/PM in 12-hour accessibility descriptions even when the
     *   visual clock hides it, so TalkBack always reads an unambiguous time.
     */
    fun formatTime(
        context: Context,
        timeFormat: String,
        amPmPref: String,
        includeSeconds: Boolean,
        oneUiAmPmMode: Boolean = false,
        forAccessibility: Boolean = false
    ): String {
        val locale: Locale = context.resources.configuration.locales.let {
            if (!it.isEmpty) it[0] else Locale.getDefault()
        }
        val is24Hour = is24Hour(context, timeFormat)
        val includeAmPm = when {
            is24Hour -> false
            forAccessibility -> true
            amPmPref == ClockPrefs.AM_PM_SHOW -> true
            amPmPref == ClockPrefs.AM_PM_HIDE -> false
            else -> oneUiAmPmMode
        }
        val skeleton = when {
            is24Hour && includeSeconds -> "Hms"
            is24Hour -> "Hm"
            includeSeconds -> "hms"
            else -> "hm"
        }
        var pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
        if (!includeAmPm) {
            pattern = stripAmPmFromPattern(pattern)
        }
        val formatted = SimpleDateFormat(pattern, locale).format(Date())
        // One UI strips narrow no-break spaces from the status-bar clock text.
        return formatted.replace("\u202F", "")
    }

    /** Remove an unquoted 'a' (AM/PM designator) from a SimpleDateFormat pattern. */
    fun stripAmPmFromPattern(pattern: String): String {
        val out = StringBuilder(pattern.length)
        var inQuote = false
        for (c in pattern) {
            if (c == '\'') {
                inQuote = !inQuote
                out.append(c)
            } else if (!inQuote && c == 'a') {
                // Drop AM/PM designator.
            } else {
                out.append(c)
            }
        }
        return out.toString().trim()
    }
}
