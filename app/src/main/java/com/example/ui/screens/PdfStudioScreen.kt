package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.PictureAsPdf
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private enum class PdfInputMode { IMAGES, PDF_FILES }
private enum class PdfPageSize(val label: String, val width: Int, val height: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfStudioScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(PdfInputMode.IMAGES) }
    var files by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var landscape by remember { mutableStateOf(false) }
    var fitToPage by remember { mutableStateOf(true) }
    var grayscale by remember { mutableStateOf(false) }
    var includePageNumbers by remember { mutableStateOf(true) }
    var margin by remember { mutableFloatStateOf(24f) }
    var status by remember { mutableStateOf("Create a PDF from images or merge selected PDFs.") }
    var processing by remember { mutableStateOf(false) }

    val inputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { selected ->
        files = selected.take(40)
        status = if (selected.size > 40) {
            "Selected the first 40 files. A batch is limited to 40 inputs."
        } else {
            "${selected.size} file(s) selected."
        }
    }
    val outputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { output ->
        if (output != null && files.isNotEmpty()) {
            processing = true
            status = "Building PDF… Keep the app open."
            val options = PdfExportOptions(
                pageSize = pageSize,
                landscape = landscape,
                fitToPage = fitToPage,
                grayscale = grayscale,
                includePageNumbers = includePageNumbers,
                margin = margin
            )
            scope.launch {
                val result = try {
                    Result.success(withContext(Dispatchers.IO) {
                        exportPdf(context, files, output, mode, options)
                    })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    Result.failure(exception)
                }
                processing = false
                status = result.fold(
                    { "Saved PDF with $it page(s). Source files were not changed." },
                    { "Could not create PDF: ${it.localizedMessage ?: "unknown error"}" }
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { androidx.compose.material3.Text("PDF & Document Studio", color = TextPrimary) },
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
            androidx.compose.material3.Text(
                "Local processing only. Merged PDF pages are flattened into images; selectable text and links are not preserved.",
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == PdfInputMode.IMAGES,
                    onClick = { mode = PdfInputMode.IMAGES; files = emptyList() },
                    label = { androidx.compose.material3.Text("Images to PDF") }
                )
                FilterChip(
                    selected = mode == PdfInputMode.PDF_FILES,
                    onClick = { mode = PdfInputMode.PDF_FILES; files = emptyList() },
                    label = { androidx.compose.material3.Text("Merge PDFs") }
                )
            }
            Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.Text(
                        if (mode == PdfInputMode.IMAGES) "Select images in page order" else "Select PDFs in merge order",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            inputPicker.launch(
                                if (mode == PdfInputMode.IMAGES) arrayOf("image/*") else arrayOf("application/pdf")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        androidx.compose.material3.Text(
                            if (files.isEmpty()) "Choose files (up to 40)" else "Choose files · ${files.size} selected",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    files.forEachIndexed { index, uri ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Text(
                                "${index + 1}. ${displayName(context, uri)}",
                                modifier = Modifier.weight(1f),
                                color = TextSecondary,
                                maxLines = 1
                            )
                            IconButton(
                                onClick = { files = moveItem(files, index, index - 1) },
                                enabled = index > 0
                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up") }
                            IconButton(
                                onClick = { files = moveItem(files, index, index + 1) },
                                enabled = index < files.lastIndex
                            ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move down") }
                        }
                    }
                    androidx.compose.material3.Text("Page size", color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfPageSize.entries.forEach { item ->
                            FilterChip(
                                selected = pageSize == item,
                                onClick = { pageSize = item },
                                label = { androidx.compose.material3.Text(item.label) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = landscape, onCheckedChange = { landscape = it })
                        androidx.compose.material3.Text("Landscape pages", color = TextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fitToPage, onCheckedChange = { fitToPage = it })
                        androidx.compose.material3.Text("Fit within page (off = fill/crop)", color = TextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = grayscale, onCheckedChange = { grayscale = it })
                        androidx.compose.material3.Text("Grayscale output", color = TextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includePageNumbers, onCheckedChange = { includePageNumbers = it })
                        androidx.compose.material3.Text("Add page numbers", color = TextPrimary)
                    }
                    androidx.compose.material3.Text("Page margin: ${margin.toInt()} pt", color = TextSecondary)
                    Slider(value = margin, onValueChange = { margin = it }, valueRange = 0f..72f)
                    Button(
                        onClick = { outputPicker.launch("glitch-document.pdf") },
                        enabled = files.isNotEmpty() && !processing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Text(if (processing) "Creating…" else "Choose save location & create PDF")
                    }
                }
            }
            if (processing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            androidx.compose.material3.Text(status, color = TextSecondary)
        }
    }
}

private data class PdfExportOptions(
    val pageSize: PdfPageSize,
    val landscape: Boolean,
    val fitToPage: Boolean,
    val grayscale: Boolean,
    val includePageNumbers: Boolean,
    val margin: Float
)

private const val MAX_PDF_PAGES = 200
private const val MAX_IMAGE_EDGE = 4096

private fun exportPdf(
    context: Context,
    files: List<Uri>,
    outputUri: Uri,
    mode: PdfInputMode,
    options: PdfExportOptions
): Int {
    val document = PdfDocument()
    var pageNumber = 0
    try {
        files.forEach { uri ->
            if (mode == PdfInputMode.IMAGES) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                } ?: throw IOException("Could not read ${displayName(context, uri)}.")
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw IOException("${displayName(context, uri)} is not a supported image.")
                }
                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
                }
                val bitmap = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOptions)
                }
                    ?: throw IOException("${displayName(context, uri)} is not a supported image.")
                try {
                    ensurePageCapacity(pageNumber)
                    pageNumber++
                    addBitmapPage(document, bitmap, pageNumber, options)
                } finally {
                    bitmap.recycle()
                }
            } else {
                val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IOException("Could not open ${displayName(context, uri)}.")
                descriptor.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (index in 0 until renderer.pageCount) {
                            ensurePageCapacity(pageNumber)
                            renderer.openPage(index).use { sourcePage ->
                                val scale = minOf(1f, 1600f / maxOf(sourcePage.width, sourcePage.height))
                                val bitmap = Bitmap.createBitmap(
                                    (sourcePage.width * scale).toInt().coerceAtLeast(1),
                                    (sourcePage.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bitmap.eraseColor(Color.WHITE)
                                sourcePage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                try {
                                    pageNumber++
                                    addBitmapPage(document, bitmap, pageNumber, options)
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
            }
        }
        if (pageNumber == 0) throw IOException("There were no pages to export.")
        val output = context.contentResolver.openOutputStream(outputUri, "w")
            ?: throw IOException("Could not write the selected output file.")
        output.use(document::writeTo)
        return pageNumber
    } finally {
        document.close()
    }
}

private fun ensurePageCapacity(currentPageCount: Int) {
    if (currentPageCount >= MAX_PDF_PAGES) {
        throw IOException("PDF creation is limited to $MAX_PDF_PAGES pages per file.")
    }
}

private fun calculateInSampleSize(width: Int, height: Int): Int {
    var sampleSize = 1
    while (width / sampleSize > MAX_IMAGE_EDGE || height / sampleSize > MAX_IMAGE_EDGE) {
        sampleSize *= 2
    }
    return sampleSize
}

private fun addBitmapPage(document: PdfDocument, bitmap: Bitmap, pageNumber: Int, options: PdfExportOptions) {
    val portraitWidth = options.pageSize.width.toFloat()
    val portraitHeight = options.pageSize.height.toFloat()
    val pageWidth = if (options.landscape) portraitHeight else portraitWidth
    val pageHeight = if (options.landscape) portraitWidth else portraitHeight
    val page = document.startPage(
        PdfDocument.PageInfo.Builder(pageWidth.toInt(), pageHeight.toInt(), pageNumber).create()
    )
    page.canvas.drawColor(Color.WHITE)
    val content = RectF(
        options.margin,
        options.margin,
        pageWidth - options.margin,
        pageHeight - options.margin - if (options.includePageNumbers) 24f else 0f
    )
    val sourceWidth = bitmap.width.toFloat()
    val sourceHeight = bitmap.height.toFloat()
    val scale = if (options.fitToPage) {
        minOf(content.width() / sourceWidth, content.height() / sourceHeight)
    } else {
        maxOf(content.width() / sourceWidth, content.height() / sourceHeight)
    }
    val drawWidth = sourceWidth * scale
    val drawHeight = sourceHeight * scale
    val target = RectF(
        content.centerX() - drawWidth / 2f,
        content.centerY() - drawHeight / 2f,
        content.centerX() + drawWidth / 2f,
        content.centerY() + drawHeight / 2f
    )
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (options.grayscale) {
            colorFilter = android.graphics.ColorMatrixColorFilter(
                android.graphics.ColorMatrix().apply { setSaturation(0f) }
            )
        }
    }
    val save = page.canvas.save()
    page.canvas.clipRect(content)
    page.canvas.drawBitmap(bitmap, null, target, paint)
    page.canvas.restoreToCount(save)
    if (options.includePageNumbers) {
        page.canvas.drawText(
            pageNumber.toString(),
            pageWidth / 2f,
            pageHeight - options.margin / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 10f
                textAlign = Paint.Align.CENTER
            }
        )
    }
    document.finishPage(page)
}

private fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && it.moveToFirst()) return it.getString(index)
    }
    return uri.lastPathSegment ?: "document"
}

private fun moveItem(items: List<Uri>, from: Int, to: Int): List<Uri> {
    if (to !in items.indices || from !in items.indices) return items
    return items.toMutableList().apply { add(to, removeAt(from)) }
}
