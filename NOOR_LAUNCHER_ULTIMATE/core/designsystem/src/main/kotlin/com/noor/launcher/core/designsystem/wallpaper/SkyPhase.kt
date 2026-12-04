package com.noor.launcher.core.designsystem.wallpaper

import java.time.ZonedDateTime

/** The five moods of NOOR's sky, following the prayer day. */
enum class SkyPhase { DAWN, DAY, GOLDEN, DUSK, NIGHT }

object SkyPhases {
    /**
     * Fajr→Sunrise dawn, Sunrise→Asr day, Asr→Maghrib golden hour, Maghrib→Isha dusk, otherwise
     * night. Uses the user's real prayer times when they exist.
     */
    fun from(
        now: ZonedDateTime,
        fajr: ZonedDateTime,
        sunrise: ZonedDateTime,
        asr: ZonedDateTime,
        maghrib: ZonedDateTime,
        isha: ZonedDateTime,
    ): SkyPhase = when {
        now.isBefore(fajr) -> SkyPhase.NIGHT
        now.isBefore(sunrise) -> SkyPhase.DAWN
        now.isBefore(asr) -> SkyPhase.DAY
        now.isBefore(maghrib) -> SkyPhase.GOLDEN
        now.isBefore(isha) -> SkyPhase.DUSK
        else -> SkyPhase.NIGHT
    }

    /** Fallback by clock hour when no location is set yet. */
    fun fromHour(hour: Int): SkyPhase = when (hour) {
        in 4..5 -> SkyPhase.DAWN
        in 6..14 -> SkyPhase.DAY
        in 15..17 -> SkyPhase.GOLDEN
        18 -> SkyPhase.DUSK
        else -> SkyPhase.NIGHT
    }
}
