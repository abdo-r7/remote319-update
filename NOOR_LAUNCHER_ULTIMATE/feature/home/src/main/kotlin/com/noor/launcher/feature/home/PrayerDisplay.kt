package com.noor.launcher.feature.home

import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import java.time.DayOfWeek

/**
 * The timetable the home screen shows. After Isha the next prayer is tomorrow's Fajr, so the
 * row switches to tomorrow's times (labelled "tomorrow") instead of mixing two days.
 */
internal val PrayerState.Ready.displayDay: PrayerDay
    get() {
        val tomorrow = tomorrow
        return if (tomorrow != null && next.time.toLocalDate().isAfter(today.date)) tomorrow else today
    }

internal val PrayerState.Ready.showsTomorrow: Boolean get() = displayDay !== today

/** Whether [prayer] in [displayDay] is the next prayer (highlighted). */
internal fun PrayerState.Ready.isNext(prayer: Prayer): Boolean =
    prayer == next.prayer && next.time.toLocalDate() == displayDay.date

/** Friday's noon prayer is named Jumu'ah, judged by the day actually displayed. */
internal val PrayerDay.isFriday: Boolean get() = date.dayOfWeek == DayOfWeek.FRIDAY
