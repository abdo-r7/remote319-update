package com.noor.launcher.core.designsystem.catalog

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.designsystem.theme.NoorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each section of the catalog fits the screen its screenshot is taken on ([CatalogScreenshotTest]).
 * There a section is laid out on a screen of fixed height, so a section that outgrew its screen
 * would have its last components squeezed to nothing and the picture would still look finished.
 * Here the same section scrolls, and must have nowhere to scroll to. Text is measured with real
 * fonts, as in the screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = CATALOG_SCREEN)
class CatalogFitsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun assertFits(section: CatalogSection) {
        // NOOR AI's orb moves for ever: the clock stands still so the screen can settle.
        compose.mainClock.autoAdvance = false
        compose.setContent { NoorTheme { NoorCatalog(Modifier.testTag("catalog"), sections = listOf(section)) } }
        compose.waitForIdle()
        val past = compose.onNodeWithTag("catalog").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
        assertWithMessage("$section runs $past px past the bottom of the screen its screenshot is taken on: make that screen taller")
            .that(past)
            .isEqualTo(0f)
    }

    @Test @Config(qualifiers = COLOURS_SCREEN) fun colours() = assertFits(CatalogSection.Colours)

    @Test @Config(qualifiers = TYPE_SCREEN) fun type() = assertFits(CatalogSection.Type)

    @Test @Config(qualifiers = CONTROLS_SCREEN) fun controls() = assertFits(CatalogSection.Controls)

    @Test @Config(qualifiers = SURFACES_SCREEN) fun surfaces() = assertFits(CatalogSection.Surfaces)

    @Test fun layout() = assertFits(CatalogSection.Layout)

    @Test @Config(qualifiers = ICONS_SCREEN) fun icons() = assertFits(CatalogSection.Icons)
}
