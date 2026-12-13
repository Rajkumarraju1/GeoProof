package com.rkdevstudios.geoproof.data

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Everything GeoProof engraves into a photo.
 *
 * Raw values stay in SI units so the stamp renderer can format them per template;
 * the derived strings are the canonical readings used across the UI and the stamp.
 *
 * [use24Hour] only changes how the frozen [capturedAtMillis] is printed. The moment of the
 * capture never changes, so an edit can restyle the clock without rewriting the timestamp.
 */
data class StampData(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val headingDegrees: Float? = null,
    val address: PostalAddress? = null,
    val capturedAtMillis: Long,
    /** The user's own note, drawn only when they typed one. */
    val note: String? = null,
    /** False prints `09:52 PM`, true prints `21:52`. */
    val use24Hour: Boolean = false,
    /**
     * File name of the clean, un-stamped capture in app-private storage, relative to
     * `filesDir/originals`. An edit draws the new card on that clean frame, so the photo
     * keeps its exact framing and only the card changes. Null on older photos.
     */
    val rawFile: String? = null,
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

    /** e.g. `Lat 26.91243° N   Long 75.78727° E`, the card's coordinate row. */
    val latLongLine: String
        get() {
            val lat = latitude ?: return "LOCATION UNAVAILABLE"
            val lon = longitude ?: return "LOCATION UNAVAILABLE"
            return String.format(
                Locale.US,
                "Lat %.5f° %s   Long %.5f° %s",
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

    /** e.g. `Thursday, 03/12/2026 09:52 PM GMT +05:30` */
    val captureTimestamp: String
        get() {
            val pattern = if (use24Hour) "EEEE, dd/MM/yyyy HH:mm" else "EEEE, dd/MM/yyyy hh:mm a"
            val time = SimpleDateFormat(pattern, Locale.US)
                .format(Date(capturedAtMillis))
            val offsetMinutes = TimeZone.getDefault().getOffset(capturedAtMillis) / 60_000
            val sign = if (offsetMinutes >= 0) "+" else "-"
            val minutes = abs(offsetMinutes)
            return String.format(
                Locale.US,
                "%s GMT %s%02d:%02d",
                time,
                sign,
                minutes / 60,
                minutes % 60
            )
        }

    /** Resolved address when geocoding succeeded, otherwise the raw coordinates. */
    val locationLine: String
        get() = address?.formatted ?: coordinateLine

    /**
     * The stamp as JSON, small enough for an EXIF user comment. Only values the card needs
     * are kept, and absent ones are left out so the string stays short.
     */
    fun toJson(): String {
        val root = JSONObject()
        latitude?.let { root.put("lat", it) }
        longitude?.let { root.put("lng", it) }
        accuracyMeters?.let { root.put("acc", it.toDouble()) }
        altitudeMeters?.let { root.put("alt", it) }
        headingDegrees?.let { root.put("hdg", it.toDouble()) }
        address?.let { value ->
            root.put(
                "addr",
                JSONObject().apply {
                    put("primary", value.primary)
                    value.secondary?.let { put("secondary", it) }
                    value.detail?.let { put("detail", it) }
                    value.cityLine?.let { put("city", it) }
                    value.countryCode?.let { put("cc", it) }
                }
            )
        }
        root.put("at", capturedAtMillis)
        note?.let { root.put("note", it) }
        root.put("h24", use24Hour)
        rawFile?.let { root.put("raw", it) }
        return root.toString()
    }

    companion object {
        /** Reads [toJson] back; null when the text is missing or not a GeoProof stamp. */
        fun fromJson(raw: String?): StampData? {
            val text = raw?.let { value ->
                val start = value.indexOf('{')
                if (start < 0) null else value.substring(start).trim().takeIf { it.endsWith("}") }
            } ?: return null
            return runCatching {
                val root = JSONObject(text)
                val at = root.longOrNull("at") ?: return null
                val address = root.optJSONObject("addr")?.let { value ->
                    value.stringOrNull("primary")?.let { primary ->
                        PostalAddress(
                            primary = primary,
                            secondary = value.stringOrNull("secondary"),
                            detail = value.stringOrNull("detail"),
                            cityLine = value.stringOrNull("city"),
                            countryCode = value.stringOrNull("cc"),
                        )
                    }
                }
                StampData(
                    latitude = root.doubleOrNull("lat"),
                    longitude = root.doubleOrNull("lng"),
                    accuracyMeters = root.doubleOrNull("acc")?.toFloat(),
                    altitudeMeters = root.doubleOrNull("alt"),
                    headingDegrees = root.doubleOrNull("hdg")?.toFloat(),
                    address = address,
                    capturedAtMillis = at,
                    note = root.stringOrNull("note"),
                    use24Hour = root.optBoolean("h24", false),
                    rawFile = root.stringOrNull("raw"),
                )
            }.getOrNull()
        }
    }
}

/** Eight-point compass label for [degrees]. */
fun cardinalOf(degrees: Float): String {
    val sectors = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (((((degrees % 360f) + 360f) % 360f) / 45f).roundToInt()) % 8
    return sectors[index]
}

private fun JSONObject.doubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

private fun JSONObject.longOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) optLong(key).takeIf { it > 0L } else null

private fun JSONObject.stringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
