package com.noor.launcher.core.ui

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NumeralStyle
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class NoorFormatTest {
    private val t = ZonedDateTime.of(2026, 12, 3, 22, 5, 0, 0, ZoneId.of("Africa/Cairo"))

    @Test
    fun `clock in 24h and 12h with both numeral styles`() {
        assertThat(NoorFormat.clock(t, use24h = true, NumeralStyle.WESTERN)).isEqualTo("22:05")
        assertThat(NoorFormat.clock(t, use24h = false, NumeralStyle.WESTERN)).isEqualTo("10:05")
        assertThat(NoorFormat.clock(t, use24h = true, NumeralStyle.EASTERN_ARABIC)).isEqualTo("٢٢:٠٥")
    }

    @Test
    fun `gregorian date uses locale month names and requested digits`() {
        val date = LocalDate.of(2026, 12, 3)
        assertThat(NoorFormat.gregorian(date, Locale.ENGLISH, NumeralStyle.WESTERN)).isEqualTo("3 December 2026")
        assertThat(NoorFormat.gregorian(date, Locale.forLanguageTag("ar-EG"), NumeralStyle.WESTERN)).isEqualTo("3 ديسمبر 2026")
        assertThat(NoorFormat.gregorian(date, Locale.forLanguageTag("ar-EG"), NumeralStyle.EASTERN_ARABIC)).isEqualTo("٣ ديسمبر ٢٠٢٦")
    }

    @Test
    fun `hijri date in Arabic and English`() {
        val h = HijriDate(1448, 6, 23)
        assertThat(NoorFormat.hijri(h, arabic = true, NumeralStyle.WESTERN)).isEqualTo("23 جمادى الآخرة 1448")
        assertThat(NoorFormat.hijri(h, arabic = false, NumeralStyle.WESTERN)).startsWith("23 Jumada")
    }

    @Test
    fun `weekday name follows locale`() {
        assertThat(NoorFormat.weekday(LocalDate.of(2026, 12, 3), Locale.forLanguageTag("ar"))).isEqualTo("الخميس")
        assertThat(NoorFormat.weekday(LocalDate.of(2026, 12, 3), Locale.ENGLISH)).isEqualTo("Thursday")
    }
}
