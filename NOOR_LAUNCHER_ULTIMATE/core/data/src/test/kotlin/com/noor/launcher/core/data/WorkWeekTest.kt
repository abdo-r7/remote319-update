package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.alarm.WorkWeek
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.ZoneId
import java.util.Locale

/** Android's own calendar data (ICU), so it runs on Robolectric's real framework classes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkWeekTest {
    private val sundayToThursday = setOf(SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY)
    private val mondayToFriday = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

    @Test
    fun `Egypt and Saudi Arabia work Sunday to Thursday`() {
        assertThat(WorkWeek.forRegion("EG")).isEqualTo(sundayToThursday)
        assertThat(WorkWeek.forRegion("SA")).isEqualTo(sundayToThursday)
    }

    @Test
    fun `most of the world works Monday to Friday`() {
        assertThat(WorkWeek.forRegion("US")).isEqualTo(mondayToFriday)
        assertThat(WorkWeek.forRegion("GB")).isEqualTo(mondayToFriday)
        assertThat(WorkWeek.forRegion("001")).isEqualTo(mondayToFriday)
        assertThat(WorkWeek.forRegion("ZZ")).doesNotContain(SATURDAY)
    }

    @Test
    fun `the region comes from where the phone is before its language`() {
        assertThat(WorkWeek.region(ZoneId.of("Africa/Cairo"), Locale.US)).isEqualTo("EG")
        assertThat(WorkWeek.region(ZoneId.of("Asia/Riyadh"), Locale.forLanguageTag("ar"))).isEqualTo("SA")
        // UTC belongs to no country: the language's region, then the world.
        assertThat(WorkWeek.region(ZoneId.of("UTC"), Locale.forLanguageTag("ar-EG"))).isEqualTo("EG")
        assertThat(WorkWeek.region(ZoneId.of("UTC"), Locale.forLanguageTag("ar"))).isEqualTo("001")
        assertThat(WorkWeek.forDevice(ZoneId.of("Africa/Cairo"), Locale.forLanguageTag("ar-EG"))).isEqualTo(sundayToThursday)
        assertThat(WorkWeek.forDevice(ZoneId.of("Africa/Cairo"), Locale.forLanguageTag("ar-EG"))).hasSize(DayOfWeek.entries.size - 2)
    }
}
