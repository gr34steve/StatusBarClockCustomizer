package com.example.statusbarclockcustomizer

/**
 * Remote-preference group/key names and option values shared by the Settings UI
 * and the SystemUI hook. Keep this file free of SystemUI-only APIs.
 */
object ClockPrefs {
    const val GROUP = "statusbar_clock"

    const val KEY_SHOW_SECONDS = "show_seconds"
    const val KEY_TIME_FORMAT = "time_format"
    const val KEY_AM_PM = "am_pm"
    const val KEY_RESTART_SYSTEM_UI = "restart_systemui"

    const val FORMAT_SYSTEM = "system"
    const val FORMAT_24H = "24h"
    const val FORMAT_12H = "12h"

    const val AM_PM_AUTO = "auto"
    const val AM_PM_SHOW = "show"
    const val AM_PM_HIDE = "hide"

    fun normalizeFormat(value: String?): String {
        return when (value) {
            FORMAT_24H, FORMAT_12H -> value
            else -> FORMAT_SYSTEM
        }
    }

    fun normalizeAmPm(value: String?): String {
        return when (value) {
            AM_PM_SHOW, AM_PM_HIDE -> value
            else -> AM_PM_AUTO
        }
    }
}
