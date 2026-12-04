package com.noor.launcher.feature.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ConversationAgeTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val today = LocalDate.of(2026, 12, 4)

    private fun at(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun age(millis: Long) = ConversationAge.of(millis, today, zone)

    @Test
    fun `conversations are grouped by the day they were last used`() {
        assertThat(age(at(today, 0))).isEqualTo(ConversationAge.TODAY)
        assertThat(age(at(today, 23, 59))).isEqualTo(ConversationAge.TODAY)
        assertThat(age(at(today.minusDays(1), 0))).isEqualTo(ConversationAge.YESTERDAY)
        assertThat(age(at(today.minusDays(1), 23, 59))).isEqualTo(ConversationAge.YESTERDAY)
        assertThat(age(at(today.minusDays(2)))).isEqualTo(ConversationAge.WEEK)
        assertThat(age(at(today.minusDays(6)))).isEqualTo(ConversationAge.WEEK)
        assertThat(age(at(today.minusDays(7)))).isEqualTo(ConversationAge.OLDER)
        assertThat(age(at(today.minusYears(1)))).isEqualTo(ConversationAge.OLDER)
    }

    @Test
    fun `days are the phone's own days, not UTC's`() {
        // 00:30 in Cairo is still the day before in UTC.
        assertThat(age(at(today, 0, 30))).isEqualTo(ConversationAge.TODAY)
    }

    @Test
    fun `a clock set back counts a later conversation as today`() {
        assertThat(age(at(today.plusDays(1)))).isEqualTo(ConversationAge.TODAY)
    }
}
