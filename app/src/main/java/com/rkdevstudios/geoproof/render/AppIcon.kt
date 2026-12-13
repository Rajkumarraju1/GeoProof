package com.rkdevstudios.geoproof.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import com.rkdevstudios.geoproof.R

/**
 * The launcher icon as a bitmap for the stamp header. It is drawn through the drawable
 * rather than decoded, because the shipped icon is an adaptive icon (vector-based XML)
 * that [android.graphics.BitmapFactory] cannot read.
 */
fun appIconBitmap(context: Context): Bitmap? = runCatching {
    val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)
        ?: return null
    val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, ICON_PX, ICON_PX)
    drawable.draw(Canvas(bitmap))
    bitmap
}.getOrNull()

/** Big enough for a 14 dp header mark on a 3x screen, small enough to keep the heap quiet. */
private const val ICON_PX = 192
