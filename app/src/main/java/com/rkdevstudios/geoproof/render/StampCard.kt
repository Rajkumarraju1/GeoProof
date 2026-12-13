package com.rkdevstudios.geoproof.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.ui.theme.StampPalette

/**
 * The full-width stamp card burned under every photo: a square satellite thumbnail on the
 * left, then the location, wrapped address, coordinates, timestamp and note on the right.
 *
 * Every size below is dp at [REFERENCE_WIDTH_DP]; the drawing converts them to pixels from
 * the photo width, and the Compose overlay uses the same dp numbers, so both render the
 * same proportions at any camera resolution.
 *
 * [bounds] measures the card without drawing it. An edit uses it to find the band the
 * previous card covered, so the new card replaces it instead of stacking on top.
 */
object StampCard {

    const val REFERENCE_WIDTH_DP = 412f
    const val OUTER_MARGIN_DP = 12f
    const val CARD_PAD_DP = 12f
    const val ACCENT_BAR_DP = 4f
    const val MAP_SIZE_DP = 100f
    const val CARD_RADIUS_DP = 8f
    const val MAP_RADIUS_DP = 6f
    const val COLUMN_GAP_DP = 12f

    const val LABEL_SP = 11f
    const val CITY_SP = 16f
    const val ADDRESS_SP = 11f
    const val COORDINATE_SP = 11f
    const val TIMESTAMP_SP = 8.5f
    const val NOTE_SP = 10f
    const val HEADER_ICON_DP = 14f
    const val HEADER_NAME_SP = 10f

    /** The name printed next to the launcher icon, top right of the card. */
    const val APP_NAME = "GeoProof"

    private const val HEADER_ICON_GAP_DP = 4f

    /** The area the card occupies on a [width] × [height] frame, or null when it does not fit. */
    fun bounds(width: Int, height: Int, data: StampData): RectF? =
        measure(width, height, data)?.card

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        data: StampData,
        map: Bitmap?,
        icon: Bitmap? = null,
        minCardHeight: Float = 0f,
    ) {
        val card = measure(width, height, data, minCardHeight) ?: return
        val cardLeft = card.card.left
        val cardTop = card.card.top
        val cardRight = card.card.right

        canvas.drawRoundRect(card.card, card.radius, card.radius, fill(StampPalette.SLATE_GLASS))

        // The accent bar is clipped to the card so its ends follow the rounded corners.
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(card.card, card.radius, card.radius, Path.Direction.CW) })
        canvas.drawRect(
            cardLeft,
            cardTop,
            cardLeft + card.accent,
            cardTop + card.cardHeight,
            fill(StampPalette.SIGNAL_AMBER),
        )
        canvas.restore()

        canvas.drawRoundRect(
            card.card,
            card.radius,
            card.radius,
            stroke(StampPalette.GRAPHITE_HAIRLINE, card.dp),
        )

        val mapRect = RectF(
            cardLeft + card.accent + card.pad,
            cardTop + card.pad,
            cardLeft + card.accent + card.pad + card.mapSize,
            cardTop + card.pad + card.mapSize,
        )
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(mapRect, card.mapRadius, card.mapRadius, Path.Direction.CW)
            }
        )
        if (map != null) drawCover(canvas, map, mapRect) else drawOfflineMap(canvas, mapRect, card.dp)
        canvas.restore()
        canvas.drawRoundRect(mapRect, card.mapRadius, card.mapRadius, stroke(StampPalette.GRAPHITE_HAIRLINE, card.dp))

        var y = cardTop + card.pad

        fun drawLine(line: StaticLayout) {
            canvas.save()
            canvas.translate(card.textLeft, y)
            line.draw(canvas)
            canvas.restore()
            y += line.height + card.step
        }

        // Header row: the app mark on the amber label, the app icon and name on the right.
        canvas.save()
        canvas.translate(card.textLeft, y)
        card.label.draw(canvas)
        canvas.restore()

        val iconLeft = cardRight - card.pad - card.brandWidth
        val iconTop = y + (card.headerHeight - card.iconSize) / 2f
        val iconRect = RectF(iconLeft, iconTop, iconLeft + card.iconSize, iconTop + card.iconSize)
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(iconRect, headerIconRadius(card.dp), headerIconRadius(card.dp), Path.Direction.CW)
            }
        )
        if (icon != null) {
            canvas.drawBitmap(
                icon,
                null,
                iconRect,
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
            )
        } else {
            canvas.drawRect(iconRect, fill(StampPalette.OBSIDIAN_RAISED))
            canvas.drawRoundRect(iconRect, headerIconRadius(card.dp), headerIconRadius(card.dp), stroke(StampPalette.SIGNAL_AMBER, card.dp))
        }
        canvas.restore()
        val metrics = card.brand.fontMetrics
        canvas.drawText(
            APP_NAME,
            iconRect.right + HEADER_ICON_GAP_DP * card.dp,
            iconRect.centerY() - (metrics.ascent + metrics.descent) / 2f,
            card.brand,
        )
        y += card.headerHeight + card.step

        // The city row is drawn by hand so the flag sits after the ellipsized text.
        canvas.save()
        canvas.translate(card.textLeft, y)
        card.city.draw(canvas)
        canvas.restore()
        card.flag?.let {
            canvas.drawText(
                it,
                card.textLeft + card.city.getLineWidth(0) + card.flagGap,
                y + card.city.getLineBaseline(0),
                card.flagPaint,
            )
        }
        y += card.city.height + card.step
        card.street?.let { drawLine(it) }
        drawLine(card.coordinates)
        drawLine(card.timestamp)
        card.note?.let { drawLine(it) }
    }

    /** Everything the card needs for one frame, measured but not drawn. */
    private class Measured(
        val dp: Float,
        val pad: Float,
        val accent: Float,
        val mapSize: Float,
        val radius: Float,
        val mapRadius: Float,
        val textLeft: Float,
        val label: StaticLayout,
        val city: StaticLayout,
        val street: StaticLayout?,
        val coordinates: StaticLayout,
        val timestamp: StaticLayout,
        val note: StaticLayout?,
        val flagPaint: TextPaint,
        val flag: String?,
        val flagGap: Float,
        val iconSize: Float,
        val brand: TextPaint,
        val brandWidth: Float,
        val headerHeight: Float,
        val step: Float,
        val cardHeight: Float,
        val card: RectF,
    )

    private fun measure(
        width: Int,
        height: Int,
        data: StampData,
        minCardHeight: Float = 0f,
    ): Measured? {
        val dp = width / REFERENCE_WIDTH_DP
        val outer = OUTER_MARGIN_DP * dp
        val cardLeft = outer
        val cardRight = width - outer
        if (cardRight - cardLeft < dp * 60f) return null

        val pad = CARD_PAD_DP * dp
        val accent = ACCENT_BAR_DP * dp
        val gap = COLUMN_GAP_DP * dp
        val mapSize = MAP_SIZE_DP * dp
        val radius = CARD_RADIUS_DP * dp
        val mapRadius = MAP_RADIUS_DP * dp

        val textLeft = cardLeft + accent + pad + mapSize + gap
        val textWidth = (cardRight - pad - textLeft).toInt()
        if (textWidth <= 0) return null

        val address = data.address
        val cityLine = address?.cityOnly ?: "CURRENT POSITION"
        val flag = address?.flag
        val streetLine = listOfNotNull(address?.primary, address?.secondary, address?.detail)
            .filter { it.isNotBlank() }
            .joinToString(", ")

        val label = layout(
            "GEOPROOF",
            paint(LABEL_SP * dp, StampPalette.SIGNAL_AMBER, bold = true),
            textWidth,
            1,
        )
        // The flag keeps its own slot, so a long city name ellipsizes instead of eating it.
        val cityPaint = paint(CITY_SP * dp, StampPalette.PURE_FROST, bold = true)
        val flagPaint = paint(CITY_SP * dp, StampPalette.PURE_FROST)
        val flagGap = 4f * dp
        val flagWidth = flag?.let { flagPaint.measureText(it) + flagGap } ?: 0f
        val city = layout(cityLine, cityPaint, (textWidth - flagWidth).toInt(), 1)
        val street = streetLine.takeIf { it.isNotEmpty() }?.let {
            layout(it, paint(ADDRESS_SP * dp, StampPalette.MUTED_STEEL), textWidth, 3)
        }
        val coordinates = layout(
            data.latLongLine,
            paint(COORDINATE_SP * dp, StampPalette.MUTED_STEEL, mono = true),
            textWidth,
            1,
        )
        val timestamp = layout(
            timestampText(data),
            paint(TIMESTAMP_SP * dp, StampPalette.MUTED_STEEL),
            textWidth,
            1,
        )
        val note = data.note?.takeIf { it.isNotBlank() }?.let {
            layout("Note : $it", paint(NOTE_SP * dp, StampPalette.MUTED_STEEL), textWidth, 2)
        }

        val iconSize = headerIconSize(dp)
        val brand = paint(HEADER_NAME_SP * dp, StampPalette.PURE_FROST, bold = true)
        val brandWidth = iconSize + HEADER_ICON_GAP_DP * dp + brand.measureText(APP_NAME)
        val headerHeight = maxOf(label.height.toFloat(), iconSize)

        val step = 2f * dp
        val textHeight = headerHeight + step + city.height +
            (street?.let { step + it.height } ?: 0f) +
            step + coordinates.height + step + timestamp.height +
            (note?.let { step + it.height } ?: 0f)

        // An edit can ask for at least the height of the card it replaces, so the taller old
        // card is fully covered and no old text shows around the new one.
        val cardHeight = maxOf(maxOf(mapSize, textHeight) + pad * 2, minCardHeight)
        val cardTop = height - outer - cardHeight
        val card = RectF(cardLeft, cardTop, cardRight, cardTop + cardHeight)

        return Measured(
            dp = dp,
            pad = pad,
            accent = accent,
            mapSize = mapSize,
            radius = radius,
            mapRadius = mapRadius,
            textLeft = textLeft,
            label = label,
            city = city,
            street = street,
            coordinates = coordinates,
            timestamp = timestamp,
            note = note,
            flagPaint = flagPaint,
            flag = flag,
            flagGap = flagGap,
            iconSize = iconSize,
            brand = brand,
            brandWidth = brandWidth,
            headerHeight = headerHeight,
            step = step,
            cardHeight = cardHeight,
            card = card,
        )
    }

    private fun headerIconSize(dp: Float): Float = HEADER_ICON_DP * dp

    private fun headerIconRadius(dp: Float): Float = 3f * dp

    /** `Thursday, 03/12/2026 09:52 PM GMT +05:30   GPS ±4 m`, accuracy in its state colour. */
    private fun timestampText(data: StampData): CharSequence {
        val accuracy = "GPS ${data.accuracyLine}"
        val text = SpannableString("${data.captureTimestamp}   $accuracy")
        text.setSpan(
            ForegroundColorSpan(StampPalette.accuracyArgb(data.accuracyMeters)),
            text.length - accuracy.length,
            text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        return text
    }

    private fun layout(
        text: CharSequence,
        textPaint: TextPaint,
        width: Int,
        maxLines: Int,
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, textPaint, width)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

    private fun drawCover(canvas: Canvas, bitmap: Bitmap, dest: RectF) {
        val scale = maxOf(dest.width() / bitmap.width, dest.height() / bitmap.height)
        val srcWidth = (dest.width() / scale).toInt().coerceAtMost(bitmap.width)
        val srcHeight = (dest.height() / scale).toInt().coerceAtMost(bitmap.height)
        val src = Rect(
            (bitmap.width - srcWidth) / 2,
            (bitmap.height - srcHeight) / 2,
            (bitmap.width + srcWidth) / 2,
            (bitmap.height + srcHeight) / 2,
        )
        canvas.drawBitmap(
            bitmap,
            src,
            dest,
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
    }

    /** Radar grid with an amber pin: the card still reads when the map cannot be fetched. */
    private fun drawOfflineMap(canvas: Canvas, rect: RectF, dp: Float) {
        canvas.drawRect(rect, fill(StampPalette.OBSIDIAN_RAISED))

        val cx = rect.centerX()
        val cy = rect.centerY()
        val radius = minOf(rect.width(), rect.height()) * 0.40f
        val grid = stroke(StampPalette.GRAPHITE_HAIRLINE, dp)
        repeat(3) { index ->
            canvas.drawCircle(cx, cy, radius * (index + 1) / 3f, grid)
        }
        canvas.drawLine(cx - radius, cy, cx + radius, cy, grid)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, grid)

        val pin = fill(StampPalette.SIGNAL_AMBER)
        val pinRadius = radius * 0.22f
        canvas.drawCircle(cx, cy - pinRadius * 0.6f, pinRadius, pin)
        canvas.drawCircle(
            cx,
            cy - pinRadius * 0.6f,
            pinRadius * 0.42f,
            fill(StampPalette.OBSIDIAN_RAISED),
        )
        canvas.drawPath(
            Path().apply {
                moveTo(cx - pinRadius * 0.55f, cy + pinRadius * 0.15f)
                lineTo(cx, cy + pinRadius * 1.3f)
                lineTo(cx + pinRadius * 0.55f, cy + pinRadius * 0.15f)
                close()
            },
            pin,
        )

        val tick = stroke(StampPalette.SIGNAL_AMBER, dp * 1.4f)
        canvas.drawLine(cx, cy - radius, cx, cy - radius * 0.8f, tick)
    }

    private fun paint(
        size: Float,
        argb: Int,
        bold: Boolean = false,
        mono: Boolean = false,
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = argb
        typeface = when {
            mono -> Typeface.MONOSPACE
            bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else -> Typeface.SANS_SERIF
        }
        // A soft dark halo keeps the card legible over bright ground and sky.
        setShadowLayer(size * 0.16f, 0f, size * 0.03f, Color.argb(140, 0, 0, 0))
    }

    private fun fill(argb: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = argb
        style = Paint.Style.FILL
    }

    private fun stroke(argb: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = argb
        style = Paint.Style.STROKE
        strokeWidth = width
    }
}
