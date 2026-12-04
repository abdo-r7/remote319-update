package com.noor.launcher.core.data

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.alarm.AlarmChannels
import com.noor.launcher.core.data.alarm.AlarmClock
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmIntents
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.AlarmPlanner
import com.noor.launcher.core.data.alarm.AlarmSlot
import com.noor.launcher.core.data.alarm.AlarmVault
import com.noor.launcher.core.data.alarm.RingPurpose
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.WorkAlarm
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The alarm engine against Android's real alarm and notification services (Robolectric), with the
 * prayer times NOOR computes for Cairo: what is armed, what rings, what is reported missed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmEngineTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val cairoZone = ZoneId.of("Africa/Cairo")
    private val cairo = PrayerLocation("Cairo", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val prayerSettings = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)
    private val time = FakeTimeSource() // Thursday 2026-12-03 10:22, Cairo
    private val settings = FakeSettingsRepository(
        NoorSettings(prayer = prayerSettings, alarms = AlarmSettings(fajr = FajrAlarm(enabled = true, wakeCheckMinutes = 5))),
    )
    private val hijri = JavaTimeHijriConverter()
    private val calculator = PrayerTimesCalculator(hijri)
    private val prayers = PrayerRepository(settings, time, calculator, hijri)
    private val vault = AlarmVault(context)
    private val clock = AlarmClock(context)
    private val notifier = AlarmNotifier(context, vault)
    private val engine = AlarmEngine(context, settings, prayers, clock, vault, notifier, time)

    private fun prayerAt(date: LocalDate, prayer: Prayer): ZonedDateTime =
        checkNotNull(checkNotNull(calculator.compute(date, cairo, prayerSettings))[prayer])

    /** Friday 4 December's Fajr in Cairo, as NOOR computes it. */
    private val fajrFriday: ZonedDateTime = prayerAt(LocalDate.of(2026, 12, 4), Prayer.FAJR)

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        ShadowAlarmManager.reset()
        File(context.createDeviceProtectedStorageContext().noBackupFilesDir, "alarms").deleteRecursively()
    }

    private fun armed() = shadowOf(alarmManager).scheduledAlarms

    private fun posted(): List<Notification> = shadowOf(notifications).allNotifications

    private fun startedRings(): List<RingSpec> = generateSequence { shadowOf(context).nextStartedService }
        .filter { it.action == AlarmIntents.ACTION_RING }
        .mapNotNull { RingSpec.fromJson(it.getStringExtra(AlarmIntents.EXTRA_SPEC)) }
        .toList()

    private fun fajrRing(): RingSpec = checkNotNull(vault.read().upcoming[AlarmKind.FAJR]).first()

    @Test
    fun `the next Fajr is armed as an alarm clock at its exact minute`() = runTest {
        engine.reschedule()
        val alarm = armed().single()
        assertThat(alarm.triggerAtMs).isEqualTo(fajrFriday.toInstant().toEpochMilli())
        // An alarm clock: shown in the status bar and on the lock screen, exact while the phone sleeps.
        assertThat(alarm.alarmClockInfo).isNotNull()
        assertThat(alarmManager.nextAlarmClock.triggerTime).isEqualTo(fajrFriday.toInstant().toEpochMilli())
        // Three days are kept ahead in the vault for a restart before the first unlock.
        assertThat(vault.read().upcoming.getValue(AlarmKind.FAJR)).hasSize(3)
    }

    @Test
    fun `an alarm turned off is no longer armed`() = runTest {
        engine.reschedule()
        settings.update { it.copy(alarms = it.alarms.copy(fajr = it.alarms.fajr.copy(enabled = false))) }
        engine.reschedule()
        assertThat(armed()).isEmpty()
        assertThat(vault.read().upcoming).isEmpty()
    }

    @Test
    fun `without the exact permission alarms are still set, never early`() = runTest {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        engine.reschedule()
        val alarm = armed().single()
        assertThat(alarm.alarmClockInfo).isNull()
        assertThat(alarm.triggerAtMs).isEqualTo(fajrFriday.toInstant().toEpochMilli())
    }

    @Test
    fun `a ring delivered twice rings once, and the next day is armed`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        time.set(fajrFriday)
        engine.onFired(ring)
        engine.onFired(ring)
        assertThat(startedRings()).containsExactly(ring)
        assertThat(vault.read().handled[AlarmSlot.RING_FAJR]).isEqualTo(ring.at)
        val saturday = prayerAt(LocalDate.of(2026, 12, 5), Prayer.FAJR)
        assertThat(armed().single().triggerAtMs).isEqualTo(saturday.toInstant().toEpochMilli())
    }

    @Test
    fun `a ring delivered more than ten minutes late is reported missed, not rung`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        time.set(fajrFriday.plusMinutes(AlarmPlanner.LATE_LIMIT_MINUTES + 1))
        engine.onFired(ring)
        assertThat(startedRings()).isEmpty()
        assertThat(posted().single().channelId).isEqualTo(AlarmChannels.MISSED)
    }

    @Test
    fun `a snooze is armed for its minutes and shown`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        time.set(fajrFriday)
        val snoozed = checkNotNull(engine.snooze(ring, auto = false))
        assertThat(snoozed.purpose).isEqualTo(RingPurpose.SNOOZE)
        assertThat(snoozed.at).isEqualTo(fajrFriday.plusMinutes(5).toInstant().toEpochMilli())
        assertThat(snoozed.snoozesUsed).isEqualTo(1)
        assertThat(vault.read().pending).containsExactly(snoozed)
        assertThat(armed().map { it.triggerAtMs }).contains(snoozed.at)
        assertThat(posted().single().channelId).isEqualTo(AlarmChannels.SNOOZED)
    }

    @Test
    fun `no snooze ends past the quarter hour before sunrise`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        val deadline = checkNotNull(ring.snoozeDeadline)
        time.set(ZonedDateTime.ofInstant(Instant.ofEpochMilli(deadline), cairoZone).minusMinutes(2))
        assertThat(engine.snooze(ring, auto = false)).isNull()
        assertThat(vault.read().pending).isEmpty()
    }

    @Test
    fun `after Fajr is stopped NOOR asks, and an answer stops the second ring`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        time.set(fajrFriday.plusMinutes(1))
        engine.dismissed(ring)
        val prompt = vault.read().pending.single()
        assertThat(prompt.purpose).isEqualTo(RingPurpose.WAKE_PROMPT)
        assertThat(prompt.at).isEqualTo(fajrFriday.plusMinutes(6).toInstant().toEpochMilli())

        time.set(fajrFriday.plusMinutes(6))
        engine.onFired(prompt)
        assertThat(posted().single().channelId).isEqualTo(AlarmChannels.WAKE_CHECK)
        val again = vault.read().pending.single()
        assertThat(again.purpose).isEqualTo(RingPurpose.WAKE_RING)
        assertThat(again.at).isEqualTo(fajrFriday.plusMinutes(7).toInstant().toEpochMilli())

        engine.wakeConfirmed()
        assertThat(vault.read().pending).isEmpty()
        assertThat(armed().map { it.triggerAtMs }).doesNotContain(again.at)
    }

    @Test
    fun `the work alarm asks nothing after it is stopped`() = runTest {
        settings.update { it.copy(alarms = AlarmSettings(work = WorkAlarm(enabled = true))) }
        engine.reschedule()
        val ring = checkNotNull(vault.read().upcoming[AlarmKind.WORK]).first()
        engine.dismissed(ring)
        assertThat(vault.read().pending).isEmpty()
    }

    @Test
    fun `before the first unlock the vault arms the alarms again`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        // A restart: Android forgot the alarm, and the settings stay locked until the first unlock.
        shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        settings.update { it.copy(alarms = AlarmSettings()) }
        ShadowAlarmManager.reset()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        engine.restore()
        assertThat(armed().single().triggerAtMs).isEqualTo(ring.at)
    }

    @Test
    fun `after a restart the alarm due while the phone was off rings if it is on time`() = runTest {
        engine.reschedule()
        val ring = fajrRing()
        time.set(fajrFriday.plusMinutes(4))
        engine.restore()
        assertThat(startedRings()).containsExactly(ring)
        assertThat(posted()).isEmpty()
        // The next one is armed, and a second restart does not ring the same alarm again.
        engine.restore()
        assertThat(startedRings()).isEmpty()
    }

    @Test
    fun `a preview rings now with the real countdowns and arms nothing`() = runTest {
        time.set(ZonedDateTime.of(2026, 12, 3, 21, 0, 0, 0, cairoZone))
        engine.preview(AlarmKind.FAJR)
        val preview = startedRings().single()
        assertThat(preview.purpose).isEqualTo(RingPurpose.PREVIEW)
        assertThat(preview.at).isEqualTo(time.now().toInstant().toEpochMilli())
        // Sunrise keeps its distance from Fajr, so the ring screen counts down as it will.
        val sunrise = prayerAt(LocalDate.of(2026, 12, 4), Prayer.SUNRISE)
        assertThat(checkNotNull(preview.sunrise) - preview.at).isEqualTo(sunrise.toInstant().toEpochMilli() - fajrFriday.toInstant().toEpochMilli())
        assertThat(preview.snoozeBlock(preview.at)).isNull()
        assertThat(armed()).isEmpty()
    }
}
