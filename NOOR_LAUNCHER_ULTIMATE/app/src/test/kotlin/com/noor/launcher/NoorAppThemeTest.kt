package com.noor.launcher

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.testing.FakeIconRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** NOOR's haptics setting reaches every screen: a switch, a wheel or a PIN pad need not each check it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoorAppThemeTest {

    @get:Rule
    val compose = createComposeRule()

    private fun hapticsWith(on: Boolean): HapticFeedback? {
        var haptics: HapticFeedback? = null
        val settings = NoorSettings().let { it.copy(gestures = it.gestures.copy(haptics = on)) }
        compose.setContent {
            NoorAppTheme(settings, FakeIconRepository(), reduceMotion = false) { haptics = LocalHapticFeedback.current }
        }
        compose.waitForIdle()
        return haptics
    }

    @Test
    fun `with haptics off in NOOR's settings, no screen vibrates`() {
        assertThat(hapticsWith(on = false)).isSameInstanceAs(NoHaptics)
    }

    @Test
    fun `with haptics on, screens use the phone's haptics`() {
        val haptics = hapticsWith(on = true)
        assertThat(haptics).isNotNull()
        assertThat(haptics).isNotSameInstanceAs(NoHaptics)
    }
}
