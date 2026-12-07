package com.example.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object MockRoute {
    fun distanceMeters(start: LocationCoordinates, end: LocationCoordinates): Double {
        val earthRadiusMeters = 6_371_000.0
        val startLatitude = Math.toRadians(start.latitude)
        val endLatitude = Math.toRadians(end.latitude)
        val latitudeDelta = endLatitude - startLatitude
        val longitudeDelta = Math.toRadians(end.longitude - start.longitude)
        val haversine = (
            sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
                cos(startLatitude) * cos(endLatitude) *
                sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
            ).coerceIn(0.0, 1.0)
        return 2 * earthRadiusMeters * atan2(sqrt(haversine), sqrt(1 - haversine))
    }

    fun pointAt(
        start: LocationCoordinates,
        end: LocationCoordinates,
        progress: Double
    ): LocationCoordinates {
        val fraction = progress.coerceIn(0.0, 1.0)
        val longitudeDelta = ((end.longitude - start.longitude + 540.0) % 360.0) - 180.0
        val longitude = start.longitude + longitudeDelta * fraction
        return LocationCoordinates(
            latitude = start.latitude + (end.latitude - start.latitude) * fraction,
            longitude = ((longitude + 540.0) % 360.0) - 180.0
        )
    }

    fun lengthMeters(points: List<LocationCoordinates>): Double =
        points.zipWithNext().sumOf { (start, end) -> distanceMeters(start, end) }

    fun pointAlong(points: List<LocationCoordinates>, distanceOnRouteMeters: Double): LocationCoordinates {
        require(points.isNotEmpty()) { "A route needs at least one point." }
        if (points.size == 1 || distanceOnRouteMeters <= 0.0) return points.first()

        var remainingMeters = distanceOnRouteMeters
        points.zipWithNext().forEach { (start, end) ->
            val segmentLength = distanceMeters(start, end)
            if (remainingMeters <= segmentLength) {
                val progress = if (segmentLength == 0.0) 1.0 else remainingMeters / segmentLength
                return pointAt(start, end, progress)
            }
            remainingMeters -= segmentLength
        }
        return points.last()
    }
}
