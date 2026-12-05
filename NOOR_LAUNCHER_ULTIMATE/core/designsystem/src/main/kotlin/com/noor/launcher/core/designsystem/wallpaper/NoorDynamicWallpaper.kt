package com.noor.launcher.core.designsystem.wallpaper

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.launcher.core.designsystem.theme.NoorPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * NOOR's own wallpaper: a sky that follows the prayer day, the moon in its real phase
 * (decorative, from `MoonPhase`) and a mosque skyline with warm window light at night.
 *
 * Static layers are cached with drawWithCache and only rebuilt when the size or phase changes.
 * With [animated] the stars twinkle at ~12 fps (not the display's 144 Hz) and only while the
 * launcher is resumed; callers pass `animated = false` in Battery Saver or with reduced motion.
 */
@Composable
fun NoorDynamicWallpaper(
    phase: SkyPhase,
    moonIllumination: Float,
    moonWaxing: Boolean,
    animated: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = remember(phase) { SkyPalette.of(phase) }
    val stars = remember { StarField.generate(seed = 1447, count = 80) }
    Box(
        modifier
            .fillMaxSize()
            .drawWithCache {
                val sky = Brush.verticalGradient(listOf(palette.top, palette.middle, palette.bottom))
                val glow = Brush.radialGradient(
                    colors = listOf(palette.horizonGlow, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * SkyGeometry.GLOW_CENTER_Y),
                    radius = size.width * SkyGeometry.GLOW_RADIUS,
                )
                val skyline = MosqueSkyline.path(size)
                val rim = MosqueSkyline.rimPath(size)
                val windows = MosqueSkyline.windows(size)
                val moonCenter = Offset(size.width * SkyGeometry.MOON_X, size.height * SkyGeometry.MOON_Y)
                val moonRadius = size.minDimension * SkyGeometry.MOON_RADIUS
                val moonLit = MoonShape.litPath(moonCenter, moonRadius, moonIllumination, moonWaxing)
                val moonGlow = Brush.radialGradient(
                    listOf(NoorPalette.PearlWhite.copy(alpha = SkyGeometry.MOON_HALO_ALPHA * palette.moonAlpha), Color.Transparent),
                    center = moonCenter,
                    radius = moonRadius * SkyGeometry.MOON_HALO_RADIUS,
                )
                val skylineFill = Brush.verticalGradient(
                    listOf(palette.silhouetteTop, palette.silhouetteBottom),
                    startY = size.height * SkyGeometry.SKYLINE_TOP,
                    endY = size.height,
                )
                val rimBrush = Brush.verticalGradient(
                    listOf(palette.rim, palette.rim.copy(alpha = 0f)),
                    startY = size.height * 0.70f,
                    endY = size.height * 0.92f,
                )
                onDrawBehind {
                    drawRect(sky)
                    drawRect(glow)
                    if (palette.moonAlpha > 0f) {
                        drawCircle(moonGlow, moonRadius * SkyGeometry.MOON_HALO_RADIUS, moonCenter)
                        drawCircle(NoorPalette.PearlWhite.copy(alpha = 0.06f * palette.moonAlpha), moonRadius, moonCenter)
                        drawPath(moonLit, NoorPalette.PearlWhite.copy(alpha = 0.92f * palette.moonAlpha))
                    }
                    drawPath(skyline, skylineFill)
                    drawPath(rim, rimBrush, style = Stroke(width = size.minDimension * 0.0028f))
                    windows.forEach { w -> drawPath(w, palette.windowLight) }
                }
            },
    ) {
        if (palette.starAlpha > 0f) {
            val twinkle by produceTwinkle(animated)
            // Its own layer: each twinkle redraws the stars alone, not the sky, the moon, the
            // skyline or the home drawn over them. The time is read while drawing, so no recomposition.
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { drawStars(stars, palette.starAlpha, twinkle) }
        }
    }
}

@Composable
private fun produceTwinkle(animated: Boolean) = run {
    val owner = LocalLifecycleOwner.current
    produceState(0f, animated, owner) {
        if (!animated) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var t = 0f
            while (true) {
                delay(83)
                t += 0.083f
                value = t
            }
        }
    }
}

private fun DrawScope.drawStars(stars: List<Star>, alpha: Float, time: Float) {
    val limitY = size.height * 0.62f
    for (s in stars) {
        val y = s.y * limitY
        val flicker = if (time == 0f) 1f else (0.65f + 0.35f * sin(time * s.speed + s.phase).toFloat())
        drawCircle(
            color = NoorPalette.PearlWhite.copy(alpha = (s.brightness * alpha * flicker).coerceIn(0f, 1f)),
            radius = s.radius * size.minDimension * 0.0032f,
            center = Offset(s.x * size.width, y),
        )
    }
}

/** The sky's layout, for screens that place content over [NoorDynamicWallpaper]. */
object NoorSky {
    /**
     * How far down a sky of [width] × [height] its moon reaches (its glow aside). Content that
     * starts below this never covers the moon, wherever the sky is shown.
     */
    fun moonBottom(width: Dp, height: Dp): Dp = height * SkyGeometry.MOON_Y + minOf(width, height) * SkyGeometry.MOON_RADIUS
}

internal data class Star(val x: Float, val y: Float, val radius: Float, val brightness: Float, val speed: Float, val phase: Float)

internal object StarField {
    fun generate(seed: Int, count: Int): List<Star> {
        val r = Random(seed)
        return List(count) {
            Star(
                x = r.nextFloat(),
                y = r.nextFloat() * r.nextFloat().coerceAtLeast(0.35f),
                radius = 0.5f + r.nextFloat() * 0.9f,
                brightness = 0.25f + r.nextFloat() * 0.6f,
                speed = 0.6f + r.nextFloat() * 1.6f,
                phase = r.nextFloat() * 2f * PI.toFloat(),
            )
        }
    }
}

/**
 * Where the sky's light sits, as fractions of the screen (x of width, y of height, radii of width
 * or of the shorter side). Shared with ContrastTest, which samples the sky at these places.
 */
internal object SkyGeometry {
    /** The vertical gradient runs top → middle (at half height) → bottom. */
    const val GLOW_CENTER_Y = 0.86f
    const val GLOW_RADIUS = 0.95f
    const val MOON_X = 0.80f
    const val MOON_Y = 0.115f
    const val MOON_RADIUS = 0.045f
    const val MOON_HALO_RADIUS = 4.5f
    const val MOON_HALO_ALPHA = 0.16f
    const val SKYLINE_TOP = 0.68f
}

/** Colours per phase: only the NOOR palette's hues (navy, blue, cyan, gold, pearl). */
internal data class SkyPalette(
    val top: Color,
    val middle: Color,
    val bottom: Color,
    val horizonGlow: Color,
    val silhouetteTop: Color,
    val silhouetteBottom: Color,
    val rim: Color,
    val windowLight: Color,
    val starAlpha: Float,
    val moonAlpha: Float,
) {
    companion object {
        private val Silhouette = Color(0xFF030A15)
        fun of(phase: SkyPhase): SkyPalette = when (phase) {
            SkyPhase.NIGHT -> SkyPalette(
                Color(0xFF0A1A33), NoorPalette.MidnightNavy, NoorPalette.NavyDeep,
                NoorPalette.ElectricBlue.copy(alpha = 0.10f), Silhouette.copy(alpha = 0.92f), Silhouette,
                NoorPalette.SacredGold.copy(alpha = 0.42f), NoorPalette.SacredGold.copy(alpha = 0.55f), 1f, 1f,
            )
            SkyPhase.DAWN -> SkyPalette(
                Color(0xFF0B2347), Color(0xFF0E2B55), NoorPalette.MidnightNavy,
                NoorPalette.NeonCyan.copy(alpha = 0.20f), Silhouette.copy(alpha = 0.88f), Silhouette,
                NoorPalette.NeonCyan.copy(alpha = 0.38f), NoorPalette.SacredGold.copy(alpha = 0.30f), 0.35f, 0.7f,
            )
            SkyPhase.DAY -> SkyPalette(
                Color(0xFF10325F), Color(0xFF0C2447), NoorPalette.MidnightNavy,
                NoorPalette.NeonCyan.copy(alpha = 0.14f), Silhouette.copy(alpha = 0.80f), Silhouette,
                NoorPalette.PearlWhite.copy(alpha = 0.30f), NoorPalette.SacredGold.copy(alpha = 0.10f), 0f, 0f,
            )
            SkyPhase.GOLDEN -> SkyPalette(
                Color(0xFF0C2140), Color(0xFF0A1B36), NoorPalette.MidnightNavy,
                NoorPalette.SacredGold.copy(alpha = 0.22f), Silhouette.copy(alpha = 0.86f), Silhouette,
                NoorPalette.SacredGold.copy(alpha = 0.50f), NoorPalette.SacredGold.copy(alpha = 0.18f), 0f, 0.35f,
            )
            SkyPhase.DUSK -> SkyPalette(
                Color(0xFF0A1B36), Color(0xFF081831), NoorPalette.NavyDeep,
                NoorPalette.ElectricBlue.copy(alpha = 0.18f), Silhouette.copy(alpha = 0.90f), Silhouette,
                NoorPalette.SacredGold.copy(alpha = 0.40f), NoorPalette.SacredGold.copy(alpha = 0.45f), 0.6f, 0.9f,
            )
        }
    }
}

/**
 * Lit part of the moon as seen from the northern hemisphere (waxing lit on the right). The
 * terminator is the projected half-ellipse with horizontal semi-axis |1 − 2k|·r, where k is the
 * illuminated fraction, so the area of the path equals k of the disc for every phase.
 */
internal object MoonShape {
    fun litPath(center: Offset, r: Float, illumination: Float, waxing: Boolean): Path {
        val k = illumination.coerceIn(0f, 1f)
        if (k <= 0.005f) return Path()
        if (k >= 0.995f) return Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
        val limb = androidx.compose.ui.geometry.Rect(center, r)
        val a = terminatorSemiAxis(k) * r
        val terminator = androidx.compose.ui.geometry.Rect(center.x - a, center.y - r, center.x + a, center.y + r)
        val crescent = k < 0.5f
        return Path().apply {
            moveTo(center.x, center.y - r)
            if (waxing) {
                arcTo(limb, -90f, 180f, false) // right limb, top → bottom
                arcTo(terminator, 90f, if (crescent) -180f else 180f, false) // back to the top
            } else {
                arcTo(limb, -90f, -180f, false) // left limb, top → bottom
                arcTo(terminator, 90f, if (crescent) 180f else -180f, false)
            }
            close()
        }
    }

    /** Horizontal semi-axis of the terminator ellipse, in radii. */
    internal fun terminatorSemiAxis(k: Float): Float = abs(1f - 2f * k.coerceIn(0f, 1f))

    /** Illuminated fraction of the disc for a terminator semi-axis [a] (inverse check, tests). */
    internal fun litFraction(a: Float, crescent: Boolean): Float = if (crescent) (1f - a) / 2f else (1f + a) / 2f
}

/** Mosque skyline in a 1000 x 300 virtual box anchored to the bottom of the screen. */
internal object MosqueSkyline {
    private const val VW = 1000f
    private const val VH = 300f
    private const val HEIGHT_FRACTION = 0.30f

    private class Scaler(size: Size) {
        val sx = size.width / VW
        val h = size.height * HEIGHT_FRACTION
        val sy = h / VH
        val top = size.height - h
        fun x(v: Float) = v * sx
        fun y(v: Float) = top + v * sy
    }

    fun path(size: Size): Path {
        val s = Scaler(size)
        return Path().apply {
            moveTo(s.x(0f), s.y(VH))
            // Left low arcade
            lineTo(s.x(0f), s.y(250f)); lineTo(s.x(140f), s.y(250f))
            // Left minaret
            lineTo(s.x(140f), s.y(255f)); lineTo(s.x(188f), s.y(255f)); lineTo(s.x(188f), s.y(150f))
            lineTo(s.x(182f), s.y(150f)); lineTo(s.x(182f), s.y(140f)); lineTo(s.x(190f), s.y(140f))
            lineTo(s.x(190f), s.y(95f)); lineTo(s.x(200f), s.y(48f)); lineTo(s.x(210f), s.y(95f))
            lineTo(s.x(210f), s.y(140f)); lineTo(s.x(218f), s.y(140f)); lineTo(s.x(218f), s.y(150f))
            lineTo(s.x(212f), s.y(150f)); lineTo(s.x(212f), s.y(240f))
            // Left small dome
            lineTo(s.x(262f), s.y(240f))
            cubicTo(s.x(262f), s.y(205f), s.x(285f), s.y(188f), s.x(300f), s.y(178f))
            cubicTo(s.x(315f), s.y(188f), s.x(338f), s.y(205f), s.x(338f), s.y(240f))
            // Main drum and dome
            lineTo(s.x(395f), s.y(240f)); lineTo(s.x(395f), s.y(200f)); lineTo(s.x(405f), s.y(200f))
            cubicTo(s.x(398f), s.y(140f), s.x(452f), s.y(96f), s.x(500f), s.y(72f))
            cubicTo(s.x(548f), s.y(96f), s.x(602f), s.y(140f), s.x(595f), s.y(200f))
            lineTo(s.x(605f), s.y(200f)); lineTo(s.x(605f), s.y(240f))
            // Right small dome
            lineTo(s.x(662f), s.y(240f))
            cubicTo(s.x(662f), s.y(205f), s.x(685f), s.y(188f), s.x(700f), s.y(178f))
            cubicTo(s.x(715f), s.y(188f), s.x(738f), s.y(205f), s.x(738f), s.y(240f))
            // Right minaret
            lineTo(s.x(788f), s.y(240f)); lineTo(s.x(788f), s.y(150f)); lineTo(s.x(782f), s.y(150f))
            lineTo(s.x(782f), s.y(140f)); lineTo(s.x(790f), s.y(140f)); lineTo(s.x(790f), s.y(95f))
            lineTo(s.x(800f), s.y(48f)); lineTo(s.x(810f), s.y(95f)); lineTo(s.x(810f), s.y(140f))
            lineTo(s.x(818f), s.y(140f)); lineTo(s.x(818f), s.y(150f)); lineTo(s.x(812f), s.y(150f))
            lineTo(s.x(812f), s.y(255f)); lineTo(s.x(860f), s.y(255f)); lineTo(s.x(860f), s.y(250f))
            // Right low arcade
            lineTo(s.x(1000f), s.y(250f)); lineTo(s.x(1000f), s.y(VH))
            close()
            // Finial of the main dome
            addRect(androidx.compose.ui.geometry.Rect(s.x(497.5f), s.y(46f), s.x(502.5f), s.y(74f)))
        }
    }

    /** Light-catching outline of the domes and minaret tips. */
    fun rimPath(size: Size): Path {
        val s = Scaler(size)
        return Path().apply {
            moveTo(s.x(405f), s.y(200f))
            cubicTo(s.x(398f), s.y(140f), s.x(452f), s.y(96f), s.x(500f), s.y(72f))
            cubicTo(s.x(548f), s.y(96f), s.x(602f), s.y(140f), s.x(595f), s.y(200f))
            moveTo(s.x(262f), s.y(240f))
            cubicTo(s.x(262f), s.y(205f), s.x(285f), s.y(188f), s.x(300f), s.y(178f))
            cubicTo(s.x(315f), s.y(188f), s.x(338f), s.y(205f), s.x(338f), s.y(240f))
            moveTo(s.x(662f), s.y(240f))
            cubicTo(s.x(662f), s.y(205f), s.x(685f), s.y(188f), s.x(700f), s.y(178f))
            cubicTo(s.x(715f), s.y(188f), s.x(738f), s.y(205f), s.x(738f), s.y(240f))
            moveTo(s.x(190f), s.y(95f)); lineTo(s.x(200f), s.y(48f)); lineTo(s.x(210f), s.y(95f))
            moveTo(s.x(790f), s.y(95f)); lineTo(s.x(800f), s.y(48f)); lineTo(s.x(810f), s.y(95f))
        }
    }

    /** Small arched windows on the drum and arcades. */
    fun windows(size: Size): List<Path> {
        val s = Scaler(size)
        fun arch(cx: Float, top: Float, bottom: Float, half: Float) = Path().apply {
            moveTo(s.x(cx - half), s.y(bottom))
            lineTo(s.x(cx - half), s.y(top + half))
            cubicTo(s.x(cx - half), s.y(top), s.x(cx + half), s.y(top), s.x(cx + half), s.y(top + half))
            lineTo(s.x(cx + half), s.y(bottom))
            close()
        }
        val drum = listOf(430f, 465f, 500f, 535f, 570f).map { arch(it, 212f, 236f, 8f) }
        val arcades = listOf(30f, 70f, 110f, 890f, 930f, 970f).map { arch(it, 262f, 288f, 9f) }
        return drum + arcades
    }
}
