package com.noor.launcher.core.ai

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.testing.DiskIslamicAssets
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** "NOOR AI commands" in Smart Search (brief, phase 3): what NOOR can do, and questions for the online assistant. */
@RunWith(RobolectricTestRunner::class)
class AssistantSearchProviderTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
    private val time = FakeTimeSource()
    private val hijri = JavaTimeHijriConverter()
    private val settings = FakeSettingsRepository()
    private val local = LocalAssistant(
        context, AssetQuranRepository(DiskIslamicAssets, db.quranUserDao(), time, Dispatchers.Unconfined),
        AssetAdhkarRepository(DiskIslamicAssets, Dispatchers.Unconfined),
        PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), hijri,
        FakeAppsRepository(listOf(testApp("com.whatsapp", "WhatsApp"))), FakeHiddenAppsRepository(), FakeTasksRepository(),
        FakeSmartToolsRepository(), FakeBatteryStatus(), settings, time,
    )
    private val keys = ApiKeyStore(context, FakeKeyCipher())
    private val provider = AssistantSearchProvider(context, local, settings, keys)

    @After
    fun close() {
        db.close()
        File(context.noBackupFilesDir, "ai").deleteRecursively()
    }

    private fun search(text: String): List<SearchResult> = runBlocking {
        provider.prepare()
        provider.search(SearchQuery(text))
    }

    @Test
    fun `a command NOOR understands is offered as one`() {
        val row = search("افتح واتساب").single()
        assertThat(row.id).isEqualTo("assistant:command")
        assertThat(row.source).isEqualTo(SearchSource.ASSISTANT)
        assertThat(row.title).isEqualTo("افتح واتساب")
        assertThat(row.rank).isEqualTo(MatchRank.PREFIX)
        assertThat(row.glyph).isEqualTo(SearchGlyph.ASSISTANT)
        assertThat(row.target).isEqualTo(SearchTarget.NoorAi("افتح واتساب"))
        assertThat(search("آية الكرسي").single().id).isEqualTo("assistant:command")
    }

    @Test
    fun `sums, searches and greetings are left to the calculator and to search itself`() {
        assertThat(search("كم 15 × 4")).isEmpty()
        assertThat(search("ابحث عن أحمد")).isEmpty()
        assertThat(search("السلام عليكم")).isEmpty()
    }

    @Test
    fun `a question is offered to the online assistant only once it is on and has a key`() {
        val question = "ما الحكمة من الصيام؟"
        assertThat(search(question)).isEmpty()

        runBlocking { settings.update { it.copy(ai = AiSettings(cloudEnabled = true, consentVersion = AiSettings.CONSENT_VERSION)) } }
        assertThat(search(question)).isEmpty()

        runBlocking { check(keys.save(KEY)) }
        val row = search(question).single()
        assertThat(row.id).isEqualTo("assistant:ask")
        assertThat(row.subtitle).isEqualTo(question)
        assertThat(row.rank).isEqualTo(MatchRank.RELATED)
        assertThat(row.target).isEqualTo(SearchTarget.NoorAi(question))
    }

    @Test
    fun `a name being typed is not taken for a question`() {
        assertThat(AssistantSearchProvider.looksLikeQuestion("واتساب")).isFalse()
        assertThat(AssistantSearchProvider.looksLikeQuestion("ما حكم")).isFalse()
        assertThat(AssistantSearchProvider.looksLikeQuestion("ما حكم الصيام")).isTrue()
        assertThat(AssistantSearchProvider.looksLikeQuestion("زكاة؟")).isTrue()
        assertThat(AssistantSearchProvider.looksLikeQuestion("zakat? ")).isTrue()
    }

    @Test
    fun `one letter is too little to go on`() {
        assertThat(search("ي")).isEmpty()
        assertThat(search("  ")).isEmpty()
    }

    private companion object {
        const val KEY = "sk-ant-api03-test-0000000000WXYZ"
    }
}
