package com.noor.launcher.core.search.calculator

import com.noor.launcher.core.common.text.BidiText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** "12×3+4" gives one row with the result, in the user's digits; opening it copies the value. */
class CalculatorProvider @Inject constructor(
    private val settings: SettingsRepository,
) : SearchProvider {
    override val source = SearchSource.CALCULATOR

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val value = Calculator.evaluate(query.text) ?: return emptyList()
        val numerals = settings.settings.first().appearance.numerals
        return listOf(
            SearchResult(
                id = "calculator",
                source = source,
                // Numbers and sums read left to right even in Arabic: "-5" must not show as "5-".
                title = BidiText.ltr(Calculator.display(value, numerals)),
                subtitle = BidiText.ltr(query.text),
                // A calculation is exactly what was asked for: it outranks any name that merely matches.
                rank = MatchRank.EXACT,
                target = SearchTarget.Copy(Calculator.plain(value)),
                glyph = SearchGlyph.CALCULATOR,
            ),
        )
    }
}
