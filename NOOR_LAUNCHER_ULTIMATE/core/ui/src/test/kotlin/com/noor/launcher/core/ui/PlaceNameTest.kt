package com.noor.launcher.core.ui

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.PrayerLocation
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaceNameTest {
    private val arabic = Locale.forLanguageTag("ar")

    @Test
    fun `a city from the list follows the UI language`() {
        // Saved while the UI was Arabic, shown after switching to English (and back).
        val riyadh = PrayerLocation("الرياض", 24.6333, 46.7167, "Asia/Riyadh", LocationSource.CITY_LIST)

        assertThat(riyadh.localizedName(Locale.ENGLISH)).isEqualTo("Riyadh")
        assertThat(riyadh.localizedName(arabic)).isEqualTo("الرياض")
    }

    @Test
    fun `GPS and manual places keep the name they were saved with`() {
        val gps = PrayerLocation("قرب الرياض", 24.7, 46.6, "Asia/Riyadh", LocationSource.GPS)
        val manual = PrayerLocation("مسجد الحي", 24.7, 46.6, "Asia/Riyadh", LocationSource.MANUAL)

        assertThat(gps.localizedName(Locale.ENGLISH)).isEqualTo("قرب الرياض")
        assertThat(manual.localizedName(Locale.ENGLISH)).isEqualTo("مسجد الحي")
    }
}
