package com.noor.launcher.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.testApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Taps through the category sheet in Arabic, as on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class CategorySheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val bank = testApp("com.bank", "Bank", AppCategory.SHOPPING_FINANCE)
    private val automaticRow = "تلقائي · ${AppCategory.SHOPPING_FINANCE.arabicLabel}"
    private var picked: AppCategory? = AppCategory.GAMES
    private var dismissed = false

    private fun show(app: LauncherApp) = compose.setContent {
        CompositionLocalProvider(LocalIconRepository provides FakeIconRepository()) {
            NoorTheme {
                CategorySheet(app, onPick = { picked = it }, onDismiss = { dismissed = true })
            }
        }
    }

    @Test
    fun `NOOR's own category comes first, once, and every other category follows`() {
        show(bank)
        compose.onNodeWithText(automaticRow).assertIsSelected()
        compose.onAllNodesWithText(AppCategory.SHOPPING_FINANCE.arabicLabel).assertCountEquals(0)
        compose.onAllNodes(isSelectable()).assertCountEquals(AppCategory.entries.size)
    }

    @Test
    fun `picking a category reports it and closes the sheet`() {
        show(bank)
        compose.onNodeWithText(AppCategory.OTHER.arabicLabel).performScrollTo().performClick()
        assertThat(picked).isEqualTo(AppCategory.OTHER)
        assertThat(dismissed).isTrue()
    }

    @Test
    fun `a moved app shows the user's choice, and automatic undoes it`() {
        show(bank.copy(category = AppCategory.PRODUCTIVITY))
        compose.onNodeWithText(AppCategory.PRODUCTIVITY.arabicLabel).assertIsSelected()
        compose.onNodeWithText(automaticRow).assertIsNotSelected().performClick()
        assertThat(picked).isNull()
        assertThat(dismissed).isTrue()
    }
}
