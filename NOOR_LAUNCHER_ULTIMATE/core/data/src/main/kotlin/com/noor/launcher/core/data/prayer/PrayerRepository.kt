package com.noor.launcher.core.data.prayer

import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.NextPrayerResolver
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NextPrayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Prayer information for the configured location, refreshed every minute. */
sealed interface PrayerState {
    /** No location yet: the UI asks the user instead of showing invented times. */
    data object NeedsLocation : PrayerState

    /** The sun does not reach the required angles here today (polar regions). */
    data class Unavailable(val reason: String) : PrayerState

    data class Ready(
        val today: PrayerDay,
        val tomorrow: PrayerDay?,
        val next: NextPrayer,
        val hijri: HijriDate,
        val now: ZonedDateTime,
    ) : PrayerState
}

@Singleton
class PrayerRepository @Inject constructor(
    settingsRepository: SettingsRepository,
    private val time: TimeSource,
    private val calculator: PrayerTimesCalculator,
    private val hijri: HijriConverter,
) {
    private val prayerSettings: Flow<PrayerSettings> =
        settingsRepository.settings.map { it.prayer }.distinctUntilChanged()

    val state: Flow<PrayerState> = combine(prayerSettings, time.minuteTicks) { settings, tick ->
        compute(settings, tick)
    }.distinctUntilChanged()

    /** Times for any date (used by the timetable and alarm scheduling). */
    fun dayFor(date: LocalDate, settings: PrayerSettings): PrayerDay? =
        settings.location?.let { calculator.compute(date, it, settings) }

    internal fun compute(settings: PrayerSettings, tick: ZonedDateTime): PrayerState {
        val location = settings.location ?: return PrayerState.NeedsLocation
        val zone = runCatching { ZoneId.of(location.zoneId) }.getOrNull()
            ?: return PrayerState.Unavailable("invalid-zone")
        val now = tick.withZoneSameInstant(zone)
        val todayDate = now.toLocalDate()
        val today = calculator.compute(todayDate, location, settings)
            ?: return PrayerState.Unavailable("polar")
        val tomorrow = calculator.compute(todayDate.plusDays(1), location, settings)
        val next = NextPrayerResolver.resolve(now, today, tomorrow)
            ?: return PrayerState.Unavailable("polar")
        val hijriDate = hijri.toHijri(todayDate, settings.hijriAdjustmentDays)
        return PrayerState.Ready(today, tomorrow, next, hijriDate, now)
    }
}
