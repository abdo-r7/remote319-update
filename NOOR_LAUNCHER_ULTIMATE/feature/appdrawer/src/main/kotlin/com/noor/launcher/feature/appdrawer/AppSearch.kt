package com.noor.launcher.feature.appdrawer

import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp

/** One letter section of the A–Z list. */
data class LetterGroup(val letter: String, val apps: List<LauncherApp>)

/** One category card of the App Library. */
data class CategoryGroup(val category: AppCategory, val apps: List<LauncherApp>)

/**
 * Instant, offline app search. Arabic is normalized (diacritics, hamza forms, taa marbuta,
 * Eastern digits) so "اذكار" finds "أذكار" and "واتساب" finds "واتسآب". Package names match too,
 * so typing "whatsapp" finds an app whose label is Arabic.
 */
object AppSearch {

    private const val EXACT = 0
    private const val PREFIX = 1
    private const val WORD_PREFIX = 2
    private const val ALL_TOKENS = 3
    private const val CONTAINS = 4
    private const val CATEGORY = 5
    private const val PACKAGE = 6

    fun search(apps: List<LauncherApp>, rawQuery: String): List<LauncherApp> {
        val q = ArabicText.normalize(rawQuery)
        if (q.isBlank()) return emptyList()
        val tokens = q.split(' ').filter(String::isNotBlank)
        val compact = q.replace(" ", "")
        val matchingCategories = AppCategory.entries.filter { c ->
            ArabicText.normalize(c.arabicLabel).contains(q) || ArabicText.normalize(c.englishLabel).contains(q)
        }.toSet()
        return apps.mapNotNull { app ->
            val key = app.searchKey
            val words = key.split(' ')
            val score = when {
                key == q -> EXACT
                key.startsWith(q) -> PREFIX
                words.any { it.startsWith(q) } -> WORD_PREFIX
                tokens.size > 1 && tokens.all { t -> words.any { it.startsWith(t) } } -> ALL_TOKENS
                key.contains(q) -> CONTAINS
                app.category in matchingCategories -> CATEGORY
                compact.length >= 3 && app.packageName.lowercase().contains(compact) -> PACKAGE
                else -> null
            }
            score?.let { it to app }
        }
            .sortedBy { it.first } // stable: keeps the catalog's locale-aware alphabetical order inside a score
            .map { it.second }
    }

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
