package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.net.URI
import java.net.URISyntaxException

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
    var isYtdlnisInstalled by remember {
        mutableStateOf(context.packageManager.getLaunchIntentForPackage(YTDLNIS_PACKAGE) != null)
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

    fun sendUrlToYtdlnis() {
        val normalizedUrl = normalizeWebUrl(url)
        if (normalizedUrl == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar("Enter a valid http or https link.") }
            return
        }
        if (!isYtdlnisInstalled) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Install YTDLnis to continue. Opening its official releases.")
            }
            openOfficialReleasePage()
            return
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, normalizedUrl)
            putExtra("TYPE", selectedType)
            setPackage(YTDLNIS_PACKAGE)
        }
        try {
            context.startActivity(shareIntent)
        } catch (_: ActivityNotFoundException) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("YTDLnis could not accept this link. Open the downloader app and try again.")
            }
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
                        if (isYtdlnisInstalled) "YTDLnis is ready" else "Connect YTDLnis",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isYtdlnisInstalled) {
                            "Send a link directly to YTDLnis, or open it to use its complete downloader."
                        } else {
                            "Install the separate YTDLnis app to access its downloader and full feature set here."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Video, audio, or playlist link") },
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
                    Button(onClick = { sendUrlToYtdlnis() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isYtdlnisInstalled) "Continue in YTDLnis" else "Get YTDLnis",
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (isYtdlnisInstalled) {
                        Button(onClick = { openYtdlnis() }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null)
                            Text("Open all downloader features", modifier = Modifier.padding(start = 8.dp))
                        }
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
                    Text("Available in YTDLnis", color = CyberCyan, fontWeight = FontWeight.Bold)
                    Text(
                        "- Audio/video, playlists, bulk links, and supported websites\n" +
                            "- Download queue, schedules, history, and channel monitoring\n" +
                            "- Subtitles, metadata, chapters, trimming, and format options\n" +
                            "- Cookies, command templates, plugins, and app settings",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Text(
                "YTDLnis is a separate GPL-3.0 app and is not bundled into Glitch OS. " +
                    "Use the official release page, and only download media you have permission to save.",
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
