package com.example

import com.example.core.util.TimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatterTest {

    @Test
    fun `formatDuration formats seconds and minutes accurately`() {
        assertEquals("00:00", TimeFormatter.formatDuration(0L))
        assertEquals("00:09", TimeFormatter.formatDuration(9_500L))
        assertEquals("01:05", TimeFormatter.formatDuration(65_000L))
        assertEquals("1:01:01", TimeFormatter.formatDuration(3_661_000L))
    }

    @Test
    fun `formatTimestampPrecise formats centiseconds`() {
        assertEquals("00:00.00", TimeFormatter.formatTimestampPrecise(0L))
        assertEquals("00:12.45", TimeFormatter.formatTimestampPrecise(12_450L))
        assertEquals("02:03.08", TimeFormatter.formatTimestampPrecise(123_080L))
    }
}
