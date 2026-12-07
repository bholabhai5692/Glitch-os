package com.example.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockRouteTest {
    @Test
    fun computesDistanceAndInterpolatesBetweenLocations() {
        val start = LocationCoordinates(0.0, 0.0)
        val end = LocationCoordinates(0.0, 1.0)

        assertTrue(MockRoute.distanceMeters(start, end) in 111_000.0..112_000.0)
        assertEquals(LocationCoordinates(0.0, 0.5), MockRoute.pointAt(start, end, 0.5))
        assertEquals(start, MockRoute.pointAt(start, end, -1.0))
        assertEquals(end, MockRoute.pointAt(start, end, 2.0))
    }

    @Test
    fun takesShortestPathAcrossTheDateLine() {
        val halfway = MockRoute.pointAt(
            LocationCoordinates(0.0, 179.0),
            LocationCoordinates(0.0, -179.0),
            0.5
        )

        assertEquals(-180.0, halfway.longitude, 0.000001)
        assertEquals(222_000.0, MockRoute.distanceMeters(
            LocationCoordinates(0.0, 179.0),
            LocationCoordinates(0.0, -179.0)
        ), 1_000.0)
    }

    @Test
    fun followsRouteSegmentsAndStopsAtTheRouteEnd() {
        val points = listOf(
            LocationCoordinates(0.0, 0.0),
            LocationCoordinates(0.0, 0.01),
            LocationCoordinates(0.01, 0.01)
        )
        val firstSegmentLength = MockRoute.distanceMeters(points[0], points[1])

        val atFirstTurn = MockRoute.pointAlong(points, firstSegmentLength)
        assertEquals(points[1].latitude, atFirstTurn.latitude, 0.000001)
        assertEquals(points[1].longitude, atFirstTurn.longitude, 0.000001)
        assertEquals(points.last(), MockRoute.pointAlong(points, Double.MAX_VALUE))
        assertEquals(
            MockRoute.distanceMeters(points[0], points[1]) +
                MockRoute.distanceMeters(points[1], points[2]),
            MockRoute.lengthMeters(points),
            0.001
        )
    }
}
