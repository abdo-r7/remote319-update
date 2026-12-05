package com.noor.launcher.core.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The question before something that cannot be undone, laid out and answered as an iOS alert. Text
 * is measured with real fonts (native graphics), since the layout depends on how long the answers are.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class NoorConfirmDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private var confirmed = 0
    private var dismissed = 0

    private fun show(confirm: String = "حذف", dismiss: String = "إلغاء") = compose.setContent {
        NoorTheme {
            NoorConfirmDialog(
                title = "حذف المحادثة؟",
                message = "ستُحذف المحادثة وملفاتها من هاتفك.",
                confirmLabel = confirm,
                dismissLabel = dismiss,
                onConfirm = { confirmed++ },
                onDismiss = { dismissed++ },
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun `TalkBack reads the question as a heading and each answer as a button`() {
        show()
        compose.onNodeWithText("حذف المحادثة؟").assert(isHeading())
        compose.onNodeWithText("ستُحذف المحادثة وملفاتها من هاتفك.").assertExists()
        compose.onNodeWithText("حذف").assert(isButton).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("إلغاء").assert(isButton).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `each answer does its own thing`() {
        show()
        compose.onNodeWithText("إلغاء").performClick()
        assertThat(dismissed to confirmed).isEqualTo(1 to 0)
        compose.onNodeWithText("حذف").performClick()
        assertThat(dismissed to confirmed).isEqualTo(1 to 1)
    }

    /**
     * Which side each answer takes follows the reading direction (the way out at the start: on the
     * right in Arabic). A dialog's window takes its direction from the app, which this library test
     * runs without, so that is checked in the app's own Arabic screenshot (ai_delete_conversation_ar).
     */
    @Test
    fun `short answers sit side by side`() {
        show()
        val delete = compose.onNodeWithText("حذف").getBoundsInRoot()
        val cancel = compose.onNodeWithText("إلغاء").getBoundsInRoot()
        assertThat(delete.top).isEqualTo(cancel.top)
        // Half the width each, give or take the pixel of the hairline between them.
        assertThat(delete.width.value).isWithin(1f).of(cancel.width.value)
        assertThat(maxOf(delete.left, cancel.left)).isAtLeast(minOf(delete.right, cancel.right))
    }

    @Test
    fun `answers too long to share the width go one above the other, the way out last`() {
        show(confirm = "حذف كل المحادثات وملفاتها من هذا الهاتف", dismiss = "إبقاء المحادثات كما هي الآن")
        val delete = compose.onNodeWithText("حذف كل المحادثات وملفاتها من هذا الهاتف").getBoundsInRoot()
        val keep = compose.onNodeWithText("إبقاء المحادثات كما هي الآن").getBoundsInRoot()
        assertThat(keep.top).isGreaterThan(delete.bottom - 1.dp)
    }
}
