package com.example.ui.screens

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class PermissionInfo(
    val title: String,
    val description: String,
    val permission: String
)

private val runtimePermissionInfo = listOf(
    PermissionInfo("Camera", "Used only when opening GPS Camera to take photos or videos.", Manifest.permission.CAMERA),
    PermissionInfo("Location", "Used for real GPS photo metadata and the user-selected Android mock-location QA tool.", Manifest.permission.ACCESS_FINE_LOCATION),
    PermissionInfo("Microphone", "Used only for voice recording or optional audio during video recording.", Manifest.permission.RECORD_AUDIO),
    PermissionInfo("Notifications", "Used for playback, recording, and foreground-service status.", Manifest.permission.POST_NOTIFICATIONS)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDashboardScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshKey by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshKey++ }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshKey++ }
    @Suppress("UNUSED_VARIABLE")
    val stateRead = refreshKey

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Permissions", color = TextPrimary) },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row {
                        Icon(Icons.Default.Security, contentDescription = null, tint = NeonGreen)
                        Text(
                            "You stay in control",
                            modifier = Modifier.padding(start = 8.dp),
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "Permission requests use Android's own prompts. Status is read on-device; use Android settings to revoke access or manage special access.",
                        color = TextSecondary
                    )
                }
            }

            Text("APP PERMISSIONS", color = TextPrimary, fontWeight = FontWeight.Bold)
            runtimePermissionInfo.forEach { info ->
                val granted = ContextCompat.checkSelfPermission(context, info.permission) ==
                    PackageManager.PERMISSION_GRANTED
                PermissionCard(
                    title = info.title,
                    description = info.description,
                    status = if (granted) "Allowed" else "Not allowed",
                    action = if (granted) "Manage in Android settings" else "Request or manage",
                    onAction = {
                        if (!granted && info.permission in setOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                        ) {
                            permissionLauncher.launch(info.permission)
                        } else {
                            openAppSettings(context)
                        }
                    }
                )
            }

            Text("SPECIAL ACCESS", color = TextPrimary, fontWeight = FontWeight.Bold)
            val mockLocationSelected = isMockLocationSelected(context)
            PermissionCard(
                title = "Mock location test provider",
                description = "Android requires a user to select Glitch OS in Developer options. Android and other apps can identify these coordinates as mock data.",
                status = if (mockLocationSelected) "Selected in Developer options" else "Not selected",
                action = "Open Developer options",
                onAction = {
                    openSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                }
            )

            val vpnIntent = VpnService.prepare(context)
            PermissionCard(
                title = "VPN profile",
                description = "Android shows a system confirmation before Glitch OS can create a VPN connection.",
                status = if (vpnIntent == null) "System authorization granted" else "System authorization needed",
                action = if (vpnIntent == null) "Open app settings" else "Review system prompt",
                onAction = {
                    if (vpnIntent == null) openAppSettings(context)
                    else vpnPermissionLauncher.launch(vpnIntent)
                }
            )

            Button(onClick = { openAppSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open Android app settings")
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    status: String,
    action: String,
    onAction: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = DarkSurface)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Text(status, color = NeonGreen, style = MaterialTheme.typography.labelMedium)
            Button(onClick = onAction, modifier = Modifier.fillMaxWidth()) { Text(action) }
        }
    }
}

private fun openAppSettings(context: Context) {
    openSettings(
        context,
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )
}

private fun openSettings(context: Context, action: String, data: Uri? = null) {
    val intent = Intent(action).apply {
        if (data != null) this.data = data
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (exception: ActivityNotFoundException) {
        Toast.makeText(context, "This Android settings page is unavailable.", Toast.LENGTH_LONG).show()
    } catch (exception: SecurityException) {
        Toast.makeText(context, "Android blocked access to this settings page.", Toast.LENGTH_LONG).show()
    }
}

private fun isMockLocationSelected(context: Context): Boolean {
    val appOps = context.getSystemService(AppOpsManager::class.java)
    return appOps?.checkOpNoThrow(
        AppOpsManager.OPSTR_MOCK_LOCATION,
        Process.myUid(),
        context.packageName
    ) == AppOpsManager.MODE_ALLOWED
}
