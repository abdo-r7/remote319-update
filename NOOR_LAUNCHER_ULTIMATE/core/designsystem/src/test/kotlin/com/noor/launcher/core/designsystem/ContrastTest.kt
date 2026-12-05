package com.noor.launcher.core.designsystem

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.designsystem.component.GlassLayers
import com.noor.launcher.core.designsystem.component.PAGE_DOT_IDLE_ALPHA
import com.noor.launcher.core.designsystem.component.ROW_ICON_CHIP_ALPHA
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorPalette
import com.noor.launcher.core.designsystem.theme.noorColorsFor
import com.noor.launcher.core.designsystem.theme.toMaterial
import com.noor.launcher.core.designsystem.wallpaper.SkyGeometry
import com.noor.launcher.core.designsystem.wallpaper.SkyPalette
import com.noor.launcher.core.designsystem.wallpaper.SkyPhase
import com.noor.launcher.core.designsystem.wallpaper.forPhotoWallpaper
import com.noor.launcher.core.model.IslamicAccent
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.2 contrast for every colour pair NOOR draws, in all four schemes (dark or light, gold or
 * cyan accent). Text needs 4.5:1 (SC 1.4.3, also for large text: NOOR asks the stricter level
 * everywhere); icons and control states need 3:1 (SC 1.4.11).
 *
 * Translucent layers are composited exactly as they are drawn: glass uses [GlassLayers], the home
 * sky uses [SkyPalette] and [SkyGeometry], sampled down the middle of the screen where the horizon
 * glow is brightest, from the top to 80% of the height (the last row of app labels). Stars are
 * points of light and are left out.
 *
 * The worst value of each pair is written to build/reports/contrast/contrast.md for the docs.
 */
class ContrastTest {

    private val schemes = listOf(
        Scheme("dark · gold", noorColorsFor(true, IslamicAccent.SACRED_GOLD)),
        Scheme("dark · cyan", noorColorsFor(true, IslamicAccent.NEON_CYAN)),
        Scheme("light · gold", noorColorsFor(false, IslamicAccent.SACRED_GOLD)),
        Scheme("light · cyan", noorColorsFor(false, IslamicAccent.NEON_CYAN)),
    )

    @Test
    fun `wcag maths matches published reference values`() {
        assertThat(contrast(Rgb.of(Color.Black), Rgb.of(Color.White))).isWithin(0.01).of(21.0)
        assertThat(contrast(Rgb.of(Color.White), Rgb.of(Color.White))).isWithin(0.001).of(1.0)
        // #767676 on white is the classic lightest grey that passes AA: 4.54:1.
        assertThat(contrast(Rgb.of(Color(0xFF767676)), Rgb.of(Color.White))).isWithin(0.01).of(4.54)
        // Alpha is composited before measuring: black at 50% (128/255) over white is #7F7F7F, 4.00:1.
        assertThat(contrast(Color.Black.copy(alpha = 0.5f).over(Rgb.of(Color.White)), Rgb.of(Color.White)))
            .isWithin(0.01).of(4.00)
    }

    @Test
    fun `every text colour reaches 4_5 to 1 on every surface it can sit on`() {
        val failures = mutableListOf<String>()
        for (scheme in schemes) {
            val c = scheme.colors
            val surfaces = textSurfaces(c)
            for ((token, color) in textTokens(c)) {
                for ((name, surface) in surfaces) {
                    check(scheme, token, color, name, surface, TEXT, failures)
                }
            }
            // Destructive text (uninstall, clear) is only used on screens and sheets.
            for ((name, surface) in flatSurfaces(c)) check(scheme, "danger", c.danger, name, surface, TEXT, failures)
        }
        assertWithMessage(failures.joinToString("\n", prefix = "Pairs below WCAG minimum:\n")).that(failures).isEmpty()
    }

    @Test
    fun `text on home cards stays readable over any photo wallpaper`() {
        // A photo can be any colour; cards over it get a solid body, so it no longer matters.
        val photos = linkedMapOf(
            "white photo" to Rgb.of(Color.White),
            "black photo" to Rgb.of(Color.Black),
            "grey photo" to Rgb(0.5, 0.5, 0.5),
            "gold photo" to Rgb.of(NoorPalette.SacredGold),
            "cyan photo" to Rgb.of(NoorPalette.NeonCyan),
        )
        val failures = mutableListOf<String>()
        for (scheme in schemes.filter { it.colors.isDark }) {
            val c = scheme.colors.forPhotoWallpaper()
            for ((token, color) in textTokens(c)) {
                for ((name, surface) in glassCards(c, photos)) check(scheme, token, color, name, surface, TEXT, failures)
            }
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `the night screen's amber reaches 4_5 to 1 on black`() {
        val failures = mutableListOf<String>()
        for (scheme in schemes) {
            val c = scheme.colors
            check(scheme, "nightText", c.nightText, "night", Rgb.of(c.night), TEXT, failures)
            check(scheme, "nightTextDim", c.nightTextDim, "night", Rgb.of(c.night), TEXT, failures)
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `labels on filled colours reach 4_5 to 1`() {
        val failures = mutableListOf<String>()
        for (scheme in schemes) {
            val c = scheme.colors
            check(scheme, "onAccent", c.onAccent, "accent", Rgb.of(c.accent), TEXT, failures)
            check(scheme, "onDanger", c.onDanger, "danger", Rgb.of(c.danger), TEXT, failures)
            // Material components read these pairs from the theme NOOR builds.
            val m = c.toMaterial()
            check(scheme, "M3 onPrimary", m.onPrimary, "primary", Rgb.of(m.primary), TEXT, failures)
            check(scheme, "M3 onSecondary", m.onSecondary, "secondary", Rgb.of(m.secondary), TEXT, failures)
            check(scheme, "M3 onTertiary", m.onTertiary, "tertiary", Rgb.of(m.tertiary), TEXT, failures)
            check(scheme, "M3 onError", m.onError, "error", Rgb.of(m.error), TEXT, failures)
            check(scheme, "M3 onBackground", m.onBackground, "background", Rgb.of(m.background), TEXT, failures)
            check(scheme, "M3 onSurface", m.onSurface, "surface", Rgb.of(m.surface), TEXT, failures)
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `icons and control states reach 3 to 1`() {
        val failures = mutableListOf<String>()
        for (scheme in schemes) {
            val c = scheme.colors
            for ((cardName, card) in glassCards(c, flatSurfaces(c))) {
                // Row icons sit on a 16% chip of their own colour.
                for ((token, tint) in listOf("accentGlow" to c.accentGlow, "islamic" to c.islamic, "danger" to c.danger)) {
                    check(scheme, "icon $token", tint, "chip on $cardName", tint.copy(alpha = ROW_ICON_CHIP_ALPHA).over(card), UI, failures)
                }
                // Danger icons (privacy rows) sit on plain glass rows.
                check(scheme, "icon danger", c.danger, cardName, card, UI, failures)
                // Switch: the thumb must stand out from its track in both states. Off, it is set apart
                // by its own colour (the dark theme) or by its rim (the light theme's pale track).
                val offTrack = c.switchTrackOff.over(card)
                val thumb = contrast(c.onAccent.over(offTrack), offTrack)
                val rim = contrast(c.switchThumbRim.over(offTrack), offTrack)
                if (maxOf(thumb, rim) < UI) {
                    failures += "${scheme.name}: switch thumb (off) on track on $cardName = ${fmt(thumb)}, rim ${fmt(rim)} (needs $UI)"
                }
            }
            check(scheme, "switch thumb (on)", c.onAccent, "accent track", Rgb.of(c.accent), UI, failures)
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `the prayer timeline's marks stand out on the prayer card`() {
        val failures = mutableListOf<String>()
        // The timeline is on the home's prayer card, and the home is always dark.
        for (scheme in schemes.filter { it.colors.isDark }) {
            val c = scheme.colors
            val behind = LinkedHashMap(flatSurfaces(c)).apply { putAll(skySamples()) }
            for ((cardName, card) in glassCards(c, behind).filterKeys { it.startsWith("Islamic") }) {
                check(scheme, "timeline (next)", c.islamic, cardName, card, UI, failures)
                check(scheme, "timeline (passed)", c.textSecondary, cardName, card, UI, failures)
                check(scheme, "timeline (to come)", c.textTertiary, cardName, card, UI, failures)
            }
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `page dots stand out from the sky and the skyline`() {
        val failures = mutableListOf<String>()
        // The home is always dark (it sits on NOOR's night-blue sky).
        for (scheme in schemes.filter { it.colors.isDark }) {
            val c = scheme.colors
            for (phase in SkyPhase.entries) {
                val palette = SkyPalette.of(phase)
                // The dots sit just above the dock: over the open sky or over the mosque skyline.
                for (y in steps(0.80, 0.95)) {
                    val sky = skyAt(palette, y)
                    val t = ((y - SkyGeometry.SKYLINE_TOP) / (1.0 - SkyGeometry.SKYLINE_TOP)).coerceIn(0.0, 1.0)
                    val silhouette = palette.silhouetteBottom.copy(
                        alpha = lerp(palette.silhouetteTop.alpha.toDouble(), palette.silhouetteBottom.alpha.toDouble(), t).toFloat(),
                    ).over(sky)
                    for ((name, behind) in listOf("sky $phase@$y" to sky, "skyline $phase@$y" to silhouette)) {
                        check(scheme, "page dot", c.textPrimary.copy(alpha = PAGE_DOT_IDLE_ALPHA), name, behind, UI, failures)
                        check(scheme, "page dot (current)", c.textPrimary, name, behind, UI, failures)
                    }
                }
            }
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    @Test
    fun `writes the contrast report`() {
        val rows = mutableListOf<String>()
        for (scheme in schemes) {
            val c = scheme.colors
            val surfaces = textSurfaces(c)
            for ((token, color) in textTokens(c) + ("danger" to c.danger)) {
                val pool = if (token == "danger") flatSurfaces(c) else surfaces
                val (name, ratio) = pool.map { (n, s) -> n to contrast(color.over(s), s) }.minBy { it.second }
                rows += "| ${scheme.name} | $token | ${fmt(ratio)} | $name |"
            }
            rows += "| ${scheme.name} | onAccent on accent | ${fmt(contrast(c.onAccent.over(Rgb.of(c.accent)), Rgb.of(c.accent)))} | — |"
        }
        val out = File("build/reports/contrast/contrast.md")
        out.parentFile?.mkdirs()
        out.writeText(
            "| Scheme | Text colour | Lowest ratio | Where |\n|---|---|---|---|\n" + rows.joinToString("\n") + "\n",
        )
        assertThat(out.exists()).isTrue()
    }

    // ---- surfaces -----------------------------------------------------------------------------

    private fun textTokens(c: NoorColors) = listOf(
        "textPrimary" to c.textPrimary,
        "textSecondary" to c.textSecondary,
        "textTertiary" to c.textTertiary,
        "islamic" to c.islamic,
        "accentGlow" to c.accentGlow,
    )

    private fun flatSurfaces(c: NoorColors) = linkedMapOf(
        "background" to Rgb.of(c.background),
        "backgroundTop" to Rgb.of(c.backgroundTop),
        "backgroundBottom" to Rgb.of(c.backgroundBottom),
        "sheet" to Rgb.of(c.sheet),
    )

    /** Everything text can be drawn on in this scheme. */
    private fun textSurfaces(c: NoorColors): Map<String, Rgb> {
        val flat = flatSurfaces(c)
        val out = LinkedHashMap<String, Rgb>(flat)
        for ((name, bg) in flat) {
            out["plain glass on $name"] = c.glass.over(bg)
            out["plain strong glass on $name"] = c.glassStrong.over(bg)
        }
        val behindCards = LinkedHashMap<String, Rgb>(flat)
        if (c.isDark) {
            val sky = skySamples()
            out.putAll(sky)
            behindCards.putAll(sky)
        }
        out.putAll(glassCards(c, behindCards))
        return out
    }

    /** A text card (normal glass, with and without the Islamic wash), at its top and bottom edge. */
    private fun glassCards(c: NoorColors, behind: Map<String, Rgb>): Map<String, Rgb> {
        val out = LinkedHashMap<String, Rgb>()
        for (islamicTint in listOf(false, true)) {
            val l = GlassLayers.of(c, strong = false, islamicTint = islamicTint)
            val kind = if (islamicTint) "Islamic glass" else "glass"
            for ((name, bg) in behind) {
                val body = l.body.over(bg)
                out["$kind top on $name"] = l.tintTop.overOrSelf(l.sheenTop.over(body))
                out["$kind bottom on $name"] = l.tintBottom.overOrSelf(l.sheenBottom.over(body))
            }
        }
        return out
    }

    /** The home sky down the middle of the screen, plus the halo just outside the moon. */
    private fun skySamples(): Map<String, Rgb> {
        val out = LinkedHashMap<String, Rgb>()
        for (phase in SkyPhase.entries) {
            val palette = SkyPalette.of(phase)
            for (y in steps(0.0, 0.80)) out["sky $phase@$y"] = skyAt(palette, y)
            if (palette.moonAlpha > 0f) {
                val halo = SkyGeometry.MOON_HALO_ALPHA * palette.moonAlpha * (1f - 1f / SkyGeometry.MOON_HALO_RADIUS)
                out["moon halo $phase"] = NoorPalette.PearlWhite.copy(alpha = halo).over(skyAt(palette, SkyGeometry.MOON_Y.toDouble()))
            }
        }
        return out
    }

    /**
     * The sky colour at height [y] (0 = top, 1 = bottom) on the centre line: the three-stop
     * gradient plus the radial horizon glow. The glow is blended premultiplied, which is brighter
     * than Android's unpremultiplied gradient, so the test errs towards the harder case.
     */
    private fun skyAt(p: SkyPalette, y: Double): Rgb {
        val base = if (y <= 0.5) Rgb.of(p.top).mix(Rgb.of(p.middle), y / 0.5) else Rgb.of(p.middle).mix(Rgb.of(p.bottom), (y - 0.5) / 0.5)
        val d = hypot(0.0, (y - SkyGeometry.GLOW_CENTER_Y) * ASPECT) / SkyGeometry.GLOW_RADIUS
        return if (d < 1.0) p.horizonGlow.copy(alpha = (p.horizonGlow.alpha * (1.0 - d)).toFloat()).over(base) else base
    }

    // ---- checking -----------------------------------------------------------------------------

    private fun check(scheme: Scheme, token: String, fg: Color, surface: String, bg: Rgb, minimum: Double, failures: MutableList<String>) {
        val ratio = contrast(fg.over(bg), bg)
        if (ratio < minimum) failures += "${scheme.name}: $token on $surface = ${fmt(ratio)} (needs $minimum)"
    }

    private data class Scheme(val name: String, val colors: NoorColors)

    private data class Rgb(val r: Double, val g: Double, val b: Double) {
        fun mix(o: Rgb, t: Double) = Rgb(lerp(r, o.r, t), lerp(g, o.g, t), lerp(b, o.b, t))

        companion object {
            fun of(c: Color): Rgb {
                require(c.alpha == 1f) { "Expected an opaque colour, got $c" }
                return Rgb(c.red.toDouble(), c.green.toDouble(), c.blue.toDouble())
            }
        }
    }

    /** Source-over in sRGB, as Compose and Skia draw it. */
    private fun Color.over(bg: Rgb): Rgb {
        val a = alpha.toDouble()
        return Rgb(red * a + bg.r * (1 - a), green * a + bg.g * (1 - a), blue * a + bg.b * (1 - a))
    }

    private fun Color?.overOrSelf(bg: Rgb) = this?.over(bg) ?: bg

    private companion object {
        const val TEXT = 4.5
        const val UI = 3.0

        /** HOT 60 Pro window in dp: 408 × 907. */
        const val ASPECT = 907.0 / 408.0

        fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

        fun steps(from: Double, to: Double): List<Double> =
            (0..((to - from) * 100).toInt()).map { (from * 100 + it) / 100.0 }

        /** WCAG 2.2 relative luminance (sRGB). */
        fun luminance(c: Rgb): Double {
            fun ch(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            return 0.2126 * ch(c.r) + 0.7152 * ch(c.g) + 0.0722 * ch(c.b)
        }

        fun contrast(a: Rgb, b: Rgb): Double {
            val la = luminance(a)
            val lb = luminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }

        fun fmt(v: Double) = String.format(Locale.ROOT, "%.2f", v)
    }
}
