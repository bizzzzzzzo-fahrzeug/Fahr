package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission")
fun readBestLastKnownLocation(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )
    val best = providers
        .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
        .maxByOrNull { it.time }
    return best?.let { it.latitude to it.longitude }
}

/**
 * Streams live GPS/network location fixes while a driver is online or assigned to an active ride.
 * Uses only standard foreground location permissions already declared in AndroidManifest.xml.
 */
@Composable
fun DriverLocationBroadcaster(
    active: Boolean,
    onLocationUpdate: (lat: Double, lng: Double) -> Unit,
    onPermissionDenied: () -> Unit = {},
) {
    val context = LocalContext.current
    val latestOnUpdate by rememberUpdatedState(onLocationUpdate)
    val latestOnDenied by rememberUpdatedState(onPermissionDenied)

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var promptedThisSession by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasPermission = granted
        if (granted) {
            readBestLastKnownLocation(context)?.let { (lat, lng) ->
                latestOnUpdate(lat, lng)
            }
        } else {
            latestOnDenied()
        }
    }

    LaunchedEffect(active) {
        val currentlyGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        hasPermission = currentlyGranted
        if (active && !currentlyGranted && !promptedThisSession) {
            promptedThisSession = true
            launcher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    DisposableEffect(active, hasPermission) {
        if (!active || !hasPermission) {
            return@DisposableEffect onDispose { }
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@DisposableEffect onDispose { }

        readBestLastKnownLocation(context)?.let { (lat, lng) ->
            latestOnUpdate(lat, lng)
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                latestOnUpdate(location.latitude, location.longitude)
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        providers.forEach { provider ->
            runCatching {
                if (lm.isProviderEnabled(provider)) {
                    lm.requestLocationUpdates(
                        provider,
                        3_500L,
                        8f,
                        listener,
                        Looper.getMainLooper(),
                    )
                }
            }
        }

        onDispose {
            runCatching { lm.removeUpdates(listener) }
        }
    }
}
