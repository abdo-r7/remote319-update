package com.noor.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.feature.islamic.AdhkarChapterPage
import com.noor.launcher.feature.islamic.AdhkarViewModel
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A chapter of the adhkar opened by its number, as shortcuts, search and other apps open it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class AdhkarChapterPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val adhkar = AdhkarViewModel(AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined))

    @Test
    fun `a chapter in the book shows its adhkar`() {
        compose.setContent { Themed(reduceMotion = true) { AdhkarChapterPage(id = 27, onBack = {}, onShowAll = {}, viewModel = adhkar) } }
        compose.onNodeWithText("المس الذكر لتعدّ مراته").assertIsDisplayed()
        compose.onNodeWithText("لا يوجد هذا الباب").assertDoesNotExist()
    }

    @Test
    fun `a dhikr said more than once shows its total beside the ring that counts down what is left`() {
        compose.setContent { Themed(reduceMotion = true) { AdhkarChapterPage(id = 27, onBack = {}, onShowAll = {}, viewModel = adhkar) } }
        // The book's second dhikr of the morning (number 76, the three Quls) is said three times; the first once.
        compose.onNodeWithText("من 3", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("من 1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a number the book does not have says so and offers every chapter, instead of loading without end`() {
        var shownAll = 0
        compose.setContent { Themed(reduceMotion = true) { AdhkarChapterPage(id = 9_999, onBack = {}, onShowAll = { shownAll++ }, viewModel = adhkar) } }
        compose.onNodeWithText("لا يوجد هذا الباب").assertIsDisplayed()
        compose.onNodeWithText("كل الأبواب").performClick()
        assertThat(shownAll).isEqualTo(1)
    }
}
