package com.example.sleeptimer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun newerVersion() {
        assertTrue(isNewer("v0.2.0", "0.1.0"))
        assertTrue(isNewer("v0.10.0", "0.9.5"))
        assertTrue(isNewer("1.0", "0.9.9"))
    }

    @Test fun notNewer() {
        assertFalse(isNewer("v0.1.0", "0.1.0"))
        assertFalse(isNewer("v0.1.0", "0.1.1"))
    }

    @Test fun timeFormat() {
        assertEquals("30:00", formatTime(30 * 60_000L))
        assertEquals("00:01", formatTime(1))
        assertEquals("24:37", formatTime(24 * 60_000L + 36_500L))
        assertEquals("2:00:00", formatTime(120 * 60_000L))
    }
}