package com.noor.launcher.core.islamic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ZoneTabTest {

    @Test
    fun `parses minute and second precision ISO 6709 coordinates`() {
        val (lat, lon) = ZoneTab.parseCoordinates("+3003+03115")!!
        assertThat(lat).isWithin(1e-9).of(30 + 3 / 60.0)
        assertThat(lon).isWithin(1e-9).of(31 + 15 / 60.0)

        val (lat2, lon2) = ZoneTab.parseCoordinates("-332654-0703040")!!
        assertThat(lat2).isWithin(1e-9).of(-(33 + 26 / 60.0 + 54 / 3600.0))
        assertThat(lon2).isWithin(1e-9).of(-(70 + 30 / 60.0 + 40 / 3600.0))
    }

    @Test
    fun `rejects malformed coordinates`() {
        assertThat(ZoneTab.parseCoordinates("3003+03115")).isNull()
        assertThat(ZoneTab.parseCoordinates("+3075+03115")).isNull()
        assertThat(ZoneTab.parseCoordinates("+30a3+03115")).isNull()
    }

    @Test
    fun `parses tab separated rows and skips comments`() {
        val text = """
            # comment
            EG	+3003+03115	Africa/Cairo
            SA	+2438+04643	Asia/Riyadh
            bad line
        """.trimIndent()
        val rows = ZoneTab.parse(text)
        assertThat(rows.map { it.zoneId }).containsExactly("Africa/Cairo", "Asia/Riyadh").inOrder()
        assertThat(rows[1].countryCode).isEqualTo("SA")
    }

    @Test
    fun `haversine distance Cairo to Riyadh is about 1640 km`() {
        // Independent reference: great-circle Cairo (30.05,31.25) to Riyadh (24.633,46.717).
        assertThat(ZoneTab.distanceKm(30.05, 31.25, 24.6333, 46.7167)).isWithin(10.0).of(1640.0)
        assertThat(ZoneTab.distanceKm(10.0, 10.0, 10.0, 10.0)).isWithin(1e-9).of(0.0)
    }
}
