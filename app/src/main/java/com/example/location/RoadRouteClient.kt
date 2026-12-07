package com.example.location

import okhttp3.OkHttpClient
import okhttp3.Request
import com.squareup.moshi.JsonReader
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

class RoadRouteClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    fun findDrivingRoute(
        start: LocationCoordinates,
        end: LocationCoordinates
    ): List<LocationCoordinates> {
        require(start.isValid() && end.isValid()) { "Route coordinates are invalid." }

        val url = "https://router.project-osrm.org/route/v1/driving/" +
            "${start.longitude},${start.latitude};${end.longitude},${end.latitude}" +
            "?overview=full&geometries=geojson&steps=false"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "GlitchOS/1.2 (+https://github.com/bholabhai5692/Glitch-os)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Road routing failed (HTTP ${response.code}).")
            }
            val body = response.body?.string()
                ?: throw IOException("Road routing returned an empty response.")
            return parseRouteGeometry(body)
        }
    }

    companion object {
        internal fun parseRouteGeometry(json: String): List<LocationCoordinates> {
            var code: String? = null
            var message: String? = null
            var routePoints: List<LocationCoordinates>? = null

            JsonReader.of(Buffer().writeUtf8(json)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "code" -> code = reader.nextString()
                        "message" -> message = reader.nextString()
                        "routes" -> {
                            reader.beginArray()
                            if (reader.hasNext()) {
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    if (reader.nextName() == "geometry") {
                                        reader.beginObject()
                                        while (reader.hasNext()) {
                                            if (reader.nextName() == "coordinates") {
                                                routePoints = readCoordinates(reader)
                                            } else {
                                                reader.skipValue()
                                            }
                                        }
                                        reader.endObject()
                                    } else {
                                        reader.skipValue()
                                    }
                                }
                                reader.endObject()
                            }
                            while (reader.hasNext()) reader.skipValue()
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }

            if (code != "Ok") {
                throw IOException(message?.takeIf(String::isNotBlank) ?: "No drivable road route was found.")
            }
            val points = routePoints ?: throw IOException("Road routing returned no route geometry.")
            if (points.size < 2) throw IOException("Road routing returned an incomplete route.")
            return points
        }

        private fun readCoordinates(reader: JsonReader): List<LocationCoordinates> {
            val points = mutableListOf<LocationCoordinates>()
            reader.beginArray()
            while (reader.hasNext()) {
                reader.beginArray()
                val longitude = reader.nextDouble()
                val latitude = reader.nextDouble()
                while (reader.hasNext()) reader.skipValue()
                reader.endArray()
                val point = LocationCoordinates(latitude, longitude)
                if (!point.isValid()) throw IOException("Road routing returned invalid coordinates.")
                points += point
            }
            reader.endArray()
            return points
        }
    }
}

private fun LocationCoordinates.isValid(): Boolean =
    latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0
