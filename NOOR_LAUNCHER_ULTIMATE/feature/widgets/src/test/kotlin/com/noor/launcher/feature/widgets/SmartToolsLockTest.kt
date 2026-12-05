package com.noor.launcher.feature.widgets

import android.provider.AlarmClock
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.islamic.QuranSearchHit
import com.noor.launcher.core.data.islamic.TasbihRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.QuranMetadata
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeNextAlarm
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.testing.testWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * NOOR's lock reaches Smart Tools: a locked app's widget shows NOOR's lock card instead of what
 * the app draws (a messages widget would otherwise show the messages), and its tap opens the app
 * through the lock. The clock widget's alarms ask first when the clock app is locked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartToolsLockTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chat = testApp("com.chat", "Chat")
    private val inbox = testWidgetProvider("com.chat", "Inbox", appLabel = "Chat")
    private val notes = testWidgetProvider("com.notes", "Notes")
    private val chatWidget = SmartWidget.App(id = 1, appWidgetId = 100, provider = inbox.flattened, userSerial = 0, size = WidgetSize.MEDIUM)
    private val notesWidget = SmartWidget.App(id = 2, appWidgetId = 101, provider = notes.flattened, userSerial = 0, size = WidgetSize.SMALL)
    private val host = FakeWidgetHost(listOf(inbox, notes)).apply {
        grant(100, inbox)
        grant(101, notes)
    }
    private val actions = FakeAppActions()
    private val lock = FakeAppLock(LockSettings(lockedApps = setOf("com.chat")))
    private val hijri = JavaTimeHijriConverter()

    private fun viewModel(lock: FakeAppLock = this.lock): SmartToolsViewModel {
        val settings = FakeSettingsRepository()
        val time = FakeTimeSource()
        return SmartToolsViewModel(
            tools = FakeSmartToolsRepository(listOf(chatWidget, notesWidget)),
            host = host,
            settingsRepository = settings,
            prayerRepository = PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri),
            quran = NoQuran,
            tasbih = NoTasbih,
            hijri = hijri,
            time = time,
            battery = FakeBatteryStatus(),
            alarms = FakeNextAlarm(),
            apps = FakeAppsRepository(listOf(chat)),
            appActions = actions,
            lock = lock,
            appScope = CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined,
        )
    }

    @Test
    fun `a locked app's widget shows NOOR's lock, and only that app's`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val state = awaitUntil { it.appWidgets.size == 2 }
            assertThat(state.appWidgets.getValue(chatWidget.id).locked).isTrue()
            assertThat(state.appWidgets.getValue(notesWidget.id).locked).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `its tap opens the app through the lock, and the widget shows again while the app is unlocked`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.appWidgets[chatWidget.id]?.locked == true }
            assertThat(vm.openLocked(chatWidget)).isTrue()
            // The app opens as from the library, so NOOR's lock asks first.
            assertThat(actions.launched).containsExactly(chat.key)

            lock.unlocked(LockTarget.App("com.chat"))
            val open = awaitUntil { it.appWidgets[chatWidget.id]?.locked == false }
            assertThat(open.appWidgets.getValue(chatWidget.id).label).isEqualTo("Inbox")

            // Locked again (the screen went off): its content is covered again.
            lock.lockAll()
            awaitUntil { it.appWidgets[chatWidget.id]?.locked == true }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `before the lock's settings are read, an app's widget counts as locked`() = runTest {
        val vm = viewModel(FakeAppLock(initial = null))
        vm.uiState.test {
            val state = awaitUntil { it.appWidgets.size == 2 }
            assertThat(state.appWidgets.values.map { it.locked }).containsExactly(true, true)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a widget whose app is gone from the library opens nothing`() {
        val vm = viewModel()
        assertThat(vm.openLocked(notesWidget)).isFalse()
        assertThat(actions.launched).isEmpty()
    }

    @Test
    fun `the clock widget opens the alarms through NOOR's lock`() {
        val vm = viewModel()
        assertThat(vm.openClock()).isTrue()
        assertThat(actions.opened.single().action).isEqualTo(AlarmClock.ACTION_SHOW_ALARMS)
    }

    /** No Quran widget is in these stacks, so nothing reads it. */
    private object NoQuran : QuranRepository {
        override suspend fun metadata(): QuranMetadata = error("unused")
        override suspend fun surah(number: Int): List<Ayah> = emptyList()
        override suspend fun bismillah(): String = ""
        override suspend fun search(query: String, limit: Int): List<QuranSearchHit> = emptyList()
        override suspend fun prepareSearch() = Unit
        override val progress: Flow<AyahRef?> = flowOf(null)
        override suspend fun saveProgress(ref: AyahRef) = Unit
        override val bookmarks: Flow<List<AyahRef>> = flowOf(emptyList())
        override suspend fun setBookmarked(ref: AyahRef, bookmarked: Boolean) = Unit
    }

    private object NoTasbih : TasbihRepository {
        override fun observe(phrase: TasbihPhrase): Flow<TasbihState> = emptyFlow()
        override suspend fun save(phrase: TasbihPhrase, state: TasbihState) = Unit
    }
}
