package com.noor.launcher.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranUserDao {
    @Query("SELECT * FROM quran_progress WHERE id = 0")
    fun observeProgress(): Flow<QuranProgressEntity?>

    @Upsert
    suspend fun saveProgress(entity: QuranProgressEntity)

    @Query("SELECT * FROM quran_bookmarks ORDER BY created_at DESC")
    fun observeBookmarks(): Flow<List<QuranBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBookmark(entity: QuranBookmarkEntity)

    @Query("DELETE FROM quran_bookmarks WHERE surah = :surah AND ayah = :ayah")
    suspend fun removeBookmark(surah: Int, ayah: Int)
}

@Dao
interface TasbihDao {
    @Query("SELECT * FROM tasbih_counters")
    fun observeAll(): Flow<List<TasbihCounterEntity>>

    @Query("SELECT * FROM tasbih_counters WHERE id = :id")
    suspend fun get(id: String): TasbihCounterEntity?

    @Upsert
    suspend fun upsert(entity: TasbihCounterEntity)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY done ASC, COALESCE(due_at, created_at) ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Insert
    suspend fun insert(task: TaskEntity): Long

    /** Puts a deleted task back as it was, under its own id. */
    @Upsert
    suspend fun restore(task: TaskEntity)

    @Query("UPDATE tasks SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM tasks WHERE done = 1")
    suspend fun deleteCompleted(): Int
}
