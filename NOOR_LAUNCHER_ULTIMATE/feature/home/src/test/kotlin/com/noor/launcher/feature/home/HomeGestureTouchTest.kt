package com.noor.launcher.feature.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.GestureSettings
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalIconRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One real touch test per home gesture, plus the cases where a gesture must *not* fire: a page
 * turn, an icon's long press, three fingers (XOS's screenshot gesture), a touch Android cancels,
 * edit mode, and a gesture the user set to do nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeGestureTouchTest {
    @get:Rule
    val compose = createComposeRule()

    private val alpha = testApp("t.alpha", "Alpha")
    private val bravo = testApp("t.bravo", "Bravo")
    private val charlie = testApp("t.charlie", "Charlie")
    private val dockApp = testApp("t.dock", "Docked")

    /** Every gesture does something, so each one reaches the screen's caller. */
    private val allOn = GestureSettings(
        swipeUp = GestureAction.OpenAppLibrary,
        swipeDown = GestureAction.OpenSearch,
        twoFingerSwipeDown = GestureAction.OpenQuickSettings,
        doubleTap = GestureAction.LockScreen,
        longPress = GestureAction.HomeCustomization,
        pinchIn = GestureAction.PageOverview,
        edgeSwipeRight = GestureAction.OpenNoorSettings,
        edgeSwipeLeft = GestureAction.OpenNotifications,
    )

    private var gestures by mutableStateOf(allOn)
    private var editing by mutableStateOf(false)
    private val fired = mutableListOf<HomeGesture>()
    private val haptics = mutableListOf<HapticFeedbackType>()
    private var menuFor: LauncherApp? = null

    private val recordingHaptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            haptics += hapticFeedbackType
        }
    }

    private val callbacks = HomeCallbacks(
        onLaunch = { _, _ -> },
        onAppLongPress = { app, _, _ -> menuFor = app },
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

    /** Two app pages after Today: Alpha and Bravo on the first, Charlie on the second. */
    private fun show(direction: LayoutDirection = LayoutDirection.Ltr, page: Int = 1) {
        compose.setContent {
            val state = HomeUiState(
                isLoading = false,
                pages = listOf(listOf(HomeEntry.App(1, alpha), HomeEntry.App(2, bravo)), listOf(HomeEntry.App(3, charlie))),
                dock = listOf(HomeEntry.App(10, dockApp)),
                settings = NoorSettings(onboardingCompleted = true, gestures = gestures),
            )
            CompositionLocalProvider(
                LocalIconRepository provides FakeIconRepository(),
                LocalHapticFeedback provides recordingHaptics,
                LocalLayoutDirection provides direction,
            ) {
                NoorTheme {
                    HomeScreen(
                        state, callbacks, homePressSignal = 0, editing = editing,
                        edit = HomeEditCallbacks.None.copy(onEditingChange = { editing = it }),
                        initialPage = page,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput(block)
        compose.waitForIdle()
    }

    /** A one-finger swipe between two points given as fractions of the screen. */
    private fun swipeAcross(fromX: Float, fromY: Float, toX: Float, toY: Float) = touch {
        swipe(percentOffset(fromX, fromY), percentOffset(toX, toY), durationMillis = 250)
    }

    private fun TouchInjectionScope.fingersDown(at: List<Offset>) = at.forEachIndexed { id, point -> down(id, point) }

    private fun TouchInjectionScope.moveFingers(count: Int, by: Offset, steps: Int = 12) = repeat(steps) {
        repeat(count) { id -> updatePointerBy(id, by / steps.toFloat()) }
        move()
    }

    private fun TouchInjectionScope.liftFingers(count: Int) = repeat(count) { id -> up(id) }

    @Test
    fun `swipes up and down on empty space fire their gestures, with a tick`() {
        show()
        swipeAcross(0.5f, 0.7f, 0.5f, 0.4f)
        swipeAcross(0.5f, 0.4f, 0.5f, 0.7f)
        assertThat(fired).containsExactly(HomeGesture.SWIPE_UP, HomeGesture.SWIPE_DOWN).inOrder()
        assertThat(haptics).containsExactly(HapticFeedbackType.GestureThresholdActivate, HapticFeedbackType.GestureThresholdActivate)
    }

    @Test
    fun `a sideways swipe only turns the page`() {
        show()
        compose.onNodeWithText("Charlie").assertIsNotDisplayed()
        swipeAcross(0.8f, 0.6f, 0.2f, 0.6f)
        compose.onNodeWithText("Charlie").assertIsDisplayed()
        assertThat(fired).isEmpty()
    }

    @Test
    fun `swiping right on the Today page is the right edge swipe`() {
        show(page = 0)
        swipeAcross(0.2f, 0.75f, 0.8f, 0.75f)
        assertThat(fired).containsExactly(HomeGesture.EDGE_SWIPE_RIGHT)
    }

    @Test
    fun `in Arabic the Today page is the right-hand end, so there it is the left edge swipe`() {
        show(LayoutDirection.Rtl, page = 0)
        swipeAcross(0.8f, 0.75f, 0.2f, 0.75f)
        assertThat(fired).containsExactly(HomeGesture.EDGE_SWIPE_LEFT)
    }

    @Test
    fun `swiping left on the last page is the left edge swipe`() {
        show(page = 2)
        swipeAcross(0.8f, 0.6f, 0.2f, 0.6f)
        assertThat(fired).containsExactly(HomeGesture.EDGE_SWIPE_LEFT)
    }

    @Test
    fun `in Arabic swiping right on the last page is the right edge swipe, so Smart Tools stays a right swipe`() {
        show(LayoutDirection.Rtl, page = 2)
        swipeAcross(0.2f, 0.6f, 0.8f, 0.6f)
        assertThat(fired).containsExactly(HomeGesture.EDGE_SWIPE_RIGHT)
    }

    @Test
    fun `two fingers moving down fire the two-finger gesture, not a swipe or a page turn`() {
        show()
        touch {
            fingersDown(listOf(percentOffset(0.4f, 0.35f), percentOffset(0.6f, 0.35f)))
            moveFingers(2, Offset(0f, height * 0.3f))
            liftFingers(2)
        }
        assertThat(fired).containsExactly(HomeGesture.TWO_FINGER_SWIPE_DOWN)
        compose.onNodeWithText("Alpha").assertIsDisplayed()
    }

    @Test
    fun `pinching fires the pinch gesture and leaves the page where it was`() {
        show()
        // Lopsided, as thumbs often are: the first finger sweeps toward the second, which stays
        // nearly still. Left to the pages, that sweep would turn to the next page.
        touch {
            pinch(
                start0 = percentOffset(0.9f, 0.5f), end0 = percentOffset(0.3f, 0.5f),
                start1 = percentOffset(0.15f, 0.5f), end1 = percentOffset(0.17f, 0.5f),
            )
        }
        assertThat(fired).containsExactly(HomeGesture.PINCH_IN)
        compose.onNodeWithText("Alpha").assertIsDisplayed()
        compose.onNodeWithText("Charlie").assertIsNotDisplayed()
    }

    @Test
    fun `a double tap on empty space fires its gesture`() {
        show()
        touch { doubleClick(percentOffset(0.5f, 0.6f)) }
        assertThat(fired).containsExactly(HomeGesture.DOUBLE_TAP)
    }

    @Test
    fun `a long press on empty space fires its gesture`() {
        show()
        touch { longClick(percentOffset(0.5f, 0.6f)) }
        assertThat(fired).containsExactly(HomeGesture.LONG_PRESS)
        assertThat(haptics).containsExactly(HapticFeedbackType.LongPress)
    }

    @Test
    fun `a long press on an icon lifts the icon instead`() {
        show()
        val bounds = compose.onNodeWithText("Alpha").getBoundsInRoot()
        val icon = with(compose.density) {
            Offset(((bounds.left + bounds.right) / 2).toPx(), (bounds.top + 6.dp + NoorSizes.appIcon / 2).toPx())
        }
        touch { longClick(icon) }
        assertThat(menuFor).isEqualTo(alpha)
        assertThat(fired).isEmpty()
    }

    @Test
    fun `three fingers are never a NOOR gesture`() {
        show()
        touch {
            fingersDown(listOf(percentOffset(0.3f, 0.3f), percentOffset(0.5f, 0.3f), percentOffset(0.7f, 0.3f)))
            moveFingers(3, Offset(0f, height * 0.3f))
            liftFingers(3)
        }
        touch {
            fingersDown(listOf(percentOffset(0.2f, 0.5f), percentOffset(0.5f, 0.45f), percentOffset(0.8f, 0.5f)))
            moveFingers(3, Offset(width * 0.05f, 0f))
            liftFingers(3)
        }
        assertThat(fired).isEmpty()
        compose.onNodeWithText("Alpha").assertIsDisplayed()
    }

    @Test
    fun `a touch that Android takes over fires nothing`() {
        show()
        touch {
            down(percentOffset(0.5f, 0.7f))
            moveBy(Offset(0f, -height * 0.3f), delayMillis = 100)
            cancel()
        }
        assertThat(fired).isEmpty()
    }

    @Test
    fun `nothing fires while the home is being arranged`() {
        editing = true
        show()
        swipeAcross(0.5f, 0.7f, 0.5f, 0.4f)
        touch {
            pinch(
                start0 = percentOffset(0.15f, 0.5f), end0 = percentOffset(0.45f, 0.5f),
                start1 = percentOffset(0.85f, 0.5f), end1 = percentOffset(0.55f, 0.5f),
            )
        }
        assertThat(fired).isEmpty()
        assertThat(editing).isTrue()
    }

    @Test
    fun `a gesture set to do nothing fires nothing and gives no tick`() {
        gestures = allOn.copy(swipeUp = GestureAction.None, doubleTap = GestureAction.None)
        show()
        swipeAcross(0.5f, 0.7f, 0.5f, 0.4f)
        touch { doubleClick(percentOffset(0.5f, 0.6f)) }
        assertThat(fired).isEmpty()
        assertThat(haptics).isEmpty()
        swipeAcross(0.5f, 0.4f, 0.5f, 0.7f)
        assertThat(fired).containsExactly(HomeGesture.SWIPE_DOWN)
    }

    @Test
    fun `turning haptics off silences the tick`() {
        gestures = allOn.copy(haptics = false)
        compose.setContent {
            val state = HomeUiState(
                isLoading = false,
                pages = listOf(listOf(HomeEntry.App(1, alpha))),
                dock = emptyList(),
                settings = NoorSettings(onboardingCompleted = true, gestures = gestures),
            )
            CompositionLocalProvider(
                LocalIconRepository provides FakeIconRepository(),
                LocalHapticFeedback provides recordingHaptics,
                com.noor.launcher.core.ui.LocalHapticsEnabled provides gestures.haptics,
            ) {
                NoorTheme { HomeScreen(state, callbacks, homePressSignal = 0, initialPage = 1) }
            }
        }
        swipeAcross(0.5f, 0.7f, 0.5f, 0.4f)
        assertThat(fired).containsExactly(HomeGesture.SWIPE_UP)
        assertThat(haptics).isEmpty()
    }
}
