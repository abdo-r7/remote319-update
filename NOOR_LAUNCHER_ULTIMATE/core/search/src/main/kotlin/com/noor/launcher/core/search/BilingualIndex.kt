package com.noor.launcher.core.search

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import java.util.Locale

/** An item known by a title from resources and by [aliases]: other words people type for it. */
class IndexEntry<T>(val item: T, @StringRes val title: Int, val aliases: List<String>)

/** An item that matched, with how well. */
class IndexMatch<T>(val item: T, val rank: MatchRank)

/**
 * Searches named items in both of NOOR's languages at once: "خلفية" finds "Wallpaper" while
 * NOOR is in English, and "wifi" finds "واي فاي" while it is in Arabic.
 *
 * Results come best first: the higher [MatchRank]; then a match in the title before one in an
 * alias; then, among title matches, the shorter title, which is closer to what was typed.
 * Otherwise the entries keep their order.
 */
class BilingualIndex<T>(context: Context, private val entries: List<IndexEntry<T>>) {

    private class Names(val titles: List<String>, val aliases: List<String>)

    private class Scored<T>(val item: T, val rank: MatchRank, val inTitle: Boolean, val titleLength: Int)

    private val names: List<Names> = run {
        val languages = LANGUAGES.map { context.inLocale(it) }
        entries.map { entry ->
            Names(
                titles = languages.map { ArabicText.normalize(it.getString(entry.title)) }.distinct(),
                aliases = entry.aliases.map(ArabicText::normalize),
            )
        }
    }

    fun search(query: SearchQuery): List<IndexMatch<T>> {
        if (query.isBlank) return emptyList()
        return entries.indices.mapNotNull { i ->
            val name = names[i]
            var titleRank = MatchRank.NONE
            var titleLength = Int.MAX_VALUE
            for (title in name.titles) {
                val rank = TextMatch.rank(query.normalized, title)
                if (rank > titleRank || (rank == titleRank && rank != MatchRank.NONE && title.length < titleLength)) {
                    titleRank = rank
                    titleLength = title.length
                }
            }
            val aliasRank = TextMatch.best(query.normalized, name.aliases)
            val rank = maxOf(titleRank, aliasRank)
            if (rank == MatchRank.NONE) null else Scored(entries[i].item, rank, inTitle = titleRank >= aliasRank, titleLength)
        }
            .sortedWith(BEST_FIRST)
            .map { IndexMatch(it.item, it.rank) }
    }

    private companion object {
        val LANGUAGES: List<Locale> = listOf(Locale.forLanguageTag("ar"), Locale.ENGLISH)

        val BEST_FIRST: Comparator<Scored<*>> = compareByDescending<Scored<*>> { it.rank }
            .thenByDescending { it.inTitle }
            .thenBy { if (it.inTitle) it.titleLength else 0 }

        fun Context.inLocale(locale: Locale): Context =
            createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
    }
}
