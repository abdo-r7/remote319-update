package com.noor.launcher.core.search

/**
 * One place the search looks in. Implementations are bound into a set with Hilt, so a feature
 * module can add its own (NOOR's settings come from `feature:settings`).
 */
interface SearchProvider {
    val source: SearchSource

    /** Among the providers of one source, lower comes first when results match equally well. */
    val order: Int get() = 0

    /**
     * Results for [query], best first. Called off the main thread for every change of the query,
     * so it must be quick. It never asks for a permission: without one it returns nothing.
     */
    suspend fun search(query: SearchQuery): List<SearchResult>

    /**
     * Reads ahead whatever is slow to read (contacts, the files in the chosen folders), so the
     * first letters typed find it at once. Called when the App Library opens, if the source is on.
     */
    suspend fun prepare() {}

    /** Lets go of anything kept in memory, because the user turned the source off. */
    fun release() {}
}
