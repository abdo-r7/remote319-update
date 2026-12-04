package com.noor.launcher.core.data.usage

import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.database.dao.LaunchEventDao
import com.noor.launcher.core.database.dao.UsageDao
import com.noor.launcher.core.database.entity.LaunchEventEntity
import com.noor.launcher.core.model.AppKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device launch history for "Recent" and Adaptive Home suggestions. Only launches made from
 * NOOR are recorded (no UsageStats permission), and only while the user allows it.
 */
interface UsageRepository {
    suspend fun recordLaunch(app: AppKey)
    fun recentApps(limit: Int): Flow<List<AppKey>>

    /** Apps the user tends to open around this time of day (last 28 days), most frequent first. */
    fun suggestions(limit: Int): Flow<List<AppKey>>
    suspend fun clear()
    suspend fun forgetPackage(packageName: String)
}

@Singleton
class RoomUsageRepository @Inject constructor(
    private val usageDao: UsageDao,
    private val eventDao: LaunchEventDao,
    private val time: TimeSource,
) : UsageRepository {

    override suspend fun recordLaunch(app: AppKey) {
        val now = time.now()
        val key = app.flatten()
        usageDao.recordLaunch(key, now.toInstant().toEpochMilli())
        eventDao.insert(
            LaunchEventEntity(appKey = key, timestamp = now.toInstant().toEpochMilli(), hourOfDay = now.hour, dayOfWeek = now.dayOfWeek.value),
        )
        eventDao.deleteOlderThan(now.minus(RETENTION).toInstant().toEpochMilli())
    }

    override fun recentApps(limit: Int): Flow<List<AppKey>> =
        usageDao.observeRecent(limit).map { list -> list.mapNotNull { AppKey.unflatten(it.appKey) } }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun suggestions(limit: Int): Flow<List<AppKey>> =
        time.minuteTicks
            .map { it.hour }
            .distinctUntilChanged()
            .flatMapLatest { hour ->
                val since = time.now().minus(RETENTION).toInstant().toEpochMilli()
                val window = eventDao.observeTopInHours(since, (hour - 1).coerceAtLeast(0), (hour + 1).coerceAtMost(23), limit)
                combine(window, usageDao.observeMostUsed(limit)) { inWindow, mostUsed ->
                    (inWindow.filter { it.launches >= MIN_LAUNCHES_FOR_HABIT }.map { it.appKey } + mostUsed.map { it.appKey })
                        .distinct()
                        .take(limit)
                        .mapNotNull(AppKey::unflatten)
                }
            }

    override suspend fun clear() {
        usageDao.clear()
        eventDao.clear()
    }

    override suspend fun forgetPackage(packageName: String) {
        usageDao.deletePackage(packageName)
        eventDao.deletePackage(packageName)
    }

    private companion object {
        val RETENTION: Duration = Duration.ofDays(28)
        const val MIN_LAUNCHES_FOR_HABIT = 2
    }
}
