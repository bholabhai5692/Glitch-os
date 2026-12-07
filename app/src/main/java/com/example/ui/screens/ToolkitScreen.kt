package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.example.tools.toolkit.ImageMetadataTools
import com.example.tools.toolkit.MediaToolExporter
import com.example.tools.toolkit.NetworkDiagnosticResult
import com.example.tools.toolkit.NetworkDiagnostics
import com.example.tools.toolkit.StorageFile
import com.example.tools.toolkit.StorageScanResult
import com.example.tools.toolkit.StorageScanner
import com.example.tools.toolkit.SubtitleCue
import com.example.tools.toolkit.createSrt
import com.example.tools.toolkit.formatBytes
import com.example.tools.toolkit.parseTimeToMillis
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

private const val TOOL_PREFERENCES = "toolkit_preferences"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolkitScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) {
        context.getSharedPreferences(TOOL_PREFERENCES, Context.MODE_PRIVATE)
    }

    var mediaEnabled by remember { mutableStateOf(preferences.getBoolean("media_enabled", false)) }
    var captionsEnabled by remember { mutableStateOf(preferences.getBoolean("captions_enabled", false)) }
    var metadataEnabled by remember { mutableStateOf(preferences.getBoolean("metadata_enabled", false)) }
    var storageEnabled by remember { mutableStateOf(preferences.getBoolean("storage_enabled", false)) }
    var networkEnabled by remember { mutableStateOf(preferences.getBoolean("network_enabled", false)) }
    var outputHeight by remember { mutableStateOf(preferences.getInt("output_height", 720)) }
    var trimStart by remember { mutableStateOf("0") }
    var trimEnd by remember { mutableStateOf("") }
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoName by remember { mutableStateOf<String?>(null) }
    var videoDurationMs by remember { mutableStateOf<Long?>(null) }
    var isMediaBusy by remember { mutableStateOf(false) }
    var mediaStatus by remember { mutableStateOf("Choose a video to trim, resize, or extract its audio.") }

    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var selectedImageName by remember { mutableStateOf<String?>(null) }
    var imageMetadata by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var removeAllMetadata by remember {
        mutableStateOf(preferences.getBoolean("metadata_remove_all", true))
    }
    var metadataStatus by remember { mutableStateOf("JPEG metadata is inspected locally on this device.") }

    var captionStart by remember { mutableStateOf("0") }
    var captionEnd by remember { mutableStateOf("3") }
    var captionText by remember { mutableStateOf("") }
    var captionLanguage by remember {
        mutableStateOf(preferences.getString("caption_language", "en-US") ?: "en-US")
    }
    val captionCues = remember { mutableStateListOf<SubtitleCue>() }
    var captionStatus by remember { mutableStateOf("Create timed subtitle cues and export them as an SRT file.") }
    var pendingSrt by remember { mutableStateOf<String?>(null) }

    var selectedTree by remember { mutableStateOf<Uri?>(null) }
    var minFileSizeMb by remember { mutableStateOf(preferences.getInt("storage_min_mb", 100).toFloat()) }
    var includeHidden by remember { mutableStateOf(preferences.getBoolean("storage_hidden", false)) }
    var recursiveScan by remember { mutableStateOf(preferences.getBoolean("storage_recursive", true)) }
    var findDuplicates by remember { mutableStateOf(preferences.getBoolean("storage_duplicates", false)) }
    var isStorageBusy by remember { mutableStateOf(false) }
    var storageScanJob by remember { mutableStateOf<Job?>(null) }
    var storageResult by remember { mutableStateOf<StorageScanResult?>(null) }
    var storageStatus by remember { mutableStateOf("Choose a folder to review its largest files.") }
    var fileToDelete by remember { mutableStateOf<StorageFile?>(null) }

    var networkTimeout by remember { mutableStateOf(preferences.getInt("network_timeout", 5_000).toFloat()) }
    var isNetworkBusy by remember { mutableStateOf(false) }
    var networkResult by remember { mutableStateOf<NetworkDiagnosticResult?>(null) }
    var networkStatus by remember { mutableStateOf("Network checks run only when you tap Test network.") }

    fun persistBoolean(key: String, value: Boolean) {
        preferences.edit { putBoolean(key, value) }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedVideo = uri
            selectedVideoName = queryDisplayName(context, uri)
            scope.launch {
                try {
                    val duration = withContext(Dispatchers.IO) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(context, uri)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull()
                        } finally {
                            retriever.release()
                        }
                    }
                    videoDurationMs = duration
                    trimStart = "0"
                    trimEnd = duration?.let { "%.1f".format(java.util.Locale.ROOT, it / 1000.0) }.orEmpty()
                    mediaStatus = if (duration == null) {
                        "Could not read the video duration. Choose a supported video file."
                    } else {
                        "Video ready · ${formatDuration(duration)}"
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    mediaStatus = "Could not read this video: ${exception.message ?: "unsupported file"}"
                }
            }
        } else {
            mediaStatus = "No video selected."
        }
    }

    val videoOutputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { outputUri ->
        val source = selectedVideo
        if (outputUri == null || source == null) return@rememberLauncherForActivityResult
        val startMs = parseTimeToMillis(trimStart)
        val endMs = parseTimeToMillis(trimEnd)
        val duration = videoDurationMs
        if (startMs == null || endMs == null || startMs >= endMs ||
            duration == null || endMs > duration
        ) {
            mediaStatus = "Enter a valid trim range in seconds or HH:MM:SS format."
            return@rememberLauncherForActivityResult
        }

        isMediaBusy = true
        mediaStatus = "Preparing video export..."
        val outputFile = File(context.cacheDir, "toolkit_${UUID.randomUUID()}.mp4")
        try {
            MediaToolExporter.trimAndResize(
                context = context,
                input = source,
                output = outputFile,
                startMs = startMs,
                endMs = endMs,
                outputHeight = outputHeight
            ) { result ->
                scope.launch {
                    try {
                        result.getOrThrow()
                        withContext(Dispatchers.IO) {
                            val destination = context.contentResolver.openOutputStream(outputUri, "w")
                                ?: throw IOException("Could not open the chosen output file.")
                            destination.use { output ->
                                outputFile.inputStream().use { input -> input.copyTo(output) }
                            }
                        }
                        mediaStatus = "Trimmed video saved."
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        mediaStatus = "Video export failed: ${exception.message ?: "unknown error"}"
                    } finally {
                        outputFile.delete()
                        isMediaBusy = false
                    }
                }
            }
        } catch (exception: Exception) {
            outputFile.delete()
            isMediaBusy = false
            mediaStatus = "Video export failed: ${exception.message ?: "invalid export settings"}"
        }
    }

    val audioOutputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4")
    ) { outputUri ->
        val source = selectedVideo
        if (outputUri == null || source == null) return@rememberLauncherForActivityResult
        isMediaBusy = true
        mediaStatus = "Extracting audio..."
        val outputFile = File(context.cacheDir, "toolkit_audio_${UUID.randomUUID()}.mp4")
        try {
            MediaToolExporter.extractAudio(context, source, outputFile) { result ->
                scope.launch {
                    try {
                        result.getOrThrow()
                        withContext(Dispatchers.IO) {
                            val destination = context.contentResolver.openOutputStream(outputUri, "w")
                                ?: throw IOException("Could not open the chosen audio output file.")
                            destination.use { output ->
                                outputFile.inputStream().use { input -> input.copyTo(output) }
                            }
                        }
                        mediaStatus = "Audio saved."
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        mediaStatus = "Audio extraction failed: ${exception.message ?: "unknown error"}"
                    } finally {
                        outputFile.delete()
                        isMediaBusy = false
                    }
                }
            }
        } catch (exception: Exception) {
            outputFile.delete()
            isMediaBusy = false
            mediaStatus = "Audio extraction failed: ${exception.message ?: "unsupported video"}"
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedImage = uri
        selectedImageName = uri?.let { queryDisplayName(context, it) }
        if (uri == null) {
            imageMetadata = emptyMap()
            metadataStatus = "No image selected."
        } else {
            scope.launch {
                try {
                    imageMetadata = withContext(Dispatchers.IO) {
                        ImageMetadataTools.readCommonMetadata(context.contentResolver, uri)
                    }
                    metadataStatus = if (imageMetadata.isEmpty()) {
                        "No common EXIF metadata was found."
                    } else {
                        "Found ${imageMetadata.size} common EXIF field(s)."
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    metadataStatus = "Could not inspect image metadata: ${exception.message ?: "unsupported image"}"
                }
            }
        }
    }

    val imageOutputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { outputUri ->
        val source = selectedImage
        if (outputUri == null || source == null) return@rememberLauncherForActivityResult
        metadataStatus = "Removing selected EXIF fields..."
        scope.launch {
            val cacheFile = File(context.cacheDir, "metadata_${UUID.randomUUID()}.jpg")
            try {
                withContext(Dispatchers.IO) {
                    ImageMetadataTools.stripCommonMetadata(
                        contentResolver = context.contentResolver,
                        inputUri = source,
                        outputUri = outputUri,
                        cacheFile = cacheFile,
                        removeAllCommonMetadata = removeAllMetadata
                    )
                }
                metadataStatus = "Cleaned JPEG saved. Other metadata formats, including some XMP data, may remain."
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                metadataStatus = "Could not save cleaned image: ${exception.message ?: "write failed"}"
            } finally {
                cacheFile.delete()
            }
        }
    }

    val storagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        selectedTree = uri
        storageResult = null
        if (uri == null) {
            storageStatus = "No folder selected."
        } else {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                storageStatus = "Folder selected. Scan is read-only until you explicitly delete a file."
            } catch (exception: SecurityException) {
                storageStatus = "Could not keep folder access: ${exception.message ?: "permission denied"}"
            }
        }
    }

    val speechPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val recognized = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !recognized.isNullOrBlank()) {
            captionText = recognized
            captionStatus = "Dictation added to the caption editor. Set its start and end times, then add it."
        } else {
            captionStatus = "No speech was recognized."
        }
    }

    val srtOutputPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { outputUri ->
        val srt = pendingSrt
        if (outputUri == null || srt == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(outputUri, "w")
                        ?: throw IOException("Could not open the selected SRT output.")
                    output.use { it.write(srt.toByteArray(Charsets.UTF_8)) }
                }
                captionStatus = "SRT subtitle file saved."
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                captionStatus = "Could not save SRT: ${exception.message ?: "write failed"}"
            } finally {
                pendingSrt = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Utility toolkit", color = TextPrimary, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                }
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 110.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Five user-controlled tools. Each tool is opt-in, settings are stored on this device, and file access is limited to items you choose.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            item {
                ToolkitCard(
                    title = "Offline Media Toolkit",
                    description = "Trim and resize a video, or extract its audio. Exports are created only after you choose a destination.",
                    icon = Icons.Default.VideoFile,
                    enabled = mediaEnabled,
                    onEnabledChanged = {
                        mediaEnabled = it
                        persistBoolean("media_enabled", it)
                    }
                ) {
                    OutlinedButton(
                        onClick = { videoPicker.launch(arrayOf("video/*")) },
                        enabled = !isMediaBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(selectedVideoName ?: "Choose a video", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (videoDurationMs != null) {
                        Text("Duration: ${formatDuration(videoDurationMs!!)}", color = TextSecondary)
                        Text("Trim range (seconds or HH:MM:SS)", color = TextPrimary, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = trimStart,
                                onValueChange = { trimStart = it },
                                label = { Text("Start") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                            OutlinedTextField(
                                value = trimEnd,
                                onValueChange = { trimEnd = it },
                                label = { Text("End") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        Text("Output height", color = TextPrimary, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(480, 720, 1080).forEach { height ->
                                OptionButton(
                                    label = "${height}p",
                                    selected = outputHeight == height,
                                    enabled = !isMediaBusy,
                                    onClick = {
                                        outputHeight = height
                                        preferences.edit { putInt("output_height", height) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Button(
                            onClick = { videoOutputPicker.launch("trimmed_video.mp4") },
                            enabled = !isMediaBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isMediaBusy) "Processing..." else "Trim and resize video")
                        }
                        OutlinedButton(
                            onClick = { audioOutputPicker.launch("extracted_audio.mp4") },
                            enabled = !isMediaBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Extract audio")
                        }
                    }
                    StatusText(mediaStatus)
                }
            }

            item {
                ToolkitCard(
                    title = "Caption Studio",
                    description = "Dictate individual caption lines, set their timing, and export an editable SRT subtitle file.",
                    icon = Icons.Default.Subtitles,
                    enabled = captionsEnabled,
                    onEnabledChanged = {
                        captionsEnabled = it
                        persistBoolean("captions_enabled", it)
                    }
                ) {
                    OutlinedTextField(
                        value = captionLanguage,
                        onValueChange = {
                            captionLanguage = it
                            preferences.edit { putString("caption_language", it) }
                        },
                        label = { Text("Dictation language tag (e.g. en-US, hi-IN)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, captionLanguage)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak one caption line")
                            }
                            try {
                                speechPicker.launch(intent)
                            } catch (exception: android.content.ActivityNotFoundException) {
                                captionStatus = "No speech recognition app is available on this device."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Dictate caption line")
                    }
                    Text(
                        "Dictation uses the device's configured speech recognizer and creates one caption at a time; it does not automatically transcribe an entire video.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = captionStart,
                            onValueChange = { captionStart = it },
                            label = { Text("Start (s or HH:MM:SS)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        OutlinedTextField(
                            value = captionEnd,
                            onValueChange = { captionEnd = it },
                            label = { Text("End (s or HH:MM:SS)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    OutlinedTextField(
                        value = captionText,
                        onValueChange = { captionText = it },
                        label = { Text("Caption text") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Button(
                        onClick = {
                            val start = parseTimeToMillis(captionStart)
                            val end = parseTimeToMillis(captionEnd)
                            if (start == null || end == null || start >= end || captionText.isBlank()) {
                                captionStatus = "Enter caption text and a valid start/end time."
                            } else {
                                captionCues += SubtitleCue(start, end, captionText.trim())
                                captionText = ""
                                captionStatus = "${captionCues.size} caption cue(s) ready."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add caption cue")
                    }
                    captionCues.forEachIndexed { index, cue ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${formatDuration(cue.startMs)}–${formatDuration(cue.endMs)}  ${cue.text}",
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { captionCues.removeAt(index) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove caption")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val srt = createSrt(captionCues)
                            if (srt.isBlank()) {
                                captionStatus = "Add at least one valid caption cue before exporting."
                            } else {
                                pendingSrt = srt
                                srtOutputPicker.launch("captions.srt")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Export SRT")
                    }
                    StatusText(captionStatus)
                }
            }

            item {
                ToolkitCard(
                    title = "Photo Metadata Privacy",
                    description = "Inspect common JPEG EXIF fields and save a separate copy with GPS-only or common EXIF fields removed.",
                    icon = Icons.Default.Security,
                    enabled = metadataEnabled,
                    onEnabledChanged = {
                        metadataEnabled = it
                        persistBoolean("metadata_enabled", it)
                    }
                ) {
                    OutlinedButton(
                        onClick = { imagePicker.launch(arrayOf("image/jpeg")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(selectedImageName ?: "Choose JPEG image", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = removeAllMetadata,
                            onCheckedChange = {
                                removeAllMetadata = it
                                persistBoolean("metadata_remove_all", it)
                            }
                        )
                        Text("Remove common EXIF fields (off = GPS fields only)", color = TextPrimary)
                    }
                    imageMetadata.forEach { (tag, value) ->
                        Text("$tag: $value", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (selectedImage != null) {
                        OutlinedButton(
                            onClick = { imageOutputPicker.launch("cleaned_image.jpg") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save cleaned copy")
                        }
                    }
                    Text(
                        "This writes a new JPEG; the original is not changed. Some XMP or vendor-specific metadata may remain.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    StatusText(metadataStatus)
                }
            }

            item {
                ToolkitCard(
                    title = "Storage Analyzer",
                    description = "Review large files in a folder you explicitly select. Deletion always requires a second confirmation.",
                    icon = Icons.Default.FolderOpen,
                    enabled = storageEnabled,
                    onEnabledChanged = {
                        storageEnabled = it
                        persistBoolean("storage_enabled", it)
                    }
                ) {
                    OutlinedButton(
                        onClick = { storagePicker.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (selectedTree == null) "Choose folder" else "Change folder")
                    }
                    Text("Minimum file size: ${minFileSizeMb.toInt()} MB", color = TextPrimary)
                    Slider(
                        value = minFileSizeMb,
                        onValueChange = {
                            minFileSizeMb = it
                            preferences.edit { putInt("storage_min_mb", it.toInt()) }
                        },
                        valueRange = 1f..1_024f
                    )
                    PreferenceCheckbox(
                        label = "Include hidden files",
                        checked = includeHidden,
                        onCheckedChange = {
                            includeHidden = it
                            persistBoolean("storage_hidden", it)
                        }
                    )
                    PreferenceCheckbox(
                        label = "Scan subfolders",
                        checked = recursiveScan,
                        onCheckedChange = {
                            recursiveScan = it
                            persistBoolean("storage_recursive", it)
                        }
                    )
                    PreferenceCheckbox(
                        label = "Find exact duplicates (SHA-256)",
                        checked = findDuplicates,
                        onCheckedChange = {
                            findDuplicates = it
                            persistBoolean("storage_duplicates", it)
                        }
                    )
                    Button(
                        onClick = {
                            if (isStorageBusy) {
                                storageScanJob?.cancel()
                                return@Button
                            }
                            val folder = selectedTree
                            if (folder == null) {
                                storageStatus = "Choose a folder before scanning."
                            } else {
                                storageScanJob = scope.launch {
                                    isStorageBusy = true
                                    storageResult = null
                                    storageStatus = "Scanning selected folder..."
                                    try {
                                        storageResult = StorageScanner.scan(
                                            context = context,
                                            treeUri = folder,
                                            minSizeBytes = minFileSizeMb.toLong() * 1024 * 1024,
                                            includeHidden = includeHidden,
                                            recursive = recursiveScan,
                                            findDuplicates = findDuplicates
                                        )
                                        val result = storageResult!!
                                        storageStatus = "Reviewed ${result.visitedFileCount} file(s); ${result.files.size} match the size filter."
                                    } catch (exception: CancellationException) {
                                        storageStatus = "Storage scan cancelled."
                                        throw exception
                                    } catch (exception: Exception) {
                                        storageStatus = "Folder scan failed: ${exception.message ?: "provider error"}"
                                    } finally {
                                        isStorageBusy = false
                                        storageScanJob = null
                                    }
                                }
                            }
                        },
                        enabled = selectedTree != null || isStorageBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isStorageBusy) "Cancel scan" else "Analyze folder")
                    }
                    storageResult?.let { result ->
                        if (result.truncated) {
                            Text("Scan reached the 5,000-entry safety limit. Choose a smaller folder for a complete scan.", color = TextSecondary)
                        }
                        if (findDuplicates) {
                            Text(
                                "Exact duplicate groups: ${result.duplicateGroups.size}",
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            result.duplicateGroups.forEachIndexed { index, group ->
                                Text("Duplicate group ${index + 1}", color = CyberCyan)
                                group.forEach { duplicate ->
                                    Text(
                                        "${duplicate.name} · ${formatBytes(duplicate.sizeBytes)}",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        result.files.take(30).forEach { file ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name.ifBlank { "(unnamed file)" }, color = TextPrimary, maxLines = 2)
                                    Text(formatBytes(file.sizeBytes), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { fileToDelete = file }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete ${file.name}",
                                        tint = ErrorRed
                                    )
                                }
                            }
                        }
                        if (result.files.size > 30) {
                            Text("Showing the 30 largest matches out of ${result.files.size}.", color = TextSecondary)
                        }
                    }
                    StatusText(storageStatus)
                }
            }

            item {
                ToolkitCard(
                    title = "Network Diagnostics",
                    description = "On demand, checks current network state, DNS resolution, and HTTPS response time against an Android connectivity-check endpoint.",
                    icon = Icons.Default.Speed,
                    enabled = networkEnabled,
                    onEnabledChanged = {
                        networkEnabled = it
                        persistBoolean("network_enabled", it)
                    }
                ) {
                    Text("HTTPS timeout: ${(networkTimeout / 1_000).toInt()} seconds", color = TextPrimary)
                    Slider(
                        value = networkTimeout,
                        onValueChange = {
                            networkTimeout = it
                            preferences.edit { putInt("network_timeout", it.toInt()) }
                        },
                        valueRange = 1_000f..15_000f,
                        steps = 13
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                isNetworkBusy = true
                                networkResult = null
                                networkStatus = "Running DNS and HTTPS checks..."
                                try {
                                    networkResult = NetworkDiagnostics.run(context, networkTimeout.toInt())
                                    networkStatus = "Network check finished."
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (exception: Exception) {
                                    networkStatus = "Network check failed: ${exception.message ?: "unknown error"}"
                                } finally {
                                    isNetworkBusy = false
                                }
                            }
                        },
                        enabled = !isNetworkBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isNetworkBusy) "Testing..." else "Test network")
                    }
                    networkResult?.let { result -> NetworkResultDetails(result) }
                    StatusText(networkStatus)
                    Text(
                        "This is a connectivity and latency check, not a bandwidth speed test. It uses the device DNS resolver and sends a small request to connectivitycheck.gstatic.com only when you start it.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    val pendingDelete = fileToDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Delete selected file?") },
            text = {
                Text(
                    "Delete ${pendingDelete.name.ifBlank { "this file" }} (${formatBytes(pendingDelete.sizeBytes)}) from the folder you selected? This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tree = selectedTree
                        fileToDelete = null
                        if (tree == null) {
                            storageStatus = "The selected folder is no longer available."
                        } else {
                            scope.launch {
                                try {
                                    val deleted = withContext(Dispatchers.IO) {
                                        DocumentsContract.deleteDocument(
                                            context.contentResolver,
                                            pendingDelete.uri
                                        )
                                    }
                                    if (!deleted) throw IOException("The document provider refused to delete this file.")
                                    storageResult?.let { current ->
                                        storageResult = current.copy(
                                            files = current.files.filterNot { it.uri == pendingDelete.uri },
                                            duplicateGroups = current.duplicateGroups.mapNotNull { group ->
                                            group.filterNot { it.uri == pendingDelete.uri }.takeIf { it.size > 1 }
                                            },
                                            visitedFileCount = (current.visitedFileCount - 1).coerceAtLeast(0)
                                        )
                                    }
                                    storageStatus = "File deleted. Rescan to refresh the folder report."
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (exception: Exception) {
                                    storageStatus = "Could not delete the file: ${exception.message ?: "provider error"}"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { fileToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ToolkitCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = CyberCyan)
                Spacer(Modifier.width(8.dp))
                Text(title, modifier = Modifier.weight(1f), color = TextPrimary, fontWeight = FontWeight.Bold)
                Switch(checked = enabled, onCheckedChange = onEnabledChanged)
            }
            Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            if (enabled) {
                content()
            } else {
                Text("This tool is off. Turn it on to use it.", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun OptionButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) CyberCyan.copy(alpha = 0.18f) else DarkSurfaceElevated,
            contentColor = if (selected) CyberCyan else TextPrimary
        )
    ) {
        Text(label)
    }
}

@Composable
private fun PreferenceCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, color = TextPrimary)
    }
}

@Composable
private fun StatusText(status: String) {
    Text(status, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun NetworkResultDetails(result: NetworkDiagnosticResult) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Connection: ${result.connectionType}", color = TextPrimary)
        Text("Validated internet: ${if (result.validatedInternet) "Yes" else "No"}", color = TextSecondary)
        Text("DNS lookup: ${result.dnsLookupMillis?.let { "$it ms" } ?: "Failed"}", color = TextSecondary)
        Text(
            "HTTPS response: ${result.httpsResponseCode?.toString() ?: "Unavailable"} · " +
                (result.httpsLatencyMillis?.let { "$it ms" } ?: "no response"),
            color = TextSecondary
        )
        result.error?.let { Text("Details: $it", color = ErrorRed, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && column >= 0) cursor.getString(column) else null
    }

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(java.util.Locale.ROOT, hours, minutes, seconds)
    } else {
        "%02d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }
}
