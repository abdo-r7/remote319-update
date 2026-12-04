package com.noor.launcher.core.search.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.noor.launcher.core.search.BilingualIndex
import com.noor.launcher.core.search.IndexEntry
import com.noor.launcher.core.search.R
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Pages of the phone's Settings app, by name or by another word for them. */
@Singleton
class SystemSettingsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : SearchProvider {
    override val source = SearchSource.SETTINGS

    // NOOR's own settings come first when both match equally well.
    override val order = 1

    // Built on the first search: a page this phone lacks is never offered.
    private val index: BilingualIndex<SystemSetting> by lazy {
        BilingualIndex(context, SystemSettingsCatalog.entries.filter { resolves(it.intent()) }.map { IndexEntry(it, it.title, it.aliases) })
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val subtitle = context.getString(R.string.search_system_settings)
        return index.search(query).map { match ->
            val setting = match.item
            SearchResult(
                id = "system-settings:${setting.id}",
                source = source,
                // Read on every search, so it follows a change of language.
                title = context.getString(setting.title),
                subtitle = subtitle,
                rank = match.rank,
                target = SearchTarget.Activity(setting.intent()),
                glyph = SearchGlyph.SETTINGS,
            )
        }
    }

    private fun resolves(intent: Intent): Boolean {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return info != null
    }
}
