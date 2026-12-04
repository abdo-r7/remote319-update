package com.noor.launcher.core.islamic

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerAdjustments
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.noor.launcher.core.model.AsrMadhab
import com.noor.launcher.core.model.HighLatitudeMode
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date

/**
 * Astronomical prayer-time calculation.
 *
 * The solar mathematics come from the Adhan library (Batoul Apps, MIT licence; algorithms from
 * Jean Meeus, *Astronomical Algorithms*). NOOR adds:
 *  - the Umm al-Qura Ramadan rule (Isha = Maghrib + 120 min instead of 90),
 *  - the Diyanet (Türkiye) parameter set published with Adhan's JS/Swift ports,
 *  - user minute offsets, custom angles and method recommendation by time zone.
 *
 * Returns `null` when the sun never reaches the required angles (polar day/night) instead of
 * inventing times.
 */
class PrayerTimesCalculator(
    private val hijriConverter: HijriConverter = JavaTimeHijriConverter(),
) {

    fun compute(date: LocalDate, location: PrayerLocation, settings: PrayerSettings): PrayerDay? {
        val zone = runCatching { ZoneId.of(location.zoneId) }.getOrNull() ?: return null
        val method = settings.method ?: MethodRecommender.recommend(location.zoneId)
        val params = parametersFor(method, settings, isRamadan = isRamadan(date, settings))
        val times = PrayerTimes(
            Coordinates(location.latitude, location.longitude),
            DateComponents(date.year, date.monthValue, date.dayOfMonth),
            params,
        )
        val all = listOf(times.fajr, times.sunrise, times.dhuhr, times.asr, times.maghrib, times.isha)
        if (all.any { it == null }) return null
        // Adhan 1.2.1 leaves the current clock's milliseconds in its results; whole seconds make
        // the same day compute to the same instants (alarms and tests rely on it).
        fun Date.zoned() = toInstant().truncatedTo(ChronoUnit.SECONDS).atZone(zone)
        return PrayerDay(
            date = date,
            times = linkedMapOf(
                Prayer.FAJR to times.fajr.zoned(),
                Prayer.SUNRISE to times.sunrise.zoned(),
                Prayer.DHUHR to times.dhuhr.zoned(),
                Prayer.ASR to times.asr.zoned(),
                Prayer.MAGHRIB to times.maghrib.zoned(),
                Prayer.ISHA to times.isha.zoned(),
            ),
            method = method,
            location = location,
        )
    }

    private fun isRamadan(date: LocalDate, settings: PrayerSettings): Boolean =
        runCatching { hijriConverter.toHijri(date, settings.hijriAdjustmentDays).month == RAMADAN }
            .getOrDefault(false)

    internal fun parametersFor(
        method: PrayerMethod,
        settings: PrayerSettings,
        isRamadan: Boolean,
    ): CalculationParameters {
        val params: CalculationParameters = when (method) {
            PrayerMethod.EGYPTIAN -> CalculationMethod.EGYPTIAN.parameters
            PrayerMethod.UMM_AL_QURA -> CalculationMethod.UMM_AL_QURA.parameters.also {
                if (isRamadan) it.ishaInterval = UMM_AL_QURA_RAMADAN_ISHA_INTERVAL
            }
            PrayerMethod.MUSLIM_WORLD_LEAGUE -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            PrayerMethod.KARACHI -> CalculationMethod.KARACHI.parameters
            PrayerMethod.DUBAI -> CalculationMethod.DUBAI.parameters
            PrayerMethod.KUWAIT -> CalculationMethod.KUWAIT.parameters
            PrayerMethod.QATAR -> CalculationMethod.QATAR.parameters
            PrayerMethod.SINGAPORE -> CalculationMethod.SINGAPORE.parameters
            PrayerMethod.NORTH_AMERICA -> CalculationMethod.NORTH_AMERICA.parameters
            PrayerMethod.MOON_SIGHTING_COMMITTEE -> CalculationMethod.MOON_SIGHTING_COMMITTEE.parameters
            // Diyanet parameters as published in Adhan (JS/Swift): Fajr 18°, Isha 17° with
            // method adjustments sunrise −7, dhuhr +5, asr +4, maghrib +7 minutes.
            PrayerMethod.TURKEY -> CalculationParameters(18.0, 17.0, CalculationMethod.OTHER)
                .withMethodAdjustments(PrayerAdjustments(0, -7, 5, 4, 7, 0))
            PrayerMethod.CUSTOM -> settings.customAngles.let { custom ->
                if (custom.ishaIntervalMinutes > 0) {
                    CalculationParameters(custom.fajrAngle, custom.ishaIntervalMinutes, CalculationMethod.OTHER)
                } else {
                    CalculationParameters(custom.fajrAngle, custom.ishaAngle, CalculationMethod.OTHER)
                }
            }
        }
        params.madhab = when (settings.madhab) {
            AsrMadhab.STANDARD -> Madhab.SHAFI
            AsrMadhab.HANAFI -> Madhab.HANAFI
        }
        params.highLatitudeRule = when (settings.highLatitudeMode) {
            HighLatitudeMode.MIDDLE_OF_THE_NIGHT -> HighLatitudeRule.MIDDLE_OF_THE_NIGHT
            HighLatitudeMode.SEVENTH_OF_THE_NIGHT -> HighLatitudeRule.SEVENTH_OF_THE_NIGHT
            HighLatitudeMode.TWILIGHT_ANGLE -> HighLatitudeRule.TWILIGHT_ANGLE
        }
        val o = settings.offsets
        params.adjustments = PrayerAdjustments(o.fajr, o.sunrise, o.dhuhr, o.asr, o.maghrib, o.isha)
        return params
    }

    companion object {
        private const val RAMADAN = 9
        const val UMM_AL_QURA_RAMADAN_ISHA_INTERVAL = 120
    }
}
