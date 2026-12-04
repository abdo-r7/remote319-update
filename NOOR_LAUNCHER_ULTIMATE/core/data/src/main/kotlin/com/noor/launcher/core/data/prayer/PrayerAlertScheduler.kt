package com.noor.launcher.core.data.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.islamic.alerts.PrayerAlertPlanner
import com.noor.launcher.core.model.Prayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** How precisely Android will deliver the next alert. */
enum class AlertPrecision {
    /** "Alarms & reminders" is allowed: the alert comes at the minute. */
    EXACT,

    /** Not allowed: Android may hold the alert back while the phone sleeps (usually a few minutes). */
    APPROXIMATE,
}

interface PrayerAlertScheduler {
    /**
     * Plans the next alert from the current settings and replaces any alarm already set; cancels it
     * when alerts are off. Returns the alert now scheduled, or null.
     *
     * [after]: plan only alerts later than this too. The alert receiver passes the alert it just
     * showed, so a clock that reads a moment early can never schedule the same alert twice.
     */
    suspend fun reschedule(after: Instant? = null): PrayerAlert?

    fun precision(): AlertPrecision
}

/**
 * One alarm at a time through [AlarmManager]: the next alert only. The receiver that shows it plans
 * the next one, and so do a restart, a clock or time-zone change and any change to the settings
 * (see `PrayerAlertReceivers` in the app). No service runs in the background.
 */
@Singleton
class AlarmPrayerAlertScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val prayerRepository: PrayerRepository,
    private val time: TimeSource,
) : PrayerAlertScheduler {

    private val alarms: AlarmManager? get() = context.getSystemService()

    override fun precision(): AlertPrecision {
        val manager = alarms ?: return AlertPrecision.APPROXIMATE
        return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            AlertPrecision.EXACT
        } else {
            AlertPrecision.APPROXIMATE
        }
    }

    override suspend fun reschedule(after: Instant?): PrayerAlert? {
        val manager = alarms ?: return null
        val settings = settingsRepository.settings.first().prayer
        val now = time.now()
        val from = if (after != null && after.isAfter(now.toInstant())) ZonedDateTime.ofInstant(after, now.zone) else now
        val next = PrayerAlertPlanner.next(from, settings) { date -> prayerRepository.dayFor(date, settings) }
        val operation = pendingIntent(next)
        if (next == null) {
            manager.cancel(operation)
            return null
        }
        val at = next.at.toInstant().toEpochMilli()
        if (precision() == AlertPrecision.EXACT) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
        return next
    }

    private fun pendingIntent(alert: PrayerAlert?): PendingIntent {
        val intent = Intent(ACTION_PRAYER_ALERT).setPackage(context.packageName)
        if (alert != null) {
            intent.putExtra(EXTRA_PRAYER, alert.prayer.name)
                .putExtra(EXTRA_KIND, alert.kind.name)
                .putExtra(EXTRA_AT, alert.at.toInstant().toEpochMilli())
                .putExtra(EXTRA_PRAYER_TIME, alert.prayerTime.toInstant().toEpochMilli())
                .putExtra(EXTRA_ZONE, alert.prayerTime.zone.id)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        /** Delivered to the app's alert receiver only (the intent names NOOR's package). */
        const val ACTION_PRAYER_ALERT = "com.noor.launcher.action.PRAYER_ALERT"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_KIND = "kind"
        const val EXTRA_AT = "at"
        const val EXTRA_PRAYER_TIME = "prayer_time"
        const val EXTRA_ZONE = "zone"
        private const val REQUEST_CODE = 0x5A1A

        /** Reads the alert an [ACTION_PRAYER_ALERT] intent carries; null when it is incomplete. */
        fun alertFrom(intent: Intent): PrayerAlert? {
            val prayer = intent.getStringExtra(EXTRA_PRAYER)?.let { runCatching { Prayer.valueOf(it) }.getOrNull() } ?: return null
            val kind = intent.getStringExtra(EXTRA_KIND)?.let { runCatching { AlertKind.valueOf(it) }.getOrNull() } ?: return null
            val millis = intent.getLongExtra(EXTRA_PRAYER_TIME, -1L).takeIf { it > 0 } ?: return null
            val zone = intent.getStringExtra(EXTRA_ZONE)?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
            val prayerTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
            val at = intent.getLongExtra(EXTRA_AT, millis).let { ZonedDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
            return PrayerAlert(prayer, kind, at, prayerTime)
        }
    }
}
