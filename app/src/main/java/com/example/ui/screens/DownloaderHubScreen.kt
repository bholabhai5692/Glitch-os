package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.ui.components.VideoPlayerView
import com.yausername.youtubedl_android.YoutubeDL
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.util.UUID

private const val YTDLNIS_PACKAGE = "com.deniscerri.ytdl"
private const val YTDLNIS_RELEASES = "https://github.com/deniscerri/ytdlnis/releases/latest"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloaderHubScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf("video") }
    var isDownloading by rememberSaveable { mutableStateOf(false) }
    var isCheckingPreview by rememberSaveable { mutableStateOf(false) }
    var downloadProgress by rememberSaveable { mutableStateOf(0f) }
    var downloadStatus by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<YtDlpMediaPreview?>(null) }
    var isPreviewPlaying by rememberSaveable { mutableStateOf(false) }
    val normalizedUrl = normalizeWebUrl(url)
    val currentPreview = preview?.takeIf {
        it.sourceUrl == normalizedUrl && it.mediaType == selectedType
    }
    var startAfterStoragePermission by remember { mutableStateOf(false) }
    var isYtdlnisInstalled by remember {
        mutableStateOf(context.packageManager.getLaunchIntentForPackage(YTDLNIS_PACKAGE) != null)
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startAfterStoragePermission = true
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Storage permission is required to save downloads on this Android version.")
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isYtdlnisInstalled =
                    context.packageManager.getLaunchIntentForPackage(YTDLNIS_PACKAGE) != null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openOfficialReleasePage() {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(YTDLNIS_RELEASES)))
        } catch (_: ActivityNotFoundException) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("No browser is available to open the official release page.")
            }
        }
    }

    fun openYtdlnis() {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(YTDLNIS_PACKAGE)
        if (launchIntent == null) {
            openOfficialReleasePage()
            return
        }
        try {
            context.startActivity(launchIntent)
        } catch (_: ActivityNotFoundException) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("YTDLnis could not be opened. Try installing the latest release.")
            }
        }
    }

    fun checkPreview() {
        if (isCheckingPreview || isDownloading) return
        val sourceUrl = normalizeWebUrl(url)
        if (sourceUrl == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar("Enter a valid http or https link.") }
            return
        }
        val mediaType = selectedType
        isCheckingPreview = true
        isPreviewPlaying = false
        preview = null
        downloadStatus = ""
        coroutineScope.launch {
            try {
                preview = withContext(Dispatchers.IO) {
                    fetchYtDlpPreview(context, sourceUrl, mediaType)
                }
            } catch (exception: YoutubeDLException) {
                snackbarHostState.showSnackbar(
                    "Could not load preview: ${exception.message ?: "yt-dlp could not read this link."}"
                )
            } catch (exception: YoutubeDL.CanceledException) {
                snackbarHostState.showSnackbar("Preview lookup was canceled.")
            } catch (exception: InterruptedException) {
                Thread.currentThread().interrupt()
                snackbarHostState.showSnackbar("Preview lookup was interrupted.")
            } catch (exception: IOException) {
                snackbarHostState.showSnackbar(
                    "Could not load preview: ${exception.message ?: "No playable preview was found."}"
                )
            } catch (exception: IllegalStateException) {
                snackbarHostState.showSnackbar(
                    "Could not load preview: ${exception.message ?: "yt-dlp is not ready."}"
                )
            } finally {
                isCheckingPreview = false
            }
        }
    }

    fun startDownload() {
        if (isDownloading || isCheckingPreview) return
        val normalizedUrl = normalizeWebUrl(url)
        if (normalizedUrl == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar("Enter a valid http or https link.") }
            return
        }
        val mediaType = selectedType
        if (currentPreview?.let {
                it.sourceUrl == normalizedUrl && it.mediaType == mediaType
            } != true
        ) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Check this link first to load its preview.")
            }
            return
        }
        if (
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }

        isDownloading = true
        downloadProgress = 0f
        downloadStatus = "Starting yt-dlp…"
        val processId = UUID.randomUUID().toString()
        coroutineScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadWithYtDlp(context, normalizedUrl, mediaType, processId) { progress, line ->
                        launch {
                            downloadProgress = progress
                            downloadStatus = line.ifBlank { "Downloading…" }
                        }
                    }
                }
                downloadProgress = 100f
                downloadStatus = "Saved to Downloads/Glitch OS/${file.name}"
                snackbarHostState.showSnackbar("Download complete: ${file.name}")
            } catch (exception: YoutubeDLException) {
                downloadStatus = "Download failed: ${exception.message ?: "yt-dlp could not process this link."}"
                snackbarHostState.showSnackbar(downloadStatus)
            } catch (exception: IOException) {
                downloadStatus = "Download failed: ${exception.message ?: "Could not save the downloaded file."}"
                snackbarHostState.showSnackbar(downloadStatus)
            } catch (exception: SecurityException) {
                downloadStatus = "Download failed: storage access was denied."
                snackbarHostState.showSnackbar(downloadStatus)
            } catch (exception: IllegalStateException) {
                downloadStatus = "Download failed: ${exception.message ?: "yt-dlp is not ready."}"
                snackbarHostState.showSnackbar(downloadStatus)
            } finally {
                isDownloading = false
            }
        }
    }

    LaunchedEffect(startAfterStoragePermission) {
        if (startAfterStoragePermission) {
            startAfterStoragePermission = false
            startDownload()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Media downloader", color = TextPrimary, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = DarkBackground)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Download media",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Paste a supported link and download it here with yt-dlp. Files are saved in Downloads/Glitch OS.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Video or audio link") },
                        placeholder = { Text("https://example.com/...") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = selectedType == "video",
                            onClick = { selectedType = "video" },
                            label = { Text("Video") }
                        )
                        FilterChip(
                            selected = selectedType == "audio",
                            onClick = { selectedType = "audio" },
                            label = { Text("Audio") }
                        )
                    }
                    Button(
                        onClick = { checkPreview() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isCheckingPreview && !isDownloading
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null)
                        Text(
                            if (isCheckingPreview) "Checking link…" else "Check link & load preview",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (isCheckingPreview) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            "Getting title and a playable stream from yt-dlp…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    currentPreview?.let { mediaPreview ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                mediaPreview.thumbnailUrl?.let { thumbnail ->
                                    AsyncImage(
                                        model = thumbnail,
                                        contentDescription = "${mediaPreview.title} thumbnail",
                                        modifier = Modifier.fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Text(
                                    mediaPreview.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    listOfNotNull(
                                        mediaPreview.uploader,
                                        formatPreviewDuration(mediaPreview.durationSeconds)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Button(
                                    onClick = { isPreviewPlaying = !isPreviewPlaying },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Text(
                                        if (isPreviewPlaying) "Stop preview" else "Play preview",
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                                if (isPreviewPlaying) {
                                    VideoPlayerView(
                                        videoUri = Uri.parse(mediaPreview.playableUrl),
                                        modifier = Modifier.fillMaxWidth()
                                            .height(220.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        autoPlay = true
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { startDownload() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = currentPreview != null && !isDownloading && !isCheckingPreview
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isDownloading) "Downloading…" else "Download with yt-dlp",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (isDownloading || downloadStatus.isNotBlank()) {
                        if (isDownloading) {
                            LinearProgressIndicator(
                                progress = downloadProgress / 100f,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${downloadProgress.toInt()}% · $downloadStatus",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Text(
                                downloadStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Button(onClick = { openYtdlnis() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null)
                        Text(
                            if (isYtdlnisInstalled) "Open YTDLnis for its queue and other tools" else "Get YTDLnis for its queue and other tools",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Powered by yt-dlp", color = CyberCyan, fontWeight = FontWeight.Bold)
                    Text(
                        "- Downloads supported public links directly to your device\n" +
                            "- Video mode prefers a single MP4 stream; audio mode saves the best available audio stream\n" +
                            "- For playlists, queued jobs, subtitles, cookies, or advanced format controls, open YTDLnis",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Text(
                "yt-dlp is provided through the GPL-3.0 youtubedl-android library. " +
                    "Only download media you have permission to save.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

internal fun normalizeWebUrl(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val candidate = if ("://" in trimmed) trimmed else "https://$trimmed"
    val uri = try {
        URI(candidate)
    } catch (_: URISyntaxException) {
        return null
    }
    return candidate.takeIf {
        uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank()
    }
}
