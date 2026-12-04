package com.noor.launcher.feature.appdrawer

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSection
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import com.noor.launcher.core.testing.testApp
import org.junit.Test

class SearchLayoutTest {
    private val quran = AppMatch(testApp("com.quran", "القرآن"), MatchRank.PREFIX)
    private val weak = AppMatch(testApp("com.tafsir", "تفسير القرآن"), MatchRank.CONTAINS)

    private fun result(id: String, source: SearchSource, rank: MatchRank) =
        SearchResult(id, source, id, null, rank, SearchTarget.Copy(id), SearchGlyph.SEARCH)

    private fun section(source: SearchSource, vararg ranks: MatchRank) =
        SearchSection(source, ranks.mapIndexed { i, r -> result("${source.name}$i", source, r) })

    @Test
    fun `apps come first unless another source matched strictly better`() {
        val settings = section(SearchSource.SETTINGS, MatchRank.PREFIX)
        val contacts = section(SearchSource.CONTACTS, MatchRank.WORD_PREFIX)
        val tie = SearchLayout.arrange(listOf(quran), listOf(settings, contacts))
        assertThat(tie.blocks).containsExactly(
            SearchBlock.Apps(listOf(quran.app)), SearchBlock.Section(settings), SearchBlock.Section(contacts),
        ).inOrder()
        assertThat(tie.topHit).isEqualTo(TopHit.App(quran.app))

        val exactContact = section(SearchSource.CONTACTS, MatchRank.EXACT)
        val better = SearchLayout.arrange(listOf(weak), listOf(settings, exactContact))
        assertThat(better.blocks).containsExactly(
            SearchBlock.Section(exactContact), SearchBlock.Apps(listOf(weak.app)), SearchBlock.Section(settings),
        ).inOrder()
        assertThat(better.topHit).isEqualTo(TopHit.Result(exactContact.results.first()))
    }

    @Test
    fun `a sum's answer leads and is what go copies`() {
        val calculator = section(SearchSource.CALCULATOR, MatchRank.EXACT)
        val files = section(SearchSource.FILES, MatchRank.EXACT)
        val arranged = SearchLayout.arrange(listOf(quran), listOf(calculator, files))
        assertThat(arranged.blocks.first()).isEqualTo(SearchBlock.Calculator(calculator.results.first()))
        assertThat(arranged.topHit).isEqualTo(TopHit.Result(calculator.results.first()))
        // Equal best matches in two sources: the earlier source leads.
        val shortcuts = section(SearchSource.SHORTCUTS, MatchRank.EXACT)
        val noApps = SearchLayout.arrange(emptyList(), listOf(shortcuts, files))
        assertThat(noApps.blocks).containsExactly(SearchBlock.Section(shortcuts), SearchBlock.Section(files)).inOrder()
    }

    @Test
    fun `nothing found leaves nothing to open`() {
        val arranged = SearchLayout.arrange(emptyList(), emptyList())
        assertThat(arranged.blocks).isEmpty()
        assertThat(arranged.topHit).isNull()
    }
}
