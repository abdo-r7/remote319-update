package com.noor.launcher.core.search

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.search.settings.SystemSettingsCatalog
import com.noor.launcher.core.search.settings.SystemSettingsProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class SystemSettingsProviderTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val everyPage = SystemSettingsCatalog.entries.map { it.action }

    /** Makes these Settings actions resolvable, as the phone's Settings app does. */
    private fun phoneHas(actions: List<String>) {
        val pm = shadowOf(context.packageManager)
        actions.forEach { action ->
            val component = ComponentName("com.android.settings", "com.android.settings.${action.substringAfterLast('.')}")
            pm.addActivityIfNotPresent(component)
            pm.addIntentFilterForActivity(component, IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    private fun search(text: String) = runBlocking { SystemSettingsProvider(context).search(SearchQuery(text)) }

    @Test
    fun `a page is found by its name or by another word for it, in either language`() {
        phoneHas(everyPage)
        assertThat(search("واي فاي").first().title).isEqualTo("واي فاي")
        assertThat(search("wifi").first().id).isEqualTo("system-settings:wifi")
        assertThat(search("سماعات").single().id).isEqualTo("system-settings:bluetooth")
        val display = search("سطوع").single()
        assertThat(display.title).isEqualTo("الشاشة")
        assertThat(display.subtitle).isEqualTo("إعدادات الهاتف")
        assertThat((display.target as SearchTarget.Activity).intent.action).isEqualTo("android.settings.DISPLAY_SETTINGS")
    }

    @Test
    fun `results rank the exact name first, then words that start with the query`() {
        phoneHas(everyPage)
        val results = search("الشاشة")
        // A word in a title before a word in another name for the page; the shorter title first;
        // otherwise the catalog's order.
        assertThat(results.map { it.title })
            .containsExactly("الشاشة", "بث الشاشة", "تطبيق الشاشة الرئيسية", "التدوير التلقائي", "الأمان", "تسهيل الاستخدام")
            .inOrder()
        assertThat(results.first().rank).isEqualTo(MatchRank.EXACT)
        assertThat(results.drop(1).map { it.rank }.distinct()).containsExactly(MatchRank.WORD_PREFIX)
        assertThat(search("بلو").single().rank).isEqualTo(MatchRank.PREFIX)
    }

    @Test
    fun `a page this phone cannot open is never offered`() {
        phoneHas(listOf("android.settings.WIFI_SETTINGS"))
        assertThat(search("بلوتوث")).isEmpty()
        assertThat(search("nfc")).isEmpty()
        assertThat(search("wifi")).hasSize(1)
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English the titles are English and Arabic words still work`() {
        phoneHas(everyPage)
        val display = search("سطوع").single()
        assertThat(display.title).isEqualTo("Display")
        assertThat(display.subtitle).isEqualTo("Phone settings")
        assertThat(search("bluetooth").single().title).isEqualTo("Bluetooth")
    }

    @Test
    fun `every page is declared for package visibility and has a unique id`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        SystemSettingsCatalog.entries.forEach {
            assertWithMessage(it.id).that(manifest).contains("android:name=\"${it.action}\"")
        }
        assertThat(SystemSettingsCatalog.entries.map { it.id }).containsNoDuplicates()
    }
}
