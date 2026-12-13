package com.rkdevstudios.geoproof.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.rkdevstudios.geoproof.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fetches the satellite thumbnail from the Google Static Maps API and keeps the last few
 * tiles in memory, so the live viewfinder and back-to-back captures at one site reuse a
 * single request. A new tile is fetched only once the fix moves past [REFRESH_METRES] or
 * crosses the fourth decimal place.
 */
class StaticMapRepository {

    private val cache = object : LruCache<String, Entry>(CACHE_ENTRIES) {}

    /** The cached tile for this fix, or null when it is missing or stale. */
    fun cached(latitude: Double, longitude: Double): Bitmap? {
        val entry = cache.get(key(latitude, longitude)) ?: return null
        return entry.bitmap.takeIf { entry.matches(latitude, longitude) }
    }

    /**
     * Returns the tile for this fix, fetching it when nothing fresh is cached. Null means
     * "draw the offline card": no key configured, no connection, or the service refused it.
     */
    suspend fun tile(latitude: Double, longitude: Double): Bitmap? {
        cached(latitude, longitude)?.let { return it }

        val bitmap = withContext(Dispatchers.IO) { fetch(latitude, longitude) } ?: return null
        cache.put(key(latitude, longitude), Entry(bitmap, latitude, longitude))
        return bitmap
    }

    private fun fetch(latitude: Double, longitude: Double): Bitmap? {
        val apiKey = BuildConfig.MAPS_STATIC_API_KEY
        if (apiKey.isBlank()) return null

        val url = runCatching {
            URL(
                String.format(
                    Locale.US,
                    "https://maps.googleapis.com/maps/api/staticmap" +
                        "?center=%.6f,%.6f&zoom=%d&size=%dx%d&scale=%d&maptype=satellite" +
                        "&markers=color:red%%7C%.6f,%.6f&key=%s",
                    latitude,
                    longitude,
                    ZOOM,
                    TILE_PX,
                    TILE_PX,
                    SCALE,
                    latitude,
                    longitude,
                    apiKey,
                )
            )
        }.getOrNull() ?: return null

        return runCatching {
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Accept", "image/*")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                connection.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private class Entry(
        val bitmap: Bitmap,
        val latitude: Double,
        val longitude: Double,
    ) {
        fun matches(lat: Double, lon: Double): Boolean =
            keyPart(lat) == keyPart(latitude) &&
                keyPart(lon) == keyPart(longitude) &&
                distanceMeters(lat, lon, latitude, longitude) < REFRESH_METRES
    }

    private companion object {
        private const val ZOOM = 17
        private const val TILE_PX = 200
        private const val SCALE = 2
        private const val TIMEOUT_MS = 4_000
        private const val CACHE_ENTRIES = 8

        /** Roughly one zoom-17 tile: below this the satellite image is visually identical. */
        private const val REFRESH_METRES = 18.0
        private const val EARTH_RADIUS_M = 6_371_000.0

        private fun key(latitude: Double, longitude: Double): String =
            String.format(Locale.US, "%.4f,%.4f", latitude, longitude)

        private fun keyPart(value: Double): String =
            String.format(Locale.US, "%.4f", value)

        private fun distanceMeters(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double,
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            return 2 * EARTH_RADIUS_M * asin(sqrt(a))
        }
    }
}
