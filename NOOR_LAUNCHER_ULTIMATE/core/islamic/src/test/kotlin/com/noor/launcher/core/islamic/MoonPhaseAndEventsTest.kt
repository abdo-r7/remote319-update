package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.PrayerMethod
import org.junit.Test
import java.time.Instant

class MoonPhaseAndEventsTest {

    @Test
    fun `mean phase is close to known new and full moons`() {
        // Published lunations (UTC): new moon 2024-04-08 18:21, full moon 2024-04-23 23:49.
        val newMoon = MoonPhase.phase(Instant.parse("2024-04-08T18:21:00Z"))
        val fullMoon = MoonPhase.phase(Instant.parse("2024-04-23T23:49:00Z"))
        assertThat(minOf(newMoon, 1 - newMoon)).isLessThan(0.04)
        assertThat(fullMoon).isWithin(0.04).of(0.5)
        assertThat(MoonPhase.illumination(Instant.parse("2024-04-23T23:49:00Z"))).isGreaterThan(0.98)
    }

    @Test
    fun `fixed islamic events are found on their dates only`() {
        assertThat(IslamicEvent.on(HijriDate(1448, 9, 1))).containsExactly(IslamicEvent.RAMADAN_START)
        assertThat(IslamicEvent.on(HijriDate(1448, 12, 9))).containsExactly(IslamicEvent.DAY_OF_ARAFAH)
        assertThat(IslamicEvent.on(HijriDate(1448, 12, 12))).containsExactly(IslamicEvent.TASHREEQ)
        assertThat(IslamicEvent.on(HijriDate(1448, 6, 23))).isEmpty()
    }

    @Test
    fun `method recommendation by time zone`() {
        assertThat(MethodRecommender.recommend("Africa/Cairo")).isEqualTo(PrayerMethod.EGYPTIAN)
        assertThat(MethodRecommender.recommend("Asia/Riyadh")).isEqualTo(PrayerMethod.UMM_AL_QURA)
        assertThat(MethodRecommender.recommend("Europe/Istanbul")).isEqualTo(PrayerMethod.TURKEY)
        assertThat(MethodRecommender.recommend("America/Toronto")).isEqualTo(PrayerMethod.NORTH_AMERICA)
        assertThat(MethodRecommender.recommend("Europe/Paris")).isEqualTo(PrayerMethod.MUSLIM_WORLD_LEAGUE)
    }
}
