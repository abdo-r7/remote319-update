package com.noor.launcher.core.search.shortcuts

import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Apps' icon shortcuts, by their own names ("محادثة جديدة") or with the app's name before them
 * ("واتساب محادثة"). Only while NOOR is the default home app, which Android requires, and never
 * for an app the user hid from NOOR.
 */
class ShortcutsProvider @Inject constructor(
    private val shortcuts: ShortcutsRepository,
    private val apps: AppsRepository,
    private val hidden: HiddenAppsRepository,
) : SearchProvider {
    override val source = SearchSource.SHORTCUTS

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        if (!shortcuts.isAvailable()) return emptyList()
        val hiddenKeys = hidden.hidden.first()
        val visible = apps.catalog.value.apps.filter { it.key !in hiddenKeys && !it.isSuspended }
        if (visible.isEmpty()) return emptyList()
        val byKey: Map<AppKey, LauncherApp> = visible.associateBy { it.key }
        val firstByPackage: Map<Pair<String, Long>, LauncherApp> = visible.groupBy { it.packageName to it.key.userSerial }.mapValues { it.value.first() }

        return shortcuts.all().mapNotNull { shortcut ->
            val app = shortcut.appKey?.let(byKey::get)
                ?: firstByPackage[shortcut.packageName to shortcut.userSerial]
                ?: return@mapNotNull null
            val label = ArabicText.normalize(shortcut.shortLabel)
            val names = listOfNotNull(label, shortcut.longLabel?.let(ArabicText::normalize), "${app.searchKey} $label")
            val rank = TextMatch.best(query.normalized, names)
            if (rank == MatchRank.NONE) return@mapNotNull null
            SearchResult(
                id = "shortcut:${shortcut.key}",
                source = source,
                title = shortcut.menuLabel,
                subtitle = app.label,
                rank = rank,
                target = SearchTarget.Shortcut(shortcut),
                glyph = SearchGlyph.SHORTCUT,
                app = app.key,
            )
        }.sortedByDescending { it.rank }
    }
}
