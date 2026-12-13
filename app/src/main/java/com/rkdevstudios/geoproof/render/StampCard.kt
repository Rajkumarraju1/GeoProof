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

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        data: StampData,
        map: Bitmap?,
        icon: Bitmap? = null,
    ) {
        val dp = width / REFERENCE_WIDTH_DP
        val outer = OUTER_MARGIN_DP * dp
        val cardLeft = outer
        val cardRight = width - outer
        if (cardRight - cardLeft < dp * 60f) return

        val pad = CARD_PAD_DP * dp
        val accent = ACCENT_BAR_DP * dp
        val gap = COLUMN_GAP_DP * dp
        val mapSize = MAP_SIZE_DP * dp
        val radius = CARD_RADIUS_DP * dp
        val mapRadius = MAP_RADIUS_DP * dp

        val textLeft = cardLeft + accent + pad + mapSize + gap
        val textWidth = (cardRight - pad - textLeft).toInt()
        if (textWidth <= 0) return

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

        val cardHeight = maxOf(mapSize, textHeight) + pad * 2
        val cardTop = height - outer - cardHeight
        val card = RectF(cardLeft, cardTop, cardRight, cardTop + cardHeight)

        canvas.drawRoundRect(card, radius, radius, fill(StampPalette.SLATE_GLASS))

        // The accent bar is clipped to the card so its ends follow the rounded corners.
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(card, radius, radius, Path.Direction.CW) })
        canvas.drawRect(
            cardLeft,
            cardTop,
            cardLeft + accent,
            cardTop + cardHeight,
            fill(StampPalette.SIGNAL_AMBER),
        )
        canvas.restore()

        canvas.drawRoundRect(card, radius, radius, stroke(StampPalette.GRAPHITE_HAIRLINE, dp))

        val mapRect = RectF(
            cardLeft + accent + pad,
            cardTop + pad,
            cardLeft + accent + pad + mapSize,
            cardTop + pad + mapSize,
        )
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(mapRect, mapRadius, mapRadius, Path.Direction.CW)
            }
        )
        if (map != null) drawCover(canvas, map, mapRect) else drawOfflineMap(canvas, mapRect, dp)
        canvas.restore()
        canvas.drawRoundRect(mapRect, mapRadius, mapRadius, stroke(StampPalette.GRAPHITE_HAIRLINE, dp))

        var y = cardTop + pad

        fun drawLine(line: StaticLayout) {
            canvas.save()
            canvas.translate(textLeft, y)
            line.draw(canvas)
            canvas.restore()
            y += line.height + step
        }

        // Header row: the app mark on the amber label, the app icon and name on the right.
        canvas.save()
        canvas.translate(textLeft, y)
        label.draw(canvas)
        canvas.restore()

        val iconLeft = cardRight - pad - brandWidth
        val iconTop = y + (headerHeight - iconSize) / 2f
        val iconRect = RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(iconRect, headerIconRadius(dp), headerIconRadius(dp), Path.Direction.CW)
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
            canvas.drawRoundRect(iconRect, headerIconRadius(dp), headerIconRadius(dp), stroke(StampPalette.SIGNAL_AMBER, dp))
        }
        canvas.restore()
        val metrics = brand.fontMetrics
        canvas.drawText(
            APP_NAME,
            iconRect.right + HEADER_ICON_GAP_DP * dp,
            iconRect.centerY() - (metrics.ascent + metrics.descent) / 2f,
            brand,
        )
        y += headerHeight + step

        // The city row is drawn by hand so the flag sits after the ellipsized text.
        canvas.save()
        canvas.translate(textLeft, y)
        city.draw(canvas)
        canvas.restore()
        flag?.let {
            canvas.drawText(
                it,
                textLeft + city.getLineWidth(0) + flagGap,
                y + city.getLineBaseline(0),
                flagPaint,
            )
        }
        y += city.height + step
        street?.let { drawLine(it) }
        drawLine(coordinates)
        drawLine(timestamp)
        note?.let { drawLine(it) }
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
