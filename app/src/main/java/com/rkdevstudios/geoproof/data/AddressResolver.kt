package com.rkdevstudios.geoproof.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

/** A human-readable address split into the two lines the stamp can draw. */
data class PostalAddress(
    val primary: String,
    val secondary: String? = null,
) {
    val formatted: String get() = listOfNotNull(primary, secondary).joinToString(", ")
}

/**
 * Turns coordinates into a place name. Geocoding is best-effort: any failure returns
 * null and callers fall back to the raw coordinates.
 */
class AddressResolver(private val context: Context) {

    suspend fun reverseGeocode(latitude: Double, longitude: Double): PostalAddress? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            reverseGeocodeAsync(latitude, longitude)
        } else {
            reverseGeocodeBlocking(latitude, longitude)
        }

    private suspend fun reverseGeocodeBlocking(latitude: Double, longitude: Double): PostalAddress? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                Geocoder(context, Locale.getDefault())
                    .getFromLocation(latitude, longitude, 1)
                    ?.firstOrNull()
                    ?.toPostalAddress()
            }.getOrNull()
        }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun reverseGeocodeAsync(latitude: Double, longitude: Double): PostalAddress? {
        if (!Geocoder.isPresent()) return null

        return suspendCancellableCoroutine { continuation ->
            val geocoder = Geocoder(context, Locale.getDefault())
            val listener = object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    if (continuation.isActive) {
                        continuation.resume(addresses.firstOrNull()?.toPostalAddress())
                    }
                }

                override fun onError(errorMessage: String?) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }

            runCatching { geocoder.getFromLocation(latitude, longitude, 1, listener) }
                .onFailure { if (continuation.isActive) continuation.resume(null) }
        }
    }
}

private fun Address.toPostalAddress(): PostalAddress? {
    val streetLine = listOfNotNull(subThoroughfare, thoroughfare)
        .joinToString(" ")
        .trim()
        .ifEmpty { null }
    val areaLine = listOfNotNull(locality, subAdminArea, adminArea)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")
        .ifEmpty { null }
    val countryLine = countryName?.takeIf { it.isNotBlank() }

    val primary = streetLine
        ?: featureName?.takeIf { it.isNotBlank() }
        ?: areaLine
        ?: countryLine
        ?: return null

    val secondary = listOfNotNull(
        areaLine?.takeIf { it != primary },
        countryLine?.takeIf { it != primary && it != areaLine }
    ).joinToString(", ").ifEmpty { null }

    return PostalAddress(primary = primary, secondary = secondary)
}
