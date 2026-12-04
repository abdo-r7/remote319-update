package com.noor.launcher.core.data

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.model.LocationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationRepositoryTest {
    private val repository = LocationRepository(ApplicationProvider.getApplicationContext(), Dispatchers.Unconfined)

    @Test
    fun `city list comes from the bundled IANA zone table`() = runTest {
        val cities = repository.cities(Locale.ENGLISH)
        assertThat(cities.size).isGreaterThan(300)
        val cairo = cities.single { it.zoneId == "Africa/Cairo" }
        assertThat(cairo.countryCode).isEqualTo("EG")
        assertThat(cairo.latitude).isWithin(0.1).of(30.05)
        assertThat(cairo.longitude).isWithin(0.1).of(31.25)
        assertThat(cairo.name).isEqualTo("Cairo")
        val location = cairo.toPrayerLocation()
        assertThat(location.source).isEqualTo(LocationSource.CITY_LIST)
        assertThat(location.zoneId).isEqualTo("Africa/Cairo")
    }

    @Test
    fun `city names are localised for Arabic and searchable without diacritics`() = runTest {
        val cities = repository.cities(Locale.forLanguageTag("ar"))
        val riyadh = cities.single { it.zoneId == "Asia/Riyadh" }
        assertThat(riyadh.name).isEqualTo("الرياض")
        assertThat(riyadh.searchKey).contains("الرياض")
    }
}
