package com.noor.launcher.core.data.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.R
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The notification channels of prayer alerts. The user picks their sounds in Android's settings. */
object PrayerAlertChannels {
    /** A prayer begins: heads-up, with the channel's sound. */
    const val PRAYER_TIME = "prayer_time"

    /** Some minutes before a prayer. */
    const val REMINDER = "prayer_reminder"
}

/** Shows prayer alerts as notifications. Nothing here runs unless an alarm NOOR set goes off. */
@Singleton
class PrayerNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val prayerRepository: PrayerRepository,
    private val time: TimeSource,
) {
    private val manager: NotificationManagerCompat get() = NotificationManagerCompat.from(context)

    /** Creates the channels, or renames them in the current language. Cheap: call at every start. */
    fun ensureChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(PrayerAlertChannels.PRAYER_TIME, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(context.getString(R.string.prayer_alert_channel_time))
                    .setDescription(context.getString(R.string.prayer_alert_channel_time_desc))
                    .setShowBadge(false)
                    .build(),
                NotificationChannelCompat.Builder(PrayerAlertChannels.REMINDER, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(R.string.prayer_alert_channel_reminder))
                    .setDescription(context.getString(R.string.prayer_alert_channel_reminder_desc))
                    .setShowBadge(false)
                    .build(),
            ),
        )
    }

    /** Whether a notification would show: the permission (Android 13+) and the app's own switch. */
    fun canNotify(): Boolean =
        manager.areNotificationsEnabled() &&
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                )

    /** Shows [alert]. False when notifications are not allowed. */
    suspend fun show(alert: PrayerAlert): Boolean {
        val settings = settingsRepository.settings.first()
        val texts = Texts(settings.appearance.numerals)
        val name = texts.name(alert.prayer, alert.isFriday)
        val place = settings.prayer.location?.name?.takeIf { it.isNotBlank() }
        val body = listOfNotNull(texts.time(alert.prayerTime), place).joinToString(" · ")
        return when (alert.kind) {
            AlertKind.PRAYER_TIME -> post(
                id = NOTIFICATION_PRAYER + alert.prayer.ordinal,
                channel = PrayerAlertChannels.PRAYER_TIME,
                title = context.getString(R.string.prayer_alert_time_title, name),
                text = body,
                shownAt = alert.prayerTime,
                timeout = PRAYER_TIME_TIMEOUT,
            )
            AlertKind.REMINDER -> {
                val minutes = Duration.between(alert.at, alert.prayerTime).toMinutes().toInt().coerceAtLeast(1)
                post(
                    // The same id as the prayer's own alert, which replaces the reminder when it comes.
                    id = NOTIFICATION_PRAYER + alert.prayer.ordinal,
                    channel = PrayerAlertChannels.REMINDER,
                    title = context.resources.getQuantityString(R.plurals.prayer_alert_reminder_title, minutes, texts.number(minutes), name),
                    text = body,
                    shownAt = alert.prayerTime,
                    timeout = Duration.between(time.now(), alert.prayerTime).coerceAtLeast(Duration.ofMinutes(1)),
                )
            }
        }
    }

    /** A sample alert on the prayer channel, naming the real next prayer. False when not allowed. */
    suspend fun showTest(): Boolean {
        if (!canNotify()) return false
        ensureChannels()
        val settings = settingsRepository.settings.first()
        val texts = Texts(settings.appearance.numerals)
        val next = (prayerRepository.state.first() as? PrayerState.Ready)?.next
        val text = if (next == null) {
            context.getString(R.string.prayer_alert_test_text_no_location)
        } else {
            context.getString(R.string.prayer_alert_test_text, texts.name(next.prayer, next.isFriday), texts.time(next.time))
        }
        return post(
            id = NOTIFICATION_TEST,
            channel = PrayerAlertChannels.PRAYER_TIME,
            title = context.getString(R.string.prayer_alert_test_title),
            text = text,
            shownAt = time.now(),
            timeout = TEST_TIMEOUT,
        )
    }

    // The permission is checked by canNotify() just before; a revoke in between throws, and is caught.
    @SuppressLint("MissingPermission")
    private fun post(id: Int, channel: String, title: String, text: String, shownAt: ZonedDateTime, timeout: Duration): Boolean {
        if (!canNotify()) return false
        ensureChannels()
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_PRAYERS,
            NoorScreens.islamic(context, NoorScreens.ISLAMIC_PRAYERS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_noor_prayer)
            .setColor(ContextCompat.getColor(context, R.color.noor_prayer_alert))
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(shownAt.toInstant().toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(open)
            .setTimeoutAfter(timeout.toMillis())
            .build()
        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Names and times in the app's language and the user's numerals. */
    private inner class Texts(private val numerals: NumeralStyle) {
        private val locale: Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        private val arabic = locale.language == ARABIC

        fun name(prayer: Prayer, friday: Boolean): String =
            if (arabic) prayer.arabicNameOn(friday) else prayer.englishNameOn(friday)

        fun time(at: ZonedDateTime): String {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
            return Numerals.format(at.format(DateTimeFormatter.ofPattern(pattern, locale)), numerals)
        }

        fun number(value: Int): String = Numerals.format(value.toString(), numerals)
    }

    private companion object {
        const val ARABIC = "ar"
        const val NOTIFICATION_PRAYER = 0x5A10
        const val NOTIFICATION_TEST = 0x5A1F
        const val REQUEST_OPEN_PRAYERS = 0x5A20
        val PRAYER_TIME_TIMEOUT: Duration = Duration.ofHours(1)
        val TEST_TIMEOUT: Duration = Duration.ofMinutes(10)
    }
}
