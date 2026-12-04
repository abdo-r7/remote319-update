package com.noor.launcher.core.data.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.data.R
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AlarmChallenge
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.NumeralStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The notification channels of NOOR's alarms. */
object AlarmChannels {
    /** The ringing alarm: full screen when the phone is locked, heads-up otherwise. Silent: the alarm plays its own sound. */
    const val RINGING = "alarm_ringing"
    const val SNOOZED = "alarm_snoozed"
    const val MISSED = "alarm_missed"

    /** "Are you up?" after Fajr: heads-up with a sound, as it must be heard. */
    const val WAKE_CHECK = "alarm_wake_check"
    const val REMINDERS = "alarm_reminders"
}

/**
 * Every notification of NOOR's alarms. Its texts use the numerals and clock the user chose, read
 * from [AlarmVault] so they are right before the first unlock too.
 */
@Singleton
class AlarmNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val vault: AlarmVault,
) {
    private val manager: NotificationManagerCompat get() = NotificationManagerCompat.from(context)

    /** Creates the channels, or renames them in the current language. Cheap: call at every start. */
    fun ensureChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                channel(AlarmChannels.RINGING, NotificationManagerCompat.IMPORTANCE_HIGH, R.string.alarm_channel_ringing, R.string.alarm_channel_ringing_desc)
                    .setSound(null, null)
                    .setVibrationEnabled(false)
                    .build(),
                channel(AlarmChannels.SNOOZED, NotificationManagerCompat.IMPORTANCE_LOW, R.string.alarm_channel_snoozed, R.string.alarm_channel_snoozed_desc).build(),
                channel(AlarmChannels.MISSED, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.alarm_channel_missed, R.string.alarm_channel_missed_desc).build(),
                channel(AlarmChannels.WAKE_CHECK, NotificationManagerCompat.IMPORTANCE_HIGH, R.string.alarm_channel_wake_check, R.string.alarm_channel_wake_check_desc).build(),
                channel(AlarmChannels.REMINDERS, NotificationManagerCompat.IMPORTANCE_DEFAULT, R.string.alarm_channel_reminders, R.string.alarm_channel_reminders_desc).build(),
            ),
        )
    }

    private fun channel(id: String, importance: Int, name: Int, description: Int) =
        NotificationChannelCompat.Builder(id, importance)
            .setName(context.getString(name))
            .setDescription(context.getString(description))
            .setShowBadge(false)

    /**
     * Whether the ringing alarm can show: the permission (Android 13+), the app's own switch, and
     * its ringing channel, which the user can turn off on its own.
     */
    fun canNotify(): Boolean =
        manager.areNotificationsEnabled() &&
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                ) &&
            manager.getNotificationChannelCompat(AlarmChannels.RINGING)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    /**
     * Whether a ringing alarm may fill the locked screen. Android 14+ lets the user take this away
     * (Settings › Apps › Special app access › Full-screen notifications); without it the alarm
     * still rings, as a heads-up notification.
     */
    fun canFullScreen(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return context.getSystemService<NotificationManager>()?.canUseFullScreenIntent() ?: false
    }

    /** The ringing alarm's notification, which keeps the ring service in the foreground. */
    fun ringing(spec: RingSpec, now: Long): Notification {
        ensureChannels()
        val texts = texts()
        val name = texts.alarmName(spec.kind).let { if (spec.purpose == RingPurpose.PREVIEW) context.getString(R.string.alarm_preview_title, it) else it }
        // The spec rides along for the one case where the screen must start the ring itself.
        val screen = PendingIntent.getActivity(
            context,
            REQUEST_RING_SCREEN,
            NoorScreens.alarmRing(context).putExtra(AlarmIntents.EXTRA_SPEC, spec.toJson()),
            IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, AlarmChannels.RINGING)
            .base()
            .setContentTitle(name)
            .setContentText(texts.ringingText(spec))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setWhen(spec.at)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
        if (spec.snoozeBlock(now) == null) {
            val minutes = spec.snoozeMinutes
            builder.addAction(0, context.resources.getQuantityString(R.plurals.alarm_action_snooze, minutes, texts.number(minutes)), broadcast(AlarmIntents.ACTION_SNOOZE, spec.kind))
        }
        // A challenge is answered on the ring screen, never skipped from the notification.
        val stop = if (spec.challenge == AlarmChallenge.NONE) broadcast(AlarmIntents.ACTION_DISMISS, spec.kind) else screen
        builder.addAction(0, context.getString(R.string.alarm_action_stop), stop)
        return builder.build()
    }

    /**
     * The ringing notification without the service, for when Android refuses to start it: its
     * full-screen intent opens the ring screen, which may start the service from the foreground.
     */
    fun postRingingFallback(spec: RingSpec, now: Long) = post(NOTIFICATION_RINGING, ringing(spec, now))

    fun showSnoozed(spec: RingSpec, auto: Boolean) {
        val texts = texts()
        val time = texts.time(spec.at)
        post(
            id = NOTIFICATION_SNOOZED + spec.kind.ordinal,
            notification = NotificationCompat.Builder(context, AlarmChannels.SNOOZED)
                .base()
                .setContentTitle(context.getString(R.string.alarm_snoozed_title, texts.alarmName(spec.kind)))
                .setContentText(context.getString(if (auto) R.string.alarm_snoozed_auto_text else R.string.alarm_snoozed_text, time))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setOngoing(false)
                .setWhen(spec.at)
                .setShowWhen(true)
                .setContentIntent(openAlarms(spec.kind))
                .addAction(0, context.getString(R.string.alarm_action_stop), broadcast(AlarmIntents.ACTION_CANCEL_SNOOZE, spec.kind))
                .setTimeoutAfter((spec.at - System.currentTimeMillis()).coerceAtLeast(MIN_TIMEOUT_MS))
                .build(),
        )
    }

    fun cancelSnoozed(kind: AlarmKind) = manager.cancel(NOTIFICATION_SNOOZED + kind.ordinal)

    /** The phone was off when [spec] was due. */
    fun showMissed(spec: RingSpec) {
        val texts = texts()
        post(
            id = NOTIFICATION_MISSED + spec.kind.ordinal,
            notification = NotificationCompat.Builder(context, AlarmChannels.MISSED)
                .base()
                .setContentTitle(context.getString(R.string.alarm_missed_title, texts.alarmName(spec.kind)))
                .setContentText(context.getString(R.string.alarm_missed_text, texts.time(spec.at)))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setWhen(spec.at)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(openAlarms(spec.kind))
                .build(),
        )
    }

    /** [spec] rang for ten minutes, unanswered, and could not snooze. */
    fun showSilenced(spec: RingSpec) {
        val texts = texts()
        post(
            id = NOTIFICATION_MISSED + spec.kind.ordinal,
            notification = NotificationCompat.Builder(context, AlarmChannels.MISSED)
                .base()
                .setContentTitle(context.getString(R.string.alarm_silenced_title, texts.alarmName(spec.kind)))
                .setContentText(context.getString(R.string.alarm_silenced_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setWhen(spec.at)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(openAlarms(spec.kind))
                .build(),
        )
    }

    /** "Are you up for Fajr?": answering, or tapping it at all, keeps Fajr from ringing again. */
    fun showWakePrompt(spec: RingSpec) {
        val awake = broadcast(AlarmIntents.ACTION_AWAKE, spec.kind)
        post(
            id = NOTIFICATION_WAKE,
            notification = NotificationCompat.Builder(context, AlarmChannels.WAKE_CHECK)
                .base()
                .setContentTitle(context.getString(R.string.alarm_wake_title))
                .setContentText(context.getString(R.string.alarm_wake_text))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(awake)
                .addAction(0, context.getString(R.string.alarm_action_awake), awake)
                .setTimeoutAfter(WAKE_ANSWER_MS)
                .build(),
        )
    }

    fun cancelWakePrompt() = manager.cancel(NOTIFICATION_WAKE)

    /** Bedtime, [spec] being the morning alarm it is counted back from. */
    fun showBedtime(spec: RingSpec, now: Long) {
        val texts = texts()
        val hours = ((spec.at - now + HOUR_MS / 2) / HOUR_MS).toInt().coerceAtLeast(1)
        post(
            id = NOTIFICATION_BEDTIME,
            notification = NotificationCompat.Builder(context, AlarmChannels.REMINDERS)
                .base()
                .setContentTitle(context.getString(R.string.alarm_bedtime_title))
                .setContentText(
                    context.resources.getQuantityString(R.plurals.alarm_bedtime_text, hours, texts.number(hours), texts.alarmName(spec.kind), texts.time(spec.at)),
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(openAlarms(spec.kind))
                .setTimeoutAfter((spec.at - now).coerceAtLeast(MIN_TIMEOUT_MS))
                .build(),
        )
    }

    fun showKahf() {
        val open = PendingIntent.getActivity(
            context,
            REQUEST_KAHF,
            NoorScreens.islamic(context, NoorScreens.islamicQuran(KAHF_SURAH, 1)),
            IMMUTABLE,
        )
        post(
            id = NOTIFICATION_KAHF,
            notification = NotificationCompat.Builder(context, AlarmChannels.REMINDERS)
                .base()
                .setContentTitle(context.getString(R.string.alarm_kahf_title))
                .setContentText(context.getString(R.string.alarm_kahf_text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.alarm_action_open_kahf), open)
                .setTimeoutAfter(KAHF_TIMEOUT_MS)
                .build(),
        )
    }

    private fun NotificationCompat.Builder.base(): NotificationCompat.Builder =
        setSmallIcon(R.drawable.ic_stat_noor_alarm)
            .setColor(ContextCompat.getColor(context, R.color.noor_alarm))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    // The permission is checked by canNotify() just before; a revoke in between throws, and is caught.
    @SuppressLint("MissingPermission")
    private fun post(id: Int, notification: Notification) {
        if (!canNotify()) return
        ensureChannels()
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            // Notifications were turned off a moment ago.
        }
    }

    /** One broadcast per action and alarm: the data tells them apart, as extras do not. */
    private fun broadcast(action: String, kind: AlarmKind): PendingIntent {
        val intent = Intent(action)
            .setPackage(context.packageName)
            .setData(Uri.parse("noor-alarm://action/$action/${kind.name}"))
            .putExtra(AlarmIntents.EXTRA_KIND, kind.name)
        return PendingIntent.getBroadcast(context, 0, intent, IMMUTABLE)
    }

    private fun openAlarms(kind: AlarmKind): PendingIntent =
        PendingIntent.getActivity(context, REQUEST_OPEN_ALARMS + kind.ordinal, NoorScreens.alarms(context, kind.name), IMMUTABLE)

    private fun texts(): Texts {
        val state = vault.read()
        return Texts(state.numerals, state.use24HourClock ?: DateFormat.is24HourFormat(context))
    }

    /** Names and times in the app's language, with the user's numerals and clock. */
    private inner class Texts(private val numerals: NumeralStyle, private val use24Hour: Boolean) {
        private val locale: Locale = context.resources.configuration.locales[0] ?: Locale.getDefault()

        fun alarmName(kind: AlarmKind): String = context.getString(
            when (kind) {
                AlarmKind.FAJR -> R.string.alarm_name_fajr
                AlarmKind.JUMUAH -> R.string.alarm_name_jumuah
                AlarmKind.WORK -> R.string.alarm_name_work
            },
        )

        /** In the phone's zone, as the status bar shows it at that moment. */
        fun time(at: Long): String {
            val pattern = if (use24Hour) "HH:mm" else "h:mm a"
            val text = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, locale))
            return Numerals.format(text, numerals)
        }

        fun number(value: Int): String = Numerals.format(value.toString(), numerals)

        fun ringingText(spec: RingSpec): String = when (spec.kind) {
            AlarmKind.FAJR -> {
                val fajr = spec.prayerTime ?: spec.plannedAt
                spec.sunrise?.let { context.getString(R.string.alarm_ringing_fajr_text, time(fajr), time(it)) }
                    ?: context.getString(R.string.alarm_ringing_fajr_text_no_sunrise, time(fajr))
            }
            AlarmKind.JUMUAH -> context.getString(R.string.alarm_ringing_jumuah_text, time(spec.prayerTime ?: spec.plannedAt))
            AlarmKind.WORK -> context.getString(R.string.alarm_ringing_work_text, time(spec.plannedAt))
        }
    }

    companion object {
        /** The ring service's foreground notification. */
        const val NOTIFICATION_RINGING = 0x5B00

        /** How long "Are you up?" waits for an answer before Fajr rings again. */
        const val WAKE_ANSWER_MS: Long = 60_000

        private const val NOTIFICATION_SNOOZED = 0x5B10
        private const val NOTIFICATION_MISSED = 0x5B20
        private const val NOTIFICATION_WAKE = 0x5B30
        private const val NOTIFICATION_BEDTIME = 0x5B31
        private const val NOTIFICATION_KAHF = 0x5B32

        private const val REQUEST_RING_SCREEN = 0x5B50
        private const val REQUEST_KAHF = 0x5B51
        private const val REQUEST_OPEN_ALARMS = 0x5B60

        private const val IMMUTABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private const val MIN_TIMEOUT_MS: Long = 60_000
        private const val HOUR_MS: Long = 3_600_000
        private const val KAHF_TIMEOUT_MS: Long = 12 * HOUR_MS
        private const val KAHF_SURAH = 18
    }
}
