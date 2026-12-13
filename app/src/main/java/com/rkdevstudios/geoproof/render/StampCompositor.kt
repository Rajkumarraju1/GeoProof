package com.rkdevstudios.geoproof.render

import android.graphics.Bitmap
import android.graphics.Canvas
import com.rkdevstudios.geoproof.data.StampData

/**
 * Burns the stamp into the full-resolution capture. GeoProof ships one stamp — the full-width
 * Tactical card — so there is no layout choice in the app; [StampCard] draws every size from
 * the photo width, which keeps the JPEG and the viewfinder overlay identical.
 */
object StampCompositor {

    /**
     * Returns [photo] with the stamp burnt in; the input is not modified. [map] is the
     * cached satellite thumbnail for the capture fix, or null for the offline card. [icon]
     * is the launcher icon drawn beside the app name in the card header.
     */
    fun stamp(
        photo: Bitmap,
        data: StampData,
        map: Bitmap? = null,
        icon: Bitmap? = null,
    ): Bitmap {
        val target = if (photo.isMutable && photo.config == Bitmap.Config.ARGB_8888) {
            photo
        } else {
            photo.copy(Bitmap.Config.ARGB_8888, true) ?: return photo
        }
        StampCard.draw(Canvas(target), target.width, target.height, data, map, icon)
        return target
    }
}
