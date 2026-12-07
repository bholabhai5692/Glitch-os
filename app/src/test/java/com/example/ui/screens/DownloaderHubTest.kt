package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloaderHubTest {
    @Test
    fun normalizesWebLinksWithoutScheme() {
        assertEquals("https://example.com/watch?v=1", normalizeWebUrl(" example.com/watch?v=1 "))
    }

    @Test
    fun acceptsHttpAndHttpsLinks() {
        assertEquals("http://example.com", normalizeWebUrl("http://example.com"))
        assertEquals("https://example.com", normalizeWebUrl("https://example.com"))
    }

    @Test
    fun rejectsInvalidOrNonWebLinks() {
        assertNull(normalizeWebUrl(""))
        assertNull(normalizeWebUrl("ftp://example.com/file"))
        assertNull(normalizeWebUrl("https://"))
        assertNull(normalizeWebUrl("https://bad host"))
    }

    @Test
    fun formatsPreviewDurationsWithHoursAndUnknownValues() {
        assertEquals("1:05", formatPreviewDuration(65))
        assertEquals("1:01:05", formatPreviewDuration(3665))
        assertEquals("Duration unavailable", formatPreviewDuration(0))
    }
}
