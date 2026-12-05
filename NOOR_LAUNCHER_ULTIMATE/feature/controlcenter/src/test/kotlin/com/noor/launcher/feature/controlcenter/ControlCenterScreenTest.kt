package com.noor.launcher.feature.controlcenter

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.Connectivity
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.controls.TorchState
import com.noor.launcher.core.data.controls.Volume
import com.noor.launcher.core.data.controls.WifiState
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalIconRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Control Center driven by a finger and by TalkBack: what switches itself is a switch, what
 * opens Android's page says so, sliders move from where they are, and only the space between
 * modules (or a swipe up) closes the panel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class ControlCenterScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private val camera = testApp("com.phone.camera", "الكاميرا")
    private var state by mutableStateOf(
        ControlCenterUiState(
            connectivity = Connectivity(wifi = WifiState.CONNECTED, mobileData = true, bluetooth = false),
            brightness = Brightness(level = 22, canWrite = true),
            volume = Volume(index = 5, max = 15),
            torch = TorchState(present = true, available = true),
            media = NowPlaying(playing = true),
            quickApps = listOf(camera),
        ),
    )
    private val calls = mutableListOf<String>()
    private val brightness = mutableListOf<Float>()
    private val volume = mutableListOf<Float>()
    private val media = mutableListOf<MediaCommand>()
    private var launched: LauncherApp? = null

    private fun show() {
        val actions = ControlCenterActions(
            onClose = { calls += "close" },
            onAirplane = { calls += "airplane" },
            onMobileData = { calls += "data" },
            onWifi = { calls += "wifi" },
            onBluetooth = { calls += "bluetooth" },
            onTorch = { calls += "torch" },
            onDarkTheme = { calls += "dark" },
            onRotationLock = { calls += "rotation" },
            onLocation = { calls += "location" },
            onBatterySaver = { calls += "saver" },
            onBrightness = { brightness += it; state.brightness.canWrite },
            onVolume = { volume += it; true },
            onBrightnessLocked = { calls += "brightness locked" },
            onVolumeLocked = { calls += "volume locked" },
            onMedia = { media += it },
            onOpenPlayer = { calls += "player" },
            onMediaAccess = { calls += "media access" },
            onPrayer = { calls += "prayer" },
            onQuickApp = { app, _ -> launched = app },
            onCustomize = { calls += "customize" },
            onSystemQuickSettings = { calls += "quick settings" },
        )
        compose.setContent {
            CompositionLocalProvider(LocalAppearance provides NoorSettings().appearance, LocalIconRepository provides FakeIconRepository()) {
                NoorTheme { ControlCenterScreen(state, actions) }
            }
        }
        compose.waitForIdle()
    }

    private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun `the flashlight is a switch, and Wi-Fi a button that says it opens Android`() {
        show()
        compose.onNodeWithContentDescription(text(R.string.cc_flashlight))
            .assert(role(Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.cc_off)))
            .performClick()
        compose.onNodeWithContentDescription(text(R.string.cc_wifi))
            .assert(role(Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.cc_connected)))
            .assert(SemanticsMatcher("opens Android") { it.config[SemanticsActions.OnClick].label == text(R.string.cc_opens_android) })
            .performClick()
        compose.onNodeWithContentDescription(text(R.string.cc_location)).performClick()
        assertThat(calls).containsExactly("torch", "wifi", "location").inOrder()
    }

    @Test
    fun `no SIM is said, not shown as data off`() {
        state = state.copy(connectivity = Connectivity(mobileData = null))
        show()
        compose.onNodeWithContentDescription(text(R.string.cc_mobile_data))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.cc_no_sim)))
    }

    @Test
    fun `the space around the modules closes the panel, a tap inside one does not`() {
        show()
        compose.onNodeWithContentDescription(text(R.string.cc_brightness)).performClick()
        compose.onNodeWithContentDescription(text(R.string.cc_mobile_data)).performTouchInput { click(topCenter.copy(y = top - 6f)) }
        assertThat(calls).isEmpty()
        assertThat(brightness).isEmpty()

        // Below the grid, where only the dimmed home shows.
        compose.onRoot().performTouchInput { click(bottomCenter.copy(y = bottom - 40f)) }
        assertThat(calls).containsExactly("close")
    }

    @Test
    fun `a swipe up closes the panel`() {
        show()
        compose.onRoot().performTouchInput { swipeUp(startY = bottom - 40f, endY = bottom - 600f) }
        assertThat(calls).containsExactly("close")
    }

    @Test
    fun `the brightness slider moves from where it is, up for brighter`() {
        show()
        compose.onNodeWithContentDescription(text(R.string.cc_brightness)).performTouchInput {
            swipeUp(startY = centerY, endY = centerY - height / 4f)
        }
        assertThat(brightness).isNotEmpty()
        val start = BrightnessCurveStart
        assertThat(brightness.first()).isAtLeast(start)
        assertThat(brightness.last()).isGreaterThan(start + 0.15f)
        assertThat(calls).isEmpty()
    }

    @Test
    fun `a slider NOOR may not move explains itself on a tap`() {
        state = state.copy(brightness = Brightness(level = 22, canWrite = false), volume = Volume(index = 5, max = 15, fixed = true))
        show()
        compose.onNodeWithContentDescription(text(R.string.cc_brightness)).performClick()
        compose.onNodeWithContentDescription(text(R.string.cc_volume)).performClick()
        assertThat(calls).containsExactly("brightness locked", "volume locked").inOrder()
        assertThat(brightness).isEmpty()
    }

    @Test
    fun `TalkBack sets the volume, and hears it as a percentage`() {
        show()
        val slider = compose.onNodeWithContentDescription(text(R.string.cc_volume))
        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.cc_percent, "33")))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0.6f) }
        assertThat(volume).containsExactly(0.6f)
    }

    @Test
    fun `media buttons keep the tape's direction in Arabic, and reach the player`() {
        show()
        val previous = compose.onNodeWithContentDescription(text(R.string.cc_previous)).fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithContentDescription(text(R.string.cc_next)).fetchSemanticsNode().boundsInRoot
        assertThat(previous.left).isLessThan(next.left)

        compose.onNodeWithContentDescription(text(R.string.cc_pause)).performClick()
        compose.onNodeWithContentDescription(text(R.string.cc_next)).performClick()
        assertThat(media).containsExactly(MediaCommand.PLAY_PAUSE, MediaCommand.NEXT).inOrder()

        // Without notification access, a tap on what plays offers to show it.
        compose.onNodeWithText(text(R.string.cc_playing)).performClick()
        assertThat(calls).containsExactly("media access")

        // With it, the same tap opens the player.
        state = state.copy(media = NowPlaying(detailed = true, playing = true, title = "سورة الملك", artist = "مشاري العفاسي"), mediaApp = "Music")
        compose.waitForIdle()
        compose.onNodeWithText("سورة الملك").performClick()
        assertThat(calls).containsExactly("media access", "player").inOrder()
    }

    @Test
    fun `quick apps open, a free place offers to add more, and the prayer card opens prayers`() {
        show()
        compose.onNodeWithText("الكاميرا").performClick()
        assertThat(launched).isEqualTo(camera)
        compose.onNodeWithText(text(R.string.cc_add_apps)).performClick()
        compose.onNodeWithText(text(R.string.cc_prayer_needs_location)).performClick()
        assertThat(calls).containsExactly("customize", "prayer").inOrder()
    }

    @Test
    fun `Android's own Quick Settings are a tap away only with the gesture service on`() {
        show()
        compose.onNodeWithText(text(R.string.cc_system_quick_settings)).assertDoesNotExist()
        state = state.copy(gestureServiceOn = true)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.cc_system_quick_settings)).performClick()
        assertThat(calls).containsExactly("quick settings")
    }

    private companion object {
        /** Where level 22 sits on the slider: half way, on Android's curve. */
        const val BrightnessCurveStart = 0.49f
    }
}
