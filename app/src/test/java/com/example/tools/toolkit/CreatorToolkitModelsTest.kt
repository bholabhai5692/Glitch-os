package com.example.tools.toolkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CreatorToolkitModelsTest {
    @Test
    fun buildsTypedQrPayloadsAndEscapesWifiValues() {
        assertEquals(
            "WIFI:T:WPA;S:studio\\;wifi;P:pass\\:word;H:true;;",
            buildQrPayload(
                QrContent(
                    QrContentType.WIFI,
                    "studio;wifi",
                    "pass:word",
                    wifiHidden = true
                )
            )
        )
        assertEquals("mailto:hello@example.com", buildQrPayload(QrContent(QrContentType.EMAIL, "hello@example.com")))
        assertNull(buildQrPayload(QrContent(QrContentType.WEB_LINK, "https://user:pass@example.com")))
    }

    @Test
    fun classifiesLinksWithoutClaimingTheyAreSafe() {
        assertEquals(LinkSafety.HTTPS, classifyLinkSafety("https://example.com/path"))
        assertEquals(LinkSafety.INSECURE_HTTP, classifyLinkSafety("http://example.com"))
        assertEquals(LinkSafety.INVALID, classifyLinkSafety("javascript:alert(1)"))
    }

    @Test
    fun scalesImagesDownWithoutUpscaling() {
        assertEquals(1280 to 640, scaledImageSize(2560, 1280, 1280))
        assertEquals(640 to 320, scaledImageSize(640, 320, 1280))
    }
}
