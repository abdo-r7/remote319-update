package com.noor.launcher.core.ui

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A field whose text is kept outside it: typing goes out, changes made outside come in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncedTextFieldStateTest {
    @get:Rule
    val compose = createComposeRule()

    private var text by mutableStateOf("")
    private val reported = mutableListOf<String>()

    /** [keep] false: what the field reports is only recorded, as by an owner that has not caught up yet. */
    private fun show(keep: Boolean = true) = compose.setContent {
        BasicTextField(
            state = rememberSyncedTextFieldState(text) {
                reported += it
                if (keep) text = it
            },
            modifier = Modifier.testTag(FIELD),
        )
    }

    private val field get() = compose.onNodeWithTag(FIELD)

    @Test
    fun `the first text is shown and not reported back`() {
        text = "بحث"
        show()
        field.assertTextEquals("بحث")
        compose.waitForIdle()
        assertThat(reported).isEmpty()
    }

    @Test
    fun `typing goes out to the owner`() {
        show()
        field.performTextInput("نور")
        compose.waitForIdle()
        assertThat(text).isEqualTo("نور")
        assertThat(reported).containsExactly("نور")
    }

    @Test
    fun `a change made outside the field comes into it`() {
        show()
        field.performTextInput("سؤال")
        compose.waitForIdle()
        text = "" // a message sent
        compose.waitForIdle()
        field.assertTextEquals("")
        text = "سبحان الله" // words dictated
        compose.waitForIdle()
        field.assertTextEquals("سبحان الله")
    }

    @Test
    fun `an owner catching up late does not undo newer typing`() {
        show(keep = false)
        field.performTextInput("أ")
        compose.waitForIdle()
        field.performTextInput("ب")
        compose.waitForIdle()
        assertThat(reported).containsExactly("أ", "أب").inOrder()
        text = "أ"
        compose.waitForIdle()
        field.assertTextEquals("أب")
        text = "أب"
        compose.waitForIdle()
        field.assertTextEquals("أب")
    }

    private companion object {
        const val FIELD = "field"
    }
}
