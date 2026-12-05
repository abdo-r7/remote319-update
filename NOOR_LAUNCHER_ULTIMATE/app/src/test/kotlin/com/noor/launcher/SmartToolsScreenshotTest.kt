package com.noor.launcher

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.room.Room
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.homeState
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.islamic.RoomTasbihRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.widgets.BatteryState
import com.noor.launcher.core.data.widgets.ChargeSource
import com.noor.launcher.core.data.widgets.RoomSmartToolsRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.model.IslamicSettings
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeNextAlarm
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.testWidgetProvider
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.widgets.R
import com.noor.launcher.feature.widgets.SmartToolsRoute
import com.noor.launcher.feature.widgets.SmartToolsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Smart Tools over the home screen, from the real view model: the prayer times NOOR computes for
 * Cairo, the reading place in the bundled Quran, the tasbih count, a charging battery and the next
 * alarm. Sheets open in their own window, so every shot is the whole screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class SmartToolsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    // Queries run on the calling thread, so a screen is complete when it is captured.
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val hijri = JavaTimeHijriConverter()
    private val time = FakeTimeSource(cairoTime(10, 22))
    private val settings = NoorSettings(
        prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN),
        islamic = IslamicSettings(tasbihPhrase = TasbihPhrase.SUBHAN_ALLAH.id),
    )

    @After
    fun tearDown() = db.close()

    private fun text(@StringRes id: Int): String = context.getString(id)

    /**
     * The view model over the first-run stack. [lockedNotes] puts the notes app's widget on top and
     * locks the app in NOOR, so the stack shows NOOR's lock in the widget's place.
     */
    private fun viewModel(lockedNotes: Boolean = false): SmartToolsViewModel {
        val repository = FakeSettingsRepository(settings)
        val quran = AssetQuranRepository(DiskAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
        val tasbih = RoomTasbihRepository(db.tasbihDao(), time)
        runBlocking {
            quran.saveProgress(AyahRef(18, 10))
            tasbih.save(TasbihPhrase.SUBHAN_ALLAH, TasbihState(count = 21, target = 33, total = 1254))
        }
        // Sample apps' widgets for the gallery (the apps of the home screenshots, no real brands).
        val host = FakeWidgetHost(
            listOf(
                testWidgetProvider("sample.music", "المشغّل", appLabel = "الموسيقى", columns = 4, rows = 1),
                testWidgetProvider("sample.calendar", "جدول اليوم", appLabel = "التقويم", columns = 4, rows = 2),
                testWidgetProvider("sample.notes", "ملاحظة", appLabel = "الملاحظات"),
                testWidgetProvider("sample.notes", "قائمة الملاحظات", appLabel = "الملاحظات", columns = 4, rows = 4),
            ),
        )
        val tools = RoomSmartToolsRepository(db.smartToolDao(), db.firstRunDao(), host)
        if (lockedNotes) {
            val notes = host.installed[2]
            val appWidgetId = host.allocateId()
            host.grant(appWidgetId, notes)
            runBlocking {
                tools.seedIfNeeded()
                tools.addApp(appWidgetId, notes.flattened, notes.userSerial, WidgetSize.SMALL)
            }
        }
        val lock = FakeAppLock(LockSettings(lockedApps = if (lockedNotes) setOf("sample.notes") else emptySet()))
        return SmartToolsViewModel(
            tools = tools,
            host = host,
            settingsRepository = repository,
            prayerRepository = PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri),
            quran = quran,
            tasbih = tasbih,
            hijri = hijri,
            time = time,
            battery = FakeBatteryStatus(BatteryState(percent = 76, charging = true, full = false, source = ChargeSource.CABLE, minutesToFull = 48)),
            alarms = FakeNextAlarm(cairoTime(4, 45).plusDays(1).toInstant()),
            apps = FakeAppsRepository(Shots.sample),
            appActions = FakeAppActions(),
            lock = lock,
            appScope = CoroutineScope(Dispatchers.Unconfined),
            io = Dispatchers.Unconfined,
        )
    }

    private fun show(editing: Boolean = false, lockedNotes: Boolean = false) {
        val vm = viewModel(lockedNotes)
        val home = homeState(cairoTime(10, 22), withLocation = true)
        compose.setContent {
            Themed(settings) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(home, callbacks, 0, covered = true)
                    SmartToolsRoute(
                        open = true,
                        startEditing = editing,
                        onClose = {},
                        onOpenSearch = {},
                        onOpenIslamic = {},
                        onOpenSettings = {},
                        onOpenNoorAi = {},
                        onAddAppWidget = { _, _ -> },
                        viewModel = vm,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
    }

    /** The first-run stack: next prayer, clock and battery, the Quran, the tasbih and the date. */
    @Test
    fun smart_tools() {
        show()
        shot("smart_tools_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun smart_tools_english() {
        show()
        shot("smart_tools_en")
    }

    /**
     * A locked app's widget: NOOR's lock card stands in its place, so nothing the app draws shows
     * until the app is opened through the lock.
     */
    @Test
    fun smart_tools_locked_app_widget() {
        show(lockedNotes = true)
        shot("smart_tools_locked_ar")
    }

    /** Arranging: remove badges, a halo on each widget, add and Done at the top. */
    @Test
    fun smart_tools_editing() {
        show(editing = true)
        shot("smart_tools_editing_ar")
    }

    /** A long press on the prayer widget (here through TalkBack's action, the same menu). */
    @Test
    fun widget_menu() {
        show()
        val options = text(R.string.tools_options)
        compose.onNode(
            SemanticsMatcher("the prayer widget") { node ->
                node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == context.getString(R.string.tools_remove_named, text(R.string.widget_prayer)) } == true
            },
        ).performCustomAccessibilityActionWithLabel(options)
        shot("smart_tools_menu_ar")
    }

    @Test
    fun gallery() {
        show(editing = true)
        compose.onNodeWithContentDescription(text(R.string.tools_add)).performClick()
        shot("smart_tools_gallery_ar")
    }

    /** One of NOOR's widgets in the gallery, drawn live at the size it is added at. */
    @Test
    fun gallery_prayer() {
        show(editing = true)
        compose.onNodeWithContentDescription(text(R.string.tools_add)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.widget_prayer)).performClick()
        shot("smart_tools_gallery_prayer_ar")
    }

    /** NOOR AI's widget in the gallery: its light, held still as widgets are, and two things to ask. */
    @Test
    fun gallery_ai() {
        show(editing = true)
        compose.onNodeWithContentDescription(text(R.string.tools_add)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.widget_ai)).performClick()
        shot("smart_tools_gallery_ai_ar")
    }
}
