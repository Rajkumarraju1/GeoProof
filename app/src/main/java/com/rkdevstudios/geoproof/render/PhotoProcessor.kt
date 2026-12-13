package com.rkdevstudios.geoproof.render

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.rkdevstudios.geoproof.data.StampData
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Moves a capture from the camera to the gallery: decoding it upright at full resolution
 * and encoding the stamped frame back out.
 *
 * The stamp values are written into the JPEG's EXIF user comment as JSON, so an edit later
 * can redraw the card without asking the user for the location again. A photo without that
 * comment is still readable, it just cannot be edited.
 */
object PhotoProcessor {

    /**
     * Decodes [file] at full resolution, applying the EXIF rotation the sensor recorded, and
     * hands back a frame the stamp can draw on directly. Null when the file is unreadable.
     */
    fun read(file: File): Bitmap? {
        val size = frameSize(file) ?: return null
        val decoded = decodePhoto(file, size) ?: return null

        val rotation = exifRotation(file)
        if (rotation == 0f) return decoded

        return runCatching { rotate(decoded, rotation) }.getOrElse { decoded }
    }

    /** `w × h` of the stored JPEG, read without decoding a single pixel. */
    private fun frameSize(file: File): IntArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return intArrayOf(bounds.outWidth, bounds.outHeight)
    }

    /**
     * Decodes straight into a mutable frame, downsampled until it fits in [MAX_PIXELS].
     * A 50 MP capture would otherwise need two copies of 200 MB before it could be stamped.
     */
    private fun decodePhoto(file: File, size: IntArray): Bitmap? {
        var sample = sampleFor(size[0], size[1])
        repeat(MEMORY_RETRIES) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }
                .getOrNull()
            if (decoded != null) return decoded
            sample *= 2
        }
        return null
    }

    private fun sampleFor(width: Int, height: Int): Int {
        var sample = 1
        while ((width / sample).toLong() * (height / sample) > MAX_PIXELS) sample *= 2
        return sample
    }

    /** Applies the EXIF turn into a fresh mutable frame, so the stamp needs no extra copy. */
    private fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val quarterTurn = degrees % 180f != 0f
        val width = if (quarterTurn) bitmap.height else bitmap.width
        val height = if (quarterTurn) bitmap.width else bitmap.height
        val upright = createBitmap(width, height)

        val canvas = Canvas(upright)
        canvas.rotate(degrees, width / 2f, height / 2f)
        canvas.drawBitmap(
            bitmap,
            (width - bitmap.width) / 2f,
            (height - bitmap.height) / 2f,
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
        bitmap.recycle()
        return upright
    }

    /**
     * Writes [bitmap] as the final JPEG into Pictures/GeoProof and returns its gallery uri.
     * [stamp] travels with it as JSON in the EXIF user comment, so a later edit can redraw
     * the card from the same values.
     */
    fun save(context: Context, bitmap: Bitmap, stamp: StampData? = null): Uri {
        val encoded = File.createTempFile("geoproof_save_", ".jpg", context.cacheDir)
        try {
            FileOutputStream(encoded).use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    "Could not encode the stamped photo"
                }
            }
            if (stamp != null) writeStamp(encoded, stamp)
            return publish(context, encoded, stamp)
        } finally {
            encoded.delete()
        }
    }

    /** The stamp values of [uri], or null when the photo carries none (an older capture). */
    fun readStamp(context: Context, uri: Uri): StampData? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            StampData.fromJson(ExifInterface(stream).getAttribute(ExifInterface.TAG_USER_COMMENT))
        }
    }.getOrNull()

    /** Stores the JSON as ASCII, because the EXIF user comment is not guaranteed UTF-8. */
    private fun writeStamp(file: File, stamp: StampData) {
        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_USER_COMMENT, asciiJson(stamp.toJson()))
        exif.saveAttributes()
    }

    private fun asciiJson(json: String): String = buildString(json.length) {
        for (character in json) {
            if (character.code in 0x20..0x7E) {
                append(character)
            } else {
                append("\\u")
                append(character.code.toString(16).padStart(4, '0'))
            }
        }
    }

    /** Creates the gallery entry and copies the finished JPEG into it. */
    private fun publish(context: Context, file: File, stamp: StampData?): Uri {
        val resolver = context.contentResolver
        val isScoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "GeoProof_${fileNameTimestamp()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_TAKEN, stamp?.capturedAtMillis ?: System.currentTimeMillis())
            if (isScoped) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/GeoProof"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create a gallery entry")

        try {
            val stream = resolver.openOutputStream(uri)
                ?: error("Could not open the gallery entry")
            stream.use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (throwable: Throwable) {
            resolver.delete(uri, null, null)
            throw throwable
        }

        if (isScoped) {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null
            )
        }
        return uri
    }

    private fun exifRotation(file: File): Float = runCatching {
        val orientation = ExifInterface(file)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    private const val JPEG_QUALITY = 92

    /** ~12 MP keeps the frame and its rotated copy inside a phone's heap. */
    private const val MAX_PIXELS = 12_000_000L
    private const val MEMORY_RETRIES = 3

    private fun fileNameTimestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
