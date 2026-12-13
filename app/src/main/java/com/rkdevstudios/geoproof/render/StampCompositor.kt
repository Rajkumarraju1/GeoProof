package com.rkdevstudios.geoproof.render

import android.content.Context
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
     *
     * [minCardHeight] makes the card at least that tall, measured from the same bottom margin.
     * An edit uses it to cover the whole band of an older, taller card.
     */
    fun stamp(
        photo: Bitmap,
        data: StampData,
        map: Bitmap? = null,
        icon: Bitmap? = null,
        minCardHeight: Float = 0f,
    ): Bitmap {
        val target = if (photo.isMutable && photo.config == Bitmap.Config.ARGB_8888) {
            photo
        } else {
            photo.copy(Bitmap.Config.ARGB_8888, true) ?: return photo
        }
        StampCard.draw(
            Canvas(target),
            target.width,
            target.height,
            data,
            map,
            icon,
            minCardHeight = minCardHeight,
        )
        return target
    }

    /**
     * Redraws the card for an edit on the clean frame of [previous], so the photo keeps its
     * exact size, aspect ratio and framing and only the card changes. The clean frame is
     * loaded from app-private storage through [StampData.rawFile]; nothing is cropped.
     *
     * [stampedCopy] decodes the saved gallery photo and is used only for a photo whose clean
     * frame is missing (an older capture, or a base file already cleaned up). The card then
     * goes over the old card's own bounds on the full-size frame, at least as tall as the
     * old one, so no old text can show around it.
     */
    fun restamp(
        context: Context,
        previous: StampData,
        data: StampData,
        map: Bitmap? = null,
        icon: Bitmap? = null,
        stampedCopy: () -> Bitmap?,
    ): Bitmap {
        val base = OriginalStore.read(context, previous.rawFile)
        if (base != null) {
            val stamped = stamp(base, data, map, icon)
            if (stamped !== base) base.recycle()
            return stamped
        }

        val photo = stampedCopy() ?: error("Could not read the photo")
        val band = StampCard.bounds(photo.width, photo.height, previous)
        val stamped = stamp(photo, data, map, icon, minCardHeight = band?.height() ?: 0f)
        if (stamped !== photo) photo.recycle()
        return stamped
    }
}
