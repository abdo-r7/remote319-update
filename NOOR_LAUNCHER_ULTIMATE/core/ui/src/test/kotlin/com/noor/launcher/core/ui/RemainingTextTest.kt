package com.noor.launcher.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "In how long", as the prayer countdowns and the alarms say it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class RemainingTextTest {
    @get:Rule
    val compose = createComposeRule()

    private fun texts(vararg minutes: Long): List<String?> {
        // Indexed, not appended: a composition can run more than once.
        val out = arrayOfNulls<String>(minutes.size)
        compose.setContent { minutes.forEachIndexed { i, m -> out[i] = remainingText(m) } }
        compose.waitForIdle()
        return out.toList()
    }

    @Test
    fun `hours and minutes within a day`() {
        assertThat(texts(5, 60, 92, 18 * 60 + 42)).containsExactly(
            "بعد 5 دقائق",
            "بعد ساعة واحدة",
            "بعد ساعة واحدة و32 دقيقة",
            "بعد 18 ساعة و42 دقيقة",
        ).inOrder()
    }

    @Test
    fun `days and hours from a day on, without the minutes`() {
        assertThat(texts(24 * 60, 69 * 60 + 8, 3 * 24 * 60 + 5 * 60)).containsExactly(
            "بعد يوم واحد",
            "بعد يومين و21 ساعة",
            "بعد 3 أيام و5 ساعات",
        ).inOrder()
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English`() {
        assertThat(texts(69 * 60 + 8, 1)).containsExactly("in 2 days 21 hr", "in 1 min").inOrder()
    }
}
