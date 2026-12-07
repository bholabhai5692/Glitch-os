package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Environment
import android.os.Looper
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.exifinterface.media.ExifInterface
import coil.compose.AsyncImage
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class GpsMedia(val file: File, val location: String?, val isVideo: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun GpsCameraScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val mediaFiles = remember { mutableStateListOf<GpsMedia>() }
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var locationGranted by remember {
        mutableStateOf(hasGpsPermission(context))
    }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var currentAddress by remember { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var cameraFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var caption by remember { mutableStateOf("") }
    var showGallery by remember { mutableStateOf(false) }
    var showOverlayOptions by remember { mutableStateOf(false) }
    var isVideoMode by rememberSaveable { mutableStateOf(false) }
    var playingVideo by remember { mutableStateOf<File?>(null) }
    var showLatitude by rememberSaveable { mutableStateOf(true) }
    var showLongitude by rememberSaveable { mutableStateOf(true) }
    var showAddress by rememberSaveable { mutableStateOf(true) }
    var showDate by rememberSaveable { mutableStateOf(true) }
    var showTime by rememberSaveable { mutableStateOf(true) }
    var showAltitude by rememberSaveable { mutableStateOf(false) }
    var showAccuracy by rememberSaveable { mutableStateOf(false) }
    var showCaption by rememberSaveable { mutableStateOf(true) }
    var status by remember { mutableStateOf("Allow camera and location access to capture GPS photos.") }
    val overlayOptions = GpsCameraOverlayOptions(
        latitude = showLatitude,
        longitude = showLongitude,
        address = showAddress,
        date = showDate,
        time = showTime,
        altitude = showAltitude,
        accuracy = showAccuracy,
        caption = showCaption
    )

    fun refreshMedia() {
        val directory = mediaDirectory(context)
        val files = directory.listFiles()
            ?.filter {
                it.isFile && (it.extension.equals("jpg", ignoreCase = true) ||
                    it.extension.equals("mp4", ignoreCase = true))
            }
            ?.sortedByDescending(File::lastModified)
            .orEmpty()
        scope.launch {
            val entries = withContext(kotlinx.coroutines.Dispatchers.IO) {
                files.map { file ->
                    val isVideo = file.extension.equals("mp4", ignoreCase = true)
                    val exif = if (isVideo) null else
                        runCatching { ExifInterface(file.absolutePath) }.getOrNull()
                    val coords = FloatArray(2)
                    val gps = if (exif?.getLatLong(coords) == true) {
                        "${"%.5f".format(Locale.US, coords[0])}, ${"%.5f".format(Locale.US, coords[1])}"
                    } else {
                        null
                    }
                    GpsMedia(file, gps, isVideo)
                }
            }
            mediaFiles.clear()
            mediaFiles.addAll(entries)
        }
    }

    fun startVideoRecording() {
        val videoOutput = videoCapture
        if (videoOutput == null) {
            status = "Video camera is still starting. Try again in a moment."
            return
        }
        val directory = mediaDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            status = "Could not create the private GPS Camera folder."
            return
        }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val finalFile = File(directory, "GPS_VIDEO_$timestamp.mp4")
        val rawFile = File(directory, "GPS_VIDEO_${timestamp}_raw.mp4")
        val capturedLocation = currentLocation
        val outputOptionsBuilder = FileOutputOptions.Builder(rawFile)
        if (capturedLocation != null) outputOptionsBuilder.setLocation(capturedLocation)
        val outputOptions = outputOptionsBuilder.build()
        val pendingRecording = videoOutput.output.prepareRecording(context, outputOptions)
        val audioEnabled =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        val recordingWithAudio = if (audioEnabled) {
            pendingRecording.withAudioEnabled()
        } else {
            pendingRecording
        }
        val capturedAddress = currentAddress
        val capturedAt = System.currentTimeMillis()
        val overlayLines = buildGpsCameraOverlayLines(
            capturedLocation,
            capturedAddress,
            capturedAt,
            overlayOptions,
            caption
        )
        status = "Starting video recording…"
        activeRecording = recordingWithAudio.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    isRecording = true
                    status = if (audioEnabled) "Recording video with audio and selected GPS overlay fields."
                    else "Recording silent video with selected GPS overlay fields."
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    isRecording = false
                    if (event.hasError()) {
                        rawFile.delete()
                        status = "Video recording failed: ${event.cause?.localizedMessage ?: event.error}"
                    } else if (overlayLines.isEmpty()) {
                        if (!rawFile.renameTo(finalFile)) {
                            status = "Video was recorded but could not be moved into the gallery."
                        } else {
                            status = "Video saved without an overlay."
                        }
                        refreshMedia()
                    } else {
                        isExportingVideo = true
                        status = "Applying selected overlay to video…"
                        exportGpsOverlayVideo(
                            context,
                            rawFile,
                            finalFile,
                            overlayLines
                        ) { result ->
                            isExportingVideo = false
                            if (result.isSuccess) {
                                rawFile.delete()
                                status = "Video saved with the selected GPS overlay."
                            } else if (rawFile.renameTo(finalFile)) {
                                status = "Overlay export failed; the original video was saved without the overlay."
                            } else {
                                status = "Video overlay export failed: ${result.exceptionOrNull()?.localizedMessage ?: "unknown error"}"
                            }
                            refreshMedia()
                        }
                    }
                }
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) status = "Microphone permission denied. Recording a silent video instead."
        startVideoRecording()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        cameraGranted = permissions[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        locationGranted = hasGpsPermission(context)
        status = when {
            !cameraGranted -> "Camera permission is needed to take photos."
            !locationGranted -> "Camera is ready. Allow location to attach real GPS coordinates."
            else -> "Camera and real GPS are ready."
        }
    }

    LaunchedEffect(Unit) {
        refreshMedia()
        if (!cameraGranted || !locationGranted) {
            status = "Grant camera and location access to use GPS Camera."
        }
    }

    val addressGrid = currentLocation?.let {
        (it.latitude * 1_000).roundToInt() to (it.longitude * 1_000).roundToInt()
    }
    LaunchedEffect(addressGrid, showAddress) {
        if (!showAddress) {
            currentAddress = null
            return@LaunchedEffect
        }
        val fix = currentLocation
        if (fix == null) {
            currentAddress = null
        } else {
            val resolvedAddress = try {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    resolveGpsAddress(context, fix)
                }
            } catch (error: IOException) {
                status = "GPS is ready, but address lookup failed: ${error.localizedMessage ?: "network unavailable"}"
                null
            }
            currentAddress = resolvedAddress
            if (showAddress && resolvedAddress.isNullOrBlank()) {
                status = "Real GPS is ready, but a complete address could not be resolved on this device."
            }
        }
    }

    DisposableEffect(locationGranted) {
        if (!locationGranted) {
            currentLocation = null
            onDispose { }
        } else {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val fix = result.lastLocation
                    if (fix != null && LocationCompat.isMock(fix)) {
                        currentLocation = null
                        status = "Mock location detected. GPS metadata is disabled until a real location fix is available."
                    } else {
                        currentLocation = fix
                    }
                }
            }
            try {
                client.requestLocationUpdates(
                    LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
                        .setMinUpdateIntervalMillis(2_500L)
                        .build(),
                    callback,
                    Looper.getMainLooper()
                )
            } catch (_: SecurityException) {
                locationGranted = false
                status = "Location permission was revoked. Allow it to attach GPS data."
            }
            onDispose { client.removeLocationUpdates(callback) }
        }
    }

    DisposableEffect(cameraGranted, cameraFacing, lifecycleOwner) {
        if (!cameraGranted) {
            capture = null
            videoCapture = null
            camera = null
            onDispose { }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            var disposed = false
            val listener = Runnable {
                if (disposed) return@Runnable
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        )
                        .build()
                    val videoOutput = VideoCapture.withOutput(recorder)
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.Builder().requireLensFacing(cameraFacing).build(),
                        preview,
                        imageCapture,
                        videoOutput
                    )
                    capture = imageCapture
                    videoCapture = videoOutput
                    status = if (locationGranted) "Camera and real GPS are ready." else
                        "Camera ready. Photos will not include GPS until location is allowed."
                } catch (error: Exception) {
                    capture = null
                    videoCapture = null
                    camera = null
                    status = "Could not start camera: ${error.localizedMessage ?: "camera unavailable"}"
                }
            }
            providerFuture.addListener(listener, mainExecutor)
            onDispose {
                disposed = true
                activeRecording?.stop()
                if (providerFuture.isDone) {
                    runCatching { providerFuture.get().unbindAll() }
                }
            }
        }
    }

    fun capturePhoto() {
        val imageCapture = capture
        if (imageCapture == null) {
            status = "Camera is still starting. Try again in a moment."
            return
        }
        val directory = mediaDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) {
            status = "Could not create the private GPS Camera folder."
            return
        }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val photoFile = File(directory, "GPS_$timestamp.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        status = "Capturing photo…"
        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val location = currentLocation
                    val capturedCaption = caption
                    val includeCaptionMetadata = showCaption && capturedCaption.isNotBlank()
                    val capturedAt = System.currentTimeMillis()
                    val overlayLines = buildGpsCameraOverlayLines(
                        location,
                        currentAddress,
                        capturedAt,
                        overlayOptions,
                        capturedCaption
                    )
                    scope.launch {
                        try {
                            withContext(kotlinx.coroutines.Dispatchers.IO) {
                                burnGpsOverlayIntoJpeg(photoFile, overlayLines)
                                ExifInterface(photoFile.absolutePath).apply {
                                    if (location != null) setGpsInfo(location)
                                    setAttribute(
                                        ExifInterface.TAG_DATETIME_ORIGINAL,
                                        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                                            .format(Date(capturedAt))
                                    )
                                    if (includeCaptionMetadata) {
                                        setAttribute(
                                            ExifInterface.TAG_IMAGE_DESCRIPTION,
                                            capturedCaption.trim()
                                        )
                                    }
                                    if (overlayLines.isNotEmpty()) {
                                        setAttribute(ExifInterface.TAG_USER_COMMENT, overlayLines.joinToString("\n"))
                                    }
                                    saveAttributes()
                                }
                            }
                            status = if (location != null) {
                                "Photo saved with real GPS coordinates and selected overlay."
                            } else {
                                "Photo saved without GPS coordinates. Allow location or wait for a real fix."
                            }
                            refreshMedia()
                        } catch (error: Exception) {
                            status = "Photo saved, but its overlay or metadata could not be written: ${error.localizedMessage ?: "unknown error"}"
                            refreshMedia()
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    status = "Photo capture failed: ${exception.localizedMessage ?: "camera error"}"
                    photoFile.delete()
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showGallery) "GPS Gallery" else "GPS Camera") },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !isRecording && !isExportingVideo
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isRecording && !isExportingVideo,
                        onClick = {
                            showGallery = !showGallery
                            if (showGallery) refreshMedia()
                        }
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Open photo gallery")
                    }
                }
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        if (showGallery) {
            if (mediaFiles.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("No GPS Camera media yet", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Text("Photos and videos are saved in this app's private GlitchGPSCamera folder.", color = TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(mediaFiles, key = { it.file.absolutePath }) { media ->
                        Card(
                            onClick = { if (media.isVideo) playingVideo = media.file },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkSurface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (media.isVideo) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = "Play captured video",
                                        tint = CyberCyan,
                                        modifier = Modifier.size(78.dp).padding(22.dp)
                                    )
                                } else {
                                    AsyncImage(
                                        model = media.file,
                                        contentDescription = "Captured photo with selected GPS overlay",
                                        modifier = Modifier.size(78.dp).clip(RoundedCornerShape(14.dp))
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(media.file.name, color = TextPrimary, maxLines = 1)
                                    Text(
                                        when {
                                            media.isVideo -> "GPS Camera video"
                                            media.location != null -> "GPS ${media.location}"
                                            else -> "No GPS metadata"
                                        },
                                        color = if (media.location == null && !media.isVideo) TextSecondary else CyberCyan,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
                                            .format(Date(media.file.lastModified())),
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    if (media.isVideo) {
                                        Text("Tap to play", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (cameraGranted) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isVideoMode,
                            onClick = { if (!isRecording && !isExportingVideo) isVideoMode = false },
                            label = { Text("Photo") },
                            leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) }
                        )
                        FilterChip(
                            selected = isVideoMode,
                            onClick = { if (!isRecording && !isExportingVideo) isVideoMode = true },
                            label = { Text("Video") },
                            leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null) }
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { showOverlayOptions = true },
                            enabled = !isRecording && !isExportingVideo
                        ) {
                            Text("Fields (${listOf(showLatitude, showLongitude, showAddress, showDate, showTime, showAltitude, showAccuracy, showCaption).count { it }})")
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    ) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )
                        Card(
                            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.62f))
                        ) {
                            val previewLines = buildGpsCameraOverlayLines(
                                currentLocation,
                                currentAddress,
                                System.currentTimeMillis(),
                                overlayOptions,
                                caption
                            )
                            Text(
                                text = previewLines.take(5).joinToString("\n")
                                    .ifBlank { "Select overlay fields to show on captured media." },
                                modifier = Modifier.padding(12.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 5
                            )
                        }
                    }
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Photo/video note (optional)") },
                        placeholder = { Text("Add text to include in the overlay") },
                        singleLine = true,
                        supportingText = { Text("Burned into the image/video when Caption is checked. GPS is always the real device fix.") }
                    )
                    Text(status, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    if (!locationGranted) {
                        TextButton(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }) {
                            Text("Enable location for real GPS metadata")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            enabled = !isRecording && !isExportingVideo,
                            onClick = {
                                cameraFacing = if (cameraFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
                        ) {
                            Icon(Icons.Default.FlipCameraAndroid, contentDescription = "Switch camera", tint = CyberCyan)
                        }
                        IconButton(
                            enabled = !isRecording && !isExportingVideo && camera?.cameraInfo?.hasFlashUnit() == true,
                            onClick = {
                            camera?.cameraControl?.enableTorch(camera?.cameraInfo?.torchState?.value != 1)
                            }
                        ) {
                            Icon(Icons.Default.FlashOn, contentDescription = "Toggle flash", tint = CyberCyan)
                        }
                        if (!isVideoMode) {
                            Button(
                                onClick = ::capturePhoto,
                                enabled = capture != null && !isExportingVideo,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text("Take photo")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isRecording) {
                                        activeRecording?.stop()
                                    } else if (
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) {
                                        startVideoRecording()
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                enabled = videoCapture != null && !isExportingVideo,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    when {
                                        isRecording -> "Stop recording"
                                        isExportingVideo -> "Saving video…"
                                        else -> "Record video"
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Real GPS Camera", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Camera access captures photos and videos. Location adds the device's actual coordinates. No mock or sample coordinates are used.",
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }) {
                            Text("Allow camera and location")
                        }
                        Text(status, color = TextSecondary, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }

            if (showOverlayOptions) {
                ModalBottomSheet(
                    onDismissRequest = { showOverlayOptions = false },
                    containerColor = DarkSurface
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "SHOW ON PHOTOS AND VIDEOS",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OverlayFieldCheckbox("Latitude", showLatitude) { showLatitude = it }
                        OverlayFieldCheckbox("Longitude", showLongitude) { showLongitude = it }
                        OverlayFieldCheckbox("Complete address", showAddress) { showAddress = it }
                        OverlayFieldCheckbox("Date", showDate) { showDate = it }
                        OverlayFieldCheckbox("Time", showTime) { showTime = it }
                        OverlayFieldCheckbox("Altitude", showAltitude) { showAltitude = it }
                        OverlayFieldCheckbox("GPS accuracy", showAccuracy) { showAccuracy = it }
                        OverlayFieldCheckbox("Caption / note", showCaption) { showCaption = it }
                        Text(
                            "Selected details are permanently burned into captured media. Photos also retain their real GPS EXIF metadata.",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        val player = remember(playingVideo) {
            playingVideo?.let { file ->
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    prepare()
                    playWhenReady = true
                }
            }
        }
        if (playingVideo != null && player != null) {
            DisposableEffect(player) {
                onDispose { player.release() }
            }
            Dialog(onDismissRequest = { playingVideo = null }) {
                Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                    AndroidView(
                        factory = { PlayerView(it).apply { this.player = player } },
                        modifier = Modifier.fillMaxWidth().height(280.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayFieldCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, color = TextPrimary)
    }
}

private fun hasGpsPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Suppress("DEPRECATION")
private fun resolveGpsAddress(context: android.content.Context, location: Location): String? {
    if (!Geocoder.isPresent()) return null
    return Geocoder(context, Locale.getDefault())
        .getFromLocation(location.latitude, location.longitude, 1)
        ?.firstOrNull()
        ?.getAddressLine(0)
}

private fun mediaDirectory(context: android.content.Context): File =
    File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir, "GlitchGPSCamera")
