package com.example.tools.toolkit

import android.content.ContentResolver
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

object ImageMetadataTools {
    private val commonMetadataTags = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_DEST_BEARING,
        ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE,
        ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_MAP_DATUM,
        ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_SATELLITES,
        ExifInterface.TAG_GPS_STATUS,
        ExifInterface.TAG_GPS_DOP,
        ExifInterface.TAG_GPS_DIFFERENTIAL,
        ExifInterface.TAG_GPS_VERSION_ID,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_USER_COMMENT
    )

    fun readCommonMetadata(contentResolver: ContentResolver, uri: Uri): Map<String, String> {
        val input = contentResolver.openInputStream(uri)
            ?: throw IOException("Could not read the selected image.")
        return input.use { stream ->
            val exif = ExifInterface(stream)
            commonMetadataTags.mapNotNull { tag ->
                exif.getAttribute(tag)
                    ?.takeIf(String::isNotBlank)
                    ?.let { tag to it }
            }.toMap()
        }
    }

    fun stripCommonMetadata(
        contentResolver: ContentResolver,
        inputUri: Uri,
        outputUri: Uri,
        cacheFile: File,
        removeAllCommonMetadata: Boolean
    ) {
        try {
            val input = contentResolver.openInputStream(inputUri)
                ?: throw IOException("Could not read the selected image.")
            input.use { source ->
                cacheFile.outputStream().use { destination -> source.copyTo(destination) }
            }

            val exif = ExifInterface(cacheFile.absolutePath)
            val tagsToRemove = if (removeAllCommonMetadata) {
                commonMetadataTags
            } else {
                listOf(
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LATITUDE_REF,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE_REF,
                    ExifInterface.TAG_GPS_ALTITUDE
                ) + commonMetadataTags.filter { it.startsWith("GPS") }
            }
            tagsToRemove.forEach { tag -> exif.setAttribute(tag, null) }
            exif.saveAttributes()

            val output = contentResolver.openOutputStream(outputUri, "w")
                ?: throw IOException("Could not write the cleaned image.")
            output.use { destination -> cacheFile.inputStream().use { it.copyTo(destination) } }
        } finally {
            cacheFile.delete()
        }
    }
}
