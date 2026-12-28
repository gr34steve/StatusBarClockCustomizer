package com.example.statusbarclockcustomizer

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockPrefsTest {

    @Test
    fun normalizeFormat_keepsKnownFormats() {
        assertEquals(ClockPrefs.FORMAT_SYSTEM, ClockPrefs.normalizeFormat("system"))
        assertEquals(ClockPrefs.FORMAT_24H, ClockPrefs.normalizeFormat("24h"))
        assertEquals(ClockPrefs.FORMAT_12H, ClockPrefs.normalizeFormat("12h"))
    }

    @Test
    fun normalizeFormat_fallsBackToSystemForUnknownOrMissingValues() {
        assertEquals(ClockPrefs.FORMAT_SYSTEM, ClockPrefs.normalizeFormat(null))
        assertEquals(ClockPrefs.FORMAT_SYSTEM, ClockPrefs.normalizeFormat(""))
        assertEquals(ClockPrefs.FORMAT_SYSTEM, ClockPrefs.normalizeFormat("24H"))
        assertEquals(ClockPrefs.FORMAT_SYSTEM, ClockPrefs.normalizeFormat("unknown"))
    }

    @Test
    fun normalizeAmPm_keepsKnownModes() {
        assertEquals(ClockPrefs.AM_PM_AUTO, ClockPrefs.normalizeAmPm("auto"))
        assertEquals(ClockPrefs.AM_PM_SHOW, ClockPrefs.normalizeAmPm("show"))
        assertEquals(ClockPrefs.AM_PM_HIDE, ClockPrefs.normalizeAmPm("hide"))
    }

    @Test
    fun normalizeAmPm_fallsBackToAutoForUnknownOrMissingValues() {
        assertEquals(ClockPrefs.AM_PM_AUTO, ClockPrefs.normalizeAmPm(null))
        assertEquals(ClockPrefs.AM_PM_AUTO, ClockPrefs.normalizeAmPm(""))
        assertEquals(ClockPrefs.AM_PM_AUTO, ClockPrefs.normalizeAmPm("SHOW"))
        assertEquals(ClockPrefs.AM_PM_AUTO, ClockPrefs.normalizeAmPm("unknown"))
    }
}
