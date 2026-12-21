package com.astrex

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.astrex.data.SkyData
import com.astrex.sensor.OrientationTracker
import com.astrex.ui.SkyAssets
import com.astrex.ui.SkyScreen
import com.astrex.ui.SkySettings
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class MainActivity : ComponentActivity() {
    private lateinit var tracker: OrientationTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tracker = OrientationTracker(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { AstrexApp(tracker) }
        }
    }

    override fun onResume() {
        super.onResume()
        tracker.start()
    }

    override fun onPause() {
        super.onPause()
        tracker.stop()
    }
}

@Composable
fun AstrexApp(tracker: OrientationTracker) {
    val ctx = LocalContext.current
    val catalog = remember { SkyData.load(ctx) }
    val assets = remember { SkyAssets(ctx) }
    val settings = remember { SkySettings(ctx.getSharedPreferences("astrex_settings", Context.MODE_PRIVATE)) }

    // Placeholder location (Bengaluru) used only until the GPS fix arrives.
    var latLon by remember { mutableStateOf(12.9716 to 77.5946) }
    var hasFix by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            fetchLocation(ctx) { lat, lon -> latLon = lat to lon; hasFix = true }
        }
    }
    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    SkyScreen(catalog, assets, settings, latLon.first, latLon.second, hasFix, tracker)
}

@SuppressLint("MissingPermission")
private fun fetchLocation(ctx: Context, onFix: (Double, Double) -> Unit) {
    LocationServices.getFusedLocationProviderClient(ctx)
        .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
        .addOnSuccessListener { loc -> if (loc != null) onFix(loc.latitude, loc.longitude) }
}
