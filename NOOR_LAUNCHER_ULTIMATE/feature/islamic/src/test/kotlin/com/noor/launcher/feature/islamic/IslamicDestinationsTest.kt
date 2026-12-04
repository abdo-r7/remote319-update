package com.noor.launcher.feature.islamic

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.islamic.quran.AyahRef
import org.junit.Test

/** Ids reach the Islamic Center from gestures, shortcuts, search and saved state: each must round-trip. */
class IslamicDestinationsTest {
    private val every = listOf(
        IslamicScreen.Hub,
        IslamicScreen.Prayers,
        IslamicScreen.Quran,
        IslamicScreen.Reader(surah = 2, ayah = 255),
        IslamicScreen.Reader(surah = 114, ayah = 1),
        IslamicScreen.Adhkar,
        IslamicScreen.AdhkarChapter(27),
        IslamicScreen.Tasbih,
        IslamicScreen.Calendar,
        IslamicScreen.Qibla,
        IslamicScreen.Night,
    )

    @Test
    fun `every screen survives its id`() {
        every.forEach { screen ->
            assertWithMessage(screen.toString()).that(IslamicDestinations.parse(IslamicDestinations.idOf(screen))).isEqualTo(screen)
        }
    }

    @Test
    fun `links to an ayah and a chapter open them`() {
        assertThat(IslamicDestinations.parse(IslamicDestinations.reader(AyahRef(18, 10)))).isEqualTo(IslamicScreen.Reader(18, 10))
        assertThat(IslamicDestinations.parse("quran/36")).isEqualTo(IslamicScreen.Reader(36, 1))
        assertThat(IslamicDestinations.parse(IslamicDestinations.adhkarChapter(1))).isEqualTo(IslamicScreen.AdhkarChapter(1))
    }

    @Test
    fun `anything unknown or malformed falls back instead of failing`() {
        assertThat(IslamicDestinations.parse(null)).isEqualTo(IslamicScreen.Hub)
        assertThat(IslamicDestinations.parse("")).isEqualTo(IslamicScreen.Hub)
        assertThat(IslamicDestinations.parse("settings")).isEqualTo(IslamicScreen.Hub)
        assertThat(IslamicDestinations.parse("quran/115:1")).isEqualTo(IslamicScreen.Quran)
        assertThat(IslamicDestinations.parse("quran/0:1")).isEqualTo(IslamicScreen.Quran)
        assertThat(IslamicDestinations.parse("quran/2:0")).isEqualTo(IslamicScreen.Quran)
        assertThat(IslamicDestinations.parse("quran/x")).isEqualTo(IslamicScreen.Quran)
        assertThat(IslamicDestinations.parse("adhkar/x")).isEqualTo(IslamicScreen.Adhkar)
        assertThat(IslamicDestinations.parse(" qibla ")).isEqualTo(IslamicScreen.Qibla)
    }
}
