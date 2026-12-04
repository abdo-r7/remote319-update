package com.noor.launcher.core.islamic

import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos

/**
 * Mean lunar phase, accurate to well under a day — used only to draw the crescent on NOOR's
 * dynamic wallpaper. Never used for Hijri dates or religious decisions.
 */
object MoonPhase {
    private const val SYNODIC_MONTH_DAYS = 29.530588853
    /** A reference new moon: 2000-01-06 18:14 UTC. */
    private val REFERENCE_NEW_MOON: Instant = Instant.parse("2000-01-06T18:14:00Z")

    /** Moon age in days since the last mean new moon, in [0, 29.53). */
    fun ageDays(at: Instant): Double {
        val days = Duration.between(REFERENCE_NEW_MOON, at).toMillis() / 86_400_000.0
        val age = days % SYNODIC_MONTH_DAYS
        return if (age < 0) age + SYNODIC_MONTH_DAYS else age
    }

    /** Phase in [0, 1): 0 new, 0.25 first quarter, 0.5 full, 0.75 last quarter. */
    fun phase(at: Instant): Double = ageDays(at) / SYNODIC_MONTH_DAYS

    /** Illuminated fraction of the disc in [0, 1]. */
    fun illumination(at: Instant): Double = (1 - cos(2 * PI * phase(at))) / 2

    fun isWaxing(at: Instant): Boolean = phase(at) < 0.5
}
