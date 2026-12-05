package com.noor.launcher.core.data.prayer

import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import java.time.DayOfWeek
import java.time.Duration

/**
 * The timetable to show, on the home screen and in the prayer widget. After Isha the next prayer
 * is tomorrow's Fajr, so the row switches to tomorrow's times (labelled "tomorrow") instead of
 * mixing two days.
 */
val PrayerState.Ready.displayDay: PrayerDay
    get() {
        val tomorrow = tomorrow
        return if (tomorrow != null && next.time.toLocalDate().isAfter(today.date)) tomorrow else today
    }

val PrayerState.Ready.showsTomorrow: Boolean get() = displayDay !== today

/** Whether [prayer] in [displayDay] is the next prayer (highlighted). */
fun PrayerState.Ready.isNext(prayer: Prayer): Boolean =
    prayer == next.prayer && next.time.toLocalDate() == displayDay.date

/** Friday's noon prayer is named Jumu'ah, judged by the day actually displayed. */
val PrayerDay.isFriday: Boolean get() = date.dayOfWeek == DayOfWeek.FRIDAY

/**
 * Whether [prayer] has already come today. Nothing on tomorrow's timetable has (after Isha the home
 * screen shows tomorrow), and neither has a prayer the day has no time for.
 */
fun PrayerState.Ready.hasPassed(prayer: Prayer): Boolean {
    if (showsTomorrow) return false
    val time = today[prayer] ?: return false
    return !time.isAfter(now)
}

/**
 * How far the time has come from the last prayer to the next one, 0 to 1, worked out from the two
 * prayers' own times: the home screen's timeline fills that much of the way between them. Null when
 * the last prayer is not on the timetable shown: before Fajr it was yesterday's Isha, and after Isha
 * the timetable is tomorrow's. Then nothing is filled rather than a guess.
 */
val PrayerState.Ready.progressToNext: Float?
    get() {
        if (showsTomorrow) return null
        val last = today.times.entries
            .filter { it.key.isObligatoryPrayer && !it.value.isAfter(now) }
            .maxByOrNull { it.value }
            ?.value ?: return null
        val span = Duration.between(last, next.time).seconds
        if (span <= 0) return null
        return (Duration.between(last, now).seconds.toFloat() / span).coerceIn(0f, 1f)
    }
