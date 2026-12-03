package com.rkdevstudios.geoproof.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val GeoProofColorScheme = darkColorScheme(
    primary = SignalAmber,
    onPrimary = ObsidianCarbon,
    primaryContainer = SignalAmber,
    onPrimaryContainer = ObsidianCarbon,
    secondary = EmeraldLock,
    onSecondary = ObsidianCarbon,
    background = ObsidianCarbon,
    onBackground = PureFrost,
    surface = ObsidianCarbon,
    onSurface = PureFrost,
    surfaceVariant = GraphiteHairline,
    onSurfaceVariant = MutedSteel,
    outline = GraphiteHairline,
    outlineVariant = GraphiteHairline,
    error = WarningCoral,
    onError = ObsidianCarbon
)

/**
 * GeoProof is a field instrument: it is dark only, and it does not follow the system accent.
 * [MaterialTheme.localColorScheme] is intentionally not overridable at runtime.
 */
@Composable
fun GeoProofTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GeoProofColorScheme,
        typography = GeoProofTypography,
        content = content
    )
}
