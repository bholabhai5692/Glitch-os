package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.network.OpenMusicCatalog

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
    fun onlyAllowsTheCatalogCreativeCommonsAttributionLicense() {
        assertTrue(OpenMusicCatalog.isAllowedLicense(OpenMusicCatalog.CC_BY_LICENSE))
        assertFalse(OpenMusicCatalog.isAllowedLicense("http://creativecommons.org/publicdomain/zero/1.0/"))
        assertFalse(OpenMusicCatalog.isAllowedLicense(""))
    }
}
