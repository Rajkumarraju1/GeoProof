package com.rkdevstudios.geoproof.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Everything GeoProof engraves into a photo.
 *
 * Raw values stay in SI units so the stamp renderer can format them per template;
 * the derived strings are the canonical readings used across the UI and the stamp.
 */
data class StampData(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val headingDegrees: Float? = null,
    val address: PostalAddress? = null,
    val capturedAtMillis: Long,
) {
    val hasFix: Boolean get() = latitude != null && longitude != null

    /** e.g. `26.91243° N, 75.78727° E` */
    val coordinateLine: String
        get() {
            val lat = latitude ?: return "LOCATION UNAVAILABLE"
            val lon = longitude ?: return "LOCATION UNAVAILABLE"
            return String.format(
                Locale.US,
                "%.5f° %s, %.5f° %s",
                abs(lat),
                if (lat >= 0) "N" else "S",
                abs(lon),
                if (lon >= 0) "E" else "W"
            )
        }

    /** e.g. `±5 m` */
    val accuracyLine: String
        get() = accuracyMeters?.let { "±${it.roundToInt()} m" } ?: "±—"

    /** e.g. `214 m` */
    val altitudeLine: String
        get() = altitudeMeters?.let { "${it.roundToInt()} m" } ?: "—"

    /** e.g. `247° WSW` */
    val headingLine: String
        get() {
            val heading = headingDegrees ?: return "—"
            return String.format(Locale.US, "%03d° %s", heading.roundToInt() % 360, cardinalOf(heading))
        }

    /** Resolved address when geocoding succeeded, otherwise the raw coordinates. */
    val locationLine: String
        get() = address?.formatted ?: coordinateLine
}

/** Eight-point compass label for [degrees]. */
fun cardinalOf(degrees: Float): String {
    val sectors = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (((((degrees % 360f) + 360f) % 360f) / 45f).roundToInt()) % 8
    return sectors[index]
}
