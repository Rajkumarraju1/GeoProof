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

/**
 * A human-readable address split into the lines the stamp draws: the street on its
 * own, the sub-locality chain under it, and the city, region, postal code and
 * country last. Each line is optional because Geocoder fills different fields per
 * country.
 */
data class PostalAddress(
    val primary: String,
    val secondary: String? = null,
    val detail: String? = null,
    /** City, region and country alone, e.g. `Bengaluru, Karnataka, India`. */
    val cityLine: String? = null,
    /** ISO 3166-1 alpha-2 code from the platform, e.g. `IN`, used for the country flag. */
    val countryCode: String? = null,
) {
    val formatted: String get() = listOfNotNull(primary, secondary, detail).joinToString(", ")

    /**
     * The city row for the stamp card: [cityLine] when the platform split it out, otherwise
     * [detail] with the postal code removed, so the card never prints the PIN twice.
     */
    val cityOnly: String?
        get() = cityLine?.takeIf { it.isNotBlank() }
            ?: detail?.replace(POSTAL_CODE, "")?.trim()?.takeIf { it.isNotBlank() }

    /**
     * Flag drawn after the city row, e.g. 🇮🇳. It is kept apart from [cityOnly] so a long
     * city line ellipsizes without taking the flag with it.
     */
    val flag: String?
        get() {
            val code = countryCode?.trim()?.uppercase(Locale.US) ?: return null
            if (code.length != 2 || code.any { it < 'A' || it > 'Z' }) return null
            val base = 0x1F1E6 - 'A'.code
            return String(Character.toChars(base + code[0].code)) +
                String(Character.toChars(base + code[1].code))
        }

    private companion object {
        val POSTAL_CODE = Regex("\\s+\\b\\d{4,6}\\b")
    }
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

/**
 * Builds the three lines from the platform address. The structured fields usually stop
 * at the city, while the full address line also carries the sub-locality chain
 * (`Yeshwanthpur Suburb II Stage, ... Peenya, Bengaluru, Karnataka 560058, India`), so the
 * chain is recovered from that line and every part already shown elsewhere is dropped.
 */
private fun Address.toPostalAddress(): PostalAddress? {
    val street = listOfNotNull(subThoroughfare, thoroughfare)
        .joinToString(" ")
        .trim()
        .ifEmpty { null }
        ?: featureName?.takeIf { it.isNotBlank() }

    // No street means the platform only resolved the area; show its full line rather
    // than repeating the city in both the primary and the detail row.
    val cityLine = distinctLine(listOfNotNull(locality, adminArea, countryName))

    if (street == null) {
        val parts = fullAddressParts()
        return when (parts.size) {
            0 -> null
            1 -> PostalAddress(primary = parts.first(), cityLine = cityLine, countryCode = countryCode)
            else -> PostalAddress(
                primary = parts.first(),
                detail = distinctLine(parts.drop(1)),
                cityLine = cityLine,
                countryCode = countryCode,
            )
        }
    }

    val city = locality?.takeIf { it.isNotBlank() }
    val region = adminArea?.takeIf { it.isNotBlank() }
    val postal = postalCode?.takeIf { it.isNotBlank() }
    val country = countryName?.takeIf { it.isNotBlank() }

    val regionLine = listOfNotNull(region, postal).joinToString(" ").ifEmpty { null }
    val tail = distinctLine(listOfNotNull(city, regionLine, country))
    val shown = listOfNotNull(street, city, regionLine, country)

    val secondary = distinctLine(
        (fullAddressParts() + listOfNotNull(subLocality?.takeIf { it.isNotBlank() }))
            .filterNot { it.isCoveredBy(shown) }
    )

    return PostalAddress(
        primary = street,
        secondary = secondary,
        detail = tail,
        cityLine = distinctLine(listOfNotNull(city, region, country)),
        countryCode = countryCode,
    )
}

/** Every line the platform returned, split into its comma-separated parts. */
private fun Address.fullAddressParts(): List<String> =
    (0..maxAddressLineIndex)
        .mapNotNull { getAddressLine(it) }
        .flatMap { it.split(',') }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.US) }

private fun distinctLine(parts: List<String>): String? =
    parts.filter { it.isNotBlank() }
        .distinctBy { it.lowercase(Locale.US) }
        .joinToString(", ")
        .ifEmpty { null }

/**
 * True when [known] already shows this part: the same text, a fragment of it
 * (`112a` inside `112a 3rd Cross Road`) or mostly the same words (`3rd Cross Rd`
 * when the street line says `112a 3rd Cross Road`).
 */
private fun String.isCoveredBy(known: List<String>): Boolean {
    if (known.any { it.equals(this, ignoreCase = true) || it.contains(this, ignoreCase = true) }) {
        return true
    }
    val words = words()
    if (words.isEmpty()) return true
    val knownWords = known.flatMap { it.words() }.toSet()
    return words.count { it in knownWords } * 2 >= words.size
}

private fun String.words(): Set<String> =
    lowercase(Locale.US)
        .split(WORD_SEPARATOR)
        .filter { it.isNotEmpty() }
        .toSet()

private val WORD_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")
