package com.noor.launcher

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.room.Room
import com.github.takahirom.roborazzi.captureRoboImage
import com.noor.launcher.Shots.cairo
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.data.islamic.RoomTasbihRepository
import com.noor.launcher.core.data.prayer.AlertPrecision
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.model.IslamicSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The Islamic Center, rendered with the texts NOOR really ships (read from the source tree, as the
 * APK reads its assets) and the real repositories over an in-memory database.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class IslamicScreenshotTest {

    private val context = RuntimeEnvironment.getApplication()
    // Queries run on the calling thread, so a screen is complete when it is captured.
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val hijri = JavaTimeHijriConverter()
    private val settings = NoorSettings(prayer = PrayerSettings(location = cairo))

    @After
    fun tearDown() = db.close()

    private fun time(hour: Int, minute: Int) = FakeTimeSource(ZonedDateTime.of(2026, 12, 4, hour, minute, 0, 0, ZoneId.of("Africa/Cairo")))

    private fun quran(time: FakeTimeSource) = AssetQuranRepository(DiskAssets, db.quranUserDao(), time, Dispatchers.Unconfined)

    private fun islamic(settings: NoorSettings = this.settings, time: FakeTimeSource = time(10, 22)): IslamicViewModel {
        val repository = FakeSettingsRepository(settings)
        val quran = quran(time)
        runBlocking { quran.saveProgress(AyahRef(18, 10)) }
        return IslamicViewModel(repository, PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri), quran, hijri, time)
    }

    private fun shot(name: String, settings: NoorSettings = this.settings, content: @Composable () -> Unit) {
        captureRoboImage("src/test/screenshots/$name.png") { Themed(settings) { content() } }
    }

    @Test
    fun hub() {
        val vm = islamic()
        shot("islamic_hub_ar") { HubPage(navigate = {}, onBack = {}, onOpenSettings = {}, viewModel = vm) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun hub_english() {
        val vm = islamic()
        shot("islamic_hub_en") { HubPage(navigate = {}, onBack = {}, onOpenSettings = {}, viewModel = vm) }
    }

    /** The day's six times with the next prayer marked; alerts are on, so each prayer has its bell. */
    @Test
    fun prayers() {
        val withAlerts = settings.copy(prayer = settings.prayer.copy(alerts = PrayerAlerts(masterEnabled = true, enabled = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB))))
        val vm = islamic(withAlerts, time(15, 10))
        shot("islamic_prayers_ar", withAlerts) { PrayersPage(onBack = {}, onOpenSettings = {}, viewModel = vm) }
    }

    @Test
    fun quran_index() {
        val time = time(10, 22)
        val quran = quran(time)
        runBlocking { quran.saveProgress(AyahRef(18, 10)) }
        val vm = QuranViewModel(quran)
        shot("islamic_quran_index_ar") { QuranIndexPage(navigate = {}, onBack = {}, viewModel = vm) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun quran_index_english() {
        val vm = QuranViewModel(quran(time(10, 22)))
        shot("islamic_quran_index_en") { QuranIndexPage(navigate = {}, onBack = {}, viewModel = vm) }
    }

    /** Al-Mulk from its first ayah: the surah's frame, the Basmala as its heading, then the text. */
    @Test
    fun reader() {
        val time = time(10, 22)
        val vm = QuranViewModel(quran(time))
        val islamic = islamic(time = time)
        shot("islamic_reader_ar") { ReaderPage(surah = 67, startAyah = 1, onBack = {}, onOpenSurah = {}, viewModel = vm, islamic = islamic) }
    }

    @Test
    fun adhkar() {
        val vm = AdhkarViewModel(AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined))
        shot("islamic_adhkar_ar") { AdhkarIndexPage(navigate = {}, onBack = {}, viewModel = vm) }
    }

    /** Morning and evening adhkar (Hisn al-Muslim, chapter 27). */
    @Test
    fun adhkar_chapter() {
        val vm = AdhkarViewModel(AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined))
        shot("islamic_adhkar_chapter_ar") { AdhkarChapterPage(id = 27, onBack = {}, viewModel = vm) }
    }

    /** In English each dhikr adds the source's transliteration and translation. */
    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun adhkar_chapter_english() {
        val vm = AdhkarViewModel(AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined))
        shot("islamic_adhkar_chapter_en") { AdhkarChapterPage(id = 27, onBack = {}, viewModel = vm) }
    }

    @Test
    fun tasbih() {
        val time = time(10, 22)
        val tasbih = RoomTasbihRepository(db.tasbihDao(), time)
        runBlocking { tasbih.save(TasbihPhrase.SUBHAN_ALLAH, TasbihState(count = 21, target = 33, total = 1254)) }
        val chosen = settings.copy(islamic = IslamicSettings(tasbihPhrase = TasbihPhrase.SUBHAN_ALLAH.id))
        val vm = TasbihViewModel(tasbih, FakeSettingsRepository(chosen), CoroutineScope(Dispatchers.Unconfined))
        shot("islamic_tasbih_ar", chosen) { TasbihPage(onBack = {}, viewModel = vm) }
    }

    @Test
    fun calendar() {
        val vm = islamic()
        shot("islamic_calendar_ar") { CalendarPage(onBack = {}, onOpenSettings = {}, viewModel = vm) }
    }

    /** Facing a little left of the Qibla from Cairo: the guide says how far to turn. */
    @Test
    fun qibla() {
        val vm = islamic()
        shot("islamic_qibla_ar") { QiblaPage(onBack = {}, onOpenSettings = {}, viewModel = vm, previewHeading = 121f) }
    }

    @Test
    fun night() {
        val vm = islamic(time = time(23, 40))
        shot("islamic_night_ar") { NightPage(onBack = {}, viewModel = vm) }
    }

    /** Alerts on, a reminder ten minutes before, and no exact-alarm permission yet. */
    @Test
    fun prayer_alerts() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val time = time(15, 10)
        val alerts = settings.copy(prayer = settings.prayer.copy(alerts = PrayerAlerts(masterEnabled = true, reminderMinutesBefore = 10)))
        val repository = FakeSettingsRepository(alerts)
        val prayers = PrayerRepository(repository, time, PrayerTimesCalculator(hijri), hijri)
        val maghrib = ZonedDateTime.of(2026, 12, 4, 16, 58, 0, 0, ZoneId.of("Africa/Cairo"))
        val scheduler = object : PrayerAlertScheduler {
            override suspend fun reschedule(after: Instant?) = PrayerAlert(Prayer.MAGHRIB, AlertKind.REMINDER, maghrib.minusMinutes(10), maghrib)
            override fun precision() = AlertPrecision.APPROXIMATE
        }
        val vm = PrayerAlertsViewModel(repository, scheduler, PrayerNotifier(context, repository, prayers, time))
        shot("settings_prayer_alerts_ar", alerts) {
            Column(Modifier.fillMaxSize().background(Noor.colors.background)) {
                NoorTopBar("تنبيهات الصلاة", onBack = {}, backLabel = "رجوع")
                PrayerAlertsPage(onOpenLocation = {}, viewModel = vm)
            }
        }
    }

    /** The bundled texts, read from the source tree as the APK reads its assets. */
    private object DiskAssets : IslamicAssets {
        private val dir: File by lazy {
            val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
            File(root, "core/data/src/main/assets/islamic")
        }

        override fun read(name: String): String = File(dir, name).readText()
    }
}
