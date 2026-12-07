package com.example.tools.toolkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolkitModelsTest {
    @Test
    fun parsesSecondMinuteAndHourTimeFormats() {
        assertEquals(2_500L, parseTimeToMillis("2.5"))
        assertEquals(62_500L, parseTimeToMillis("01:02.5"))
        assertEquals(3_723_000L, parseTimeToMillis("01:02:03"))
        assertNull(parseTimeToMillis("00:62:00"))
        assertNull(parseTimeToMillis("NaN"))
    }

    @Test
    fun createsChronologicalSrtAndSkipsInvalidCues() {
        val srt = createSrt(
            listOf(
                SubtitleCue(2_000, 3_000, "Second"),
                SubtitleCue(1_000, 1_500, " First "),
                SubtitleCue(4_000, 4_000, "Invalid")
            )
        )

        assertTrue(srt.startsWith("1\n00:00:01,000 --> 00:00:01,500\nFirst"))
        assertTrue(srt.contains("2\n00:00:02,000 --> 00:00:03,000\nSecond"))
        assertTrue(!srt.contains("Invalid"))
    }

    @Test
    fun formatsStorageSizes() {
        assertEquals("12 B", formatBytes(12))
        assertEquals("1.0 KB", formatBytes(1024))
    }
}
