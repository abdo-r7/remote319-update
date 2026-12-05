package com.noor.launcher.core.designsystem.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import com.noor.launcher.core.designsystem.component.NoorHighlightIndication
import com.noor.launcher.core.model.IslamicAccent

/**
 * Root of every NOOR screen. All visual decisions flow from here: colours, type, shapes, motion.
 */
@Composable
fun NoorTheme(
    darkTheme: Boolean = true,
    islamicAccent: IslamicAccent = IslamicAccent.SACRED_GOLD,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = remember(darkTheme, islamicAccent) { noorColorsFor(darkTheme, islamicAccent) }
    val typography = remember { NoorTypography() }
    val motion = remember(reduceMotion) { NoorMotion(reduced = reduceMotion) }
    MaterialTheme(
        colorScheme = remember(colors) { colors.toMaterial() },
        typography = remember(typography) { typography.toMaterial() },
        shapes = NoorShapes.material,
    ) {
        CompositionLocalProvider(
            LocalNoorColors provides colors,
            LocalNoorTypography provides typography,
            LocalNoorMotion provides motion,
            // Touch feedback as on iOS: a soft highlight, not a ripple.
            LocalIndication provides remember(colors, motion) { NoorHighlightIndication(colors.pressHighlight, motion) },
            content = content,
        )
    }
}

/** The four NOOR colour schemes: dark or light, with the gold or the cyan Islamic accent. */
fun noorColorsFor(darkTheme: Boolean, islamicAccent: IslamicAccent): NoorColors = when {
    darkTheme && islamicAccent == IslamicAccent.NEON_CYAN ->
        noorDarkColors(islamic = NoorPalette.NeonCyan, islamicDeep = NoorPalette.ElectricBlue)
    darkTheme -> noorDarkColors()
    islamicAccent == IslamicAccent.NEON_CYAN ->
        noorLightColors(islamic = NoorPalette.ElectricBlueDeep, islamicDeep = NoorPalette.ElectricBlueDeep)
    else -> noorLightColors()
}

/** Short accessors: `Noor.colors.textPrimary`, `Noor.type.title`, `Noor.motion.standard()`. */
object Noor {
    val colors: NoorColors
        @Composable @ReadOnlyComposable get() = LocalNoorColors.current
    val type: NoorTypography
        @Composable @ReadOnlyComposable get() = LocalNoorTypography.current
    val motion: NoorMotion
        @Composable @ReadOnlyComposable get() = LocalNoorMotion.current
}

internal fun NoorColors.toMaterial(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = glassStrong,
        onPrimaryContainer = textPrimary,
        secondary = accentGlow,
        onSecondary = background,
        tertiary = islamic,
        onTertiary = background,
        background = background,
        onBackground = textPrimary,
        surface = sheet,
        onSurface = textPrimary,
        surfaceVariant = glass,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = background,
        surfaceContainerLow = sheet,
        surfaceContainer = sheet,
        surfaceContainerHigh = sheet,
        surfaceContainerHighest = sheet,
        outline = glassBorderTop,
        outlineVariant = divider,
        error = danger,
        onError = onDanger,
        scrim = scrim,
    )
}
