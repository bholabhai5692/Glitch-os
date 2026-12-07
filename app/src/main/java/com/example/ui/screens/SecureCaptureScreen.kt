package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.MainActivity
import com.example.R
import com.example.security.SecureMediaVault
import com.example.security.VaultMedia
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val EXTRA_OPEN_SECURE_CAPTURE = "com.example.extra.OPEN_SECURE_CAPTURE"
private const val CAMERA_PREFERENCES = "secure_capture_settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureCaptureScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) {
        context.getSharedPreferences(CAMERA_PREFERENCES, Context.MODE_PRIVATE)
    }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val vaultItems = remember { mutableStateListOf<VaultMedia>() }

    var pinConfigured by remember { mutableStateOf(SecureMediaVault.hasPin(context)) }
    var isUnlocked by rememberSaveable { mutableStateOf(false) }
    var pin by rememberSaveable { mutableStateOf("") }
    var confirmPin by rememberSaveable { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var isPinProcessing by remember { mutableStateOf(false) }
    var lockoutUntil by remember {
        mutableStateOf(preferences.getLong("pin_lockout_until", 0L))
    }
    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    var selectedTab by rememberSaveable { mutableStateOf("capture") }
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var audioGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraFacing by rememberSaveable {
        mutableStateOf(preferences.getInt("camera_facing", CameraSelector.LENS_FACING_BACK))
    }
    var videoQuality by rememberSaveable {
        mutableStateOf(preferences.getString("video_quality", "HD") ?: "HD")
    }
    var flashEnabled by rememberSaveable {
        mutableStateOf(preferences.getBoolean("flash_enabled", false))
    }
    var microphoneEnabled by rememberSaveable {
        mutableStateOf(preferences.getBoolean("microphone_enabled", false))
    }
    var videoMode by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf("Unlock the vault to start capture.") }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<VaultMedia?>(null) }
    var pendingExport by remember { mutableStateOf<VaultMedia?>(null) }

    LaunchedEffect(lockoutUntil) {
        while (currentTime < lockoutUntil) {
            delay(1_000)
            currentTime = System.currentTimeMillis()
        }
        if (lockoutUntil > 0) {
            preferences.edit { remove("pin_lockout_until").putInt("pin_failures", 0) }
            lockoutUntil = 0L
        }
    }

    fun refreshVault() {
        scope.launch {
            val entries = withContext(Dispatchers.IO) { SecureMediaVault.list(context) }
            vaultItems.clear()
            vaultItems.addAll(entries)
        }
    }

    fun finishPinEntry() {
        if (currentTime < lockoutUntil) return
        pinError = null
        if (!pinConfigured) {
            if (!SecureMediaVault.isValidPin(pin)) {
                pinError = "Choose a PIN with 6 to 12 digits."
            } else if (pin != confirmPin) {
                pinError = "PINs do not match."
            } else {
                val enteredPin = pin
                isPinProcessing = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SecureMediaVault.setPin(context, enteredPin) }
                        pinConfigured = true
                        isUnlocked =
                            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        pin = ""
                        confirmPin = ""
                        status = if (isUnlocked) {
                            "Vault ready. Camera preview is visible while capture is active."
                        } else {
                            "PIN saved. Unlock the vault to continue."
                        }
                        if (isUnlocked) refreshVault()
                    } catch (exception: Exception) {
                        pinError = "Could not set vault PIN: ${exception.message ?: "storage error"}"
                    } finally {
                        isPinProcessing = false
                    }
                }
            }
        } else {
            val enteredPin = pin
            isPinProcessing = true
            scope.launch {
                try {
                    val valid = withContext(Dispatchers.IO) {
                        SecureMediaVault.verifyPin(context, enteredPin)
                    }
                    if (valid) {
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            isUnlocked = true
                            preferences.edit { putInt("pin_failures", 0) }
                            pin = ""
                            status = "Vault unlocked."
                            refreshVault()
                        }
                    } else {
                        pin = ""
                        val attempts = preferences.getInt("pin_failures", 0) + 1
                        if (attempts >= 5) {
                            lockoutUntil = System.currentTimeMillis() + 30_000L
                            preferences.edit {
                                putInt("pin_failures", 0)
                                putLong("pin_lockout_until", lockoutUntil)
                            }
                            pinError = "Too many attempts. Try again in 30 seconds."
                        } else {
                            preferences.edit { putInt("pin_failures", attempts) }
                            pinError = "Incorrect PIN. ${5 - attempts} attempt(s) before a short lockout."
                        }
                    }
                } catch (exception: Exception) {
                    pinError = "Could not verify PIN: ${exception.message ?: "vault error"}"
                } finally {
                    isPinProcessing = false
                }
            }
        }
    }

    fun startVideoCapture(withAudio: Boolean) {
        if (!isUnlocked || !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            status = "Unlock the vault and open the capture screen before recording."
            return
        }
        val capture = videoCapture
        if (capture == null) {
            status = "Camera is starting. Try again in a moment."
            return
        }
        val tempFile = File(context.cacheDir, "secure_capture_${UUID.randomUUID()}.mp4")
        try {
            val options = FileOutputOptions.Builder(tempFile).build()
            var pending = capture.output.prepareRecording(context, options)
            if (withAudio) pending = pending.withAudioEnabled()
            status = "Starting video. Keep the preview visible; recording stops when this screen backgrounds."
            isRecording = true
            activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        status = if (withAudio) "Recording video with microphone. Stop to save to the vault."
                        else "Recording silent video. Stop to save to the vault."
                    }
                    is VideoRecordEvent.Finalize -> {
                        activeRecording = null
                        isRecording = false
                        if (event.hasError()) {
                            tempFile.delete()
                            status = "Video capture failed: ${event.cause?.localizedMessage ?: event.error}"
                        } else {
                            status = "Encrypting video into the vault…"
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        SecureMediaVault.save(context, tempFile, isVideo = true)
                                    }
                                    status = "Video saved to the encrypted vault."
                                    refreshVault()
                                } catch (exception: Exception) {
                                    status = "Could not save video to the vault: ${exception.message ?: "encryption failed"}"
                                } finally {
                                    tempFile.delete()
                                }
                            }
                        }
                    }
                }
            }
        } catch (exception: Exception) {
            tempFile.delete()
            activeRecording = null
            isRecording = false
            status = "Could not start video capture: ${exception.localizedMessage ?: "camera or microphone unavailable"}"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioGranted = granted
        if (granted && microphoneEnabled && isUnlocked &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            startVideoCapture(withAudio = true)
        }
        else {
            microphoneEnabled = false
            preferences.edit { putBoolean("microphone_enabled", false) }
            if (isUnlocked && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                status = "Microphone permission denied. Starting video without audio."
                startVideoCapture(withAudio = false)
            } else {
                status = "Unlock the vault and tap Record to capture."
            }
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraGranted = granted
        status = if (granted) "Camera ready." else "Camera permission is needed for capture."
    }
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { destinationUri ->
        val media = pendingExport
        if (destinationUri == null || media == null) return@rememberLauncherForActivityResult
        scope.launch {
            val temporary = File(
                context.cacheDir,
                "vault_export_${UUID.randomUUID()}.${if (media.isVideo) "mp4" else "jpg"}"
            )
            try {
                withContext(Dispatchers.IO) {
                    SecureMediaVault.decrypt(context, media.file, temporary)
                    val output = context.contentResolver.openOutputStream(destinationUri, "w")
                        ?: throw IOException("Could not open the chosen destination.")
                    output.use { destination -> temporary.inputStream().use { it.copyTo(destination) } }
                }
                status = "Vault item exported to the location you chose."
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                status = "Export failed: ${exception.message ?: "vault file could not be opened"}"
            } finally {
                temporary.delete()
                pendingExport = null
            }
        }
    }

    val currentRecording by rememberUpdatedState(activeRecording)
    val currentCameraProvider by rememberUpdatedState(cameraProvider)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                currentRecording?.stop()
                currentCameraProvider?.unbindAll()
                cameraProvider = null
                isUnlocked = false
                selectedTab = "capture"
                status = "Vault locked when the app went to the background."
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            currentRecording?.stop()
        }
    }

    DisposableEffect(isUnlocked, cameraGranted, cameraFacing, videoQuality, flashEnabled, selectedTab) {
        if (!isUnlocked || !cameraGranted || selectedTab != "capture") {
            imageCapture = null
            videoCapture = null
            camera = null
            onDispose { }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val executor = ContextCompat.getMainExecutor(context)
            var disposed = false
            providerFuture.addListener({
                if (!disposed) {
                    try {
                        val provider = providerFuture.get()
                        cameraProvider = provider
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val photoCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setFlashMode(
                                if (flashEnabled) ImageCapture.FLASH_MODE_ON
                                else ImageCapture.FLASH_MODE_OFF
                            )
                            .build()
                        val quality = when (videoQuality) {
                            "SD" -> Quality.SD
                            "FHD" -> Quality.FHD
                            else -> Quality.HD
                        }
                        val recorder = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.from(
                                    quality,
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
                            photoCapture,
                            videoOutput
                        )
                        imageCapture = photoCapture
                        videoCapture = videoOutput
                        status = "Camera preview active. Capture starts only when you tap a button."
                    } catch (exception: Exception) {
                        status = "Could not start camera: ${exception.localizedMessage ?: "camera unavailable"}"
                    }
                }
            }, executor)
            onDispose {
                disposed = true
                if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
                cameraProvider = null
            }
        }
    }

    LaunchedEffect(camera, flashEnabled, isRecording) {
        camera?.cameraControl?.enableTorch(flashEnabled && isRecording)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Secure Capture & Vault", color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !isRecording) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    if (isUnlocked) {
                        IconButton(
                            enabled = !isRecording,
                            onClick = {
                                isUnlocked = false
                                status = "Vault locked."
                            }
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = "Lock vault", tint = TextPrimary)
                        }
                    }
                }
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        if (!isUnlocked) {
            PinGate(
                modifier = Modifier.fillMaxSize().padding(padding),
                isSetup = !pinConfigured,
                isProcessing = isPinProcessing,
                isLockedOut = currentTime < lockoutUntil,
                lockoutSeconds = ((lockoutUntil - currentTime + 999) / 1_000).coerceAtLeast(0),
                pin = pin,
                confirmPin = confirmPin,
                error = pinError,
                onPinChange = { pin = it.filter(Char::isDigit).take(12) },
                onConfirmPinChange = { confirmPin = it.filter(Char::isDigit).take(12) },
                onSubmit = ::finishPinEntry
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("capture" to "Capture", "vault" to "Vault", "settings" to "Settings")
                        .forEach { (tab, label) ->
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { if (!isRecording) selectedTab = tab },
                                enabled = !isRecording,
                                label = { Text(label) }
                            )
                        }
                }
                when (selectedTab) {
                    "capture" -> {
                        if (!cameraGranted) {
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Allow camera access") }
                        } else {
                            Text(
                                "Camera is active only on this visible screen. Android's camera/microphone privacy indicators remain enabled; capture stops when the app backgrounds.",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                                    .height(330.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            ) {
                                androidx.compose.ui.viewinterop.AndroidView(
                                    factory = { previewView },
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isRecording) {
                                    Text(
                                        "● RECORDING",
                                        color = ErrorRed,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = CyberCyan)
                                Spacer(Modifier.width(8.dp))
                                Text(if (videoMode) "Video mode" else "Photo mode", color = TextPrimary)
                                Spacer(Modifier.weight(1f))
                                FilterChip(
                                    selected = !videoMode,
                                    onClick = { if (!isRecording) videoMode = false },
                                    label = { Text("Photo") }
                                )
                                Spacer(Modifier.width(6.dp))
                                FilterChip(
                                    selected = videoMode,
                                    onClick = { if (!isRecording) videoMode = true },
                                    label = { Text("Video") }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (!isRecording) {
                                            cameraFacing = if (cameraFacing == CameraSelector.LENS_FACING_BACK) {
                                                CameraSelector.LENS_FACING_FRONT
                                            } else {
                                                CameraSelector.LENS_FACING_BACK
                                            }
                                            preferences.edit { putInt("camera_facing", cameraFacing) }
                                        }
                                    },
                                    enabled = !isRecording,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.FlipCameraAndroid, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (cameraFacing == CameraSelector.LENS_FACING_BACK) "Back" else "Front")
                                }
                                Button(
                                    onClick = {
                                        if (videoMode) {
                                            if (isRecording) {
                                                activeRecording?.stop()
                                                status = "Finishing recording and encrypting video…"
                                            } else if (microphoneEnabled && !audioGranted) {
                                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            } else {
                                                startVideoCapture(microphoneEnabled && audioGranted)
                                            }
                                        } else {
                                            val capture = imageCapture
                                            if (capture == null) {
                                                status = "Camera is starting. Try again in a moment."
                                            } else {
                                                val temporary = File(
                                                    context.cacheDir,
                                                    "secure_photo_${UUID.randomUUID()}.jpg"
                                                )
                                                val options = ImageCapture.OutputFileOptions.Builder(temporary).build()
                                                status = "Capturing photo…"
                                                capture.takePicture(
                                                    options,
                                                    ContextCompat.getMainExecutor(context),
                                                    object : ImageCapture.OnImageSavedCallback {
                                                        override fun onImageSaved(
                                                            output: ImageCapture.OutputFileResults
                                                        ) {
                                                            scope.launch {
                                                                try {
                                                                    withContext(Dispatchers.IO) {
                                                                        SecureMediaVault.save(
                                                                            context,
                                                                            temporary,
                                                                            isVideo = false
                                                                        )
                                                                    }
                                                                    status = "Photo saved to the encrypted vault."
                                                                    refreshVault()
                                                                } catch (exception: Exception) {
                                                                    status = "Could not save photo: ${exception.message ?: "encryption failed"}"
                                                                } finally {
                                                                    temporary.delete()
                                                                }
                                                            }
                                                        }

                                                        override fun onError(exception: ImageCaptureException) {
                                                            temporary.delete()
                                                            status = "Photo capture failed: ${exception.localizedMessage ?: "camera error"}"
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    enabled = !isRecording || videoMode,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (videoMode) Icons.Default.Videocam else Icons.Default.PhotoCamera,
                                        contentDescription = null
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        when {
                                            videoMode && isRecording -> "Stop & save"
                                            videoMode -> "Record"
                                            else -> "Capture"
                                        }
                                    )
                                }
                            }
                        }
                    }
                    "vault" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = CyberCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("${vaultItems.size} encrypted item(s)", color = TextPrimary, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = ::refreshVault) { Text("Refresh") }
                        }
                        if (vaultItems.isEmpty()) {
                            Text("Photos and videos captured here are encrypted on-device and stored inside the vault.", color = TextSecondary)
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(vaultItems, key = { it.file.name }) { media ->
                                    VaultItemCard(
                                        media = media,
                                        onExport = {
                                            pendingExport = media
                                            exportPicker.launch(
                                                "${if (media.isVideo) "secure_video" else "secure_photo"}_${media.modifiedAt}.${if (media.isVideo) "mp4" else "jpg"}"
                                            )
                                        },
                                        onDelete = { itemToDelete = media }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                SettingsCard("Camera settings") {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Flash / video light", modifier = Modifier.weight(1f), color = TextPrimary)
                                        Switch(
                                            checked = flashEnabled,
                                            onCheckedChange = {
                                                flashEnabled = it
                                                preferences.edit { putBoolean("flash_enabled", it) }
                                            }
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = microphoneEnabled,
                                            onCheckedChange = {
                                                microphoneEnabled = it
                                                preferences.edit { putBoolean("microphone_enabled", it) }
                                            }
                                        )
                                        Text("Record video with microphone (optional)", color = TextPrimary)
                                    }
                                    Text("Video resolution", color = TextPrimary, fontWeight = FontWeight.Medium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("SD", "HD", "FHD").forEach { quality ->
                                            FilterChip(
                                                selected = videoQuality == quality,
                                                onClick = {
                                                    videoQuality = quality
                                                    preferences.edit { putString("video_quality", quality) }
                                                },
                                                label = { Text(quality) }
                                            )
                                        }
                                    }
                                    Text(
                                        "The selected camera lens and device capabilities determine the available quality. A lower quality may be used if the chosen one is unavailable.",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            item {
                                SettingsCard("Launcher shortcut") {
                                    Text(
                                        "Add a shortcut that opens this PIN-protected screen. It does not start capture on its own.",
                                        color = TextSecondary
                                    )
                                    Button(
                                        onClick = {
                                            val intent = Intent(context, MainActivity::class.java).apply {
                                                action = Intent.ACTION_VIEW
                                                putExtra(EXTRA_OPEN_SECURE_CAPTURE, true)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                            }
                                            val shortcut = ShortcutInfoCompat.Builder(context, "secure_capture")
                                                .setShortLabel("Secure Capture")
                                                .setLongLabel("Open Secure Capture and Vault")
                                                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                                                .setIntent(intent)
                                                .build()
                                            val accepted = ShortcutManagerCompat.requestPinShortcut(
                                                context,
                                                shortcut,
                                                null
                                            )
                                            status = if (accepted) {
                                                "Shortcut request sent to the launcher."
                                            } else {
                                                "This launcher does not support pinned shortcuts."
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Add capture shortcut")
                                    }
                                }
                            }
                            item {
                                SettingsCard("Privacy") {
                                    Text(
                                        "Capture is manual and visible. Recording stops when the app leaves the foreground; the app locks when you return. Files are encrypted using an Android Keystore key. Exported copies are no longer protected by this vault.",
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
                Text(status, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    val deleteTarget = itemToDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete from vault?") },
            text = { Text("This permanently deletes the encrypted ${if (deleteTarget.isVideo) "video" else "photo"}.") },
            confirmButton = {
                Button(
                    onClick = {
                        val deleted = SecureMediaVault.delete(deleteTarget)
                        if (deleted) {
                            vaultItems.remove(deleteTarget)
                            status = "Encrypted item deleted."
                        } else {
                            status = "Could not delete the vault item."
                        }
                        itemToDelete = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PinGate(
    modifier: Modifier,
    isSetup: Boolean,
    isProcessing: Boolean,
    isLockedOut: Boolean,
    lockoutSeconds: Long,
    pin: String,
    confirmPin: String,
    error: String?,
    onPinChange: (String) -> Unit,
    onConfirmPinChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = CyberCyan, modifier = Modifier.padding(12.dp))
        Text(
            if (isSetup) "Set vault PIN first" else "Unlock Secure Vault",
            color = TextPrimary,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isSetup) "Choose a 6–12 digit PIN. Capture and vault access stay locked until setup is complete."
            else "Enter your PIN to access the camera and encrypted files.",
            color = TextSecondary
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = onPinChange,
            label = { Text(if (isSetup) "New PIN" else "PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isError = error != null
        )
        if (isSetup) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = confirmPin,
                onValueChange = onConfirmPinChange,
                label = { Text("Confirm PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = error != null
            )
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = ErrorRed)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onSubmit,
            enabled = !isProcessing && !isLockedOut && pin.isNotEmpty() && (!isSetup || confirmPin.isNotEmpty()),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    isProcessing -> "Checking…"
                    isLockedOut -> "Try again in ${lockoutSeconds}s"
                    isSetup -> "Set PIN and continue"
                    else -> "Unlock"
                }
            )
        }
    }
}

@Composable
private fun VaultItemCard(
    media: VaultMedia,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = DarkSurface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (media.isVideo) Icons.Default.Videocam else Icons.Default.PhotoCamera,
                contentDescription = null,
                tint = CyberCyan
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(if (media.isVideo) "Encrypted video" else "Encrypted photo", color = TextPrimary)
                Text(
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(media.modifiedAt)),
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = onExport) { Text("Export") }
            TextButton(onClick = onDelete) { Text("Delete", color = ErrorRed) }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold)
            content()
        }
    }
}
