package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.HijriDate
import org.junit.Test
import java.time.LocalDate

class HijriConverterTest {
    private val converter = JavaTimeHijriConverter()

    /** Publicly announced Umm al-Qura dates. */
    @Test
    fun `known umm al-qura dates convert correctly`() {
        mapOf(
            "2024-07-07" to HijriDate(1446, 1, 1), // Islamic New Year 1446
            "2024-03-11" to HijriDate(1445, 9, 1), // 1 Ramadan 1445
            "2024-04-10" to HijriDate(1445, 10, 1), // Eid al-Fitr 1445
            "2024-06-16" to HijriDate(1445, 12, 10), // Eid al-Adha 1445
        ).forEach { (gregorian, hijri) ->
            assertThat(converter.toHijri(LocalDate.parse(gregorian))).isEqualTo(hijri)
        }
    }

    @Test
    fun `adjustment shifts the hijri day both ways`() {
        val date = LocalDate.parse("2024-03-11")
        // Sha'ban 1445 had 29 days in Umm al-Qura (1 Ramadan = 2024-03-11).
        assertThat(converter.toHijri(date, adjustmentDays = -1)).isEqualTo(HijriDate(1445, 8, 29))
        assertThat(converter.toHijri(date, adjustmentDays = 1)).isEqualTo(HijriDate(1445, 9, 2))
    }

    @Test
    fun `round trip is stable across two hijri years`() {
        var date = LocalDate.parse("2025-01-01")
        repeat(720) {
            for (adj in -2..2) {
                assertThat(converter.toGregorian(converter.toHijri(date, adj), adj)).isEqualTo(date)
            }
            date = date.plusDays(1)
        }
    }

    @Test
    fun `month lengths are 29 or 30 days`() {
        for (month in 1..12) assertThat(converter.lengthOfMonth(1448, month)).isIn(29..30)
    }

    @Test
    fun `month names are complete`() {
        assertThat(HijriNames.monthsArabic).hasSize(12)
        assertThat(HijriNames.monthArabic(6)).isEqualTo("جمادى الآخرة")
        assertThat(HijriNames.monthArabic(9)).isEqualTo("رمضان")
    }
}
