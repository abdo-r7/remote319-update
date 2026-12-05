package com.noor.launcher.core.designsystem.catalog

import com.github.takahirom.roborazzi.captureRoboImage
import com.noor.launcher.core.designsystem.theme.NoorTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The component catalog, one section per image, components right-to-left as NOOR ships. Every section in
 * the dark theme; in the light theme the sections whose colours change (type, layout and icons
 * only change colour, which the colour section already shows).
 *
 * The window is the phone's width and taller than the phone, so a whole section fits. Images are
 * at xhdpi to keep the repository small.
 * Record: ./gradlew :core:designsystem:recordRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = CATALOG_SCREEN)
class CatalogScreenshotTest {

    private fun shot(section: CatalogSection, dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        captureRoboImage("src/test/screenshots/catalog_${section.name.lowercase()}_$theme.png") {
            // Components right-to-left (the catalog's default), labels left-to-right.
            NoorTheme(darkTheme = dark) { NoorCatalog(sections = listOf(section), scrollable = false) }
        }
    }

    // Every semantic colour, then the palette: a taller screen.
    @Test @Config(qualifiers = COLOURS_SCREEN) fun colours_dark() = shot(CatalogSection.Colours, dark = true)

    @Test @Config(qualifiers = COLOURS_SCREEN) fun colours_light() = shot(CatalogSection.Colours, dark = false)

    // Every style down to the night clock, the largest: a taller screen.
    @Test @Config(qualifiers = TYPE_SCREEN) fun type_dark() = shot(CatalogSection.Type, dark = true)

    // The controls are the longest section: a taller screen, so nothing is squeezed.
    @Test @Config(qualifiers = CONTROLS_SCREEN) fun controls_dark() = shot(CatalogSection.Controls, dark = true)

    @Test @Config(qualifiers = CONTROLS_SCREEN) fun controls_light() = shot(CatalogSection.Controls, dark = false)

    // The surfaces end with NOOR AI's orb and voice wave: a taller screen too.
    @Test @Config(qualifiers = SURFACES_SCREEN) fun surfaces_dark() = shot(CatalogSection.Surfaces, dark = true)

    @Test @Config(qualifiers = SURFACES_SCREEN) fun surfaces_light() = shot(CatalogSection.Surfaces, dark = false)

    @Test fun layout_dark() = shot(CatalogSection.Layout, dark = true)

    // 85 icons and counting: a taller screen, so the last rows are not cut off.
    @Test @Config(qualifiers = ICONS_SCREEN) fun icons_dark() = shot(CatalogSection.Icons, dark = true)
}

// The screens the sections are laid out on. CatalogFitsTest checks each section still fits its own.
internal const val CATALOG_SCREEN = "ar-rEG-w408dp-h1240dp-xhdpi"
internal const val COLOURS_SCREEN = "ar-rEG-w408dp-h1320dp-xhdpi"
internal const val TYPE_SCREEN = "ar-rEG-w408dp-h1320dp-xhdpi"
internal const val CONTROLS_SCREEN = "ar-rEG-w408dp-h1900dp-xhdpi"
internal const val SURFACES_SCREEN = "ar-rEG-w408dp-h1580dp-xhdpi"
internal const val ICONS_SCREEN = "ar-rEG-w408dp-h1560dp-xhdpi"
