package com.rkdevstudios.geoproof.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.ui.theme.StampPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The stamp layouts GeoProof can engrave; [label] is what the camera pill shows. */
enum class StampTemplate(
    val label: String,
    val panel: Boolean,
    val stripe: Boolean,
) {
    Tactical("STAMP  TACTICAL", panel = true, stripe = true),
    FieldNote("STAMP  FIELD NOTE", panel = true, stripe = false),
    Minimal("STAMP  MINIMAL", panel = false, stripe = false);

    fun next(): StampTemplate = entries[(ordinal + 1) % entries.size]
}

/**
 * Burns the stamp into the full-resolution capture. Every size is a fraction of the photo
 * height, so one layout looks the same on a 1080p frame and on a 50 MP frame.
 */
object StampCompositor {

    /** Returns [photo] with the stamp burnt in; the input is not modified. */
    fun stamp(photo: Bitmap, data: StampData, template: StampTemplate): Bitmap {
        val target = if (photo.isMutable && photo.config == Bitmap.Config.ARGB_8888) {
            photo
        } else {
            photo.copy(Bitmap.Config.ARGB_8888, true) ?: return photo
        }
        draw(Canvas(target), target.width, target.height, data, template)
        return target
    }

    private fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        data: StampData,
        template: StampTemplate,
    ) {
        val baseUnit = height * UNIT_OF_HEIGHT
        val baseRows = rowsFor(data, template, baseUnit)
        if (baseRows.isEmpty()) return

        // Rows scale linearly with the unit, so one measurement fixes the fit on any frame.
        val scale = minOf(
            1f,
            width / fullWidth(baseRows, baseUnit, template),
            height * MAX_HEIGHT_RATIO / fullHeight(baseRows, baseUnit),
        )
        val unit = baseUnit * scale
        val rows = if (scale < 1f) rowsFor(data, template, unit) else baseRows

        val gap = unit * ROW_GAP
        val pad = unit * PANEL_PAD
        val stripe = if (template.stripe) unit * STRIPE_WIDTH else 0f
        val stripeGap = if (template.stripe) unit * STRIPE_GAP else 0f

        val panelWidth = rows.maxOf { it.width } + stripe + stripeGap + pad * 2
        val panelHeight = rows.sumOf { it.lineHeight.toDouble() }.toFloat() +
            gap * (rows.size - 1) + pad * 2

        val margin = unit * MARGIN
        val panel = RectF(
            margin,
            height - margin - panelHeight,
            margin + panelWidth,
            height - margin,
        )

        if (template.panel) {
            canvas.drawRoundRect(panel, unit * CORNER, unit * CORNER, panelPaint)
        }

        if (template.stripe) {
            val inset = pad * 0.5f
            canvas.drawRoundRect(
                RectF(
                    panel.left + inset,
                    panel.top + inset,
                    panel.left + inset + stripe,
                    panel.bottom - inset,
                ),
                stripe / 2f,
                stripe / 2f,
                stripePaint,
            )
        }

        val textLeft = panel.left + pad + stripe + stripeGap
        var cursor = panel.top + pad
        rows.forEachIndexed { index, row ->
            if (index > 0) cursor += gap
            canvas.drawText(row.text, textLeft, cursor + row.size * BASELINE_OF_SIZE, row.paint)
            cursor += row.lineHeight
        }
    }

    private fun rowsFor(data: StampData, template: StampTemplate, unit: Float): List<Row> {
        if (unit <= 0f) return emptyList()

        val address = data.address
        val primary = address?.primary?.takeIf { it.isNotBlank() }
            ?: if (data.hasFix) data.coordinateLine else "NO GPS FIX"
        val secondary = address?.secondary?.takeIf { it.isNotBlank() }

        return when (template) {
            StampTemplate.Tactical -> buildList {
                add(row("GEOPROOF", unit * 0.62f, StampPalette.SIGNAL_AMBER, mono = true, bold = true))
                add(row(primary, unit, StampPalette.PURE_FROST, mono = false, bold = true))
                secondary?.let {
                    add(row(it, unit * 0.76f, StampPalette.MUTED_STEEL, mono = false, bold = false))
                }
                if (address != null) {
                    add(row(data.coordinateLine, unit * 0.72f, StampPalette.MUTED_STEEL, mono = true, bold = false))
                }
                metaLine(data)?.let {
                    add(row(it, unit * 0.66f, StampPalette.MUTED_STEEL, mono = true, bold = false))
                }
                add(row(stampTimestamp(data.capturedAtMillis), unit * 0.66f, StampPalette.SIGNAL_AMBER, mono = true, bold = true))
            }

            StampTemplate.FieldNote -> buildList {
                add(row("GEOPROOF  ·  FIELD NOTE", unit * 0.56f, StampPalette.SIGNAL_AMBER, mono = true, bold = true))
                add(row(timeOfDay(data.capturedAtMillis), unit * 1.5f, StampPalette.PURE_FROST, mono = true, bold = true))
                add(row(dayOf(data.capturedAtMillis), unit * 0.68f, StampPalette.MUTED_STEEL, mono = true, bold = false))
                add(row(primary, unit * 0.92f, StampPalette.PURE_FROST, mono = false, bold = true))
                fieldMetaLine(data)?.let {
                    add(row(it, unit * 0.64f, StampPalette.MUTED_STEEL, mono = true, bold = false))
                }
            }

            StampTemplate.Minimal -> buildList {
                add(row(primary, unit * 0.95f, StampPalette.PURE_FROST, mono = false, bold = true))
                if (address != null) {
                    add(row(data.coordinateLine, unit * 0.72f, StampPalette.MUTED_STEEL, mono = true, bold = false))
                }
            }
        }
    }

    private fun fullWidth(rows: List<Row>, unit: Float, template: StampTemplate): Float {
        val chrome = if (template.stripe) STRIPE_WIDTH + STRIPE_GAP else 0f
        return rows.maxOf { it.width } + unit * (PANEL_PAD * 2 + chrome + MARGIN * 2)
    }

    private fun fullHeight(rows: List<Row>, unit: Float): Float =
        rows.sumOf { it.lineHeight.toDouble() }.toFloat() +
            unit * (ROW_GAP * (rows.size - 1) + PANEL_PAD * 2 + MARGIN * 2)

    /** `ALT 214 m · 247° WSW · ±5 m`, only the parts the fix actually has. */
    private fun metaLine(data: StampData): String? = listOfNotNull(
        data.altitudeMeters?.let { "ALT ${data.altitudeLine}" },
        data.headingDegrees?.let { data.headingLine },
        data.accuracyMeters?.let { data.accuracyLine },
    ).takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)

    private fun fieldMetaLine(data: StampData): String? = listOfNotNull(
        data.altitudeMeters?.let { "ALT ${data.altitudeLine}" },
        data.headingDegrees?.let { data.headingLine },
    ).takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)

    private fun stampTimestamp(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy  HH:mm:ss", Locale.US).format(Date(millis))
            .uppercase(Locale.US)

    private fun timeOfDay(millis: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))

    private fun dayOf(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(millis)).uppercase(Locale.US)

    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (StampPalette.OBSIDIAN_CARBON and 0x00FFFFFF) or (PANEL_ALPHA shl 24)
    }

    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StampPalette.SIGNAL_AMBER
    }
}

/** One stamped line: its paint, measured width and the height it reserves in the panel. */
private class Row(
    val text: String,
    val size: Float,
    val paint: Paint,
) {
    val width: Float = paint.measureText(text)
    val lineHeight: Float = size * LINE_HEIGHT
}

private fun row(text: String, size: Float, argb: Int, mono: Boolean, bold: Boolean): Row {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = argb
        typeface = when {
            mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            mono -> Typeface.MONOSPACE
            bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else -> Typeface.SANS_SERIF
        }
        // A soft dark halo keeps the type readable over bright skies and white walls.
        setShadowLayer(size * 0.14f, 0f, size * 0.02f, STAMP_SHADOW)
    }
    return Row(text, size, paint)
}

private const val UNIT_OF_HEIGHT = 0.020f
private const val ROW_GAP = 0.34f
private const val PANEL_PAD = 0.80f
private const val STRIPE_WIDTH = 0.20f
private const val STRIPE_GAP = 0.65f
private const val CORNER = 0.42f
private const val MARGIN = 1.60f
private const val LINE_HEIGHT = 1.18f
private const val BASELINE_OF_SIZE = 0.96f
private const val MAX_HEIGHT_RATIO = 0.45f
private const val PANEL_ALPHA = 0xB4
private const val SEPARATOR = "   ·   "

private val STAMP_SHADOW: Int = Color.argb(160, 0, 0, 0)
