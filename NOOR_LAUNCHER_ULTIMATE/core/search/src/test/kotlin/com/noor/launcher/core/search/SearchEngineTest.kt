package com.noor.launcher.core.search

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.SearchSettings
import com.noor.launcher.core.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchEngineTest {

    private class Source(
        override val source: SearchSource,
        override val order: Int = 0,
        private val found: (SearchQuery) -> List<SearchResult>,
    ) : SearchProvider {
        var searches = 0
        var prepares = 0
        var releases = 0
        override suspend fun search(query: SearchQuery): List<SearchResult> {
            searches++
            return found(query)
        }
        override suspend fun prepare() {
            prepares++
        }
        override fun release() {
            releases++
        }
    }

    private fun result(id: String, source: SearchSource, rank: MatchRank) =
        SearchResult(id, source, id, null, rank, SearchTarget.Copy(id), SearchGlyph.SEARCH)

    private fun engine(vararg sources: SearchProvider, search: SearchSettings = SearchSettings()) =
        SearchEngine(sources.toSet(), FakeSettingsRepository(NoorSettings(search = search)), Dispatchers.Unconfined)

    @Test
    fun `sections come in source order, each ranked best first and cut to its limit`() = runTest {
        val settings = Source(SearchSource.SETTINGS) { _ ->
            List(9) { result("s$it", SearchSource.SETTINGS, if (it == 8) MatchRank.EXACT else MatchRank.CONTAINS) }
        }
        val calculator = Source(SearchSource.CALCULATOR) { listOf(result("calc", SearchSource.CALCULATOR, MatchRank.EXACT)) }
        val sections = engine(settings, calculator).search("1+1")
        assertThat(sections.map { it.source }).containsExactly(SearchSource.CALCULATOR, SearchSource.SETTINGS).inOrder()
        val rows = sections.last().results
        assertThat(rows).hasSize(SearchSource.SETTINGS.limit)
        assertThat(rows.first().id).isEqualTo("s8")
    }

    @Test
    fun `a source the user turned off is not searched at all`() = runTest {
        val contacts = Source(SearchSource.CONTACTS) { listOf(result("c", SearchSource.CONTACTS, MatchRank.EXACT)) }
        val files = Source(SearchSource.FILES) { listOf(result("f", SearchSource.FILES, MatchRank.EXACT)) }
        val calculator = Source(SearchSource.CALCULATOR) { listOf(result("calc", SearchSource.CALCULATOR, MatchRank.EXACT)) }

        // Contacts and files start off; files also need a folder.
        assertThat(engine(contacts, files).search("ahmad")).isEmpty()
        assertThat(engine(files, search = SearchSettings(files = true)).search("ahmad")).isEmpty()
        assertThat(engine(calculator, search = SearchSettings(calculator = false)).search("1+1")).isEmpty()
        assertThat(contacts.searches + files.searches + calculator.searches).isEqualTo(0)

        val on = SearchSettings(contacts = true, files = true, fileFolders = listOf("content://tree/docs"))
        assertThat(engine(contacts, files, search = on).search("ahmad").map { it.source })
            .containsExactly(SearchSource.CONTACTS, SearchSource.FILES).inOrder()
    }

    @Test
    fun `a failing source does not hide the others`() = runTest {
        val broken = Source(SearchSource.CONTACTS) { throw SecurityException("permission revoked") }
        val settings = Source(SearchSource.SETTINGS) { listOf(result("s", SearchSource.SETTINGS, MatchRank.PREFIX)) }
        val sections = engine(broken, settings, search = SearchSettings(contacts = true)).search("wifi")
        assertThat(sections.map { it.source }).containsExactly(SearchSource.SETTINGS)
    }

    @Test
    fun `equal matches from two providers of one source keep the providers' order`() = runTest {
        val phone = Source(SearchSource.SETTINGS, order = 1) { listOf(result("phone", SearchSource.SETTINGS, MatchRank.PREFIX)) }
        val noor = Source(SearchSource.SETTINGS, order = 0) {
            listOf(result("noor-exact", SearchSource.SETTINGS, MatchRank.EXACT), result("noor", SearchSource.SETTINGS, MatchRank.PREFIX))
        }
        val ids = engine(phone, noor).search("loc").single().results.map { it.id }
        assertThat(ids).containsExactly("noor-exact", "noor", "phone").inOrder()
    }

    @Test
    fun `only the sources that are on read ahead, and those turned off let go of what they read`() = runTest {
        val contacts = Source(SearchSource.CONTACTS) { listOf(result("c", SearchSource.CONTACTS, MatchRank.EXACT)) }
        val files = Source(SearchSource.FILES) { emptyList() }
        val settings = FakeSettingsRepository(NoorSettings(search = SearchSettings(contacts = true)))
        val engine = SearchEngine(setOf(contacts, files), settings, Dispatchers.Unconfined)

        engine.prepare()
        assertThat(contacts.prepares).isEqualTo(1)
        assertThat(files.prepares).isEqualTo(0)
        assertThat(contacts.releases).isEqualTo(0)

        settings.update { it.copy(search = it.search.copy(contacts = false)) }
        assertThat(engine.search("ahmad")).isEmpty()
        assertThat(contacts.searches).isEqualTo(0)
        assertThat(contacts.releases).isEqualTo(1)
    }

    @Test
    fun `a blank query searches nothing`() = runTest {
        val settings = Source(SearchSource.SETTINGS) { listOf(result("s", SearchSource.SETTINGS, MatchRank.PREFIX)) }
        assertThat(engine(settings).search("   ")).isEmpty()
        assertThat(settings.searches).isEqualTo(0)
    }
}
