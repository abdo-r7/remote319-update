package com.noor.launcher.core.data

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.prayer.PrayerAlertChannels
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrayerNotifierTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val cairo = PrayerLocation("Cairo", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val time = FakeTimeSource() // Thursday 2026-12-03 10:22, Cairo
    private val settings = FakeSettingsRepository(
        NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN, alerts = PrayerAlerts(masterEnabled = true))),
    )
    private val hijri = JavaTimeHijriConverter()
    private val notifier = PrayerNotifier(context, settings, PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), time)

    private val dhuhr = ZonedDateTime.of(2026, 12, 3, 11, 44, 0, 0, ZoneId.of("Africa/Cairo"))

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Before
    fun allow() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `the prayer channel alerts and the reminder channel is quieter`() {
        notifier.ensureChannels()
        assertThat(manager.getNotificationChannel(PrayerAlertChannels.PRAYER_TIME).importance).isEqualTo(NotificationManager.IMPORTANCE_HIGH)
        assertThat(manager.getNotificationChannel(PrayerAlertChannels.REMINDER).importance).isEqualTo(NotificationManager.IMPORTANCE_DEFAULT)
        assertThat(manager.getNotificationChannel(PrayerAlertChannels.PRAYER_TIME).canShowBadge()).isFalse()
    }

    @Test
    fun `a prayer's alert names it, with its time and place, and opens the prayer times`() = runTest {
        assertThat(notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.PRAYER_TIME, dhuhr, dhuhr))).isTrue()
        val alert = posted().single()
        assertThat(alert.channelId).isEqualTo(PrayerAlertChannels.PRAYER_TIME)
        assertThat(alert.title).isEqualTo("It's time for Dhuhr")
        assertThat(alert.text).isEqualTo("11:44 AM · Cairo")
        assertThat(alert.`when`).isEqualTo(dhuhr.toInstant().toEpochMilli())
        val opens = shadowOf(alert.contentIntent).savedIntent
        assertThat(opens.component?.className).isEqualTo(NoorScreens.ISLAMIC_ACTIVITY)
        assertThat(opens.getStringExtra(NoorScreens.EXTRA_ISLAMIC_DESTINATION)).isEqualTo(NoorScreens.ISLAMIC_PRAYERS)
    }

    @Test
    fun `on Friday the noon prayer is Jumu'ah`() = runTest {
        val friday = dhuhr.plusDays(1)
        notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.PRAYER_TIME, friday, friday))
        assertThat(posted().single().title).isEqualTo("It's time for Jumu'ah")
    }

    @Test
    fun `a reminder counts the minutes, and the prayer's own alert replaces it`() = runTest {
        notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.REMINDER, dhuhr.minusMinutes(10), dhuhr))
        val reminder = posted().single()
        assertThat(reminder.channelId).isEqualTo(PrayerAlertChannels.REMINDER)
        assertThat(reminder.title).isEqualTo("Dhuhr in 10 minutes")

        notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.PRAYER_TIME, dhuhr, dhuhr))
        assertThat(posted().map { it.channelId }).containsExactly(PrayerAlertChannels.PRAYER_TIME)
    }

    @Test
    @Config(qualifiers = "ar")
    fun `in Arabic the count agrees with the number`() = runTest {
        notifier.show(PrayerAlert(Prayer.ASR, AlertKind.REMINDER, dhuhr.minusMinutes(10), dhuhr))
        assertThat(posted().single().title).isEqualTo("صلاة العصر بعد 10 دقائق")
        notifier.show(PrayerAlert(Prayer.MAGHRIB, AlertKind.REMINDER, dhuhr.minusMinutes(15), dhuhr))
        assertThat(posted().map { it.title }).contains("صلاة المغرب بعد 15 دقيقة")
        notifier.show(PrayerAlert(Prayer.ISHA, AlertKind.PRAYER_TIME, dhuhr, dhuhr))
        assertThat(posted().map { it.title }).contains("حان وقت صلاة العشاء")
    }

    @Test
    fun `nothing is shown while notifications are off`() = runTest {
        shadowOf(manager).setNotificationsEnabled(false)
        assertThat(notifier.canNotify()).isFalse()
        assertThat(notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.PRAYER_TIME, dhuhr, dhuhr))).isFalse()
        assertThat(notifier.showTest()).isFalse()
        assertThat(posted()).isEmpty()
    }

    @Test
    fun `nothing is shown without the notification permission`() = runTest {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(notifier.canNotify()).isFalse()
        assertThat(notifier.show(PrayerAlert(Prayer.DHUHR, AlertKind.PRAYER_TIME, dhuhr, dhuhr))).isFalse()
        assertThat(posted()).isEmpty()
    }

    @Test
    fun `the test alert names the real next prayer`() = runTest {
        assertThat(notifier.showTest()).isTrue()
        val test = posted().single()
        assertThat(test.channelId).isEqualTo(PrayerAlertChannels.PRAYER_TIME)
        assertThat(test.title).isEqualTo("Test alert from NOOR")
        assertThat(test.text).startsWith("This is how a prayer alert looks. Next: Dhuhr, ")
    }

    @Test
    fun `without a location the test alert says so instead of naming a prayer`() = runTest {
        settings.update { it.copy(prayer = it.prayer.copy(location = null)) }
        notifier.showTest()
        assertThat(posted().single().text).isEqualTo("This is how a prayer alert looks. Set your location to see the next prayer.")
    }
}
