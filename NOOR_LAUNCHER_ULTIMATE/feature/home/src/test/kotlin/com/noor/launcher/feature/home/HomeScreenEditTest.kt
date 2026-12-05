package com.noor.launcher.feature.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalIconRepository
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Drives real touch input through [HomeScreen]: long-press lifts an icon, moving drags it,
 * and the drop becomes an arrangement or a folder — the same path a finger takes on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenEditTest {
    @get:Rule
    val compose = createComposeRule()

    private val alpha = testApp("t.alpha", "Alpha", AppCategory.PRODUCTIVITY)
    private val bravo = testApp("t.bravo", "Bravo", AppCategory.PRODUCTIVITY)
    private val charlie = testApp("t.charlie", "Charlie")
    private val delta = testApp("t.delta", "Delta")
    private val dockApp = testApp("t.dock", "Docked")

    private val state = HomeUiState(
        isLoading = false,
        pages = listOf(listOf(HomeEntry.App(1, alpha), HomeEntry.App(2, bravo), HomeEntry.App(3, charlie), HomeEntry.App(4, delta))),
        dock = listOf(HomeEntry.App(10, dockApp)),
        settings = NoorSettings(onboardingCompleted = true),
    )

    private var editing by mutableStateOf(false)
    private var arranged: Arrangement? = null
    private var merged: Triple<Long, Long, String>? = null
    private var menuFor: LauncherApp? = null
    private var launched: LauncherApp? = null

    private val callbacks = HomeCallbacks(
        onLaunch = { app, _ -> launched = app },
        onAppLongPress = { app, _, _ -> menuFor = app },
        onOpenFolder = {},
        onOpenLibrary = {},
        onOpenSearch = {},
        onVoiceSearch = null,
        onGesture = {},
        onPrayerCardClick = {},
        onSetLocation = {},
        onClockClick = {},
        onDateClick = {},
        onMakeDefault = {},
        onDismissWelcome = {},
        onPageCapacity = {},
    )

    @Before
    fun setUp() {
        compose.setContent {
            CompositionLocalProvider(LocalIconRepository provides FakeIconRepository(), LocalAppearance provides state.settings.appearance) {
                NoorTheme {
                    HomeScreen(
                        state, callbacks, homePressSignal = 0, editing = editing,
                        edit = HomeEditCallbacks(
                            onEditingChange = { editing = it },
                            onArrange = { arranged = it },
                            onMerge = { dragged, target, title -> merged = Triple(dragged, target, title) },
                            onRemove = {},
                        ),
                    )
                }
            }
        }
        // Page 0 is Today; the apps are on the first app page.
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
    }

    /** Centre of an app's icon (the tile's top padding is 6 dp), in root pixels. */
    private fun iconCenter(label: String): Offset {
        val bounds = compose.onNodeWithText(label).getBoundsInRoot()
        return with(compose.density) {
            Offset(((bounds.left + bounds.right) / 2).toPx(), (bounds.top + 6.dp + NoorSizes.appIcon / 2).toPx())
        }
    }

    /** Long-press [from], then move a little so the icon is being dragged. */
    private fun pickUpAndStartDragging(from: Offset) {
        compose.onRoot().performTouchInput {
            down(from)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            // Clearly past the touch slop (Robolectric's slop is larger than a phone's 8 dp).
            moveTo(from + Offset(viewConfiguration.touchSlop * 2.5f, 0f))
        }
        compose.waitForIdle()
    }

    /**
     * Moves to [to] and rests there long enough for the preview to settle. The rest is counted from
     * the frame that sees the finger arrive, so the screen catches up first; the test clock moving
     * on its own does not run that frame unless something else happens to be animating.
     */
    private fun dragTo(to: Offset) {
        compose.onRoot().performTouchInput {
            moveTo(to)
            advanceEventTime(600)
            moveBy(Offset(1f, 0f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun drop() {
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun `dragging an app onto another cell rearranges the page and enters edit mode`() {
        val alphaIcon = iconCenter("Alpha")
        val charlieIcon = iconCenter("Charlie")
        pickUpAndStartDragging(alphaIcon)
        assertThat(editing).isTrue()

        // Below Charlie's icon (on its label): the slot, not a folder.
        dragTo(charlieIcon + Offset(0f, with(compose.density) { 44.dp.toPx() }))
        drop()

        assertThat(merged).isNull()
        assertThat(arranged).isEqualTo(Arrangement(pages = listOf(listOf(2L, 3L, 1L, 4L)), dock = listOf(10L)))
        assertThat(launched).isNull()
    }

    @Test
    fun `resting an app on another app's icon makes a folder named after their category`() {
        val alphaIcon = iconCenter("Alpha")
        val bravoIcon = iconCenter("Bravo")
        pickUpAndStartDragging(alphaIcon)

        dragTo(bravoIcon)
        drop()

        assertThat(arranged).isNull()
        assertThat(merged).isEqualTo(Triple(1L, 2L, AppCategory.PRODUCTIVITY.englishLabel))
    }

    @Test
    fun `long-press without moving opens the app menu instead of launching`() {
        val alphaIcon = iconCenter("Alpha")
        compose.onRoot().performTouchInput {
            down(alphaIcon)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        compose.waitForIdle()

        assertThat(menuFor).isEqualTo(alpha)
        assertThat(launched).isNull()
        assertThat(editing).isFalse()
        assertThat(arranged).isNull()
    }

    @Test
    fun `in edit mode a tap does not launch and Done leaves edit mode`() {
        editing = true
        compose.waitForIdle()

        compose.onNodeWithText("Alpha").performClick()
        assertThat(launched).isNull()

        compose.onNodeWithText("Done").performClick()
        assertThat(editing).isFalse()

        compose.onNodeWithText("Alpha").performClick()
        assertThat(launched).isEqualTo(alpha)
    }
}
