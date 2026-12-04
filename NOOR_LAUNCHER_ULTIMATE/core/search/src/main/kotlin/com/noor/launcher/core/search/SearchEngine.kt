package com.noor.launcher.core.search

import android.util.Log
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.model.SearchSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Searches every source the user left on, all at once, and returns one section per source that
 * found something, in [SearchSource] order. Apps are searched by the App Library itself, which
 * already holds them, so their results appear without waiting for this.
 */
@Singleton
class SearchEngine @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards SearchProvider>,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val ordered = providers.sortedWith(compareBy({ it.source }, { it.order }))

    suspend fun search(raw: String): List<SearchSection> {
        val query = SearchQuery(raw)
        if (query.isBlank) return emptyList()
        val found = coroutineScope {
            enabledProviders().map { provider -> async(io) { provider.safely(emptyList()) { search(query) } } }.awaitAll()
        }
        return found.flatten()
            .groupBy { it.source }
            .toSortedMap()
            .map { (source, results) -> SearchSection(source, results.sortedByDescending { it.rank }.take(source.limit)) }
    }

    /** Reads ahead for the sources that are on; see [SearchProvider.prepare]. */
    suspend fun prepare() {
        coroutineScope {
            enabledProviders().forEach { provider -> launch(io) { provider.safely(Unit) { prepare() } } }
        }
    }

    /** The providers of the sources the user left on. The others drop what they kept in memory. */
    private suspend fun enabledProviders(): List<SearchProvider> {
        val enabled = settings.settings.first().search
        val (on, off) = ordered.partition { enabled.allows(it.source) }
        off.forEach { it.release() }
        return on
    }

    private suspend fun <T> SearchProvider.safely(fallback: T, block: suspend SearchProvider.() -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // One failing source (a permission revoked a moment ago, a folder that was removed) must
        // not take the others down with it.
        Log.w(TAG, "${source.name} search failed", e)
        fallback
    }

    private companion object {
        const val TAG = "NoorSearch"
    }
}

/** Whether the user left [source] on. */
fun SearchSettings.allows(source: SearchSource): Boolean = when (source) {
    SearchSource.CALCULATOR -> calculator
    SearchSource.SHORTCUTS -> shortcuts
    SearchSource.SETTINGS -> settings
    SearchSource.CONTACTS -> contacts
    SearchSource.FILES -> files && fileFolders.isNotEmpty()
    SearchSource.ISLAMIC -> islamic
    SearchSource.ASSISTANT -> assistant
}
