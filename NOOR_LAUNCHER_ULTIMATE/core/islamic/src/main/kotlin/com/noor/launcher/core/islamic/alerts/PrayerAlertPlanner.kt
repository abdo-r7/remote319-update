package com.noor.launcher.core.islamic.alerts

import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerSettings
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class AlertKind {
    /** At the prayer time. */
    PRAYER_TIME,

    /** [com.noor.launcher.core.model.PrayerAlerts.reminderMinutesBefore] minutes before it. */
    REMINDER,
}

data class PrayerAlert(
    val prayer: Prayer,
    val kind: AlertKind,
    /** When the notification is due. */
    val at: ZonedDateTime,
    /** The prayer time itself (equal to [at] for [AlertKind.PRAYER_TIME]). */
    val prayerTime: ZonedDateTime,
) {
    val isFriday: Boolean get() = prayerTime.dayOfWeek == java.time.DayOfWeek.FRIDAY
}

/**
 * Works out the alerts to come from the user's settings. NOOR keeps a single alarm: the next alert.
 * When it fires (or the phone restarts, or the clock, zone or settings change) the next one is
 * planned again from here, so nothing goes stale.
 */
object PrayerAlertPlanner {

    /**
     * The alerts strictly after [now], soonest first, looking [daysAhead] days ahead. Empty when
     * alerts are off, no prayer is chosen or there is no location: never an alert at a guessed time.
     */
    fun upcoming(
        now: ZonedDateTime,
        settings: PrayerSettings,
        dayFor: (LocalDate) -> PrayerDay?,
        daysAhead: Int = 2,
    ): List<PrayerAlert> {
        val alerts = settings.alerts
        val location = settings.location
        if (!alerts.masterEnabled || alerts.enabled.isEmpty() || location == null) return emptyList()
        val zone = runCatching { ZoneId.of(location.zoneId) }.getOrNull() ?: return emptyList()
        val localNow = now.withZoneSameInstant(zone)
        val reminder = alerts.reminderMinutesBefore.coerceIn(0, MAX_REMINDER_MINUTES)
        val out = mutableListOf<PrayerAlert>()
        for (offset in 0..daysAhead) {
            val day = dayFor(localNow.toLocalDate().plusDays(offset.toLong())) ?: continue
            for (prayer in Prayer.entries) {
                if (!prayer.isObligatoryPrayer || prayer !in alerts.enabled) continue
                val time = day[prayer] ?: continue
                if (reminder > 0) out += PrayerAlert(prayer, AlertKind.REMINDER, time.minusMinutes(reminder.toLong()), time)
                out += PrayerAlert(prayer, AlertKind.PRAYER_TIME, time, time)
            }
        }
        return out.filter { it.at.isAfter(localNow) }.sortedBy { it.at.toInstant() }
    }

    fun next(now: ZonedDateTime, settings: PrayerSettings, dayFor: (LocalDate) -> PrayerDay?): PrayerAlert? =
        upcoming(now, settings, dayFor).firstOrNull()

    /**
     * Whether an alert Android delivers at [now] is still worth showing. Alarms can come late (the
     * phone was off, or idle without the exact-alarm permission): a reminder is pointless once its
     * prayer has begun, and a prayer's own alert after [LATE_LIMIT_MINUTES].
     */
    fun isTimely(alert: PrayerAlert, now: ZonedDateTime): Boolean = when (alert.kind) {
        AlertKind.REMINDER -> now.isBefore(alert.prayerTime)
        AlertKind.PRAYER_TIME -> !now.isAfter(alert.prayerTime.plusMinutes(LATE_LIMIT_MINUTES))
    }

    const val LATE_LIMIT_MINUTES = 20L

    const val MAX_REMINDER_MINUTES = 60

    /** Reminder choices offered in settings (0 = at the prayer time only). */
    val reminderChoices: List<Int> = listOf(0, 5, 10, 15, 20, 30)
}
