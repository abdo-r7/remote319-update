package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerRepositoryTest {
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val hijri = JavaTimeHijriConverter()
    private val time = FakeTimeSource() // Thursday 2026-12-03 10:22, Cairo

    private fun repository(settings: FakeSettingsRepository) =
        PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri)

    @Test
    fun `without a location no times are invented`() = runTest {
        val state = repository(FakeSettingsRepository()).state.first()
        assertThat(state).isEqualTo(PrayerState.NeedsLocation)
    }

    @Test
    fun `with a location the next prayer and the Hijri date are computed`() = runTest {
        val settings = FakeSettingsRepository(NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)))
        val state = repository(settings).state.first() as PrayerState.Ready
        assertThat(state.next.prayer).isEqualTo(Prayer.DHUHR)
        assertThat(state.next.isFriday).isFalse()
        assertThat(state.next.minutesRemaining).isGreaterThan(0)
        assertThat(state.today.times.keys).containsExactlyElementsIn(Prayer.entries)
        assertThat(state.hijri.year).isEqualTo(1448)
        assertThat(state.hijri.month).isEqualTo(6)
        assertThat(state.hijri.day).isEqualTo(23)
    }

    @Test
    fun `after Isha the next prayer is tomorrow's Fajr`() = runTest {
        time.set(ZonedDateTime.of(2026, 12, 3, 23, 30, 0, 0, ZoneId.of("Africa/Cairo")))
        val settings = FakeSettingsRepository(NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)))
        val state = repository(settings).state.first() as PrayerState.Ready
        assertThat(state.next.prayer).isEqualTo(Prayer.FAJR)
        assertThat(state.next.time.toLocalDate()).isEqualTo(time.now().toLocalDate().plusDays(1))
        // Tomorrow (2026-12-04) is a Friday: the UI then names Dhuhr "Jumu'ah".
        assertThat(state.next.isFriday).isTrue()
    }

    @Test
    fun `Hijri adjustment shifts the date for local moon sighting`() = runTest {
        val settings = FakeSettingsRepository(
            NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN, hijriAdjustmentDays = 1)),
        )
        val state = repository(settings).state.first() as PrayerState.Ready
        assertThat(state.hijri.day).isEqualTo(24)
    }

    @Test
    fun `the device time zone does not change the location's prayer day`() = runTest {
        // The phone is still on Riyadh time but the prayer location is Cairo: times are Cairo's.
        time.set(ZonedDateTime.of(2026, 12, 3, 11, 22, 0, 0, ZoneId.of("Asia/Riyadh")))
        val settings = FakeSettingsRepository(NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)))
        val state = repository(settings).state.first() as PrayerState.Ready
        assertThat(state.now.zone).isEqualTo(ZoneId.of("Africa/Cairo"))
        assertThat(state.today[Prayer.DHUHR]!!.zone).isEqualTo(ZoneId.of("Africa/Cairo"))
    }
}
