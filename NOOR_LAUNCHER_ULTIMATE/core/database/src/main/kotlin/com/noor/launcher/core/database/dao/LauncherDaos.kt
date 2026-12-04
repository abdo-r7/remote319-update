package com.noor.launcher.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.AppUsageEntity
import com.noor.launcher.core.database.entity.FirstRunEntity
import com.noor.launcher.core.database.entity.HiddenAppEntity
import com.noor.launcher.core.database.entity.LaunchEventEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.LockedAppEntity
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LauncherItemDao {
    @Query("SELECT * FROM launcher_items ORDER BY container, container_id, position")
    fun observeAll(): Flow<List<LauncherItemEntity>>

    @Query("SELECT * FROM launcher_items ORDER BY container, container_id, position")
    suspend fun getAll(): List<LauncherItemEntity>

    @Query("SELECT COUNT(*) FROM launcher_items")
    suspend fun count(): Int

    @Query("SELECT * FROM launcher_items WHERE container = :container AND container_id = :containerId ORDER BY position")
    suspend fun inContainer(container: String, containerId: Long): List<LauncherItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM launcher_items WHERE container = :container AND container_id = :containerId")
    suspend fun maxPosition(container: String, containerId: Long): Int

    @Query("SELECT COALESCE(MAX(container_id), -1) FROM launcher_items WHERE container = 'page'")
    suspend fun maxPage(): Long

    @Insert
    suspend fun insert(item: LauncherItemEntity): Long

    @Insert
    suspend fun insertAll(items: List<LauncherItemEntity>)

    @Update
    suspend fun update(items: List<LauncherItemEntity>)

    @Query("DELETE FROM launcher_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM launcher_items WHERE container = 'folder' AND container_id = :folderId")
    suspend fun deleteFolderContents(folderId: Long)

    @Query("DELETE FROM launcher_items WHERE app_key = :appKey")
    suspend fun deleteByAppKey(appKey: String)

    @Query("DELETE FROM launcher_items WHERE substr(app_key, 1, length(:packagePrefix) + 1) = :packagePrefix || '/'")
    suspend fun deleteByPackage(packagePrefix: String)

    /** Runs [block] as one transaction, so observers never see a half-applied layout change. */
    @Transaction
    suspend fun inTransaction(block: suspend () -> Unit) {
        block()
    }

    /** Re-numbers positions 0..n-1 inside one container, keeping the current order. */
    @Transaction
    suspend fun compact(container: String, containerId: Long) {
        val items = inContainer(container, containerId)
        update(items.mapIndexed { index, item -> item.copy(position = index) })
    }
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM app_usage WHERE app_key = :appKey")
    suspend fun get(appKey: String): AppUsageEntity?

    @Upsert
    suspend fun upsert(entity: AppUsageEntity)

    @Transaction
    suspend fun recordLaunch(appKey: String, at: Long) {
        val current = get(appKey)
        upsert(AppUsageEntity(appKey, (current?.launchCount ?: 0) + 1, at))
    }

    @Query("SELECT * FROM app_usage ORDER BY last_launched_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage ORDER BY launch_count DESC LIMIT :limit")
    fun observeMostUsed(limit: Int): Flow<List<AppUsageEntity>>

    @Query("DELETE FROM app_usage WHERE substr(app_key, 1, length(:packageName) + 1) = :packageName || '/'")
    suspend fun deletePackage(packageName: String)

    @Query("DELETE FROM app_usage")
    suspend fun clear()
}

/** A count of launches of one app inside a time-of-day window. */
data class AppLaunchCount(val appKey: String, val launches: Int)

@Dao
interface LaunchEventDao {
    @Insert
    suspend fun insert(event: LaunchEventEntity)

    /** Most launched apps whose launch hour falls in [fromHour, toHour] (inclusive, 0-23). */
    @Query(
        """
        SELECT app_key AS appKey, COUNT(*) AS launches FROM launch_events
        WHERE timestamp >= :since AND hour_of_day BETWEEN :fromHour AND :toHour
        GROUP BY app_key ORDER BY launches DESC LIMIT :limit
        """,
    )
    fun observeTopInHours(since: Long, fromHour: Int, toHour: Int, limit: Int): Flow<List<AppLaunchCount>>

    @Query("DELETE FROM launch_events WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM launch_events WHERE substr(app_key, 1, length(:packageName) + 1) = :packageName || '/'")
    suspend fun deletePackage(packageName: String)

    @Query("DELETE FROM launch_events")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM launch_events")
    suspend fun count(): Int
}

@Dao
interface HiddenAppDao {
    @Query("SELECT * FROM hidden_apps")
    fun observeAll(): Flow<List<HiddenAppEntity>>

    @Upsert
    suspend fun hide(entity: HiddenAppEntity)

    @Query("DELETE FROM hidden_apps WHERE app_key = :appKey")
    suspend fun unhide(appKey: String)
}

@Dao
interface LockedAppDao {
    @Query("SELECT * FROM locked_apps")
    fun observeAll(): Flow<List<LockedAppEntity>>

    @Upsert
    suspend fun lock(entity: LockedAppEntity)

    @Query("DELETE FROM locked_apps WHERE app_key = :appKey")
    suspend fun unlock(appKey: String)
}

@Dao
interface AppOverrideDao {
    @Query("SELECT * FROM app_overrides")
    fun observeAll(): Flow<List<AppOverrideEntity>>

    @Upsert
    suspend fun upsert(entity: AppOverrideEntity)

    @Query("DELETE FROM app_overrides WHERE package_name = :packageName")
    suspend fun delete(packageName: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY last_used_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE `query` = :query")
    suspend fun get(query: String): SearchHistoryEntity?

    @Upsert
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface SmartToolDao {
    @Query("SELECT * FROM smart_tools ORDER BY position ASC, id ASC")
    fun observeAll(): Flow<List<SmartToolEntity>>

    @Query("SELECT * FROM smart_tools ORDER BY position ASC, id ASC")
    suspend fun getAll(): List<SmartToolEntity>

    @Query("SELECT * FROM smart_tools WHERE id = :id")
    suspend fun get(id: Long): SmartToolEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM smart_tools")
    suspend fun lastPosition(): Int

    @Insert
    suspend fun insert(entity: SmartToolEntity): Long

    @Query("UPDATE smart_tools SET size = :size WHERE id = :id")
    suspend fun setSize(id: Long, size: String)

    @Query("UPDATE smart_tools SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM smart_tools WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM smart_tools WHERE app_widget_id IN (:appWidgetIds)")
    suspend fun deleteAppWidgets(appWidgetIds: List<Int>)

    /** Rewrites every position in the given order (ids not listed keep theirs). */
    @Transaction
    suspend fun reorder(ids: List<Long>) {
        ids.forEachIndexed { index, id -> setPosition(id, index) }
    }
}

@Dao
interface FirstRunDao {
    @Query("SELECT EXISTS(SELECT 1 FROM first_run WHERE step = :step)")
    suspend fun isDone(step: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markDone(entity: FirstRunEntity)
}
