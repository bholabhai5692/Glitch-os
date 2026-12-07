package com.example.tools.toolkit

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object MediaToolExporter {
    fun trimAndResize(
        context: Context,
        input: Uri,
        output: File,
        startMs: Long,
        endMs: Long,
        outputHeight: Int,
        onComplete: (Result<Unit>) -> Unit
    ) {
        require(startMs >= 0 && endMs > startMs) { "Choose a valid trim range." }
        require(outputHeight in setOf(480, 720, 1080)) { "Choose a supported output resolution." }
        output.parentFile?.mkdirs()

        val mediaItem = MediaItem.Builder()
            .setUri(input)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()
        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(outputHeight))))
            .build()
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                onComplete(Result.success(Unit))
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                output.delete()
                onComplete(Result.failure(exportException))
            }
        }
        try {
            Transformer.Builder(context.applicationContext)
                .addListener(listener)
                .build()
                .start(editedMediaItem, output.absolutePath)
        } catch (exception: Exception) {
            output.delete()
            onComplete(Result.failure(exception))
        }
    }

    fun extractAudio(
        context: Context,
        input: Uri,
        output: File,
        onComplete: (Result<Unit>) -> Unit
    ) {
        output.parentFile?.mkdirs()
        val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(input))
            .setRemoveVideo(true)
            .build()
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                onComplete(Result.success(Unit))
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                output.delete()
                onComplete(Result.failure(exportException))
            }
        }
        try {
            Transformer.Builder(context.applicationContext)
                .addListener(listener)
                .build()
                .start(editedMediaItem, output.absolutePath)
        } catch (exception: Exception) {
            output.delete()
            onComplete(Result.failure(exception))
        }
    }
}
