package com.rkdevstudios.geoproof.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** A single position reading, kept in raw units for the stamp renderer. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val altitudeMeters: Double?,
    val bearingDegrees: Float?,
    val timestampMillis: Long,
)

/** Where the location pipeline currently stands, for the GPS pill. */
enum class LocationStatus {
    Idle,
    Searching,
    Fixed,
    Denied,
    Disabled,
    Unavailable,
}

/**
 * Streams high-accuracy positions from the fused provider. Each collection registers
 * its own callback and removes it when the flow is cancelled, so the tracker never
 * holds the radio open behind the ViewModel's back.
 */
class LocationTracker(private val context: Context) {

    private val client: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    fun updates(): Flow<LocationFix> = callbackFlow {
        if (!context.hasLocationPermission()) {
            close(IllegalStateException("Location permission not granted"))
            return@callbackFlow
        }

        val fused = runCatching { client }.getOrElse { error ->
            close(error)
            return@callbackFlow
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MS)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it.toFix()) }
            }
        }

        fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { error -> close(error) }

        // Show the last known position immediately instead of waiting for the first fresh fix.
        runCatching { fused.lastLocation }
            .getOrNull()
            ?.addOnSuccessListener { location -> if (location != null) trySend(location.toFix()) }

        awaitClose { fused.removeLocationUpdates(callback) }
    }

    companion object {
        private const val UPDATE_INTERVAL_MS = 1_000L
        private const val MIN_UPDATE_INTERVAL_MS = 500L

        /** True when the platform location switch is on (independent of the app grant). */
        fun isLocationEnabled(context: Context): Boolean {
            val manager = context.getSystemService(LocationManager::class.java) ?: return false
            return LocationManagerCompat.isLocationEnabled(manager)
        }
    }
}

/**
 * True only when the user granted precise location. Android 12+ lets them pick
 * "Approximate", which the platform then fuzzes to a ~3 km area.
 */
fun Context.hasPreciseLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/** Coarse-only grants still produce a fix, just a wider accuracy radius. */
fun Context.hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
    val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
    return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
}

private fun Location.toFix(): LocationFix = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
    altitudeMeters = if (hasAltitude()) altitude else null,
    bearingDegrees = if (hasBearing()) bearing else null,
    timestampMillis = time,
)
