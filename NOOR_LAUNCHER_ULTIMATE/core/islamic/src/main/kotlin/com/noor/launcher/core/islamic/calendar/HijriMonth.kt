package com.noor.launcher.core.islamic.calendar

import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.IslamicEvent
import com.noor.launcher.core.model.HijriDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class CalendarDay(
    val gregorian: LocalDate,
    val hijri: HijriDate,
    val isToday: Boolean,
    val events: List<IslamicEvent>,
)

/** One Hijri month laid out in weeks: `weeks[w][d]`, with null cells before day 1 and after the last. */
data class HijriMonth(
    val year: Int,
    val month: Int,
    val length: Int,
    val weeks: List<List<CalendarDay?>>,
) {
    val days: List<CalendarDay> get() = weeks.flatten().filterNotNull()
    val events: List<CalendarDay> get() = days.filter { it.events.isNotEmpty() }

    /** The month after this one: (year, month). */
    fun next(): Pair<Int, Int> = if (month == 12) (year + 1) to 1 else year to (month + 1)

    fun previous(): Pair<Int, Int> = if (month == 1) (year - 1) to 12 else year to (month - 1)

    companion object {
        /**
         * Builds the month as the user's calendar has it: Umm al-Qura plus their adjustment, so
         * the month's length (29 or 30) is the one they see on the Today page.
         */
        fun build(
            year: Int,
            month: Int,
            converter: HijriConverter,
            adjustmentDays: Int,
            firstDayOfWeek: DayOfWeek,
            today: LocalDate,
        ): HijriMonth {
            val start = converter.toGregorian(HijriDate(year, month, 1), adjustmentDays)
            val (nextYear, nextMonth) = if (month == 12) (year + 1) to 1 else year to (month + 1)
            val end = converter.toGregorian(HijriDate(nextYear, nextMonth, 1), adjustmentDays)
            val length = ChronoUnit.DAYS.between(start, end).toInt().coerceIn(29, 30)
            val lead = Math.floorMod(start.dayOfWeek.value - firstDayOfWeek.value, 7)
            val cells = ArrayList<CalendarDay?>(42)
            repeat(lead) { cells += null }
            for (day in 1..length) {
                val hijri = HijriDate(year, month, day)
                val gregorian = start.plusDays(day - 1L)
                cells += CalendarDay(gregorian, hijri, gregorian == today, IslamicEvent.on(hijri))
            }
            while (cells.size % 7 != 0) cells += null
            return HijriMonth(year, month, length, cells.chunked(7))
        }
    }
}
