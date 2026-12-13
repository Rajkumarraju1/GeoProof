package com.rkdevstudios.geoproof.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The palette as raw ARGB, one source for both renderers: the stamp compositor draws with
 * android.graphics and must use exactly the same colours as the Compose theme below.
 */
object StampPalette {
    val OBSIDIAN_CARBON = 0xFF0E1013.toInt()
    val OBSIDIAN_RAISED = 0xFF15181D.toInt()
    val SLATE_GLASS = 0xD9161A20.toInt()
    val GRAPHITE_HAIRLINE = 0xFF2A303C.toInt()
    val SIGNAL_AMBER = 0xFFFFB300.toInt()
    val EMERALD_LOCK = 0xFF10B981.toInt()
    val WARNING_CORAL = 0xFFF59E0B.toInt()
    val PURE_FROST = 0xFFF8FAFC.toInt()
    val MUTED_STEEL = 0xFF94A3B8.toInt()

    /** Colour for a GPS accuracy reading: emerald under 10 m, amber under 50 m, coral beyond. */
    fun accuracyArgb(accuracyMeters: Float?): Int = when {
        accuracyMeters == null -> MUTED_STEEL
        accuracyMeters <= 10f -> EMERALD_LOCK
        accuracyMeters <= 50f -> SIGNAL_AMBER
        else -> WARNING_CORAL
    }
}

/** Obsidian Carbon — the base canvas. */
val ObsidianCarbon = Color(StampPalette.OBSIDIAN_CARBON)

/** Slightly lifted obsidian for raised surfaces. */
val ObsidianRaised = Color(StampPalette.OBSIDIAN_RAISED)

/** Slate Glass — frosted overlay panels (85% alpha). */
val SlateGlass = Color(StampPalette.SLATE_GLASS)

/** Graphite Hairline — borders and dividers. */
val GraphiteHairline = Color(StampPalette.GRAPHITE_HAIRLINE)

/** Signal Amber — the primary accent. */
val SignalAmber = Color(StampPalette.SIGNAL_AMBER)

/** Emerald Lock — verified / fixed state. */
val EmeraldLock = Color(StampPalette.EMERALD_LOCK)

/** Warning Coral — stale GPS, denied permissions. */
val WarningCoral = Color(StampPalette.WARNING_CORAL)

/** Pure Frost — primary text. */
val PureFrost = Color(StampPalette.PURE_FROST)

/** Muted Steel — secondary text and labels. */
val MutedSteel = Color(StampPalette.MUTED_STEEL)
