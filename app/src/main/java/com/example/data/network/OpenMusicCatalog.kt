package com.example.data.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OpenMusicSong(
    val identifier: String,
    val title: String,
    val artist: String,
    val subjects: List<String>,
    val licenseUrl: String,
    val durationSeconds: Int,
    val thumbnailUrl: String
)

data class OpenMusicPage(
    val songs: List<OpenMusicSong>,
    val total: Int,
    val languageFallback: Boolean = false
)

data class DownloadedOpenMusicTrack(
    val uri: String,
    val displayPath: String
)

class OpenMusicCatalog {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    fun search(
        query: String,
        language: String,
        genres: List<String>,
        offset: Int,
        limit: Int = PAGE_SIZE
    ): OpenMusicPage {
        val matchedLanguage = searchPage(query, language, genres, offset, limit)
        if (matchedLanguage.songs.isNotEmpty() || language == ANY_LANGUAGE) return matchedLanguage
        val fallback = searchPage(query, ANY_LANGUAGE, genres, offset, limit)
        return fallback.copy(languageFallback = fallback.songs.isNotEmpty())
    }

    private fun searchPage(
        query: String,
        language: String,
        genres: List<String>,
        offset: Int,
        limit: Int
    ): OpenMusicPage {
        val searchQuery = buildString {
            append("mediatype:audio AND licenseurl:\"$CC_BY_LICENSE\"")
            if (language != ANY_LANGUAGE) {
                append(" AND language:\"${escapeSearchTerm(language)}\"")
            }
            if (genres.isNotEmpty()) {
                append(" AND (")
                append(genres.joinToString(" OR ") { "subject:\"${escapeSearchTerm(it)}\"" })
                append(')')
            }
            if (query.isNotBlank()) {
                val escapedQuery = escapeSearchTerm(query.trim())
                append(" AND (title:\"$escapedQuery\" OR creator:\"$escapedQuery\")")
            }
        }
        val url = "https://archive.org/advancedsearch.php".toHttpUrl().newBuilder()
            .addQueryParameter("q", searchQuery)
            .addQueryParameter("fl[]", "identifier")
            .addQueryParameter("fl[]", "title")
            .addQueryParameter("fl[]", "creator")
            .addQueryParameter("fl[]", "licenseurl")
            .addQueryParameter("fl[]", "subject")
            .addQueryParameter("fl[]", "runtime")
            .addQueryParameter("sort[]", "downloads desc")
            .addQueryParameter("rows", limit.toString())
            .addQueryParameter("page", (offset / limit + 1).toString())
            .addQueryParameter("output", "json")
            .build()
        val json = executeJson(url.toString())
        val response = json.optJSONObject("response")
            ?: throw IOException("The open music catalog returned an invalid response.")
        val documents = response.optJSONArray("docs") ?: JSONArray()
        val songs = buildList {
            for (index in 0 until documents.length()) {
                val document = documents.optJSONObject(index) ?: continue
                val license = document.optString("licenseurl")
                if (!isAllowedLicense(license)) continue
                val identifier = document.optString("identifier").takeIf(String::isNotBlank) ?: continue
                val title = document.optString("title").takeIf(String::isNotBlank) ?: "Untitled track"
                add(
                    OpenMusicSong(
                        identifier = identifier,
                        title = title,
                        artist = document.optString("creator").ifBlank { "Unknown artist" },
                        subjects = jsonStringList(document.opt("subject")),
                        licenseUrl = license,
                        durationSeconds = parseDuration(document.optString("runtime")),
                        thumbnailUrl = "https://archive.org/services/img/${encodePath(identifier)}"
                    )
                )
            }
        }
        return OpenMusicPage(songs, response.optInt("numFound"))
    }

    fun streamUrl(song: OpenMusicSong): String = audioFile(song).url

    fun download(
        context: Context,
        song: OpenMusicSong,
        onProgress: (Long, Long) -> Unit
    ): DownloadedOpenMusicTrack {
        val audio = audioFile(song)
        if (!isAllowedLicense(audio.licenseUrl)) {
            throw IOException("This track does not have a supported Creative Commons license.")
        }
        val request = Request.Builder().url(audio.url).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Track download failed (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IOException("The track download returned no data.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeFileName(song.title, audio.extension))
                    put(MediaStore.Audio.Media.MIME_TYPE, audio.mimeType)
                    put(
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MUSIC}/Glitch Tube"
                    )
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw IOException("Could not create a Music/Glitch Tube media entry.")
                try {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var downloaded = 0L
                            var count: Int
                            while (input.read(buffer).also { count = it } >= 0) {
                                output.write(buffer, 0, count)
                                downloaded += count
                                onProgress(downloaded, body.contentLength())
                            }
                            output.flush()
                        }
                    } ?: throw IOException("Could not open the saved music file.")
                    context.contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                } catch (exception: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    throw exception
                }
                return DownloadedOpenMusicTrack(
                    uri = uri.toString(),
                    displayPath = "Music/Glitch Tube/${safeFileName(song.title, audio.extension)}"
                )
            }

            val directory = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "Glitch Tube"
            )
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Could not create the Glitch Tube music folder.")
            }
            val destination = uniqueFile(directory, safeFileName(song.title, audio.extension))
            destination.outputStream().use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    var count: Int
                    while (input.read(buffer).also { count = it } >= 0) {
                        output.write(buffer, 0, count)
                        downloaded += count
                        onProgress(downloaded, body.contentLength())
                    }
                    output.flush()
                }
            }
            return DownloadedOpenMusicTrack(
                uri = Uri.fromFile(destination).toString(),
                displayPath = destination.absolutePath
            )
        }
    }

    private fun audioFile(song: OpenMusicSong): AudioFile {
        val metadata = executeJson("https://archive.org/metadata/${encodePath(song.identifier)}")
        val license = metadata.optJSONObject("metadata")?.optString("licenseurl").orEmpty()
        if (!isAllowedLicense(license) || license != song.licenseUrl) {
            throw IOException("The track's open license could not be verified.")
        }
        val files = metadata.optJSONArray("files") ?: JSONArray()
        val candidates = buildList {
            for (index in 0 until files.length()) {
                val file = files.optJSONObject(index) ?: continue
                val name = file.optString("name")
                val format = file.optString("format")
                val extension = name.substringAfterLast('.', "").lowercase()
                if (
                    extension in AUDIO_EXTENSIONS &&
                    (format.contains("mp3", true) || extension in setOf("mp3", "m4a", "ogg", "flac", "wav"))
                ) {
                    add(
                        AudioFile(
                            name = name,
                            extension = extension,
                            mimeType = mimeType(extension),
                            licenseUrl = license,
                            url = "https://archive.org/download/${encodePath(song.identifier)}/${encodePath(name)}"
                        )
                    )
                }
            }
        }
        return candidates.sortedBy { audioPreference(it.extension) }.firstOrNull()
            ?: throw IOException("No playable audio file is available for this track.")
    }

    private fun executeJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "GlitchOS-MusicTube/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Open music catalog request failed (HTTP ${response.code}).")
            }
            val body = response.body?.string()
                ?: throw IOException("The open music catalog returned an empty response.")
            return try {
                JSONObject(body)
            } catch (exception: org.json.JSONException) {
                throw IOException("The open music catalog returned invalid data.", exception)
            }
        }
    }

    companion object {
        const val ANY_LANGUAGE = "Any language"
        const val PAGE_SIZE = 30
        const val CC_BY_LICENSE = "http://creativecommons.org/licenses/by/4.0/"
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "ogg", "oga", "flac", "wav")

        fun isAllowedLicense(licenseUrl: String): Boolean =
            licenseUrl.trim().equals(CC_BY_LICENSE, ignoreCase = true)

        private fun parseDuration(value: String): Int {
            val parts = value.trim().split(":").mapNotNull(String::toIntOrNull)
            if (parts.isEmpty()) return 0
            return parts.fold(0) { total, part -> total * 60 + part }.coerceAtLeast(0)
        }

        private fun jsonStringList(value: Any?): List<String> = when (value) {
            is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
            is String -> value.split(',').map(String::trim).filter(String::isNotBlank)
            else -> emptyList()
        }

        private fun escapeSearchTerm(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")

        private fun encodePath(value: String): String =
            value.split('/').joinToString("/") { URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20") }

        private fun mimeType(extension: String): String = when (extension) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "ogg", "oga" -> "audio/ogg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            else -> "application/octet-stream"
        }

        private fun audioPreference(extension: String): Int = when (extension) {
            "mp3" -> 0
            "m4a" -> 1
            "ogg", "oga" -> 2
            "flac" -> 3
            else -> 4
        }

        private fun safeFileName(title: String, extension: String): String {
            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
                .trim()
                .trim('.')
                .take(100)
                .ifBlank { "Untitled track" }
            return "$safeTitle.$extension"
        }

        private fun uniqueFile(directory: File, fileName: String): File {
            val original = File(directory, fileName)
            if (!original.exists()) return original
            val name = original.nameWithoutExtension
            val extension = original.extension
            var index = 1
            var candidate: File
            do {
                candidate = File(directory, "$name ($index).$extension")
                index++
            } while (candidate.exists())
            return candidate
        }
    }
}

private data class AudioFile(
    val name: String,
    val extension: String,
    val mimeType: String,
    val licenseUrl: String,
    val url: String
)
