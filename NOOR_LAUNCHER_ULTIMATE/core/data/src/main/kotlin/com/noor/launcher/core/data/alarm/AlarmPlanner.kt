package com.noor.launcher.core.data.alarm

import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerSettings
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One ring of an alarm, planned ahead. */
data class AlarmRing(
    val kind: AlarmKind,
    /** When it rings. */
    val at: ZonedDateTime,
    /** The day it belongs to, in the alarm's own zone: the day "skip the next one" names. */
    val day: LocalDate,
    /** The prayer it is set around: Fajr, or Dhuhr on Friday. Null for the work alarm. */
    val prayerTime: ZonedDateTime? = null,
    /** Fajr's sunrise, when the time of Fajr ends: the ring screen counts down to it. */
    val sunrise: ZonedDateTime? = null,
    /** The latest a snooze may end: a little before sunrise, or before the Jumu'ah adhan. */
    val snoozeDeadline: ZonedDateTime? = null,
)

/** Why the snooze button is not offered. */
enum class SnoozeBlock {
    /** The alarm allows no snooze, or every snooze is used. */
    NONE_LEFT,

    /** Snoozing would end past sunrise (Fajr) or too close to the adhan (Jumu'ah). */
    DEADLINE,
}

/**
 * Plans NOOR's alarms from the settings and the prayer times: pure, so every rule is tested
 * without a phone. The scheduler sets what this returns and plans again whenever an alarm rings,
 * the settings change, the clock or zone moves, or the phone restarts, so nothing goes stale as
 * the prayer times shift day by day.
 */
object AlarmPlanner {
    /** A ring Android delivers later than this (the phone was off) is reported missed, not rung. */
    const val LATE_LIMIT_MINUTES: Long = 10

    /** Fajr's snooze ends at least this long before sunrise, so the prayer is still on time. */
    const val SUNRISE_MARGIN_MINUTES: Long = 15

    /** Jumu'ah's snooze ends at least this long before the adhan. */
    const val DHUHR_MARGIN_MINUTES: Long = 10

    /** Far enough to find three Fridays. */
    private const val DAYS_AHEAD = 22

    /**
     * The next [count] rings of [kind] strictly after [now], soonest first. Empty when the alarm
     * is off, it has no day to ring on, or (for the prayer alarms) there is no location: never a
     * ring at a guessed time.
     */
    fun upcoming(
        kind: AlarmKind,
        now: ZonedDateTime,
        alarms: AlarmSettings,
        prayer: PrayerSettings,
        workWeek: Set<DayOfWeek>,
        dayFor: (LocalDate) -> PrayerDay?,
        count: Int = 1,
    ): List<AlarmRing> {
        val skipped = alarms.skippedDays[kind]
        val out = ArrayList<AlarmRing>(count)
        when (kind) {
            AlarmKind.FAJR -> {
                val fajr = alarms.fajr
                if (!fajr.enabled || fajr.days.isEmpty()) return emptyList()
                val local = now.inZoneOf(prayer) ?: return emptyList()
                for (date in days(local.toLocalDate())) {
                    if (date.dayOfWeek !in fajr.days || date.toEpochDay() == skipped) continue
                    val day = dayFor(date) ?: continue
                    val time = day[Prayer.FAJR] ?: continue
                    val at = time.plusMinutes(fajr.offsetMinutes.toLong())
                    if (!at.isAfter(local)) continue
                    val sunrise = day[Prayer.SUNRISE]
                    out += AlarmRing(kind, at, date, time, sunrise, sunrise?.minusMinutes(SUNRISE_MARGIN_MINUTES))
                    if (out.size == count) break
                }
            }
            AlarmKind.JUMUAH -> {
                val jumuah = alarms.jumuah
                if (!jumuah.enabled) return emptyList()
                val local = now.inZoneOf(prayer) ?: return emptyList()
                for (date in days(local.toLocalDate())) {
                    if (date.dayOfWeek != DayOfWeek.FRIDAY || date.toEpochDay() == skipped) continue
                    val dhuhr = dayFor(date)?.get(Prayer.DHUHR) ?: continue
                    val at = dhuhr.minusMinutes(jumuah.minutesBefore.toLong())
                    if (!at.isAfter(local)) continue
                    out += AlarmRing(kind, at, date, dhuhr, snoozeDeadline = dhuhr.minusMinutes(DHUHR_MARGIN_MINUTES))
                    if (out.size == count) break
                }
            }
            AlarmKind.WORK -> {
                val work = alarms.work
                val days = work.days ?: workWeek
                if (!work.enabled || days.isEmpty()) return emptyList()
                val time = LocalTime.of(work.timeOfDay / MINUTES_PER_HOUR, work.timeOfDay % MINUTES_PER_HOUR)
                for (date in days(now.toLocalDate())) {
                    if (date.dayOfWeek !in days || date.toEpochDay() == skipped) continue
                    // A time that a clock change skips rings at the first minute after the gap.
                    val at = ZonedDateTime.of(date, time, now.zone)
                    if (!at.isAfter(now)) continue
                    out += AlarmRing(kind, at, date)
                    if (out.size == count) break
                }
            }
        }
        return out
    }

    fun next(
        kind: AlarmKind,
        now: ZonedDateTime,
        alarms: AlarmSettings,
        prayer: PrayerSettings,
        workWeek: Set<DayOfWeek>,
        dayFor: (LocalDate) -> PrayerDay?,
    ): AlarmRing? = upcoming(kind, now, alarms, prayer, workWeek, dayFor).firstOrNull()

    /** The next ring of every alarm that is on, soonest first. */
    fun nextOfEach(
        now: ZonedDateTime,
        alarms: AlarmSettings,
        prayer: PrayerSettings,
        workWeek: Set<DayOfWeek>,
        dayFor: (LocalDate) -> PrayerDay?,
    ): List<AlarmRing> = AlarmKind.entries
        .mapNotNull { next(it, now, alarms, prayer, workWeek, dayFor) }
        .sortedBy { it.at.toInstant() }

    /** Whether a ring due [at] and delivered [now] still rings, or is reported missed. */
    fun isTimely(at: Instant, now: Instant): Boolean = !now.isAfter(at.plus(Duration.ofMinutes(LATE_LIMIT_MINUTES)))

    /** Why a snooze of [minutes] is not possible [now], or null when it is. */
    fun snoozeBlock(used: Int, max: Int, minutes: Int, deadline: Instant?, now: Instant): SnoozeBlock? = when {
        minutes <= 0 || used >= max -> SnoozeBlock.NONE_LEFT
        deadline != null && now.plus(Duration.ofMinutes(minutes.toLong())).isAfter(deadline) -> SnoozeBlock.DEADLINE
        else -> null
    }

    /**
     * The bedtime reminder: [hours] before the next morning alarm (Fajr or work, whichever rings
     * first), when that is still ahead. Null when it is off, or bedtime has already passed.
     */
    fun bedtime(next: List<AlarmRing>, hours: Int, now: ZonedDateTime): Pair<ZonedDateTime, AlarmRing>? {
        if (hours <= 0) return null
        val morning = next.filter { it.kind != AlarmKind.JUMUAH }.minByOrNull { it.at.toInstant() } ?: return null
        val at = morning.at.minusHours(hours.toLong())
        return if (at.isAfter(now)) at to morning else null
    }

    /** The next Surah al-Kahf reminder: Friday at [minuteOfDay], in the phone's zone. */
    fun kahfReminder(now: ZonedDateTime, minuteOfDay: Int?): ZonedDateTime? {
        if (minuteOfDay == null || minuteOfDay !in 0 until AlarmSettings.MINUTES_PER_DAY) return null
        val time = LocalTime.of(minuteOfDay / MINUTES_PER_HOUR, minuteOfDay % MINUTES_PER_HOUR)
        return days(now.toLocalDate())
            .filter { it.dayOfWeek == DayOfWeek.FRIDAY }
            .map { ZonedDateTime.of(it, time, now.zone) }
            .firstOrNull { it.isAfter(now) }
    }

    private fun days(from: LocalDate): Sequence<LocalDate> = (0..DAYS_AHEAD).asSequence().map { from.plusDays(it.toLong()) }

    /** [this] in the zone of the prayer location, or null without a usable location. */
    private fun ZonedDateTime.inZoneOf(prayer: PrayerSettings): ZonedDateTime? {
        val zone = prayer.location?.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: return null
        return withZoneSameInstant(zone)
    }

    private const val MINUTES_PER_HOUR = 60
}
