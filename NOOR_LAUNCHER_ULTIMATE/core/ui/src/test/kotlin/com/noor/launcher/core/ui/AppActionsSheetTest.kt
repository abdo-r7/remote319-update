package com.noor.launcher.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.testing.testShortcut
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class AppActionsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val chat = testApp("com.chat", "المحادثات")
    private val newChat = testShortcut(chat, "new", "محادثة جديدة")
    private val camera = testShortcut(chat, "camera", "كاميرا", longLabel = "صوّر وأرسل مباشرة")
    private var opened: AppShortcut? = null
    private var info = false
    private var dismissed = false

    private fun show(shortcuts: List<AppShortcut>) = compose.setContent {
        CompositionLocalProvider(LocalIconRepository provides FakeIconRepository()) {
            NoorTheme {
                AppActionsSheet(
                    app = chat,
                    actions = listOf(SheetAction("معلومات التطبيق", NoorIcons.Info) { info = true }),
                    onDismiss = { dismissed = true },
                    shortcuts = shortcuts,
                    onShortcut = { opened = it },
                )
            }
        }
    }

    @Test
    fun `shortcuts come before the actions, and a tap opens one and closes the menu`() {
        show(listOf(newChat, camera))
        val shortcutTop = compose.onNodeWithText("محادثة جديدة").getBoundsInRoot().top
        val actionTop = compose.onNodeWithText("معلومات التطبيق").getBoundsInRoot().top
        assertThat(shortcutTop).isLessThan(actionTop)
        // A long label is used when it fits a row.
        compose.onNodeWithText("صوّر وأرسل مباشرة").performClick()
        assertThat(opened).isEqualTo(camera)
        assertThat(dismissed).isTrue()
        assertThat(info).isFalse()
    }

    @Test
    fun `without shortcuts the menu holds only the actions`() {
        show(emptyList())
        compose.onAllNodesWithText("محادثة جديدة").assertCountEquals(0)
        compose.onNodeWithText("معلومات التطبيق").performClick()
        assertThat(info).isTrue()
    }
}
