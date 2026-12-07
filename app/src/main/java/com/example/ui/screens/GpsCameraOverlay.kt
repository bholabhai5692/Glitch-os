package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.location.Location
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class GpsCameraOverlayOptions(
    val latitude: Boolean = true,
    val longitude: Boolean = true,
    val address: Boolean = true,
    val date: Boolean = true,
    val time: Boolean = true,
    val altitude: Boolean = false,
    val accuracy: Boolean = false,
    val caption: Boolean = true
)

internal fun buildGpsCameraOverlayLines(
    location: Location?,
    address: String?,
    capturedAt: Long,
    options: GpsCameraOverlayOptions,
    caption: String = "",
    locale: Locale = Locale.getDefault()
): List<String> = buildList {
    if (location != null) {
        if (options.latitude) add("Latitude: ${"%.6f".format(Locale.US, location.latitude)}")
        if (options.longitude) add("Longitude: ${"%.6f".format(Locale.US, location.longitude)}")
        if (options.altitude && location.hasAltitude()) {
            add("Altitude: ${"%.1f".format(Locale.US, location.altitude)} m")
        }
        if (options.accuracy && location.hasAccuracy()) {
            add("Accuracy: ±${"%.0f".format(Locale.US, location.accuracy)} m")
        }
    }
    if (options.address && !address.isNullOrBlank()) add(address)
    if (options.date) add(SimpleDateFormat("MMM d, yyyy", locale).format(Date(capturedAt)))
    if (options.time) add(SimpleDateFormat("h:mm:ss a", locale).format(Date(capturedAt)))
    if (options.caption && caption.isNotBlank()) add(caption.trim())
}

internal fun burnGpsOverlayIntoJpeg(file: File, lines: List<String>) {
    if (lines.isEmpty()) return
    val orientation = ExifInterface(file.absolutePath)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val decoded = BitmapFactory.decodeFile(file.absolutePath)
        ?: error("Could not decode the captured photo.")
    val upright = orientBitmap(decoded, orientation)
    val canvas = Canvas(upright)
    drawGpsOverlay(canvas, upright.width, upright.height, lines)
    FileOutputStream(file, false).use { output ->
        check(upright.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
            "Could not write the GPS overlay to the captured photo."
        }
    }
    if (upright !== decoded) decoded.recycle()
    upright.recycle()
}

internal fun createGpsOverlayBitmap(width: Int, height: Int, lines: List<String>): Bitmap =
    Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        .also { bitmap -> drawGpsOverlay(Canvas(bitmap), bitmap.width, bitmap.height, lines) }

private fun orientBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

private fun drawGpsOverlay(canvas: Canvas, width: Int, height: Int, lines: List<String>) {
    if (lines.isEmpty()) return
    val padding = (width * 0.025f).coerceIn(12f, 40f)
    val textSize = (width * 0.026f).coerceIn(20f, 58f)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.textSize = textSize
        typeface = android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT,
            android.graphics.Typeface.BOLD
        )
    }
    val maxTextWidth = (width - 4f * padding).coerceAtLeast(textSize * 4f)
    val wrappedLines = lines.flatMap { wrapText(it, textPaint, maxTextWidth) }
    val lineHeight = textSize * 1.38f
    val boxHeight = padding * 2f + lineHeight * wrappedLines.size
    val box = RectF(
        padding,
        (height - boxHeight - padding).coerceAtLeast(padding),
        width - padding,
        (height - padding).toFloat()
    )
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(190, 0, 0, 0)
    }
    canvas.drawRoundRect(box, padding * 0.55f, padding * 0.55f, backgroundPaint)
    var baseline = box.top + padding + textSize
    wrappedLines.forEach { line ->
        canvas.drawText(line, box.left + padding, baseline, textPaint)
        baseline += lineHeight
    }
}

private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isBlank()) return emptyList()
    val words = text.split(Regex("\\s+"))
    val result = mutableListOf<String>()
    var line = ""
    words.forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(candidate) <= maxWidth) {
            line = candidate
        } else {
            if (line.isNotEmpty()) result += line
            line = word
        }
    }
    if (line.isNotEmpty()) result += line
    return result
}
