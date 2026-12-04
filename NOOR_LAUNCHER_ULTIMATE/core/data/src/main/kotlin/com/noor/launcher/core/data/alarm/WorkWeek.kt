package com.noor.launcher.core.data.alarm

import android.icu.util.Calendar
import android.icu.util.TimeZone
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.Locale

/**
 * The work week where the user lives, from the weekend in Android's own calendar data (CLDR):
 * Sunday to Thursday in Egypt and Saudi Arabia, Monday to Friday in most of the world. The region
 * comes from the phone's time zone first (where the phone is), then from the language's region.
 */
object WorkWeek {
    /** CLDR's code for "the world", whose weekend is Saturday and Sunday. */
    private const val WORLD = "001"

    fun forDevice(zone: ZoneId, locale: Locale): Set<DayOfWeek> = forRegion(region(zone, locale))

    fun region(zone: ZoneId, locale: Locale): String {
        val fromZone = runCatching { TimeZone.getRegion(zone.id) }.getOrNull()
        return when {
            fromZone != null && fromZone.length == 2 -> fromZone
            locale.country.length == 2 -> locale.country
            else -> WORLD
        }
    }

    /** The days that are not the weekend of [region], an ISO 3166 code. */
    fun forRegion(region: String): Set<DayOfWeek> {
        val data = runCatching { Calendar.getWeekDataForRegion(region) }.getOrNull()
            ?: Calendar.getWeekDataForRegion(WORLD)
        val weekend = mutableSetOf<DayOfWeek>()
        var day = data.weekendOnset
        while (weekend.size < DayOfWeek.entries.size) {
            weekend += day.toDayOfWeek()
            if (day == data.weekendCease) break
            day = day % DayOfWeek.entries.size + 1
        }
        return DayOfWeek.entries.toSet() - weekend
    }

    /** ICU counts from Sunday = 1; java.time from Monday = 1. */
    private fun Int.toDayOfWeek(): DayOfWeek = if (this == Calendar.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.of(this - 1)
}
