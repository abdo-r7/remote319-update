package com.noor.launcher.feature.appdrawer

import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp

/** One letter section of the A–Z list. */
data class LetterGroup(val letter: String, val apps: List<LauncherApp>)

/** One category card of the App Library. */
data class CategoryGroup(val category: AppCategory, val apps: List<LauncherApp>)

/** An app found by a search, with how well it matched. */
data class AppMatch(val app: LauncherApp, val rank: MatchRank)

/**
 * Instant, offline app search. Arabic is normalized (diacritics, hamza forms, taa marbuta,
 * Eastern digits) so "اذكار" finds "أذكار" and "واتساب" finds "واتسآب". Package names match too,
 * so typing "whatsapp" finds an app whose label is Arabic.
 */
object AppSearch {

    fun search(apps: List<LauncherApp>, rawQuery: String): List<LauncherApp> = rankedSearch(apps, rawQuery).map { it.app }

    /**
     * Matches best first: by the label ([TextMatch]), then apps of a category named by the query,
     * then package names. Inside each step the catalog's locale-aware alphabetical order is kept.
     */
    fun rankedSearch(apps: List<LauncherApp>, rawQuery: String): List<AppMatch> {
        val q = ArabicText.normalize(rawQuery)
        if (q.isBlank()) return emptyList()
        val compact = q.replace(" ", "")
        val matchingCategories = AppCategory.entries.filter { c ->
            ArabicText.normalize(c.arabicLabel).contains(q) || ArabicText.normalize(c.englishLabel).contains(q)
        }.toSet()
        return apps.mapNotNull { app ->
            val label = TextMatch.rank(q, app.searchKey)
            when {
                label != MatchRank.NONE -> Triple(MatchRank.EXACT.ordinal - label.ordinal, app, label)
                app.category in matchingCategories -> Triple(CATEGORY, app, MatchRank.RELATED)
                compact.length >= 3 && app.packageName.lowercase().contains(compact) -> Triple(PACKAGE, app, MatchRank.RELATED)
                else -> null
            }
        }
            .sortedBy { it.first } // stable
            .map { (_, app, rank) -> AppMatch(app, rank) }
    }

    // After the label ranks (0 = exact … 4 = contains).
    private const val CATEGORY = 5
    private const val PACKAGE = 6

    /** A–Z sections in catalog (collator) order; the letter is the first normalized character. */
    fun letterGroups(apps: List<LauncherApp>): List<LetterGroup> {
        val groups = LinkedHashMap<String, MutableList<LauncherApp>>()
        for (app in apps) {
            val first = app.searchKey.firstOrNull { it.isLetterOrDigit() }
            val letter = when {
                first == null -> "#"
                first.isDigit() -> "#"
                else -> first.uppercaseChar().toString()
            }
            groups.getOrPut(letter) { mutableListOf() }.add(app)
        }
        return groups.map { (letter, list) -> LetterGroup(letter, list) }
    }

    fun categoryGroups(apps: List<LauncherApp>): List<CategoryGroup> =
        apps.groupBy { it.category }
            .toSortedMap(compareBy { it.ordinal })
            .map { (category, list) -> CategoryGroup(category, list) }
}
