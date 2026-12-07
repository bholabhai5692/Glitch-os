package com.example.ui.screens

import android.content.Context
import android.os.Environment
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.IOException
import java.util.UUID

internal data class YtDlpMediaPreview(
    val sourceUrl: String,
    val mediaType: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    val playableUrl: String
)

internal fun fetchYtDlpPreview(
    context: Context,
    url: String,
    mediaType: String
): YtDlpMediaPreview {
    YoutubeDL.getInstance().init(context.applicationContext)
    val info = YoutubeDL.getInstance().getInfo(createMediaRequest(url, mediaType))
    val playableUrl = info.url?.takeIf(::isHttpUrl)
        ?: throw IOException("yt-dlp did not return a playable preview for this link.")

    return YtDlpMediaPreview(
        sourceUrl = url,
        mediaType = mediaType,
        title = info.title?.takeIf(String::isNotBlank)
            ?: info.fulltitle?.takeIf(String::isNotBlank)
            ?: "Untitled media",
        uploader = info.uploader?.takeIf(String::isNotBlank),
        durationSeconds = info.duration,
        thumbnailUrl = info.thumbnail?.takeIf(::isHttpUrl),
        playableUrl = playableUrl
    )
}

internal fun downloadWithYtDlp(
    context: Context,
    url: String,
    mediaType: String,
    processId: String,
    onProgress: (Float, String) -> Unit
): File {
    val downloadDirectory = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "Glitch OS"
    )
    if (!downloadDirectory.exists() && !downloadDirectory.mkdirs()) {
        throw IOException("Could not create the Downloads/Glitch OS folder.")
    }

    val jobDirectory = File(downloadDirectory, ".tmp-${UUID.randomUUID()}")
    if (!jobDirectory.mkdirs()) {
        throw IOException("Could not create a temporary download folder.")
    }

    try {
        YoutubeDL.getInstance().init(context.applicationContext)
        val request = createMediaRequest(url, mediaType).apply {
            addOption("--no-mtime")
            addOption("-o", "${jobDirectory.absolutePath}/%(title)s [%(id)s].%(ext)s")
        }
        YoutubeDL.getInstance().execute(request, processId) { percentage, _, line ->
            onProgress(percentage.coerceIn(0f, 100f), line)
        }

        val downloadedFile = jobDirectory.listFiles()
            .orEmpty()
            .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            .maxByOrNull { it.length() }
            ?: throw IOException("yt-dlp finished without producing a media file.")

        val destination = uniqueDownloadFile(downloadDirectory, downloadedFile.name)
        if (!downloadedFile.renameTo(destination)) {
            throw IOException("The video downloaded, but could not be moved into Downloads/Glitch OS.")
        }
        return destination
    } finally {
        if (jobDirectory.exists() && !jobDirectory.deleteRecursively()) {
            Log.w("YtDlpDownloader", "Could not remove temporary download files.")
        }
    }
}

internal fun formatPreviewDuration(durationSeconds: Int): String {
    if (durationSeconds <= 0) return "Duration unavailable"
    val hours = durationSeconds / 3600
    val minutes = durationSeconds % 3600 / 60
    val seconds = durationSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun createMediaRequest(url: String, mediaType: String) =
    YoutubeDLRequest(url).apply {
        addOption("--no-playlist")
        addOption(
            "-f",
            if (mediaType == "audio") "bestaudio[ext=m4a]/bestaudio" else "best[ext=mp4]/best"
        )
    }

private fun isHttpUrl(value: String): Boolean {
    val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
    return uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrBlank()
}

private fun uniqueDownloadFile(directory: File, originalName: String): File {
    val original = File(directory, originalName)
    if (!original.exists()) return original

    val baseName = original.nameWithoutExtension
    val extension = original.extension
    var suffix = 1
    var candidate: File
    do {
        val numberedName = if (extension.isBlank()) {
            "$baseName ($suffix)"
        } else {
            "$baseName ($suffix).$extension"
        }
        candidate = File(directory, numberedName)
        suffix++
    } while (candidate.exists())
    return candidate
}
