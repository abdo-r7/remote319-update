package com.noor.launcher.core.data.search

import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.database.dao.SearchHistoryDao
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Recent search queries, kept on the device only while the user allows it. */
interface SearchHistoryRepository {
    fun recent(limit: Int): Flow<List<String>>
    suspend fun record(query: String)
    suspend fun delete(query: String)
    suspend fun clear()
}

@Singleton
class RoomSearchHistoryRepository @Inject constructor(
    private val dao: SearchHistoryDao,
    private val settings: SettingsRepository,
    private val time: TimeSource,
) : SearchHistoryRepository {

    override fun recent(limit: Int): Flow<List<String>> = dao.observeRecent(limit).map { list -> list.map { it.query } }

    override suspend fun record(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < MIN_LENGTH || !settings.settings.first().privacy.keepSearchHistory) return
        val existing = dao.get(trimmed)
        dao.upsert(
            SearchHistoryEntity(trimmed, time.now().toInstant().toEpochMilli(), (existing?.useCount ?: 0) + 1),
        )
    }

    override suspend fun delete(query: String) = dao.delete(query)

    override suspend fun clear() = dao.clear()

    private companion object {
        const val MIN_LENGTH = 2
    }
}
