package com.noor.launcher.core.designsystem.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** NOOR's own switch: it toggles, says what it is, is big enough to hit, and ticks as it turns. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class NoorSwitchTest {

    @get:Rule
    val compose = createComposeRule()

    private val ticks = mutableListOf<HapticFeedbackType>()
    private val recorder = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            ticks += hapticFeedbackType
        }
    }

    private val isSwitch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    @Test
    fun `a switch on its own toggles, reads its label and is a full touch target`() {
        compose.setContent {
            NoorTheme {
                CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                    var on by remember { mutableStateOf(false) }
                    NoorSwitch(checked = on, onCheckedChange = { on = it }, label = "Wi-Fi")
                }
            }
        }
        val switch = compose.onNodeWithContentDescription("Wi-Fi")
        switch.assert(isSwitch).assertIsOff().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        switch.performClick()
        switch.assertIsOn()
        switch.performClick()
        switch.assertIsOff()
        assertThat(ticks).containsExactly(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff).inOrder()
    }

    @Test
    fun `a toggle row is one switch for TalkBack, toggled from anywhere on it`() {
        compose.setContent {
            NoorTheme {
                CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                    var on by remember { mutableStateOf(true) }
                    Column { GlassGroup { ToggleRow("الاهتزاز", checked = on, onCheckedChange = { on = it }) } }
                }
            }
        }
        compose.onAllNodes(isToggleable()).assertCountEquals(1)
        compose.onNodeWithText("الاهتزاز").performClick()
        compose.onNode(isToggleable()).assert(isSwitch).assertIsOff()
        assertThat(ticks).containsExactly(HapticFeedbackType.ToggleOff)
    }

    @Test
    fun `a disabled toggle row does not change`() {
        var changes = 0
        compose.setContent {
            NoorTheme { ToggleRow("غير متاح", checked = false, onCheckedChange = { changes++ }, enabled = false) }
        }
        compose.onNodeWithText("غير متاح").performClick()
        compose.onNode(isToggleable()).assertIsOff()
        assertThat(changes).isEqualTo(0)
    }

    @Test
    fun `touch feedback is NOOR's highlight, not a ripple`() {
        var indication: Any? = null
        compose.setContent { NoorTheme { indication = LocalIndication.current } }
        compose.waitForIdle()
        assertThat(indication).isInstanceOf(NoorHighlightIndication::class.java)
    }
}
