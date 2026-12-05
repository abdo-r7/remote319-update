package com.noor.launcher.feature.spaces.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.spaces.SpacesDestinations
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class SpacesSearchProviderTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun search(text: String) = runBlocking { SpacesSearchProvider(context).search(SearchQuery(text)) }

    private val SearchResult.opens get() = (target as SearchTarget.Activity).intent

    @Test
    fun `driving finds driving mode, which opens straight into it`() {
        val driving = search("وضع القيادة").first()
        assertThat(driving.title).isEqualTo("وضع القيادة")
        assertThat(driving.glyph).isEqualTo(SearchGlyph.DRIVING)
        assertThat(driving.opens.component?.className).isEqualTo(NoorScreens.SPACES_ACTIVITY)
        assertThat(driving.opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.DRIVING.id)
        assertThat(search("سيارة").first().opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.DRIVING.id)
        assertThat(search("android auto").first().title).isEqualTo("وضع القيادة")
    }

    @Test
    fun `each space is found by its name in either language, the hub by the word spaces`() {
        assertThat(search("سفر").first().opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.TRAVEL.id)
        assertThat(search("ترفيه").first().opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.ENTERTAINMENT.id)
        val hub = search("مساحات").first()
        assertThat(hub.title).isEqualTo("مساحات نور")
        assertThat(hub.opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isNull()
    }

    @Test
    fun `tasks are found by name, and a new task opens the page ready to write it`() {
        val tasks = search("مهامي").first()
        assertThat(tasks.title).isEqualTo("المهام")
        assertThat(tasks.glyph).isEqualTo(SearchGlyph.TASKS)
        assertThat(tasks.opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.TASKS.id)
        val new = search("مهمة جديدة").first()
        assertThat(new.title).isEqualTo("مهمة جديدة")
        assertThat(new.opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(SpacesDestinations.TASKS_NEW)
        assertThat(search("to-do").first().opens.getStringExtra(NoorScreens.EXTRA_SPACE)).isEqualTo(NoorSpace.TASKS.id)
        assertThat(new.id).isNotEqualTo(tasks.id)
    }

    @Test
    fun `a space that is only planned is not found`() {
        NoorSpace.entries.filterNot { it.built }.forEach { planned ->
            assertThat(SpacesIndex.entries.map { it.space }).doesNotContain(planned)
        }
        assertThat(search("المنزل الذكي")).isEmpty()
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English the names are English`() {
        assertThat(search("driving").first().title).isEqualTo("Driving mode")
        assertThat(search("السفر").first().title).isEqualTo("Travel")
    }
}
