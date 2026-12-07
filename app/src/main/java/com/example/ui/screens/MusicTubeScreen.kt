package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.MainApplication
import com.example.data.local.MusicTrackEntity
import com.example.data.network.OpenMusicCatalog
import com.example.data.network.OpenMusicSong
import com.example.media.GlitchTubePlaybackService
import com.example.media.GlitchTubePlaybackState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow

private val musicLanguages = listOf(
    OpenMusicCatalog.ANY_LANGUAGE,
    "English",
    "Hindi",
    "Punjabi",
    "Spanish",
    "French",
    "Japanese",
    "Other"
)

private val musicGenres = listOf(
    "Pop", "Rock", "Classical", "Jazz", "Electronic", "Hip-Hop",
    "Folk", "Ambient", "Country", "Reggae", "Soundtrack", "Devotional"
)

private data class MusicTubePreferences(
    val language: String = "",
    val genres: Set<String> = emptySet(),
    val isConfigured: Boolean = false
)

private class MusicTubePreferencesStore(context: Context) {
    private val preferences = context.getSharedPreferences("music_tube_preferences", Context.MODE_PRIVATE)

    fun load() = MusicTubePreferences(
        language = preferences.getString("language", "").orEmpty(),
        genres = preferences.getStringSet("genres", emptySet()).orEmpty(),
        isConfigured = preferences.getBoolean("configured", false)
    )

    fun save(value: MusicTubePreferences) {
        preferences.edit()
            .putString("language", value.language)
            .putStringSet("genres", value.genres)
            .putBoolean("configured", true)
            .apply()
    }

    fun markDownloaded(identifier: String) {
        val downloaded = preferences.getStringSet("downloaded", emptySet()).orEmpty().toMutableSet()
        downloaded += identifier
        preferences.edit().putStringSet("downloaded", downloaded).apply()
    }

    fun isDownloaded(identifier: String) =
        preferences.getStringSet("downloaded", emptySet()).orEmpty().contains(identifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicTubeScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val catalog = remember { OpenMusicCatalog() }
    val preferenceStore = remember(context) { MusicTubePreferencesStore(context.applicationContext) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var preferences by remember { mutableStateOf(preferenceStore.load()) }
    var editingPreferences by rememberSaveable { mutableStateOf(false) }
    var draftLanguage by rememberSaveable { mutableStateOf(preferences.language) }
    var draftGenres by remember { mutableStateOf(preferences.genres) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var submittedSearch by rememberSaveable { mutableStateOf("") }
    var songs by remember { mutableStateOf(emptyList<OpenMusicSong>()) }
    var totalSongs by remember { mutableStateOf(0) }
    var nextOffset by remember { mutableStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf("") }
    var languageFallback by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableStateOf(0) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadedIds by remember { mutableStateOf(emptySet<String>()) }
    var playback by remember { mutableStateOf(GlitchTubePlaybackService.getPlaybackState(context)) }
    val listState = rememberLazyListState()
    val localMusicDao = remember(context) {
        (context.applicationContext as MainApplication).database.musicTrackDao()
    }

    suspend fun loadPage(reset: Boolean) {
        if (isLoading) return
        if (!reset && songs.size >= totalSongs && totalSongs > 0) return
        isLoading = true
        loadError = ""
        val offset = if (reset) 0 else nextOffset
        try {
            val page = withContext(Dispatchers.IO) {
                catalog.search(
                    query = submittedSearch,
                    language = preferences.language,
                    genres = preferences.genres.toList().sorted(),
                    offset = offset
                )
            }
            songs = if (reset) page.songs else (songs + page.songs).distinctBy(OpenMusicSong::identifier)
            totalSongs = page.total
            nextOffset = offset + OpenMusicCatalog.PAGE_SIZE
            languageFallback = page.languageFallback
            downloadedIds = songs.filter { preferenceStore.isDownloaded(it.identifier) }
                .mapTo(mutableSetOf(), OpenMusicSong::identifier)
        } catch (exception: IOException) {
            loadError = exception.message ?: "Could not load music. Check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(preferences, submittedSearch, refreshToken) {
        if (preferences.isConfigured) {
            songs = emptyList()
            totalSongs = 0
            nextOffset = 0
            loadPage(reset = true)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            !isLoading &&
                preferences.isConfigured &&
                songs.isNotEmpty() &&
                songs.size < totalSongs &&
                lastVisible >= listState.layoutInfo.totalItemsCount - 5
        }.collect { shouldLoad -> if (shouldLoad) loadPage(reset = false) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            playback = GlitchTubePlaybackService.getPlaybackState(context)
            delay(700)
        }
    }

    fun savePreferences(language: String, genres: Set<String>) {
        val updated = MusicTubePreferences(language, genres, isConfigured = true)
        preferenceStore.save(updated)
        preferences = updated
        editingPreferences = false
    }

    fun playSong(song: OpenMusicSong) {
        scope.launch {
            try {
                val streamUrl = withContext(Dispatchers.IO) { catalog.streamUrl(song) }
                val track = song.toMusicTrack(streamUrl)
                GlitchTubePlaybackService.play(context, listOf(track), 0)
            } catch (exception: IOException) {
                snackbar.showSnackbar(exception.message ?: "This track could not be played.")
            }
        }
    }

    fun downloadSong(song: OpenMusicSong) {
        if (downloadingId != null) return
        downloadingId = song.identifier
        downloadProgress = 0f
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    catalog.download(context, song) { downloaded, total ->
                        if (total > 0) {
                            downloadProgress = (downloaded.toFloat() / total * 100).coerceIn(0f, 100f)
                        }
                    }
                }
                preferenceStore.markDownloaded(song.identifier)
                downloadedIds = downloadedIds + song.identifier
                val downloadedTrack = song.toMusicTrack(result.uri)
                withContext(Dispatchers.IO) { localMusicDao.insertTracks(listOf(downloadedTrack)) }
                snackbar.showSnackbar("Saved to ${result.displayPath}. Credit ${song.artist} · CC BY 4.0.")
            } catch (exception: IOException) {
                snackbar.showSnackbar(exception.message ?: "Could not download this track.")
            } finally {
                downloadingId = null
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Music Tube", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("OPEN-LICENSE MUSIC", color = CyberCyan, style = MaterialTheme.typography.labelSmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    if (preferences.isConfigured) {
                        IconButton(
                            onClick = {
                                draftLanguage = preferences.language
                                draftGenres = preferences.genres
                                editingPreferences = true
                            }
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Music preferences", tint = CyberCyan)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = DarkBackground)
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = DarkBackground
    ) { padding ->
        if (!preferences.isConfigured) {
            MusicPreferencesSetup(
                modifier = Modifier.fillMaxSize().padding(padding),
                language = draftLanguage,
                genres = draftGenres,
                onLanguage = { draftLanguage = it },
                onGenres = { draftGenres = it },
                onSave = {
                    savePreferences(draftLanguage, draftGenres)
                    refreshToken++
                }
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Your music, your vibe", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Discover random tracks tailored to ${preferences.genres.joinToString().ifBlank { "your taste" }}.",
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = searchText,
                                onValueChange = { searchText = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Search songs by name or artist") },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { submittedSearch = searchText.trim() },
                                        enabled = !isLoading
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = "Search tracks")
                                    }
                                },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Search
                                ),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                    onSearch = { submittedSearch = searchText.trim() }
                                )
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        submittedSearch = searchText.trim()
                                        refreshToken++
                                    },
                                    enabled = !isLoading
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Text(if (submittedSearch.isBlank()) "Shuffle songs" else "Search")
                                }
                                Text(
                                    "${preferences.language} · ${preferences.genres.joinToString().ifBlank { "All genres" }}",
                                    modifier = Modifier.align(Alignment.CenterVertically).weight(1f),
                                    color = CyberCyan,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (playback.isPlaying || playback.title.isNotBlank()) {
                    item {
                        MusicNowPlayingCard(
                            playback = playback,
                            onPrevious = { GlitchTubePlaybackService.previous(context) },
                            onToggle = { GlitchTubePlaybackService.toggle(context) },
                            onNext = { GlitchTubePlaybackService.next(context) },
                            onStop = { GlitchTubePlaybackService.stop(context) }
                        )
                    }
                }
                if (languageFallback) {
                    item {
                        Text(
                            "There are no catalog matches tagged ${preferences.language}; showing tracks from your selected genres instead.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (loadError.isNotBlank()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(loadError, color = TextSecondary)
                                TextButton(onClick = { scope.launch { loadPage(reset = songs.isEmpty()) } }) {
                                    Text("Try again")
                                }
                            }
                        }
                    }
                }
                if (songs.isEmpty() && isLoading) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(30.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = CyberCyan)
                            Text("Finding open-license songs…", color = TextSecondary, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                } else if (songs.isEmpty() && loadError.isBlank()) {
                    item {
                        Text(
                            "No matching tracks yet. Try another search or update your genres.",
                            modifier = Modifier.padding(12.dp),
                            color = TextSecondary
                        )
                    }
                }
                items(songs, key = OpenMusicSong::identifier) { song ->
                    OpenMusicSongCard(
                        song = song,
                        isPlaying = playback.title == song.title && playback.isPlaying,
                        isDownloaded = song.identifier in downloadedIds,
                        isDownloading = downloadingId == song.identifier,
                        downloadProgress = downloadProgress,
                        onPlay = { playSong(song) },
                        onDownload = { downloadSong(song) },
                        onOpenSource = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://archive.org/details/${song.identifier}"))
                                )
                            }.onFailure {
                                scope.launch { snackbar.showSnackbar("No browser is available to open track details.") }
                            }
                        }
                    )
                }
                if (isLoading && songs.isNotEmpty()) {
                    item {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyberCyan)
                    }
                }
                item {
                    Text(
                        "Music from Internet Archive, filtered to CC BY 4.0. Give the artist credit when sharing or reusing a downloaded track.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }

    if (editingPreferences) {
        MusicPreferencesDialog(
            language = draftLanguage,
            genres = draftGenres,
            onLanguage = { draftLanguage = it },
            onGenres = { draftGenres = it },
            onDismiss = { editingPreferences = false },
            onSave = {
                savePreferences(draftLanguage, draftGenres)
                refreshToken++
            }
        )
    }
}

@Composable
private fun MusicPreferencesSetup(
    modifier: Modifier,
    language: String,
    genres: Set<String>,
    onLanguage: (String) -> Unit,
    onGenres: (Set<String>) -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Make your Music Tube", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Choose a music language and a few genres. We save these choices only on this device.",
            color = TextSecondary
        )
        Spacer(Modifier.height(22.dp))
        MusicPreferenceOptions(language, genres, onLanguage, onGenres)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onSave,
            modifier = Modifier.fillMaxWidth(),
            enabled = language.isNotBlank() && genres.isNotEmpty()
        ) {
            Text("Save my interests")
        }
    }
}

@Composable
private fun MusicPreferencesDialog(
    language: String,
    genres: Set<String>,
    onLanguage: (String) -> Unit,
    onGenres: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Your music interests", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                MusicPreferenceOptions(language, genres, onLanguage, onGenres)
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(
                        onClick = onSave,
                        enabled = language.isNotBlank() && genres.isNotEmpty()
                    ) { Text("Save") }
                }
            }
        }
    }
}

@Composable
private fun MusicPreferenceOptions(
    language: String,
    genres: Set<String>,
    onLanguage: (String) -> Unit,
    onGenres: (Set<String>) -> Unit
) {
    Text("Music language", color = CyberCyan, fontWeight = FontWeight.SemiBold)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        musicLanguages.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { option ->
                    FilterChip(
                        selected = language == option,
                        onClick = { onLanguage(option) },
                        label = { Text(option) }
                    )
                }
            }
        }
    }
    Text("Pick genres (choose at least one)", color = CyberCyan, fontWeight = FontWeight.SemiBold)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        musicGenres.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { genre ->
                    FilterChip(
                        selected = genre in genres,
                        onClick = {
                            onGenres(if (genre in genres) genres - genre else genres + genre)
                        },
                        label = { Text(genre) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenMusicSongCard(
    song: OpenMusicSong,
    isPlaying: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpenSource: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (isPlaying) DarkSurfaceElevated else DarkSurface)
    ) {
        Column {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = "Album art for ${song.title}",
                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
                contentScale = ContentScale.Crop
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (isPlaying) NeonGreen else CyberCyan,
                    modifier = Modifier.size(36.dp).clip(CircleShape).padding(5.dp)
                )
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(song.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${song.durationLabel()} · CC BY 4.0 · Attribution required",
                        color = CyberCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onOpenSource) {
                    Icon(Icons.Default.Search, contentDescription = "View source details", tint = TextSecondary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onPlay, modifier = Modifier.weight(1f)) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                    Text(if (isPlaying) "Playing" else "Play", modifier = Modifier.padding(start = 6.dp))
                }
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = onDownload,
                    enabled = !isDownloading && !isDownloaded
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = if (isDownloaded) "Downloaded" else "Download open-license track",
                            tint = if (isDownloaded) NeonGreen else CyberCyan
                        )
                    }
                }
            }
            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = CyberCyan
                )
            }
        }
    }
}

@Composable
private fun MusicNowPlayingCard(
    playback: GlitchTubePlaybackState,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated), shape = RoundedCornerShape(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("NOW PLAYING", color = NeonGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(playback.title, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
            }
            IconButton(onClick = onToggle) {
                Icon(
                    if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = CyberCyan
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = TextPrimary)
            }
            TextButton(onClick = onStop) { Text("Stop") }
        }
    }
}

private fun OpenMusicSong.durationLabel(): String {
    if (durationSeconds <= 0) return "Audio"
    val minutes = durationSeconds / 60
    val seconds = durationSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun OpenMusicSong.toMusicTrack(uri: String) = MusicTrackEntity(
    uri = uri,
    title = title,
    artist = artist,
    album = "Internet Archive · CC BY 4.0",
    category = subjects.firstOrNull() ?: "Open music",
    durationMs = durationSeconds * 1000L,
    addedAtMs = System.currentTimeMillis()
)
