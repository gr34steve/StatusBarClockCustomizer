package com.example.statusbarclockcustomizer

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockFormatterTest {

    @Test
    fun stripAmPmFromPattern_removesUnquotedDesignator() {
        assertEquals("HH:mm:ss", ClockFormatter.stripAmPmFromPattern("HH:mm:ss a"))
        assertEquals("h:mm:ss", ClockFormatter.stripAmPmFromPattern("h:mm:ss a"))
        assertEquals("", ClockFormatter.stripAmPmFromPattern("a"))
    }

    @Test
    fun stripAmPmFromPattern_keepsQuotedLiteralText() {
        assertEquals("'at' HH:mm", ClockFormatter.stripAmPmFromPattern("'at' HH:mm a"))
        assertEquals("hh 'a' mm", ClockFormatter.stripAmPmFromPattern("hh 'a' mm"))
    }

    @Test
    fun stripAmPmFromPattern_trimsWhitespaceLeftAtEdges() {
        assertEquals("HH:mm", ClockFormatter.stripAmPmFromPattern(" a HH:mm a "))
    }

    @Test
    fun stripAmPmFromPattern_leavesPatternsWithoutDesignatorUnchanged() {
        assertEquals("HH:mm:ss", ClockFormatter.stripAmPmFromPattern("HH:mm:ss"))
        assertEquals("", ClockFormatter.stripAmPmFromPattern(""))
    }
}
