package com.example.ui.screens

import android.location.Location
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GpsCameraOverlayTest {
    @Test
    fun createsOnlyTheSelectedOverlayFields() {
        val location = Location("test").apply {
            latitude = 37.421998
            longitude = -122.084
            altitude = 5.2
            accuracy = 4.0f
        }

        val lines = buildGpsCameraOverlayLines(
            location = location,
            address = "1600 Amphitheatre Parkway, Mountain View, CA",
            capturedAt = 0L,
            options = GpsCameraOverlayOptions(
                latitude = true,
                longitude = false,
                address = true,
                date = false,
                time = false,
                altitude = true,
                accuracy = false,
                caption = true
            ),
            caption = "Field note",
            locale = Locale.US
        )

        assertTrue(lines.any { it.startsWith("Latitude: 37.421998") })
        assertFalse(lines.any { it.startsWith("Longitude:") })
        assertTrue(lines.contains("1600 Amphitheatre Parkway, Mountain View, CA"))
        assertTrue(lines.any { it.startsWith("Altitude: 5.2 m") })
        assertTrue(lines.contains("Field note"))
        assertFalse(lines.any { it.startsWith("Accuracy:") })
        assertFalse(lines.any { it.contains("1970") })
    }

    @Test
    fun missingLocationDoesNotCreateFakeCoordinates() {
        val lines = buildGpsCameraOverlayLines(
            location = null,
            address = null,
            capturedAt = 0L,
            options = GpsCameraOverlayOptions(),
            locale = Locale.US
        )

        assertEquals(2, lines.size)
        assertFalse(lines.any { it.startsWith("Latitude:") || it.startsWith("Longitude:") })
    }

    @Test
    fun createsTransparentOverlayWithVisibleSelectedText() {
        val bitmap = createGpsOverlayBitmap(640, 480, listOf("Latitude: 37.421998"))

        assertEquals(0, bitmap.getPixel(0, 0))
        assertTrue(
            (0 until bitmap.height).any { y ->
                (0 until bitmap.width).any { x -> bitmap.getPixel(x, y) ushr 24 > 0 }
            }
        )
        bitmap.recycle()
    }
}
