package com.noor.launcher.core.model

import java.time.LocalDate
import java.time.ZonedDateTime

/** One day's computed prayer times in the location's time zone, in [Prayer] order. */
data class PrayerDay(
    val date: LocalDate,
    val times: Map<Prayer, ZonedDateTime>,
    val method: PrayerMethod,
    val location: PrayerLocation,
) {
    operator fun get(prayer: Prayer): ZonedDateTime? = times[prayer]
}

/** The next obligatory prayer relative to "now". */
data class NextPrayer(
    val prayer: Prayer,
    val time: ZonedDateTime,
    val isFriday: Boolean,
    /** Minutes remaining, rounded up so "0" only appears at the exact minute. */
    val minutesRemaining: Long,
)

/** A date in the Hijri (Umm al-Qura) calendar after the user's adjustment. */
data class HijriDate(val year: Int, val month: Int, val day: Int) {
    init {
        require(month in 1..12) { "month out of range: $month" }
        require(day in 1..30) { "day out of range: $day" }
    }
}
