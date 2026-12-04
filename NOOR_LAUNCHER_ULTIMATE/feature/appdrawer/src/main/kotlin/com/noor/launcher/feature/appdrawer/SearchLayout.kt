package com.noor.launcher.feature.appdrawer

import androidx.compose.runtime.Immutable
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSection
import com.noor.launcher.core.search.SearchSource

/** What the keyboard's "go" key opens: always the first thing shown. */
sealed interface TopHit {
    data class App(val app: LauncherApp) : TopHit
    data class Result(val result: SearchResult) : TopHit
}

/** One block of search results, in the order they are shown. */
@Immutable
sealed interface SearchBlock {
    data class Calculator(val result: SearchResult) : SearchBlock
    data class Apps(val apps: List<LauncherApp>) : SearchBlock
    data class Section(val section: SearchSection) : SearchBlock
}

/** The blocks to show for a search, and the [topHit] that "go" opens. */
data class ArrangedSearch(val blocks: List<SearchBlock>, val topHit: TopHit?)

/**
 * Orders a search's results. A sum's answer comes first. Apps come next, unless another source
 * found something strictly better (an exact setting against a part of an app's name): that
 * source's results then come before the apps. Either way, "go" opens the first thing shown.
 */
internal object SearchLayout {

    fun arrange(apps: List<AppMatch>, sections: List<SearchSection>): ArrangedSearch {
        val calculator = sections.firstOrNull { it.source == SearchSource.CALCULATOR }?.results?.firstOrNull()
        val others = sections.filter { it.source != SearchSource.CALCULATOR && it.results.isNotEmpty() }
        val bestApp = apps.firstOrNull()
        // The first section with the best match: earlier sources win ties.
        val bestOther = others.maxByOrNull { it.results.first().rank }
        val lead = bestOther?.takeIf { bestApp == null || it.results.first().rank > bestApp.rank }

        val blocks = buildList {
            calculator?.let { add(SearchBlock.Calculator(it)) }
            lead?.let { add(SearchBlock.Section(it)) }
            if (apps.isNotEmpty()) add(SearchBlock.Apps(apps.map { it.app }))
            others.filter { it !== lead }.forEach { add(SearchBlock.Section(it)) }
        }
        val topHit = when {
            calculator != null -> TopHit.Result(calculator)
            lead != null -> TopHit.Result(lead.results.first())
            bestApp != null -> TopHit.App(bestApp.app)
            else -> null
        }
        return ArrangedSearch(blocks, topHit)
    }
}
