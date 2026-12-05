@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.homeState
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.ui.GestureServiceSheet
import com.noor.launcher.core.ui.labelRes
import com.noor.launcher.feature.home.HomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * NOOR's bottom sheets open in a window of their own, so these are captured as the whole screen:
 * the sheet above the screen it was opened from, as the user sees it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class SheetScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /**
     * What a user reads before NOOR sends them to Android's accessibility settings: what the
     * gesture service does and does not do, and how to turn it on. Shown here because two-finger
     * swipe down (Quick Settings by default) was used while the service was off.
     */
    @Test
    fun gesture_service_sheet() {
        val home = homeState(cairoTime(10, 22), withLocation = true)
        compose.setContent {
            Themed(home.settings) {
                HomeScreen(home, callbacks, 0)
                GestureServiceSheet(
                    reason = stringResource(GestureAction.OpenQuickSettings.labelRes()),
                    onOpenAccessibilitySettings = {},
                    onOpenAppInfo = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/gesture_service_sheet_ar.png")
        compose.assertAccessible("gesture_service_sheet_ar")
    }
}
