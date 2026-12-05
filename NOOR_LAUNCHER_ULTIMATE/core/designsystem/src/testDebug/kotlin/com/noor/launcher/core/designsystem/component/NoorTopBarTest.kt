package com.noor.launcher.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The large title folds into the bar as the page scrolls, as on iOS, and TalkBack always reads one title. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class NoorTopBarTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var state: NoorTopBarState

    private fun page(rows: Int, largeTitle: Boolean = true) {
        compose.setContent {
            NoorTheme {
                state = rememberNoorTopBarState()
                NoorPage("الإعدادات", onBack = {}, backLabel = "رجوع", largeTitle = largeTitle, state = state, modifier = Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize().testTag("list")) {
                        items(rows) { Text("صف $it", Modifier.height(56.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertOneTitleForTalkBack() {
        compose.onAllNodesWithText("الإعدادات").assertCountEquals(1)
        compose.onAllNodes(hasText("الإعدادات") and isHeading()).assertCountEquals(1)
    }

    @Test
    fun `the title starts large and folds into the bar as the page scrolls`() {
        page(rows = 60)
        assertThat(state.fraction).isEqualTo(0f)
        assertOneTitleForTalkBack()

        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.waitForIdle()

        assertThat(state.fraction).isEqualTo(1f)
        assertOneTitleForTalkBack()
    }

    @Test
    fun `back at the top the title unfolds again`() {
        page(rows = 60)
        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.waitForIdle()
        repeat(8) {
            compose.onNodeWithTag("list").performTouchInput { swipeDown() }
            compose.waitForIdle()
        }
        assertThat(state.fraction).isEqualTo(0f)
        assertOneTitleForTalkBack()
    }

    @Test
    fun `a short drag is not left halfway`() {
        page(rows = 60)
        compose.onNodeWithTag("list").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -40f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, -10f))
            up()
        }
        compose.waitForIdle()
        assertThat(state.fraction).isAnyOf(0f, 1f)
    }

    @Test
    fun `an inline bar keeps its title small and leaves the whole scroll to the page`() {
        page(rows = 60, largeTitle = false)
        assertOneTitleForTalkBack()
        assertThat(state.scrolledUnder).isFalse()

        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.waitForIdle()

        // Nothing folded, the content moved under the bar (its hairline shows), one title throughout.
        assertThat(state.fraction).isEqualTo(0f)
        assertThat(state.scrolledUnder).isTrue()
        assertOneTitleForTalkBack()

        repeat(8) {
            compose.onNodeWithTag("list").performTouchInput { swipeDown() }
            compose.waitForIdle()
        }
        assertThat(state.scrolledUnder).isFalse()
    }

    @Test
    fun `a bar with nothing to scroll under it keeps its large title`() {
        compose.setContent {
            NoorTheme {
                state = rememberNoorTopBarState()
                NoorPage("الإعدادات", onBack = {}, backLabel = "رجوع", state = state) {
                    Column(Modifier.testTag("list")) { Text("صف واحد") }
                }
            }
        }
        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertThat(state.fraction).isEqualTo(0f)
    }
}
