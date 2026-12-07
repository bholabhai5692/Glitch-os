package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.example.tools.toolkit.scaledImageSize
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

private enum class ImageOutputFormat(val label: String, val mimeType: String, val extension: String, val compression: Bitmap.CompressFormat) {
    JPEG("JPEG", "image/jpeg", "jpg", Bitmap.CompressFormat.JPEG),
    PNG("PNG", "image/png", "png", Bitmap.CompressFormat.PNG),
    WEBP("WebP", "image/webp", "webp", Bitmap.CompressFormat.WEBP)
}

private enum class ImageStudioMode { CONVERT, THUMBNAIL }
private enum class ThumbnailRatio(val label: String, val width: Int, val height: Int) {
    WIDE("16:9", 1280, 720),
    SQUARE("1:1", 1080, 1080),
    VERTICAL("9:16", 720, 1280)
}

private enum class WatermarkPosition(val label: String) {
    TOP_LEFT("Top left"),
    TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_RIGHT("Bottom right"),
    CENTER("Center")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageStudioScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(ImageStudioMode.CONVERT) }
    var selectedImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var format by remember { mutableStateOf(ImageOutputFormat.JPEG) }
    var maxDimension by remember { mutableIntStateOf(1920) }
    var quality by remember { mutableFloatStateOf(0.9f) }
    var ratio by remember { mutableStateOf(ThumbnailRatio.WIDE) }
    var watermarkEnabled by remember { mutableStateOf(false) }
    var thumbnailHeadlineEnabled by remember { mutableStateOf(true) }
    var watermarkText by remember { mutableStateOf("") }
    var watermarkPosition by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
    var status by remember { mutableStateOf("Choose images to convert or create a thumbnail.") }
    var isProcessing by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { images ->
        selectedImages = images.take(20)
        status = if (images.size > 20) {
            "Selected the first 20 images. Select up to 20 files per batch."
        } else {
            "${images.size} image(s) selected."
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { folder ->
        if (folder != null && selectedImages.isNotEmpty()) {
            isProcessing = true
            status = "Processing ${selectedImages.size} image(s)…"
            val options = ImageProcessingOptions(
                format = format,
                maxDimension = maxDimension,
                quality = quality,
                thumbnail = mode == ImageStudioMode.THUMBNAIL,
                thumbnailWidth = ratio.width,
                thumbnailHeight = ratio.height,
                watermark = when (mode) {
                    ImageStudioMode.THUMBNAIL -> watermarkText.takeIf { thumbnailHeadlineEnabled }?.trim().orEmpty()
                    ImageStudioMode.CONVERT -> watermarkText.takeIf { watermarkEnabled }?.trim().orEmpty()
                },
                watermarkPosition = watermarkPosition
            )
            scope.launch {
                val result = try {
                    Result.success(withContext(Dispatchers.IO) {
                        exportImages(context, selectedImages, folder, options)
                    })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    Result.failure(exception)
                }
                isProcessing = false
                status = result.fold(
                    onSuccess = { "Saved ${it} image(s). Original files were not changed; re-encoding removes EXIF metadata." },
                    onFailure = { "Could not process images: ${it.localizedMessage ?: "unknown error"}" }
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Creator & Image Studio", color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Images stay on this device. Choose the output folder and settings before export.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == ImageStudioMode.CONVERT,
                    onClick = { mode = ImageStudioMode.CONVERT },
                    label = { Text("Batch image tools") }
                )
                FilterChip(
                    selected = mode == ImageStudioMode.THUMBNAIL,
                    onClick = { mode = ImageStudioMode.THUMBNAIL },
                    label = { Text("Thumbnail maker") }
                )
            }
            Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (mode == ImageStudioMode.CONVERT) "Convert, resize & watermark" else "Build a share-ready thumbnail",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Text(
                            if (selectedImages.isEmpty()) "Choose images (up to 20)"
                            else "Choose images · ${selectedImages.size} selected",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (mode == ImageStudioMode.THUMBNAIL) {
                        Text("Canvas ratio", color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThumbnailRatio.entries.forEach { item ->
                                FilterChip(
                                    selected = ratio == item,
                                    onClick = { ratio = item },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = { watermarkText = it.take(80) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Thumbnail headline (optional)") },
                            supportingText = { Text("${watermarkText.length}/80") }
                        )
                    }
                    Text("Output format", color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageOutputFormat.entries.forEach { item ->
                            FilterChip(
                                selected = format == item,
                                onClick = { format = item },
                                label = { Text(item.label) }
                            )
                        }
                    }
                    if (mode == ImageStudioMode.CONVERT) {
                        Text("Maximum edge: ${maxDimension}px", color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1280, 1920, 2560, 4096).forEach { size ->
                                FilterChip(
                                    selected = maxDimension == size,
                                    onClick = { maxDimension = size },
                                    label = { Text(size.toString()) }
                                )
                            }
                        }
                    }
                    if (format != ImageOutputFormat.PNG) {
                        Text("Compression quality: ${(quality * 100).toInt()}%", color = TextSecondary)
                        Slider(value = quality, onValueChange = { quality = it }, valueRange = 0.2f..1f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val overlayEnabled = if (mode == ImageStudioMode.THUMBNAIL) {
                            thumbnailHeadlineEnabled
                        } else {
                            watermarkEnabled
                        }
                        Checkbox(
                            checked = overlayEnabled,
                            onCheckedChange = {
                                if (mode == ImageStudioMode.THUMBNAIL) thumbnailHeadlineEnabled = it
                                else watermarkEnabled = it
                            }
                        )
                        Text(
                            if (mode == ImageStudioMode.THUMBNAIL) "Add headline overlay" else "Add text watermark",
                            color = TextPrimary
                        )
                    }
                    if (watermarkEnabled && mode == ImageStudioMode.CONVERT) {
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = { watermarkText = it.take(80) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Watermark text (max 80 characters)") }
                        )
                        Text("Watermark position", color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WatermarkPosition.entries.forEach { item ->
                                FilterChip(
                                    selected = watermarkPosition == item,
                                    onClick = { watermarkPosition = item },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { folderPicker.launch(null) },
                        enabled = selectedImages.isNotEmpty() && !isProcessing &&
                            (!watermarkEnabled || watermarkText.isNotBlank()),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isProcessing) "Processing…" else "Choose output folder & export")
                    }
                }
            }
            if (isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(status, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class ImageProcessingOptions(
    val format: ImageOutputFormat,
    val maxDimension: Int,
    val quality: Float,
    val thumbnail: Boolean,
    val thumbnailWidth: Int,
    val thumbnailHeight: Int,
    val watermark: String,
    val watermarkPosition: WatermarkPosition
)

private fun exportImages(
    context: Context,
    images: List<Uri>,
    outputTree: Uri,
    options: ImageProcessingOptions
): Int {
    val rootId = DocumentsContract.getTreeDocumentId(outputTree)
    val parent = DocumentsContract.buildDocumentUriUsingTree(outputTree, rootId)
    val resolver = context.contentResolver
    var exported = 0
    images.forEachIndexed { index, uri ->
        val source = copyToCache(context, uri, index)
        try {
            val decoded = BitmapFactory.decodeFile(source.absolutePath)
                ?: throw IOException("Selected file is not a supported image.")
            val output = renderImage(decoded, options)
            if (output !== decoded) decoded.recycle()
            try {
                val baseName = queryDisplayName(context, uri).substringBeforeLast('.', "image")
                    .replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "image" }
                val name = if (options.thumbnail) "thumbnail_${baseName}.${options.format.extension}"
                else "${baseName}_edited.${options.format.extension}"
                val outputUri = DocumentsContract.createDocument(
                    resolver,
                    parent,
                    options.format.mimeType,
                    name
                ) ?: throw IOException("The output folder refused to create $name.")
                val stream = resolver.openOutputStream(outputUri, "w")
                    ?: throw IOException("Could not write $name.")
                stream.use {
                    if (!output.compress(options.format.compression, (options.quality * 100).toInt(), it)) {
                        throw IOException("Could not encode $name.")
                    }
                }
                exported++
            } finally {
                output.recycle()
            }
        } finally {
            source.delete()
        }
    }
    return exported
}

private fun renderImage(source: Bitmap, options: ImageProcessingOptions): Bitmap {
    val targetSize = if (options.thumbnail) {
        options.thumbnailWidth to options.thumbnailHeight
    } else {
        scaledImageSize(source.width, source.height, options.maxDimension)
    }
    val output = Bitmap.createBitmap(targetSize.first, targetSize.second, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.BLACK)
    val sourceRect = if (options.thumbnail) {
        val sourceRatio = source.width.toFloat() / source.height
        val targetRatio = targetSize.first.toFloat() / targetSize.second
        if (sourceRatio > targetRatio) {
            val cropWidth = (source.height * targetRatio).toInt().coerceAtLeast(1)
            val left = (source.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, source.height)
        } else {
            val cropHeight = (source.width / targetRatio).toInt().coerceAtLeast(1)
            val top = (source.height - cropHeight) / 2
            Rect(0, top, source.width, top + cropHeight)
        }
    } else {
        Rect(0, 0, source.width, source.height)
    }
    canvas.drawBitmap(source, sourceRect, RectF(0f, 0f, output.width.toFloat(), output.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    if (options.watermark.isNotBlank()) {
        val inset = (output.width * 0.035f).coerceIn(12f, 60f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (output.width * 0.055f).coerceIn(22f, 84f)
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            setShadowLayer(textSize * 0.12f, 1f, 2f, Color.BLACK)
        }
        val x = when (options.watermarkPosition) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> inset
            WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT ->
                (output.width - paint.measureText(options.watermark) - inset).coerceAtLeast(inset)
            WatermarkPosition.CENTER -> (output.width - paint.measureText(options.watermark)) / 2f
        }
        val y = when (options.watermarkPosition) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> inset + paint.textSize
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> output.height - inset
            WatermarkPosition.CENTER -> output.height / 2f
        }
        canvas.drawText(options.watermark, x, y, paint)
    }
    return output
}

private fun copyToCache(context: Context, uri: Uri, index: Int): File {
    val cache = File(context.cacheDir, "creator_input_$index")
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Could not open a selected image.")
    input.use { source -> cache.outputStream().use(source::copyTo) }
    return cache
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        val column = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (column >= 0 && it.moveToFirst()) return it.getString(column)
    }
    return String.format(Locale.US, "image_%d", System.currentTimeMillis())
}
