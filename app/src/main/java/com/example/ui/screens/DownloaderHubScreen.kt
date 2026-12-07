package com.example.ui.screens

import androidx.compose.runtime.Composable
import java.net.URI
import java.net.URISyntaxException

@Composable
fun DownloaderHubScreen(onNavigateBack: () -> Unit) {
    MusicTubeScreen(onNavigateBack = onNavigateBack)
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
