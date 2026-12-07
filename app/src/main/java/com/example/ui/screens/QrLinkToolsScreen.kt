package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.tools.toolkit.LinkSafety
import com.example.tools.toolkit.QrContent
import com.example.tools.toolkit.QrContentType
import com.example.tools.toolkit.buildQrPayload
import com.example.tools.toolkit.classifyLinkSafety
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.IOException

private data class QrColorPreset(val label: String, val foreground: Int, val background: Int)

private val qrColorPresets = listOf(
    QrColorPreset("Classic", android.graphics.Color.BLACK, android.graphics.Color.WHITE),
    QrColorPreset("Cyber", android.graphics.Color.rgb(0, 115, 135), android.graphics.Color.WHITE),
    QrColorPreset("Violet", android.graphics.Color.rgb(90, 35, 155), android.graphics.Color.WHITE),
    QrColorPreset("Forest", android.graphics.Color.rgb(20, 85, 45), android.graphics.Color.rgb(245, 255, 245))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrLinkToolsScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(QrContentType.WEB_LINK) }
    var value by remember { mutableStateOf("") }
    var secondaryValue by remember { mutableStateOf("") }
    var wifiSecurity by remember { mutableStateOf("WPA") }
    var wifiHidden by remember { mutableStateOf(false) }
    var errorCorrection by remember { mutableStateOf(ErrorCorrectionLevel.M) }
    var colorPreset by remember { mutableStateOf(qrColorPresets.first()) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scannedValue by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Generate a QR code or choose an image to scan.") }
    var scanning by remember { mutableStateOf(false) }
    var scanner by remember { mutableStateOf<BarcodeScanner?>(null) }
    val activeScanner by rememberUpdatedState(scanner)
    val activeQrBitmap by rememberUpdatedState(qrBitmap)

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { output ->
        val bitmap = qrBitmap
        if (output != null && bitmap != null) {
            runCatching {
                val stream = context.contentResolver.openOutputStream(output, "w")
                    ?: throw IOException("Could not write the selected file.")
                stream.use {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                        throw IOException("Could not encode the QR image.")
                    }
                }
            }.onSuccess {
                status = "QR image saved. Its data is exactly the content shown above."
            }.onFailure {
                status = "Could not save QR image: ${it.localizedMessage ?: "unknown error"}"
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri ->
        if (imageUri == null) return@rememberLauncherForActivityResult
        scanner?.close()
        scanning = true
        status = "Scanning the selected image on this device…"
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        val activeScanner = BarcodeScanning.getClient(options)
        scanner = activeScanner
        val imageTask = runCatching { InputImage.fromFilePath(context, imageUri) }
        imageTask.onFailure { error ->
            scanning = false
            status = "Could not open image: ${error.localizedMessage ?: "unknown error"}"
            activeScanner.close()
            scanner = null
        }.onSuccess { image ->
            activeScanner.process(image)
                .addOnSuccessListener(ContextCompat.getMainExecutor(context)) { results ->
                    scannedValue = results.firstOrNull()?.rawValue
                    status = if (scannedValue == null) "No QR code found in that image." else "QR content decoded. Review it before opening or copying."
                    scanning = false
                    activeScanner.close()
                    scanner = null
                }
                .addOnFailureListener(ContextCompat.getMainExecutor(context)) { error ->
                    status = "Could not scan image: ${error.localizedMessage ?: "unknown error"}"
                    scanning = false
                    activeScanner.close()
                    scanner = null
                }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeScanner?.close()
            activeQrBitmap?.recycle()
        }
    }

    val payload = buildQrPayload(
        QrContent(
            type = type,
            value = value,
            secondaryValue = secondaryValue,
            wifiSecurity = wifiSecurity,
            wifiHidden = wifiHidden
        )
    )
    val decodedLinkSafety = scannedValue?.let(::classifyLinkSafety)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QR & Link Tools", color = TextPrimary) },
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
            Text(
                "QR scanning runs on-device. Scanned links are never opened automatically.",
                color = TextSecondary
            )
            Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("QR generator", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QrContentType.entries.forEach { item ->
                            FilterChip(
                                selected = type == item,
                                onClick = { type = item },
                                label = { Text(item.label()) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it.take(2048) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(type.primaryLabel()) },
                        supportingText = { Text("${value.length}/2048") }
                    )
                    if (type == QrContentType.WIFI) {
                        OutlinedTextField(
                            value = secondaryValue,
                            onValueChange = { secondaryValue = it.take(256) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Wi-Fi password") }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("WPA", "WEP", "nopass").forEach { security ->
                                FilterChip(
                                    selected = wifiSecurity == security,
                                    onClick = { wifiSecurity = security },
                                    label = { Text(security) }
                                )
                            }
                            FilterChip(
                                selected = wifiHidden,
                                onClick = { wifiHidden = !wifiHidden },
                                label = { Text("Hidden network") }
                            )
                        }
                    }
                    Text("Error correction", color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(ErrorCorrectionLevel.L, ErrorCorrectionLevel.M, ErrorCorrectionLevel.Q, ErrorCorrectionLevel.H).forEach { level ->
                            FilterChip(
                                selected = errorCorrection == level,
                                onClick = { errorCorrection = level },
                                label = { Text(level.name) }
                            )
                        }
                    }
                    Text("Color preset", color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        qrColorPresets.forEach { preset ->
                            FilterChip(
                                selected = colorPreset == preset,
                                onClick = { colorPreset = preset },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val result = payload?.let {
                                runCatching { createQrBitmap(it, errorCorrection, colorPreset) }
                            }
                            if (result == null) {
                                status = "Enter valid content for this QR type."
                            } else {
                                result.fold(
                                    onSuccess = { qr ->
                                        qrBitmap?.recycle()
                                        qrBitmap = qr
                                        status = "QR ready. Test scans before sharing."
                                    },
                                    onFailure = { error ->
                                        status = "Could not encode QR: ${error.localizedMessage ?: "unsupported content"}"
                                    }
                                )
                            }
                        },
                        enabled = payload != null && !scanning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCode, contentDescription = null)
                        Text("Generate QR", modifier = Modifier.padding(start = 8.dp))
                    }
                    qrBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Generated QR code",
                            modifier = Modifier.align(Alignment.CenterHorizontally).size(240.dp)
                        )
                        Button(
                            onClick = { saveLauncher.launch("glitch-qr.png") },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save QR as PNG") }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Scan & review links", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { imagePicker.launch("image/*") },
                        enabled = !scanning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Text(if (scanning) "Scanning…" else "Choose QR image to scan", modifier = Modifier.padding(start = 8.dp))
                    }
                    scannedValue?.let { text ->
                        OutlinedTextField(
                            value = text,
                            onValueChange = {},
                            modifier = Modifier.fillMaxWidth(),
                            readOnly = true,
                            label = { Text("Decoded content") }
                        )
                        Text(
                            when (decodedLinkSafety) {
                                LinkSafety.HTTPS -> "HTTPS link. This is not a guarantee that the site is trustworthy."
                                LinkSafety.INSECURE_HTTP -> "Warning: this link uses unencrypted HTTP."
                                LinkSafety.REVIEW_REQUIRED -> "Review carefully: this link uses a non-standard port or internationalized domain."
                                LinkSafety.INVALID, null -> "This does not appear to be a normal web link. Review before sharing."
                            },
                            color = if (decodedLinkSafety == LinkSafety.HTTPS) CyberCyan else MaterialTheme.colorScheme.error
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { copyToClipboard(context, text) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Text("Copy", modifier = Modifier.padding(start = 6.dp))
                            }
                            if (decodedLinkSafety == LinkSafety.HTTPS || decodedLinkSafety == LinkSafety.INSECURE_HTTP ||
                                decodedLinkSafety == LinkSafety.REVIEW_REQUIRED
                            ) {
                                Button(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(text)))
                                    }.onFailure {
                                        status = "Could not open link: ${it.localizedMessage ?: "no browser available"}"
                                    }
                                }) { Text("Open link…") }
                            }
                        }
                    }
                }
            }
            Text(status, color = TextSecondary)
        }
    }
}

private fun createQrBitmap(
    payload: String,
    correction: ErrorCorrectionLevel,
    colors: QrColorPreset
): Bitmap {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to correction,
        EncodeHintType.MARGIN to 2,
        EncodeHintType.CHARACTER_SET to "UTF-8"
    )
    val matrix = MultiFormatWriter().encode(payload, BarcodeFormat.QR_CODE, 640, 640, hints)
    return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                setPixel(x, y, if (matrix[x, y]) colors.foreground else colors.background)
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Scanned QR content", text))
}

private fun QrContentType.label(): String = when (this) {
    QrContentType.TEXT -> "Text"
    QrContentType.WEB_LINK -> "Link"
    QrContentType.EMAIL -> "Email"
    QrContentType.PHONE -> "Phone"
    QrContentType.WIFI -> "Wi-Fi"
}

private fun QrContentType.primaryLabel(): String = when (this) {
    QrContentType.TEXT -> "Text"
    QrContentType.WEB_LINK -> "Web address"
    QrContentType.EMAIL -> "Email address"
    QrContentType.PHONE -> "Phone number"
    QrContentType.WIFI -> "Network name (SSID)"
}
