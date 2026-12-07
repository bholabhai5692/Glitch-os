package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.location.LocationCoordinates
import com.example.location.MockLocationController
import com.example.location.MockRoute
import com.example.location.RoadRouteClient
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "LocationScreen"
private const val INITIAL_LATITUDE = 28.6139
private const val INITIAL_LONGITUDE = 77.2090
private const val LOCATION_TIMEOUT_MS = 20_000L

@Composable
fun LocationScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mockLocationController = remember(context) { MockLocationController.getInstance(context) }
    val roadRouteClient = remember { RoadRouteClient() }
    var latitude by remember { mutableStateOf(mockLocationController.lastCoordinates?.latitude ?: INITIAL_LATITUDE) }
    var longitude by remember { mutableStateOf(mockLocationController.lastCoordinates?.longitude ?: INITIAL_LONGITUDE) }
    var isRunning by remember { mutableStateOf(mockLocationController.isRunning) }
    var mockAppSelected by remember { mutableStateOf(mockLocationController.isSelectedAsMockApp()) }
    var developerOptionsEnabled by remember { mutableStateOf(isDeveloperOptionsEnabled(context)) }
    var isLocating by remember { mutableStateOf(false) }
    var isDriving by remember { mutableStateOf(false) }
    var selectedSpeedKmh by remember { mutableStateOf(20) }
    var routePoints by remember { mutableStateOf<List<LocationCoordinates>>(emptyList()) }
    var simulatedPosition by remember { mutableStateOf(mockLocationController.lastCoordinates) }
    var routeProgress by remember { mutableStateOf(0f) }
    var driveJob by remember { mutableStateOf<Job?>(null) }
    val latestSimulatedPosition by rememberUpdatedState(simulatedPosition)

    fun showMessage(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    suspend fun moveToCurrentLocation() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            showMessage("Allow precise location to find your current position.")
            return
        }
        isLocating = true
        try {
            val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
                requestCurrentLocation(context)
            }
            if (location == null) {
                showMessage("Could not get a location fix. Check that Location is turned on and try again.")
            } else {
                latitude = location.latitude
                longitude = location.longitude
                routePoints = emptyList()
                simulatedPosition = null
                routeProgress = 0f
            }
        } catch (exception: SecurityException) {
            showMessage("Allow precise location to find your current position.")
            Log.e(TAG, "Android denied access to the current location.", exception)
        } catch (exception: IllegalArgumentException) {
            showMessage("No location provider is available. Turn on device Location and try again.")
            Log.e(TAG, "No usable current-location provider is available.", exception)
        } catch (exception: Exception) {
            if (exception is CancellationException) throw exception
            showMessage("Could not get the current location. Check device Location settings.")
            Log.e(TAG, "Could not retrieve the current location.", exception)
        } finally {
            isLocating = false
        }
    }

    fun startDrive() {
        if (driveJob?.isActive == true) return
        driveJob = scope.launch {
            val destination = LocationCoordinates(latitude, longitude)
            isDriving = true
            try {
                val heldPosition = simulatedPosition
                val origin = if (mockLocationController.isRunning && heldPosition != null) {
                    heldPosition
                } else {
                    val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
                        requestCurrentLocation(context)
                    }
                    if (location == null) {
                        showMessage("Could not get your starting location. Check device Location and try again.")
                        isDriving = false
                        return@launch
                    }
                    location.toCoordinates()
                }
                val distanceToDestination = MockRoute.distanceMeters(origin, destination)
                val route = if (distanceToDestination < 5.0) {
                    listOf(origin, destination)
                } else {
                    withContext(Dispatchers.IO) {
                        roadRouteClient.findDrivingRoute(origin, destination)
                    }
                }
                routePoints = route
                val routeStart = route.first()
                val distanceMeters = MockRoute.lengthMeters(route)
                simulatedPosition = routeStart
                routeProgress = 0f
                if (mockLocationController.isRunning) {
                    mockLocationController.update(routeStart, selectedSpeedKmh / 3.6f)
                } else {
                    mockLocationController.start(routeStart, selectedSpeedKmh / 3.6f)
                }
                isRunning = true

                var drivenMeters = 0.0
                val speedMetersPerSecond = selectedSpeedKmh / 3.6
                while (drivenMeters < distanceMeters) {
                    delay(1_000)
                    drivenMeters += speedMetersPerSecond
                    val progress = if (distanceMeters == 0.0) 1.0 else {
                        (drivenMeters / distanceMeters).coerceIn(0.0, 1.0)
                    }
                    val position = MockRoute.pointAlong(route, drivenMeters)
                    mockLocationController.update(position, (selectedSpeedKmh / 3.6).toFloat())
                    simulatedPosition = position
                    routeProgress = progress.toFloat()
                }
                val routeEnd = route.last()
                mockLocationController.update(routeEnd, (selectedSpeedKmh / 3.6).toFloat())
                simulatedPosition = routeEnd
                routeProgress = 1f
                isDriving = false
                showMessage("Arrived at the selected mock location.")
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IOException) {
                isDriving = false
                showMessage(exception.message ?: "Could not find a drivable road route.")
                Log.e(TAG, "Could not retrieve a road route.", exception)
            } catch (exception: SecurityException) {
                mockAppSelected = false
                isDriving = false
                showMessage("Select Glitch OS as the mock location app in Developer options first.")
                Log.e(TAG, "Android denied the mock location provider.", exception)
            } catch (exception: IllegalArgumentException) {
                mockAppSelected = mockLocationController.isSelectedAsMockApp()
                isDriving = false
                showMessage("Android rejected the mock provider. Re-select Glitch OS in Developer options.")
                Log.e(TAG, "Android rejected the mock location provider.", exception)
            } catch (exception: IllegalStateException) {
                isDriving = false
                showMessage(exception.message ?: "The mock location provider is not ready.")
                Log.e(TAG, "Mock location provider is not ready.", exception)
            } catch (exception: Exception) {
                isDriving = false
                showMessage("Could not complete the mock route.")
                Log.e(TAG, "Could not complete the mock route.", exception)
            }
        }
    }

    fun holdCurrentMockPosition() {
        driveJob?.cancel()
        driveJob = null
        isDriving = false
        simulatedPosition?.takeIf { mockLocationController.isRunning }?.let { position ->
            try {
                mockLocationController.update(position, 0f)
            } catch (exception: SecurityException) {
                showMessage("Android denied holding the current mock location.")
                Log.e(TAG, "Could not hold the current mock location.", exception)
            } catch (exception: IllegalArgumentException) {
                showMessage("Android rejected the current mock location.")
                Log.e(TAG, "Android rejected the current mock location.", exception)
            } catch (exception: IllegalStateException) {
                showMessage("Could not hold the current mock location.")
                Log.e(TAG, "Could not hold the current mock location.", exception)
            }
        }
    }

    fun resetMockLocation() {
        driveJob?.cancel()
        driveJob = null
        isDriving = false
        try {
            mockLocationController.stop()
            isRunning = false
            routePoints = emptyList()
            simulatedPosition = null
            routeProgress = 0f
            showMessage("Mock location reset. Device location is active again.")
        } catch (exception: SecurityException) {
            showMessage("Android denied resetting the mock location.")
            Log.e(TAG, "Could not reset the mock location provider.", exception)
        } catch (exception: IllegalArgumentException) {
            showMessage("Android could not remove the mock provider. Re-select Glitch OS in Developer options.")
            Log.e(TAG, "Could not remove the mock provider during reset.", exception)
        } catch (exception: IllegalStateException) {
            showMessage(exception.message ?: "Could not reset the mock location.")
            Log.e(TAG, "Could not reset the mock location provider.", exception)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            if (isLocating) {
                scope.launch { moveToCurrentLocation() }
            } else {
                startDrive()
            }
        } else {
            isLocating = false
            showMessage("Precise location permission is required for this action.")
        }
    }

    DisposableEffect(lifecycleOwner, mockLocationController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mockAppSelected = mockLocationController.isSelectedAsMockApp()
                developerOptionsEnabled = isDeveloperOptionsEnabled(context)
                isRunning = mockLocationController.isRunning
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            driveJob?.cancel()
            latestSimulatedPosition?.takeIf { mockLocationController.isRunning }?.let { position ->
                try {
                    mockLocationController.update(position, 0f)
                } catch (exception: SecurityException) {
                    Log.e(TAG, "Android denied holding the mock location while leaving the screen.", exception)
                } catch (exception: IllegalArgumentException) {
                    Log.e(TAG, "Android rejected the mock location while leaving the screen.", exception)
                } catch (exception: IllegalStateException) {
                    Log.e(TAG, "Could not hold the current mock location while leaving the screen.", exception)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LocationPickerMap(
            latitude = latitude,
            longitude = longitude,
            routePoints = routePoints,
            simulatedPosition = simulatedPosition,
            onLocationSelected = { selectedLatitude, selectedLongitude ->
                latitude = selectedLatitude
                longitude = selectedLongitude
                holdCurrentMockPosition()
                routePoints = emptyList()
                routeProgress = 0f
            }
        )

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            shape = CircleShape,
            color = DarkSurface.copy(alpha = 0.92f)
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
            shape = CircleShape,
            color = DarkSurface.copy(alpha = 0.92f)
        ) {
            IconButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        scope.launch { moveToCurrentLocation() }
                    } else {
                        isLocating = true
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    }
                },
                enabled = !isLocating && !isDriving
            ) {
                Icon(
                    Icons.Default.MyLocation,
                    contentDescription = "Go to current location",
                    tint = if (isLocating) TextSecondary else CyberCyan
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!mockAppSelected) {
                OutlinedButton(
                    onClick = {
                        val action = if (developerOptionsEnabled) {
                            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                        } else {
                            Settings.ACTION_DEVICE_INFO_SETTINGS
                        }
                        try {
                            context.startActivity(Intent(action))
                            showMessage(
                                if (developerOptionsEnabled) {
                                    "In Developer options, choose Glitch OS under Select mock location app."
                                } else {
                                    "Open Build number and tap it 7 times to enable Developer options, then return here."
                                }
                            )
                        } catch (exception: Exception) {
                            showMessage("Could not open Settings. Open Settings and enable Developer options manually.")
                            Log.e(TAG, "Could not open the required Android settings page.", exception)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DarkSurface.copy(alpha = 0.94f),
                        contentColor = TextPrimary
                    )
                ) {
                    Text(
                        if (developerOptionsEnabled) {
                            "Set mock app in Developer options"
                        } else {
                            "Enable Developer options"
                        }
                    )
                }
            }

            Button(
                onClick = {
                    if (mockAppSelected) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            startDrive()
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    } else {
                        showMessage("Set Glitch OS as the mock location app before setting a location.")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isDriving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberCyan,
                    contentColor = DarkBackground
                )
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null)
                Text(if (isDriving) "Driving..." else "Drive to location", modifier = Modifier.padding(start = 8.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = DarkSurface.copy(alpha = 0.94f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Driving speed", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(20, 100, 250).forEach { speed ->
                            OutlinedButton(
                                onClick = { selectedSpeedKmh = speed },
                                enabled = !isDriving,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selectedSpeedKmh == speed) {
                                        CyberCyan.copy(alpha = 0.2f)
                                    } else {
                                        Color.Transparent
                                    },
                                    contentColor = if (selectedSpeedKmh == speed) CyberCyan else TextSecondary
                                )
                            ) {
                                Text("$speed km/h")
                            }
                        }
                    }
                    if (isDriving || routePoints.isNotEmpty()) {
                        if (routePoints.isNotEmpty()) {
                            LinearProgressIndicator(
                                progress = routeProgress,
                                modifier = Modifier.fillMaxWidth(),
                                color = CyberCyan,
                                trackColor = TextSecondary.copy(alpha = 0.25f)
                            )
                        }
                        Text(
                            if (isDriving && routePoints.isEmpty()) {
                                "Finding road route..."
                            } else if (isDriving) {
                                "Road route ${(routeProgress * 100).toInt()}% · $selectedSpeedKmh km/h"
                            } else if (routeProgress >= 1f) {
                                "Location held · $selectedSpeedKmh km/h"
                            } else {
                                "Road route ready · $selectedSpeedKmh km/h"
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (isDriving) {
                OutlinedButton(
                    onClick = {
                        val wasRunning = mockLocationController.isRunning
                        holdCurrentMockPosition()
                        showMessage(
                            if (wasRunning) {
                                "Drive stopped. Mock location is held here until reset."
                            } else {
                                "Road route canceled."
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DarkSurface.copy(alpha = 0.94f),
                        contentColor = TextPrimary
                    )
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        if (isRunning) "Stop drive and hold location" else "Cancel route",
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (isRunning) {
                OutlinedButton(
                    onClick = ::resetMockLocation,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = DarkSurface.copy(alpha = 0.94f),
                        contentColor = TextPrimary
                    )
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Reset mock location", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        Text(
            "© OpenStreetMap contributors · Routing by OSRM",
            modifier = Modifier.align(Alignment.BottomStart).padding(
                start = 16.dp,
                bottom = when {
                    isRunning && !mockAppSelected -> 360.dp
                    isRunning -> 300.dp
                    !mockAppSelected -> 310.dp
                    else -> 250.dp
                }
            ),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun LocationPickerMap(
    latitude: Double,
    longitude: Double,
    routePoints: List<LocationCoordinates>,
    simulatedPosition: LocationCoordinates?,
    onLocationSelected: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnLocationSelected by rememberUpdatedState(onLocationSelected)
    val mapView = remember(context) {
        org.maplibre.android.MapLibre.getInstance(context)
        org.maplibre.android.module.http.HttpRequestUtil.setOkHttpClient(
            okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", "GlitchOS/1.2 (+https://github.com/bholabhai5692/Glitch-os)")
                        .build()
                    chain.proceed(request)
                }
                .build()
        )
        org.maplibre.android.maps.MapView(context).also { it.onCreate(null) }
    }
    var mapLibreMap by remember { mutableStateOf<org.maplibre.android.maps.MapLibreMap?>(null) }
    var marker by remember { mutableStateOf<org.maplibre.android.annotations.Marker?>(null) }
    var positionMarker by remember { mutableStateOf<org.maplibre.android.annotations.Marker?>(null) }
    var routeLine by remember { mutableStateOf<org.maplibre.android.annotations.Polyline?>(null) }

    DisposableEffect(mapView, lifecycleOwner) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) {
                    mapView.onStart()
                    started = true
                }
                Lifecycle.Event.ON_RESUME -> if (!resumed) {
                    mapView.onResume()
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE -> if (resumed) {
                    mapView.onPause()
                    resumed = false
                }
                Lifecycle.Event.ON_STOP -> if (started) {
                    mapView.onStop()
                    started = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
            started = true
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
            resumed = true
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize()
    )

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapLibreMap = map
            map.setStyle(org.maplibre.android.maps.Style.Builder().fromJson(OSM_STYLE)) {
                map.addOnMapClickListener { point ->
                    latestOnLocationSelected(point.latitude, point.longitude)
                    true
                }
            }
        }
    }

    LaunchedEffect(mapLibreMap, latitude, longitude) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val position = org.maplibre.android.geometry.LatLng(latitude, longitude)
        map.animateCamera(
            org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(position, 15.0)
        )
        marker?.remove()
        marker = map.addMarker(
            org.maplibre.android.annotations.MarkerOptions()
                .position(position)
                .title("Mock location")
        )
    }

    LaunchedEffect(mapLibreMap, routePoints) {
        val map = mapLibreMap ?: return@LaunchedEffect
        routeLine?.remove()
        routeLine = null
        if (routePoints.size < 2) return@LaunchedEffect
        routeLine = map.addPolyline(
            org.maplibre.android.annotations.PolylineOptions()
                .addAll(
                    routePoints.map { point ->
                        org.maplibre.android.geometry.LatLng(point.latitude, point.longitude)
                    }
                )
                .color(android.graphics.Color.CYAN)
                .width(5f)
        )
    }

    LaunchedEffect(mapLibreMap, simulatedPosition) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val position = simulatedPosition
        if (position == null) {
            positionMarker?.remove()
            positionMarker = null
        } else {
            val mapPosition = org.maplibre.android.geometry.LatLng(position.latitude, position.longitude)
            if (positionMarker == null) {
                positionMarker = map.addMarker(
                    org.maplibre.android.annotations.MarkerOptions()
                        .position(mapPosition)
                        .title("Simulated position")
                )
            } else {
                positionMarker?.position = mapPosition
            }
        }
    }
}

private suspend fun requestCurrentLocation(context: Context): Location? =
    suspendCancellableCoroutine { continuation ->
        val locationManager = context.getSystemService(LocationManager::class.java)
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { provider -> locationManager.isProviderEnabled(provider) }
        if (providers.isEmpty()) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }

        val handler = Handler(Looper.getMainLooper())
        lateinit var listener: LocationListener
        fun finish(location: Location?) {
            if (!continuation.isActive) return
            handler.removeCallbacksAndMessages(null)
            locationManager.removeUpdates(listener)
            continuation.resume(location)
        }
        listener = LocationListener { location -> finish(location) }
        val timeout = Runnable {
            if (continuation.isActive) {
                locationManager.removeUpdates(listener)
                continuation.resumeWithException(TimeoutException("Timed out waiting for a location fix."))
            }
        }
        continuation.invokeOnCancellation {
            handler.removeCallbacks(timeout)
            locationManager.removeUpdates(listener)
        }
        handler.postDelayed(timeout, LOCATION_TIMEOUT_MS)
        try {
            providers.forEach { provider ->
                locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        } catch (exception: SecurityException) {
            handler.removeCallbacks(timeout)
            locationManager.removeUpdates(listener)
            continuation.resumeWithException(exception)
        } catch (exception: IllegalArgumentException) {
            handler.removeCallbacks(timeout)
            locationManager.removeUpdates(listener)
            continuation.resumeWithException(exception)
        }
    }

private fun isDeveloperOptionsEnabled(context: Context): Boolean =
    Settings.Global.getInt(
        context.contentResolver,
        Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
        0
    ) == 1

private fun Location.toCoordinates() = LocationCoordinates(latitude, longitude)

private val OSM_STYLE = """
    {
      "version": 8,
      "sources": {
        "openstreetmap": {
          "type": "raster",
          "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
          "tileSize": 256,
          "attribution": "© OpenStreetMap contributors"
        }
      },
      "layers": [
        {
          "id": "openstreetmap-raster",
          "type": "raster",
          "source": "openstreetmap"
        }
      ]
    }
""".trimIndent()
