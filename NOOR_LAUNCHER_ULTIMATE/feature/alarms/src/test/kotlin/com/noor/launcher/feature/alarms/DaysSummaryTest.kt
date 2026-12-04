package com.noor.launcher.feature.alarms

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

/** When a list of days reads as a run ("Sunday to Thursday") rather than one by one. */
class DaysSummaryTest {
    @Test
    fun `a work week in a row reads from its first day to its last`() {
        assertThat(consecutiveRun(setOf(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY))).isEqualTo(SUNDAY to THURSDAY)
        assertThat(consecutiveRun(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY))).isEqualTo(MONDAY to FRIDAY)
    }

    @Test
    fun `a run can cross from Saturday to Sunday`() {
        assertThat(consecutiveRun(setOf(FRIDAY, SATURDAY, SUNDAY))).isEqualTo(FRIDAY to SUNDAY)
        assertThat(consecutiveRun(setOf(SATURDAY, SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY))).isEqualTo(SATURDAY to THURSDAY)
    }

    @Test
    fun `gaps, short runs and the whole week are listed or named instead`() {
        assertThat(consecutiveRun(setOf(SUNDAY, TUESDAY, THURSDAY))).isNull()
        assertThat(consecutiveRun(setOf(SUNDAY, MONDAY, WEDNESDAY, THURSDAY))).isNull()
        assertThat(consecutiveRun(setOf(FRIDAY, SATURDAY))).isNull()
        assertThat(consecutiveRun(emptySet())).isNull()
        assertThat(consecutiveRun(java.time.DayOfWeek.entries.toSet())).isNull()
    }
}
