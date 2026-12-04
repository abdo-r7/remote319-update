package com.noor.launcher.core.islamic

import com.noor.launcher.core.model.HijriDate
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * Gregorian ↔ Hijri conversion based on the Umm al-Qura calendar, with a user correction of
 * −2…+2 days for local moon sighting. A positive adjustment moves the Hijri date forward.
 */
interface HijriConverter {
    fun toHijri(date: LocalDate, adjustmentDays: Int = 0): HijriDate
    fun toGregorian(hijri: HijriDate, adjustmentDays: Int = 0): LocalDate
    fun lengthOfMonth(year: Int, month: Int): Int
}

/** java.time's `HijrahChronology` (Umm al-Qura variant, 1300–1600 AH). Used on the JVM and in tests. */
class JavaTimeHijriConverter : HijriConverter {

    override fun toHijri(date: LocalDate, adjustmentDays: Int): HijriDate {
        val h = HijrahDate.from(date.plusDays(adjustmentDays.toLong()))
        return HijriDate(
            year = h.get(ChronoField.YEAR),
            month = h.get(ChronoField.MONTH_OF_YEAR),
            day = h.get(ChronoField.DAY_OF_MONTH),
        )
    }

    override fun toGregorian(hijri: HijriDate, adjustmentDays: Int): LocalDate =
        LocalDate.from(HijrahChronology.INSTANCE.date(hijri.year, hijri.month, hijri.day))
            .minusDays(adjustmentDays.toLong())

    override fun lengthOfMonth(year: Int, month: Int): Int =
        HijrahChronology.INSTANCE.date(year, month, 1).lengthOfMonth()
}

object HijriNames {
    val monthsArabic = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )
    val monthsEnglish = listOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Akhir", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah",
    )

    fun monthArabic(month: Int): String = monthsArabic[month - 1]
    fun monthEnglish(month: Int): String = monthsEnglish[month - 1]
}
