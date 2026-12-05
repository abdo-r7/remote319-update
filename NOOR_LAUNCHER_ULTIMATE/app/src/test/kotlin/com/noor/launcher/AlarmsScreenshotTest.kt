@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.core.data.alarm.AlarmClock
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.AlarmVault
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.JumuahAlarm
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WorkAlarm
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.feature.alarms.AlarmsRoute
import com.noor.launcher.feature.alarms.AlarmsViewModel
import com.noor.launcher.feature.alarms.R
import com.noor.launcher.feature.alarms.ring.AlarmRingRoute
import com.noor.launcher.feature.alarms.ring.AlarmRingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * NOOR's alarms from their real view models and engine: every time on these screens is planned by
 * the engine from the prayer times NOOR computes for Cairo, and every verse and dhikr comes from
 * the bundled Quran and Hisn al-Muslim. Thursday 3 December 2026, 10:22 in Cairo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi", shadows = [FullScreenAllowed::class])
class AlarmsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val time = FakeTimeSource(cairoTime(10, 22))
    private val noorSettings = NoorSettings(
        prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN),
        alarms = AlarmSettings(
            fajr = FajrAlarm(enabled = true),
            jumuah = JumuahAlarm(enabled = true, kahfReminderAt = 9 * 60),
            work = WorkAlarm(enabled = true, timeOfDay = 7 * 60 + 30),
            bedtimeHours = 7,
        ),
    )
    private val settings = FakeSettingsRepository(noorSettings)
    private val hijri = JavaTimeHijriConverter()
    private val prayers = PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri)
    private val vault = AlarmVault(context)
    private val clock = AlarmClock(context)
    private val notifier = AlarmNotifier(context, vault)
    private val engine = AlarmEngine(context, settings, prayers, clock, vault, notifier, time)
    private val ringing = AlarmRinging()

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Robolectric starts with the alarm volume at zero, which the list would warn about.
        context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, ALARM_VOLUME, 0)
    }

    @After
    fun tearDown() {
        ShadowAlarmManager.reset()
        db.close()
        File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "alarms").deleteRecursively()
    }

    private fun showAlarms(start: AlarmKind? = null) {
        val viewModel = AlarmsViewModel(context, settings, prayers, engine, notifier, clock, ringing, time, Dispatchers.Unconfined)
        compose.setContent {
            Themed(settings.current) { AlarmsRoute(start = start, onBack = {}, onOpenSettings = {}, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    /** The next ring of [kind] as the engine arms it, with the clock set to the moment it rings. */
    private fun ringOf(kind: AlarmKind, edit: (AlarmSettings) -> AlarmSettings = { it }): RingSpec {
        runBlocking {
            settings.update { it.copy(alarms = edit(it.alarms)) }
            engine.reschedule()
        }
        val spec = checkNotNull(vault.read().upcoming[kind]).first()
        time.set(ZonedDateTime.ofInstant(Instant.ofEpochMilli(spec.at), ZoneId.of(spec.zone)))
        return spec
    }

    private fun showRing(initial: RingSpec?) {
        val quran = AssetQuranRepository(DiskAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
        val adhkar = AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined)
        val viewModel = AlarmRingViewModel(ringing, quran, adhkar, time)
        compose.setContent {
            Themed(settings.current) { AlarmRingRoute(initialSpec = initial, onFinish = {}, onOpenIslamic = {}, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
        compose.assertAccessible(name)
    }

    /** The three alarms on: Fajr leads, as the soonest; the Jumu'ah alarm before tomorrow's adhan. */
    @Test
    fun list() {
        showAlarms()
        shot("alarms_list_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun list_english() {
        showAlarms()
        shot("alarms_list_en")
    }

    /** What stops an alarm from ringing as it should, said plainly with the way to fix it. */
    @Test
    fun list_with_notifications_off() {
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        showAlarms()
        shot("alarms_warnings_ar")
    }

    /** The Fajr alarm's page: when it rings, around the adhan, and on which days. */
    @Test
    fun fajr_page() {
        showAlarms(AlarmKind.FAJR)
        shot("alarms_fajr_ar")
    }

    /** The work alarm's page: its time on the wheel and the region's work week. */
    @Test
    fun work_page() {
        showAlarms(AlarmKind.WORK)
        shot("alarms_work_ar")
    }

    /** Fajr ringing: the tathwib of the Fajr adhan and how long until sunrise. */
    @Test
    fun fajr_ringing() {
        showRing(ringOf(AlarmKind.FAJR))
        shot("alarm_ring_fajr_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun fajr_ringing_english() {
        showRing(ringOf(AlarmKind.FAJR))
        shot("alarm_ring_fajr_en")
    }

    /** The Jumu'ah alarm: the countdown to the adhan and al-Jumu'ah 62:9 from the bundled Quran. */
    @Test
    fun jumuah_ringing() {
        showRing(ringOf(AlarmKind.JUMUAH))
        shot("alarm_ring_jumuah_ar")
    }

    /** The work alarm on Sunday morning, stopped by holding the button for three seconds. */
    @Test
    fun work_ringing_hold() {
        showRing(ringOf(AlarmKind.WORK) { it.copy(work = it.work.copy(challenge = AlarmChallenge.HOLD)) })
        shot("alarm_ring_work_ar")
    }

    /** "Solve to stop": three sums, a new one after a wrong answer. */
    @Test
    fun math_challenge() {
        showRing(ringOf(AlarmKind.FAJR) { it.copy(fajr = it.fajr.copy(challenge = AlarmChallenge.MATH)) })
        compose.onNodeWithText(context.getString(R.string.ring_stop)).performClick()
        shot("alarm_ring_math_ar")
    }

    /** Fajr stopped: the dhikr of waking up from Hisn al-Muslim, and NOOR's question to come. */
    @Test
    fun fajr_stopped() {
        val spec = ringOf(AlarmKind.FAJR)
        ringing.ended(spec, AlarmRinging.Ending.DISMISSED)
        showRing(null)
        shot("alarm_stopped_ar")
    }

    /** Snoozed: when it rings again. */
    @Test
    fun fajr_snoozed() {
        val spec = ringOf(AlarmKind.FAJR)
        ringing.ended(spec, AlarmRinging.Ending.SNOOZED, spec.snoozed(spec.at).at)
        showRing(null)
        shot("alarm_snoozed_ar")
    }
}

private const val ALARM_VOLUME = 5

/** Android 14+ may take full-screen alarms away; Robolectric has no switch for it, so it is allowed here. */
@Implements(NotificationManager::class)
class FullScreenAllowed : ShadowNotificationManager() {
    @Implementation(minSdk = 34)
    protected fun canUseFullScreenIntent(): Boolean = true
}
