package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
internal fun exportGpsOverlayVideo(
    context: Context,
    input: File,
    output: File,
    lines: List<String>,
    onComplete: (Result<Unit>) -> Unit
) {
    val retriever = MediaMetadataRetriever()
    val overlay: Bitmap
    try {
        retriever.setDataSource(input.absolutePath)
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 1280
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 720
        val longestSide = maxOf(width, height)
        val scale = if (longestSide > 1920) 1920f / longestSide else 1f
        overlay = createGpsOverlayBitmap(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            lines
        )
    } catch (error: RuntimeException) {
        onComplete(Result.failure(error))
        return
    } finally {
        retriever.release()
    }

    val effect = OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlay)))
    val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input)))
        .setEffects(Effects(emptyList(), listOf(effect)))
        .build()
    val listener = object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
            overlay.recycle()
            onComplete(Result.success(Unit))
        }

        override fun onError(
            composition: Composition,
            exportResult: ExportResult,
            exportException: ExportException
        ) {
            overlay.recycle()
            output.delete()
            onComplete(Result.failure(exportException))
        }
    }
    try {
        Transformer.Builder(context)
            .addListener(listener)
            .build()
            .start(editedItem, output.absolutePath)
    } catch (error: RuntimeException) {
        overlay.recycle()
        output.delete()
        onComplete(Result.failure(error))
    }
}
