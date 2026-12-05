package com.noor.launcher.feature.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.GestureSettings
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalIconRepository
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page overview a pinch opens: open, reorder, delete and add pages, through real taps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PageOverviewTest {
    @get:Rule
    val compose = createComposeRule()

    private val alpha = testApp("t.alpha", "Alpha")
    private val bravo = testApp("t.bravo", "Bravo")
    private val charlie = testApp("t.charlie", "Charlie")
    private val delta = testApp("t.delta", "Delta")
    private val dockApp = testApp("t.dock", "Docked")

    private var overview by mutableStateOf(true)
    private var editing by mutableStateOf(false)
    private var arranged: Arrangement? = null
    private var removed: List<Long>? = null
    private val fired = mutableListOf<HomeGesture>()

    private val callbacks = HomeCallbacks(
        onLaunch = { _, _ -> },
        onAppLongPress = { _, _, _ -> },
        onOpenFolder = {},
        onOpenLibrary = {},
        onOpenSearch = {},
        onVoiceSearch = null,
        onGesture = { fired += it },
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
        val state = HomeUiState(
            isLoading = false,
            pages = listOf(
                listOf(HomeEntry.App(1, alpha), HomeEntry.App(2, bravo)),
                listOf(HomeEntry.App(3, charlie)),
                listOf(HomeEntry.App(4, delta)),
            ),
            dock = listOf(HomeEntry.App(10, dockApp)),
            settings = NoorSettings(onboardingCompleted = true, gestures = GestureSettings(swipeUp = GestureAction.OpenAppLibrary)),
        )
        compose.setContent {
            CompositionLocalProvider(LocalIconRepository provides FakeIconRepository()) {
                NoorTheme {
                    HomeScreen(
                        state, callbacks, homePressSignal = 0, editing = editing, overview = overview,
                        edit = HomeEditCallbacks(
                            onEditingChange = { editing = it },
                            onArrange = { arranged = it },
                            onMerge = { _, _, _ -> },
                            onRemove = {},
                            onOverviewChange = { overview = it },
                            onRemoveItems = { removed = it },
                        ),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `every page is shown after Today, each with its controls`() {
        compose.onNodeWithText("Manage pages").assertIsDisplayed()
        compose.onNodeWithText("Today").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page 1, 2 items").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page 2, 1 item").assertExists()
        // The first page cannot go earlier, the last cannot go later.
        compose.onNodeWithContentDescription("Move page 1 earlier").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move page 1 later").assertIsEnabled()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("New page"))
        compose.onNodeWithContentDescription("Move page 3 later").assertIsNotEnabled()
    }

    @Test
    fun `moving a page reorders the pages and leaves the dock alone`() {
        compose.onNodeWithContentDescription("Move page 1 later").performClick()
        compose.waitForIdle()
        assertThat(arranged).isEqualTo(Arrangement(pages = listOf(listOf(3L), listOf(1L, 2L), listOf(4L)), dock = listOf(10L)))
        // Shown at once, before the saved order comes back.
        compose.onNodeWithContentDescription("Page 1, 1 item").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page 2, 2 items").assertExists()
    }

    @Test
    fun `deleting a page asks first, then removes its apps from the home screen`() {
        compose.onNodeWithContentDescription("Delete page 2").performClick()
        compose.onNodeWithText("Delete page 2?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertThat(removed).isNull()

        compose.onNodeWithContentDescription("Delete page 1").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.waitForIdle()
        assertThat(removed).containsExactly(1L, 2L)
    }

    @Test
    fun `tapping a page opens it and closes the overview`() {
        compose.onNodeWithContentDescription("Page 2, 1 item").performClick()
        compose.waitForIdle()
        assertThat(overview).isFalse()
        compose.onNodeWithText("Charlie").assertIsDisplayed()
    }

    @Test
    fun `a new page starts arranging on an empty page at the end`() {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("New page"))
        compose.onNodeWithText("New page").performClick()
        compose.waitForIdle()
        assertThat(overview).isFalse()
        assertThat(editing).isTrue()
        compose.onNodeWithText("Drop an app here to start a new page").assertIsDisplayed()
    }

    @Test
    fun `while it is open the home gestures and pages underneath stay still`() {
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertThat(fired).isEmpty()
        assertThat(overview).isTrue()
    }
}
