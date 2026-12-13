package com.rkdevstudios.geoproof.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.rkdevstudios.geoproof.data.PhotoStore
import java.io.File

/**
 * Keeps the clean, un-stamped frame of every capture in `filesDir/originals`, next to the
 * stamped JPEG in the gallery. An edit redraws the card on that clean frame, so the new copy
 * has the same framing as the original and the card never moves.
 *
 * The gallery copy names its base file in the EXIF stamp (`StampData.rawFile`), and a delete
 * removes the base only when no other GeoProof photo still points at it.
 */
object OriginalStore {

    private const val DIR = "originals"

    /** ~12 MP, the same budget the stamp itself works within. */
    private const val MAX_PIXELS = 12_000_000L

    /** Writes [bitmap] as a clean JPEG and returns its file name, or null when it cannot. */
    fun save(context: Context, bitmap: Bitmap): String? = runCatching {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File.createTempFile("raw_", ".jpg", dir)
        file.outputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) {
                "Could not store the clean photo"
            }
        }
        file.name
    }.getOrNull()

    /** Decodes the clean frame named [name] upright at up to ~12 MP; null when it is gone. */
    fun read(context: Context, name: String?): Bitmap? = runCatching {
        val file = fileFor(context, name) ?: return@runCatching null
        if (!file.isFile) return@runCatching null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while ((bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) > MAX_PIXELS) {
            sample *= 2
        }
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }.getOrNull()

    /**
     * Deletes the clean frame named [name] when no saved GeoProof photo still names it. Call
     * it after the gallery entry is gone, so the deleted photo is not in the list any more.
     */
    fun deleteIfUnused(context: Context, name: String?) {
        val file = fileFor(context, name) ?: return
        if (!file.isFile) return
        val stillUsed = PhotoStore.all(context).any { uri ->
            PhotoProcessor.readStamp(context, uri)?.rawFile == name
        }
        if (!stillUsed) file.delete()
    }

    /** Null for a missing or unsafe name, so a stamp can never point outside its folder. */
    private fun fileFor(context: Context, name: String?): File? {
        if (name.isNullOrBlank()) return null
        if (name.contains('/') || name.contains('\\')) return null
        return File(File(context.filesDir, DIR), name)
    }

    private const val QUALITY = 95
}
