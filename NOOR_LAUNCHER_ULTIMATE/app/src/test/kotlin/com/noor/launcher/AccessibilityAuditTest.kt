package com.noor.launcher

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import com.noor.launcher.Shots.appsPageState
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.Shots.callbacks
import com.noor.launcher.Shots.homeState
import com.noor.launcher.Shots.libraryState
import com.noor.launcher.Shots.settingsViewModel
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.islamic.RoomTasbihRepository
import com.noor.launcher.core.data.prayer.AlertPrecision
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.feature.appdrawer.LibraryMode
import com.noor.launcher.feature.home.HomeScreen
import com.noor.launcher.feature.islamic.AdhkarChapterPage
import com.noor.launcher.feature.islamic.AdhkarIndexPage
import com.noor.launcher.feature.islamic.AdhkarViewModel
import com.noor.launcher.feature.islamic.CalendarPage
import com.noor.launcher.feature.islamic.HubPage
import com.noor.launcher.feature.islamic.IslamicViewModel
import com.noor.launcher.feature.islamic.NightPage
import com.noor.launcher.feature.islamic.PrayersPage
import com.noor.launcher.feature.islamic.QiblaPage
import com.noor.launcher.feature.islamic.QuranIndexPage
import com.noor.launcher.feature.islamic.QuranViewModel
import com.noor.launcher.feature.islamic.ReaderPage
import com.noor.launcher.feature.islamic.TasbihPage
import com.noor.launcher.feature.islamic.TasbihViewModel
import com.noor.launcher.feature.settings.PrayerAlertsPage
import com.noor.launcher.feature.settings.PrayerAlertsViewModel
import com.noor.launcher.feature.settings.SettingsPage
import com.noor.launcher.feature.settings.SettingsRoute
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
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * [assertAccessible] on the screens whose screenshots are taken without a test rule: Home, the App
 * Library, every settings page and the Islamic Center. The other screenshot tests check theirs as
 * they capture them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class AccessibilityAuditTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()

    @After
    fun tearDown() = db.close()

    /** Shows each of [screens] in turn, by name, and checks it. */
    private fun audit(screens: List<Pair<String, @Composable () -> Unit>>) {
        var shown by mutableStateOf(0)
        compose.setContent {
            key(shown) { screens[shown].second() }
        }
        screens.forEachIndexed { i, (name, _) ->
            shown = i
            compose.assertAccessible(name)
        }
    }

    @Test
    fun home() {
        val today = homeState(cairoTime(10, 22), withLocation = true)
        val apps = appsPageState()
        val entries = apps.pages.single()
        val pages = apps.copy(pages = listOf(entries.take(9), entries.drop(9)))
        audit(
            listOf(
                "home_today" to { Themed(today.settings, reduceMotion = true) { HomeScreen(today, callbacks, 0) } },
                "home_apps_page" to { Themed(apps.settings, reduceMotion = true) { HomeScreen(apps, callbacks, 0, initialPage = 1) } },
                "home_edit_mode" to { Themed(apps.settings, reduceMotion = true) { HomeScreen(apps, callbacks, 0, editing = true, initialPage = 1) } },
                "home_page_overview" to { Themed(pages.settings, reduceMotion = true) { HomeScreen(pages, callbacks, 0, initialPage = 1, overview = true) } },
            ),
        )
    }

    @Test
    fun library() = audit(
        listOf(
            "library_categories" to { Themed(reduceMotion = true) { Library(libraryState()) } },
            "library_alphabetical" to { Themed(reduceMotion = true) { Library(libraryState(mode = LibraryMode.ALPHABETICAL)) } },
            "library_search" to { Themed(reduceMotion = true) { Library(libraryState(query = "ال")) } },
            "library_search_sources" to { Themed(reduceMotion = true) { Library(Searches.notes()) } },
        ),
    )

    @Test
    fun settings_pages() {
        val settings = NoorSettings(prayer = PrayerSettings(location = cairo))
        audit(
            (SettingsPage.entries - HILT_PAGES).map { page ->
                "settings_${page.name.lowercase()}" to @Composable {
                    val vm = settingsViewModel(settings)
                    Themed(settings, reduceMotion = true) { SettingsRoute(startPage = page, appVersion = Shots.VERSION, onFinish = {}, viewModel = vm) }
                }
            },
        )
    }

    private companion object {
        /** Pages that make their own view model through Hilt; their content is checked in their own tests. */
        val HILT_PAGES = setOf(SettingsPage.PrayerAlerts, SettingsPage.ControlCenter, SettingsPage.ControlCenterApps, SettingsPage.Backup)
    }

    @Test
    fun islamic_center() {
        val time = FakeTimeSource(ZonedDateTime.of(2026, 12, 4, 10, 22, 0, 0, ZoneId.of("Africa/Cairo")))
        val settings = NoorSettings(prayer = PrayerSettings(location = cairo))
        val repository = FakeSettingsRepository(settings)
        val hijri = JavaTimeHijriConverter()
        val quran = AssetQuranRepository(DiskAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
        runBlocking { quran.saveProgress(AyahRef(18, 10)) }
        val islamic = IslamicViewModel(repository, PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri), quran, hijri, time)
        val reading = QuranViewModel(quran)
        val adhkar = AdhkarViewModel(AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined))
        val tasbih = TasbihViewModel(RoomTasbihRepository(db.tasbihDao(), time), repository, CoroutineScope(Dispatchers.Unconfined))
        val scheduler = object : PrayerAlertScheduler {
            override suspend fun reschedule(after: Instant?): PrayerAlert? = null
            override fun precision() = AlertPrecision.APPROXIMATE
        }
        val prayers = PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri)
        val alerts = PrayerAlertsViewModel(repository, scheduler, PrayerNotifier(context, repository, prayers, time))
        fun page(content: @Composable () -> Unit): @Composable () -> Unit = { Themed(settings, reduceMotion = true) { content() } }
        audit(
            listOf(
                "islamic_hub" to page { HubPage(navigate = {}, onBack = {}, onOpenSettings = {}, viewModel = islamic) },
                "islamic_prayers" to page { PrayersPage(onBack = {}, onOpenSettings = {}, viewModel = islamic) },
                "islamic_quran_index" to page { QuranIndexPage(navigate = {}, onBack = {}, viewModel = reading) },
                "islamic_reader" to page { ReaderPage(surah = 67, startAyah = 1, onBack = {}, onOpenSurah = {}, viewModel = reading, islamic = islamic) },
                "islamic_adhkar" to page { AdhkarIndexPage(navigate = {}, onBack = {}, viewModel = adhkar) },
                "islamic_adhkar_chapter" to page { AdhkarChapterPage(id = 27, onBack = {}, onShowAll = {}, viewModel = adhkar) },
                "islamic_adhkar_missing" to page { AdhkarChapterPage(id = 9_999, onBack = {}, onShowAll = {}, viewModel = adhkar) },
                "islamic_tasbih" to page { TasbihPage(onBack = {}, viewModel = tasbih) },
                "islamic_calendar" to page { CalendarPage(onBack = {}, onOpenSettings = {}, viewModel = islamic) },
                "islamic_qibla" to page { QiblaPage(onBack = {}, onOpenSettings = {}, viewModel = islamic, previewHeading = 121f) },
                "islamic_night" to page { NightPage(onBack = {}, viewModel = islamic) },
                "settings_prayer_alerts" to page { PrayerAlertsPage(onOpenLocation = {}, viewModel = alerts) },
            ),
        )
    }
}
