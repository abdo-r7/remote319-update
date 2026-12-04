package com.noor.launcher.feature.alarms.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class AlarmsSearchProviderTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun search(text: String) = runBlocking { AlarmsSearchProvider(context).search(SearchQuery(text)) }

    private val SearchResult.opens get() = (target as SearchTarget.Activity).intent

    @Test
    fun `alarm finds the alarms, which open their screen`() {
        val alarms = search("منبه").first()
        assertThat(alarms.title).isEqualTo("المنبهات")
        assertThat(alarms.glyph).isEqualTo(SearchGlyph.ALARM)
        assertThat(alarms.opens.component?.className).isEqualTo(NoorScreens.ALARMS_ACTIVITY)
        assertThat(alarms.opens.getStringExtra(NoorScreens.EXTRA_ALARM)).isNull()
    }

    @Test
    fun `each alarm is found by its moment, in either language, and opens its own page`() {
        val fajr = search("فجر").first()
        assertThat(fajr.title).isEqualTo("منبه الفجر")
        assertThat(fajr.opens.getStringExtra(NoorScreens.EXTRA_ALARM)).isEqualTo("FAJR")
        assertThat(search("الكهف").first().opens.getStringExtra(NoorScreens.EXTRA_ALARM)).isEqualTo("JUMUAH")
        assertThat(search("jumuah").first().title).isEqualTo("منبه الجمعة")
        assertThat(search("دوام").first().opens.getStringExtra(NoorScreens.EXTRA_ALARM)).isEqualTo("WORK")
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English the names are English`() {
        assertThat(search("work alarm").first().title).isEqualTo("Work alarm")
        assertThat(search("منبه الفجر").first().title).isEqualTo("Fajr alarm")
    }
}
