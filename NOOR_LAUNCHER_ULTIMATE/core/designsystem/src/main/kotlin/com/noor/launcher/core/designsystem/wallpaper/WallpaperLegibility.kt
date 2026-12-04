package com.noor.launcher.core.designsystem.wallpaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorPalette

/**
 * True while the home shows the user's own wallpaper instead of NOOR's sky.
 *
 * NOOR's sky has known colours, so its contrast is measured (ContrastTest). A photo can be any
 * colour, so contrast there cannot be promised. NOOR does the two cheap things that help most:
 * [SystemWallpaperScrim] and a soft shadow under text drawn straight on the photo
 * ([onWallpaper]). Both cost nothing on NOOR's own sky, where they are off.
 */
val LocalOnPhotoWallpaper = staticCompositionLocalOf { false }

/**
 * The home colours over the user's photo. Glass gets a solid body, so text on cards keeps its
 * measured contrast whatever the photo is (ContrastTest checks it over white and black). On
 * NOOR's sky the frosted body stays translucent.
 */
fun NoorColors.forPhotoWallpaper(): NoorColors = copy(glassBody = NoorPalette.NavyRaised)

/** Secondary text straight on the wallpaper: white on a photo, where grey-blue would sink in. */
@Composable
@ReadOnlyComposable
fun NoorColors.secondaryOnWallpaper(): Color = if (LocalOnPhotoWallpaper.current) textPrimary else textSecondary

/**
 * A scrim over the user's wallpaper: darker behind the clock and date at the top and the dock at
 * the bottom, light in the middle so the photo still shows.
 */
@Composable
fun SystemWallpaperScrim(modifier: Modifier = Modifier) {
    val scrim = NoorPalette.NavyDeep
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.56f),
                    0.32f to scrim.copy(alpha = 0.42f),
                    0.50f to scrim.copy(alpha = 0.16f),
                    0.70f to scrim.copy(alpha = 0.16f),
                    1f to scrim.copy(alpha = 0.56f),
                ),
            ),
    )
}

/** This style with a soft dark shadow when the text sits straight on the user's wallpaper. */
@Composable
@ReadOnlyComposable
fun TextStyle.onWallpaper(): TextStyle {
    if (!LocalOnPhotoWallpaper.current) return this
    val density = LocalDensity.current
    return copy(
        shadow = Shadow(
            color = NoorPalette.NavyDeep.copy(alpha = 0.7f),
            offset = Offset(0f, with(density) { 1.dp.toPx() }),
            blurRadius = with(density) { 4.dp.toPx() },
        ),
    )
}
