package com.noor.launcher.feature.settings

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.search.contacts.Contact
import com.noor.launcher.core.search.contacts.ContactsDirectory
import com.noor.launcher.core.search.files.SearchFolders
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeGestureService
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeStartupHistory
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.ui.LocalIconRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The gestures settings, in Arabic and right to left, through real taps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class GestureSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val settings = FakeSettingsRepository()
    private val quran = testApp("com.quran", "القرآن")
    private val gestureService = FakeGestureService()

    private object NoContacts : ContactsDirectory {
        override fun canRead() = false
        override suspend fun contacts(): List<Contact> = emptyList()
        override fun forget() = Unit
    }

    @Before
    fun setUp() {
        val viewModel = SettingsViewModel(
            settingsRepository = settings,
            locationRepository = LocationRepository(context, Dispatchers.Unconfined),
            apps = FakeAppsRepository(listOf(quran)),
            hidden = FakeHiddenAppsRepository(),
            defaultHome = FakeDefaultHomeManager(isDefault = true),
            contactsDirectory = NoContacts,
            searchFolders = SearchFolders(context, Dispatchers.Unconfined),
            gestureService = gestureService,
            startupHistory = FakeStartupHistory(),
            io = Dispatchers.Unconfined,
        )
        compose.setContent {
            CompositionLocalProvider(LocalIconRepository provides FakeIconRepository(), LocalLayoutDirection provides LayoutDirection.Rtl) {
                NoorTheme {
                    SettingsRoute(startPage = SettingsPage.Gestures, appVersion = "test", onFinish = {}, viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun saved() = runBlocking { settings.settings.first().gestures }

    /**
     * Scrolls the page's list to the row holding [text], so it can be seen and tapped. A one-line
     * search field scrolls too (sideways, under a long text), so the list is the one that is not a field.
     */
    private fun scrollTo(text: String) =
        compose.onNode(hasScrollAction() and !hasSetTextAction()).performScrollToNode(hasText(text, substring = true))

    private fun tap(text: String) {
        scrollTo(text)
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    @Test
    fun `each gesture shows what it does, and which ones need the service`() {
        compose.onNodeWithText("السحب للأعلى").assertIsDisplayed()
        compose.onNodeWithText("فتح مكتبة التطبيقات").assertIsDisplayed()
        compose.onNodeWithText("فتح البحث").assertIsDisplayed()
        // Two fingers down open NOOR's Control Center, which needs no service: no gesture does yet.
        scrollTo("السحب بإصبعين للأسفل")
        compose.onNodeWithText("مركز التحكم").assertIsDisplayed()
        compose.onNodeWithText("تحتاجها الآن", substring = true).assertDoesNotExist()
    }

    @Test
    fun `choosing an action saves it and shows it in the list`() {
        tap("النقر المزدوج")
        compose.onNodeWithText("نقرتان سريعتان على مساحة فارغة من الشاشة الرئيسية.").assertIsDisplayed()
        tap("قفل الشاشة")
        assertThat(saved().doubleTap).isEqualTo(GestureAction.LockScreen)
        // Back on the list, which now says that double tap needs the service.
        compose.onNodeWithText("السحب للأعلى").assertIsDisplayed()
        scrollTo("تحتاجها الآن")
        compose.onNodeWithText("تحتاجها الآن: النقر المزدوج").assertIsDisplayed()
    }

    @Test
    fun `a gesture can open an app chosen from the list`() {
        tap("السحب لليسار عند طرف الصفحات")
        // Right to left: the pages end on the left at the Today page.
        compose.onNodeWithText("في صفحة «اليوم»، اسحب نحو اليسار", substring = true).assertIsDisplayed()
        tap("فتح تطبيق…")
        compose.onNode(hasSetTextAction()).performTextInput("لا يوجد")
        compose.onNodeWithText("لا يوجد تطبيق بهذا الاسم").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("")
        compose.onNode(hasSetTextAction() and hasText("لا يوجد")).assertExists()
    }

    @Test
    fun `picking the app returns to the list of gestures`() {
        tap("السحب لليسار عند طرف الصفحات")
        tap("فتح تطبيق…")
        tap("القرآن")
        assertThat(saved().edgeSwipeLeft).isEqualTo(GestureAction.LaunchApp(quran.key))
        scrollTo("فتح القرآن")
        compose.onNodeWithText("فتح القرآن").assertIsDisplayed()
    }

    @Test
    fun `the service shows its state, and NOOR can turn it off`() {
        scrollTo("تشغيل الخدمة")
        compose.onNodeWithText("متوقفة").assertIsDisplayed()
        gestureService.on = true
        compose.waitForIdle()
        compose.onNodeWithText("مشغّلة").assertIsDisplayed()
        tap("إيقاف الخدمة")
        assertThat(gestureService.on).isFalse()
        compose.onNodeWithText("متوقفة").assertIsDisplayed()
        compose.onNodeWithText("تشغيل الخدمة").assertIsDisplayed()
    }

    @Test
    fun `turning it on explains the service before Android's settings`() {
        tap("تشغيل الخدمة")
        compose.onNodeWithText("لا تقرأ ما يظهر على الشاشة", substring = true).assertIsDisplayed()
        compose.onNodeWithText("فتح إعدادات تسهيل الاستخدام").assertExists()
        compose.onNodeWithText("«السماح بالإعدادات المحظورة»", substring = true).assertExists()
    }
}
