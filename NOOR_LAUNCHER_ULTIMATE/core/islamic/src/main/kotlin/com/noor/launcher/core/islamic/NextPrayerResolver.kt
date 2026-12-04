package com.noor.launcher.core.islamic

import com.noor.launcher.core.model.NextPrayer
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

/** Finds the next obligatory prayer (sunrise is never "next prayer"). */
object NextPrayerResolver {

    fun resolve(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay?): NextPrayer? {
        val candidate = today.upcoming(now) ?: tomorrow?.upcoming(now) ?: return null
        val (prayer, time) = candidate
        val seconds = Duration.between(now, time).seconds.coerceAtLeast(0)
        return NextPrayer(
            prayer = prayer,
            time = time,
            isFriday = time.dayOfWeek == DayOfWeek.FRIDAY,
            minutesRemaining = (seconds + 59) / 60,
        )
    }

    private fun PrayerDay.upcoming(now: ZonedDateTime): Pair<Prayer, ZonedDateTime>? =
        times.entries
            .filter { it.key.isObligatoryPrayer && it.value.isAfter(now) }
            .minByOrNull { it.value }
            ?.toPair()
}
