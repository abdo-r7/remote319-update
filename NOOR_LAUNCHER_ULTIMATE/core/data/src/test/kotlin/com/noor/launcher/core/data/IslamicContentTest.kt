package com.noor.launcher.core.data

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.data.islamic.RoomTasbihRepository
import com.noor.launcher.core.data.prayer.AlarmPrayerAlertScheduler
import com.noor.launcher.core.data.prayer.AlertPrecision
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.tasbih.TasbihCounter
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/** Reads the bundled files straight from the source tree, as the APK would from its assets. */
private object DiskIslamicAssets : IslamicAssets {
    private val dir: File by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        File(root, "core/data/src/main/assets/islamic")
    }
    override fun read(name: String): String = File(dir, name).readText()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IslamicContentTest {
    private lateinit var db: NoorDatabase
    private val cairo = ZoneId.of("Africa/Cairo")
    private val time = FakeTimeSource(ZonedDateTime.of(2026, 12, 4, 10, 0, 0, 0, cairo))

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NoorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun quran() = AssetQuranRepository(DiskIslamicAssets, db.quranUserDao(), time, Dispatchers.Unconfined)

    @Test
    fun `a surah loads with its bismillah as a heading`() = runTest {
        val repo = quran()
        val kahf = repo.surah(18)
        assertThat(kahf).hasSize(110)
        assertThat(kahf.first().ref).isEqualTo(AyahRef(18, 1))
        assertThat(kahf.first().text).doesNotContain(repo.bismillah())
        assertThat(repo.surah(1).first().text).isEqualTo(repo.bismillah())
    }

    @Test
    fun `search finds ayahs by words, ignoring diacritics, hamza forms and order`() = runTest {
        val repo = quran()
        val kursi = repo.search("الحي القيوم لا تأخذه سنه")
        assertThat(kursi.map { it.ref }).containsExactly(AyahRef(2, 255))
        // Without hamza and with taa marbuta written as haa: still found.
        assertThat(repo.search("قل هو الله احد").map { it.ref }).contains(AyahRef(112, 1))
        assertThat(repo.search("الصمد").map { it.ref }).containsExactly(AyahRef(112, 2))
        // Two letters are too few to search the whole Quran.
        assertThat(repo.search("قل")).isEmpty()
        assertThat(repo.search("رب", limit = 5)).isEmpty()
        assertThat(repo.search("الرحمن", limit = 5)).hasSize(5)
    }

    @Test
    fun `reading progress and bookmarks are kept`() = runTest {
        val repo = quran()
        assertThat(repo.progress.first()).isNull()
        repo.saveProgress(AyahRef(36, 12))
        repo.saveProgress(AyahRef(36, 13))
        assertThat(repo.progress.first()).isEqualTo(AyahRef(36, 13))
        repo.setBookmarked(AyahRef(2, 255), true)
        repo.setBookmarked(AyahRef(2, 255), true) // twice: still one
        repo.setBookmarked(AyahRef(18, 10), true)
        assertThat(repo.bookmarks.first()).containsExactly(AyahRef(2, 255), AyahRef(18, 10))
        repo.setBookmarked(AyahRef(2, 255), false)
        assertThat(repo.bookmarks.first()).containsExactly(AyahRef(18, 10))
    }

    @Test
    fun `adhkar chapters load and search by title in either language`() = runTest {
        val repo = AssetAdhkarRepository(DiskIslamicAssets, Dispatchers.Unconfined)
        assertThat(repo.chapters()).hasSize(132)
        assertThat(repo.chapter(28)!!.arabicTitle).isEqualTo("أذكار النوم")
        assertThat(repo.searchChapters("السفر").map { it.id }).contains(96)
        assertThat(repo.searchChapters("اذكار الصباح").map { it.id }).containsExactly(27)
        assertThat(repo.searchChapters("sleeping").map { it.id }).contains(28)
        assertThat(repo.searchChapters("   ")).isEmpty()
    }

    @Test
    fun `each tasbih phrase keeps its own count, target and total`() = runTest {
        val repo = RoomTasbihRepository(db.tasbihDao(), time)
        assertThat(repo.observe(TasbihPhrase.SUBHAN_ALLAH).first()).isEqualTo(TasbihState())
        var state = TasbihState(target = 33)
        repeat(34) { state = TasbihCounter.tap(state).first }
        repo.save(TasbihPhrase.SUBHAN_ALLAH, state)
        repo.save(TasbihPhrase.ALHAMDULILLAH, TasbihState(count = 2, target = 100, total = 2))
        assertThat(repo.observe(TasbihPhrase.SUBHAN_ALLAH).first()).isEqualTo(TasbihState(count = 1, target = 33, total = 34))
        assertThat(repo.observe(TasbihPhrase.ALHAMDULILLAH).first().target).isEqualTo(100)
    }

    // Prayer alerts -------------------------------------------------------------------------------

    private val location = PrayerLocation("Cairo", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)

    private fun scheduler(alerts: PrayerAlerts): Pair<AlarmPrayerAlertScheduler, AlarmManager> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = FakeSettingsRepository(
            NoorSettings(prayer = PrayerSettings(location = location, method = PrayerMethod.EGYPTIAN, alerts = alerts)),
        )
        val hijri = JavaTimeHijriConverter()
        val prayers = PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri)
        return AlarmPrayerAlertScheduler(context, settings, prayers, time) to context.getSystemService(AlarmManager::class.java)
    }

    @Test
    fun `the next alert is set as one alarm and cancelled when alerts are off`() = runTest {
        val (on, alarms) = scheduler(PrayerAlerts(masterEnabled = true))
        val next = on.reschedule()!!
        assertThat(next.prayer).isEqualTo(Prayer.DHUHR)
        val scheduled = shadowOf(alarms).scheduledAlarms
        assertThat(scheduled).hasSize(1)
        assertThat(scheduled.single().triggerAtMs).isEqualTo(next.at.toInstant().toEpochMilli())
        @Suppress("DEPRECATION") // Robolectric shows a scheduled alarm's PendingIntent only through this field.
        val intent = shadowOf(scheduled.single().operation).savedIntent
        assertThat(intent.action).isEqualTo(AlarmPrayerAlertScheduler.ACTION_PRAYER_ALERT)
        assertThat(intent.`package`).isEqualTo(ApplicationProvider.getApplicationContext<Context>().packageName)
        assertThat(AlarmPrayerAlertScheduler.alertFrom(intent)).isEqualTo(next)

        // Rescheduling replaces the alarm, never adds a second one.
        on.reschedule()
        assertThat(shadowOf(alarms).scheduledAlarms).hasSize(1)

        val (off, _) = scheduler(PrayerAlerts(masterEnabled = false))
        assertThat(off.reschedule()).isNull()
        assertThat(shadowOf(alarms).scheduledAlarms).isEmpty()
    }

    @Test
    fun `after an alert fires the next one is planned, not the same one again`() = runTest {
        val (scheduler, _) = scheduler(PrayerAlerts(masterEnabled = true, enabled = setOf(Prayer.DHUHR, Prayer.ASR), reminderMinutesBefore = 10))
        val reminder = scheduler.reschedule()!!
        assertThat(reminder.kind).isEqualTo(AlertKind.REMINDER)
        // The alarm fires a moment early by the clock: the same alert is not planned again.
        time.set(reminder.at.minusSeconds(2))
        val adhan = scheduler.reschedule(after = reminder.at.toInstant())!!
        assertThat(adhan.kind).isEqualTo(AlertKind.PRAYER_TIME)
        assertThat(adhan.prayer).isEqualTo(Prayer.DHUHR)
        time.set(adhan.at)
        assertThat(scheduler.reschedule(after = adhan.at.toInstant())!!.prayer).isEqualTo(Prayer.ASR)
    }

    @Test
    fun `without the alarms permission alerts are approximate`() {
        val (scheduler, alarms) = scheduler(PrayerAlerts(masterEnabled = true))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertThat(scheduler.precision()).isEqualTo(AlertPrecision.APPROXIMATE)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertThat(scheduler.precision()).isEqualTo(AlertPrecision.EXACT)
        assertThat(alarms).isNotNull()
    }
}
