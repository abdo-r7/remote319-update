package com.noor.launcher.core.data.prayer

import android.icu.util.Calendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.model.HijriDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Production Hijri converter backed by the platform's ICU Umm al-Qura calendar
 * (`IslamicCalendar.CalculationType.ISLAMIC_UMALQURA`). Cross-checked against java.time's
 * Umm al-Qura chronology in tests.
 */
class IcuHijriConverter : HijriConverter {

    private fun islamic(): IslamicCalendar =
        IslamicCalendar(TimeZone.GMT_ZONE, ULocale.ROOT).apply {
            calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        }

    override fun toHijri(date: LocalDate, adjustmentDays: Int): HijriDate {
        val adjusted = date.plusDays(adjustmentDays.toLong())
        val cal = islamic()
        cal.timeInMillis = adjusted.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return HijriDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    override fun toGregorian(hijri: HijriDate, adjustmentDays: Int): LocalDate {
        val cal = islamic()
        cal.clear()
        cal.set(hijri.year, hijri.month - 1, hijri.day, 12, 0)
        return Instant.ofEpochMilli(cal.timeInMillis).atZone(ZoneOffset.UTC).toLocalDate()
            .minusDays(adjustmentDays.toLong())
    }

    override fun lengthOfMonth(year: Int, month: Int): Int {
        val cal = islamic()
        cal.clear()
        cal.set(year, month - 1, 1, 12, 0)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
}
