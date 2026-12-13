package com.rkdevstudios.geoproof.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore

/**
 * Finds the stamped photos this app wrote to Pictures/GeoProof again after a restart. The
 * last saved uri is remembered so the preview slot survives process death, and a MediaStore
 * sweep is the fallback when that entry is gone (photo deleted, media rescanned).
 *
 * Only the app's own gallery entries are queried, which needs no read-media permission.
 */
object PhotoStore {

    /** The newest stamped photo, or null when the album is empty. */
    fun latest(context: Context): Uri? {
        val remembered = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST, null)
            ?.let(Uri::parse)
            ?.takeIf { readable(context, it) }
        if (remembered != null) return remembered

        val found = newestInAlbum(context) ?: return null
        remember(context, found)
        return found
    }

    /** Every photo this app stamped, newest first. Nothing else on the phone qualifies. */
    fun all(context: Context): List<Uri> = runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val selection: String
        val arguments: Array<String>
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND " +
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            arguments = arrayOf(
                "%${Environment.DIRECTORY_PICTURES}/$ALBUM%",
                "$NAME_PREFIX%"
            )
        } else {
            selection = "${MediaStore.Images.Media.DATA} LIKE ? AND " +
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            arguments = arrayOf(
                "%${Environment.DIRECTORY_PICTURES}/$ALBUM/%",
                "$NAME_PREFIX%"
            )
        }

        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            selection,
            arguments,
            "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
        )?.use { cursor ->
            val ids = ArrayList<Uri>(cursor.count)
            while (cursor.moveToNext()) {
                ids += ContentUris.withAppendedId(collection, cursor.getLong(0))
            }
            ids
        }.orEmpty()
    }.getOrDefault(emptyList())

    /**
     * Removes [uri] from the album. The app owns every photo it wrote, so no media permission
     * is needed. Returns true when the entry is gone.
     */
    fun delete(context: Context, uri: Uri): Boolean = runCatching {
        val removed = context.contentResolver.delete(uri, null, null) > 0
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST, null) == uri.toString()) {
            prefs.edit().remove(KEY_LAST).apply()
        }
        removed
    }.getOrDefault(false)

    /** Keeps [uri] as the photo the preview slot shows on the next launch. */
    fun remember(context: Context, uri: Uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST, uri.toString())
            .apply()
    }

    /** Decodes [uri] downsampled so neither side exceeds [maxPx]; null when unreadable. */
    fun decode(context: Context, uri: Uri, maxPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) {
            sample *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()

    private fun readable(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } ?: false
    }.getOrDefault(false)

    private fun newestInAlbum(context: Context): Uri? = all(context).firstOrNull()

    private const val PREFS = "geoproof_photos"
    private const val KEY_LAST = "last_saved_uri"
    private const val ALBUM = "GeoProof"

    /** Every file this app writes starts with this (`PhotoProcessor` names it so). */
    private const val NAME_PREFIX = "GeoProof_"
}
