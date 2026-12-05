package com.noor.launcher.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.FirstRunEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity

/** An item on the home screen or dock in a backup: an app, or a folder of apps. */
sealed interface BackupHomeItem {
    data class App(val appKey: String) : BackupHomeItem
    data class Folder(val title: String, val appKeys: List<String>) : BackupHomeItem
}

/**
 * What a NOOR backup file puts in the database, whole: the home pages and dock, NOOR's own widgets
 * in Smart Tools (in order, with their sizes), the Quran's reading position and bookmarks, the tasbih
 * counters, the tasks, and the categories the user chose for apps.
 */
data class BackupRows(
    val dock: List<BackupHomeItem>,
    val pages: List<List<BackupHomeItem>>,
    val noorWidgets: List<SmartToolEntity>,
    val quranProgress: QuranProgressEntity?,
    val bookmarks: List<QuranBookmarkEntity>,
    val tasbih: List<TasbihCounterEntity>,
    val tasks: List<TaskEntity>,
    val categories: List<AppOverrideEntity>,
)

/** Reads what a backup carries, and puts a backup in its place in one transaction. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM launcher_items ORDER BY container, container_id, position, id")
    suspend fun launcherItems(): List<LauncherItemEntity>

    @Query("SELECT * FROM smart_tools ORDER BY position, id")
    suspend fun smartTools(): List<SmartToolEntity>

    @Query("SELECT * FROM quran_progress WHERE id = 0")
    suspend fun quranProgress(): QuranProgressEntity?

    @Query("SELECT * FROM quran_bookmarks ORDER BY created_at, id")
    suspend fun bookmarks(): List<QuranBookmarkEntity>

    @Query("SELECT * FROM tasbih_counters ORDER BY id")
    suspend fun tasbih(): List<TasbihCounterEntity>

    @Query("SELECT * FROM tasks ORDER BY id")
    suspend fun tasks(): List<TaskEntity>

    @Query("SELECT * FROM app_overrides ORDER BY package_name")
    suspend fun categories(): List<AppOverrideEntity>

    @Query("DELETE FROM launcher_items")
    suspend fun deleteLauncherItems()

    @Insert
    suspend fun insertLauncherItem(item: LauncherItemEntity): Long

    @Query("DELETE FROM smart_tools WHERE kind != 'app'")
    suspend fun deleteNoorWidgets()

    @Insert
    suspend fun insertSmartTools(items: List<SmartToolEntity>)

    @Query("UPDATE smart_tools SET position = :position WHERE id = :id")
    suspend fun moveSmartTool(id: Long, position: Int)

    @Query("DELETE FROM quran_progress")
    suspend fun deleteQuranProgress()

    @Insert
    suspend fun insertQuranProgress(progress: QuranProgressEntity)

    @Query("DELETE FROM quran_bookmarks")
    suspend fun deleteBookmarks()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBookmarks(bookmarks: List<QuranBookmarkEntity>)

    @Query("DELETE FROM tasbih_counters")
    suspend fun deleteTasbih()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasbih(counters: List<TasbihCounterEntity>)

    @Query("DELETE FROM tasks")
    suspend fun deleteTasks()

    @Insert
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Query("DELETE FROM app_overrides")
    suspend fun deleteCategories()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<AppOverrideEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markFirstRun(steps: List<FirstRunEntity>)

    /**
     * Puts [rows] in place of what a backup carries, all or nothing. Other apps' widgets stay in Smart
     * Tools, after NOOR's; what a backup does not carry (hidden and locked apps, history, NOOR AI's
     * conversations) is not touched. The first run counts as done, so no default dock or widget is
     * added on top of the backup.
     */
    @Transaction
    suspend fun replace(rows: BackupRows) {
        deleteLauncherItems()
        insertHome(DOCK, listOf(rows.dock))
        insertHome(PAGE, rows.pages)

        val appWidgets = smartTools().filter { it.kind == APP_WIDGET }
        deleteNoorWidgets()
        insertSmartTools(rows.noorWidgets.mapIndexed { position, widget -> widget.copy(id = 0, position = position) })
        appWidgets.forEachIndexed { i, widget -> moveSmartTool(widget.id, rows.noorWidgets.size + i) }

        deleteQuranProgress()
        rows.quranProgress?.let { insertQuranProgress(it.copy(id = 0)) }
        deleteBookmarks()
        insertBookmarks(rows.bookmarks.map { it.copy(id = 0) })
        deleteTasbih()
        insertTasbih(rows.tasbih)
        deleteTasks()
        insertTasks(rows.tasks.map { it.copy(id = 0) })
        deleteCategories()
        insertCategories(rows.categories)
        markFirstRun(listOf(FirstRunEntity(FirstRunEntity.HOME_DOCK), FirstRunEntity(FirstRunEntity.SMART_TOOLS)))
    }
}

private suspend fun BackupDao.insertHome(container: String, groups: List<List<BackupHomeItem>>) {
    groups.forEachIndexed { index, items ->
        items.forEachIndexed { position, item ->
            when (item) {
                is BackupHomeItem.App -> insertLauncherItem(
                    LauncherItemEntity(container = container, containerId = index.toLong(), position = position, type = APP, appKey = item.appKey),
                )
                is BackupHomeItem.Folder -> {
                    val folderId = insertLauncherItem(
                        LauncherItemEntity(container = container, containerId = index.toLong(), position = position, type = FOLDER, title = item.title),
                    )
                    item.appKeys.forEachIndexed { inner, key ->
                        insertLauncherItem(LauncherItemEntity(container = FOLDER, containerId = folderId, position = inner, type = APP, appKey = key))
                    }
                }
            }
        }
    }
}

private const val DOCK = "dock"
private const val PAGE = "page"
private const val FOLDER = "folder"
private const val APP = "app"
private const val APP_WIDGET = "app"
