package com.example.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class RoadRouteClientTest {
    @Test
    fun parsesOsrmGeoJsonRouteInLatitudeLongitudeOrder() {
        val points = RoadRouteClient.parseRouteGeometry(
            """
                {
                  "code": "Ok",
                  "routes": [{
                    "geometry": {
                      "type": "LineString",
                      "coordinates": [[77.1, 28.1], [77.2, 28.2]]
                    }
                  }]
                }
            """.trimIndent()
        )

        assertEquals(listOf(LocationCoordinates(28.1, 77.1), LocationCoordinates(28.2, 77.2)), points)
    }

    @Test
    fun rejectsMissingRoadRoutes() {
        assertThrows(IOException::class.java) {
            RoadRouteClient.parseRouteGeometry("""{"code":"NoRoute","routes":[]}""")
        }
    }
}
