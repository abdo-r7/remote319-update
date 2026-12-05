package com.noor.launcher.feature.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.feature.settings.search.NoorSettingsIndex
import com.noor.launcher.feature.settings.search.NoorSettingsSearchProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class NoorSettingsSearchTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun search(text: String) = runBlocking { NoorSettingsSearchProvider(context).search(SearchQuery(text)) }

    @Test
    fun `a row is found by its own name and opens the page it is on`() {
        val wallpaper = search("الخلفية").first()
        assertThat(wallpaper.title).isEqualTo("الخلفية")
        assertThat(wallpaper.rank).isEqualTo(MatchRank.EXACT)
        assertThat(wallpaper.subtitle).isEqualTo("إعدادات نور · المظهر")
        assertThat(wallpaper.target).isEqualTo(SearchTarget.NoorSettings(SettingsDestinations.APPEARANCE))
        assertThat(search("حول نور").first().subtitle).isEqualTo("إعدادات نور")
    }

    @Test
    fun `other words, in either language, find a row`() {
        assertThat(search("داكن").first().title).isEqualTo("السمة")
        assertThat(search("dark").first().title).isEqualTo("السمة")
        assertThat(search("hidden").first().title).isEqualTo("التطبيقات المخفية")
        assertThat(search("حنفي").single().target).isEqualTo(SearchTarget.NoorSettings(SettingsDestinations.PRAYER))
        assertThat(search("144hz").single().title).isEqualTo("معدل تحديث الشاشة")
    }

    @Test
    fun `results rank the closest name first`() {
        // "الصلاة" is the prayer page's own word, so it comes before a row that only mentions prayer.
        val prayer = search("الصلاة").map { it.title }
        assertThat(prayer.first()).isEqualTo("مواقيت الصلاة والتقويم")
        assertThat(prayer).contains("بطاقة الصلاة")
        // Exact name, then a name that starts with the query, then a word inside a name, then
        // rows found only through another word for them ("قفل الشاشة", lock screen; "تدوير
        // الشاشة", screen rotation).
        assertThat(search("الشاشة").map { it.title }).containsExactly(
            "الشاشة الرئيسية", "الشاشة الرئيسية الافتراضية", "معدل تحديث الشاشة", "خدمة إيماءات نور", "تعديل إعدادات النظام",
        ).inOrder()
        assertThat(search("قفل الشاشة").first().target).isEqualTo(SearchTarget.NoorSettings(SettingsDestinations.GESTURES))
        assertThat(search("موقع").first().target).isEqualTo(SearchTarget.NoorSettings(SettingsDestinations.LOCATION))
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English the names are English`() {
        val theme = search("theme").first()
        assertThat(theme.title).isEqualTo("Theme")
        assertThat(theme.subtitle).isEqualTo("NOOR settings · Appearance")
        assertThat(search("خلفية").first().title).isEqualTo("Wallpaper")
    }

    @Test
    fun `every entry opens a real page and has a unique key`() {
        NoorSettingsIndex.entries.forEach { entry ->
            // The privacy center's pages open in a screen of their own (checked in the app's DestinationsTest).
            if (SettingsDestinations.privacyPage(entry.destination) != null) return@forEach
            val page = SettingsDestinations.fromId(entry.destination)
            assertThat(page == SettingsPage.Main).isEqualTo(entry.destination == SettingsDestinations.MAIN)
        }
        assertThat(NoorSettingsIndex.entries.map { it.key }).containsNoDuplicates()
    }
}
