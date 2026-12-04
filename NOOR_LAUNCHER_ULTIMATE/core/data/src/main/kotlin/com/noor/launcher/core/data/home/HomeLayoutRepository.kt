package com.noor.launcher.core.data.home

import com.noor.launcher.core.database.dao.LauncherItemDao
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.HomeItem
import com.noor.launcher.core.model.ItemContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Persistent arrangement of the dock, home pages and folders. */
interface HomeLayoutRepository {
    val items: Flow<List<HomeItem>>

    /** Fills the dock once, on first start only. */
    suspend fun seedDockIfEmpty(defaults: List<AppKey>)

    suspend fun addToDock(app: AppKey): Boolean
    suspend fun addToHome(app: AppKey, pageCapacity: Int): Int
    suspend fun remove(itemId: Long)
    suspend fun removeApp(app: AppKey)
    suspend fun removePackage(packageName: String)
    suspend fun reorder(container: ItemContainer, orderedIds: List<Long>)
    suspend fun createFolder(title: String, apps: List<AppKey>, pageCapacity: Int): Long
    suspend fun renameFolder(folderId: Long, title: String)
    suspend fun removeFromFolder(folderId: Long, app: AppKey)

    companion object {
        const val DOCK_CAPACITY = 4
    }
}

@Singleton
class RoomHomeLayoutRepository @Inject constructor(
    private val dao: LauncherItemDao,
) : HomeLayoutRepository {

    private val mutex = Mutex()

    override val items: Flow<List<HomeItem>> = dao.observeAll().map(::toModel)

    override suspend fun seedDockIfEmpty(defaults: List<AppKey>) = mutex.withLock {
        if (dao.count() > 0) return@withLock
        dao.insertAll(
            defaults.distinct().take(HomeLayoutRepository.DOCK_CAPACITY).mapIndexed { index, key ->
                LauncherItemEntity(container = DOCK, containerId = 0, position = index, type = APP, appKey = key.flatten())
            },
        )
    }

    override suspend fun addToDock(app: AppKey): Boolean = mutex.withLock {
        val dock = dao.inContainer(DOCK, 0)
        if (dock.any { it.appKey == app.flatten() }) return@withLock true
        if (dock.size >= HomeLayoutRepository.DOCK_CAPACITY) return@withLock false
        dao.insert(LauncherItemEntity(container = DOCK, containerId = 0, position = dock.size, type = APP, appKey = app.flatten()))
        true
    }

    override suspend fun addToHome(app: AppKey, pageCapacity: Int): Int = mutex.withLock {
        val page = targetPage(pageCapacity)
        val position = dao.maxPosition(PAGE, page.toLong()) + 1
        dao.insert(LauncherItemEntity(container = PAGE, containerId = page.toLong(), position = position, type = APP, appKey = app.flatten()))
        page
    }

    private suspend fun targetPage(pageCapacity: Int): Int {
        val last = dao.maxPage().toInt()
        if (last < 0) return 0
        val used = dao.inContainer(PAGE, last.toLong()).size
        return if (used < pageCapacity) last else last + 1
    }

    override suspend fun remove(itemId: Long) = mutex.withLock {
        val item = dao.getAll().firstOrNull { it.id == itemId } ?: return@withLock
        if (item.type == FOLDER) dao.deleteFolderContents(item.id)
        dao.delete(item.id)
        dao.compact(item.container, item.containerId)
        cleanupFolders()
        compactPages()
    }

    override suspend fun removeApp(app: AppKey) = mutex.withLock {
        dao.deleteByAppKey(app.flatten())
        cleanupFolders()
        compactAll()
    }

    override suspend fun removePackage(packageName: String) = mutex.withLock {
        dao.deleteByPackage(packageName)
        cleanupFolders()
        compactAll()
    }

    override suspend fun reorder(container: ItemContainer, orderedIds: List<Long>) = mutex.withLock {
        val (name, id) = container.columns()
        val current = dao.inContainer(name, id).associateBy { it.id }
        val ordered = orderedIds.mapNotNull { current[it] } + current.values.filter { it.id !in orderedIds }
        dao.update(ordered.mapIndexed { index, item -> item.copy(position = index) })
    }

    override suspend fun createFolder(title: String, apps: List<AppKey>, pageCapacity: Int): Long = mutex.withLock {
        val keys = apps.map { it.flatten() }.toSet()
        // Apps moved into the folder leave their home-page slots (dock keeps its own copy).
        dao.getAll().filter { it.container == PAGE && it.appKey in keys }.forEach { dao.delete(it.id) }
        compactPages()
        val page = targetPage(pageCapacity)
        val folderId = dao.insert(
            LauncherItemEntity(
                container = PAGE, containerId = page.toLong(),
                position = dao.maxPosition(PAGE, page.toLong()) + 1, type = FOLDER, title = title,
            ),
        )
        dao.insertAll(
            apps.distinct().mapIndexed { index, key ->
                LauncherItemEntity(container = FOLDER_CONTAINER, containerId = folderId, position = index, type = APP, appKey = key.flatten())
            },
        )
        folderId
    }

    override suspend fun renameFolder(folderId: Long, title: String) = mutex.withLock {
        dao.getAll().firstOrNull { it.id == folderId && it.type == FOLDER }?.let { dao.update(listOf(it.copy(title = title))) }
        Unit
    }

    override suspend fun removeFromFolder(folderId: Long, app: AppKey) = mutex.withLock {
        dao.inContainer(FOLDER_CONTAINER, folderId).firstOrNull { it.appKey == app.flatten() }?.let { dao.delete(it.id) }
        dao.compact(FOLDER_CONTAINER, folderId)
        cleanupFolders()
        compactPages()
    }

    /** Folders with fewer than one app are removed. */
    private suspend fun cleanupFolders() {
        val all = dao.getAll()
        all.filter { it.type == FOLDER }.forEach { folder ->
            if (all.none { it.container == FOLDER_CONTAINER && it.containerId == folder.id }) dao.delete(folder.id)
        }
    }

    /** Removes empty pages so page indices stay contiguous. */
    private suspend fun compactPages() {
        val pages = dao.getAll().filter { it.container == PAGE }.groupBy { it.containerId }.toSortedMap()
        var newIndex = 0L
        for ((_, items) in pages) {
            if (items.isEmpty()) continue
            dao.update(items.sortedBy { it.position }.mapIndexed { i, item -> item.copy(containerId = newIndex, position = i) })
            newIndex++
        }
    }

    private suspend fun compactAll() {
        dao.compact(DOCK, 0)
        dao.getAll().filter { it.type == FOLDER }.forEach { dao.compact(FOLDER_CONTAINER, it.id) }
        compactPages()
    }

    private fun ItemContainer.columns(): Pair<String, Long> = when (this) {
        ItemContainer.Dock -> DOCK to 0L
        is ItemContainer.Page -> PAGE to page.toLong()
        is ItemContainer.Folder -> FOLDER_CONTAINER to folderId
    }

    private fun toModel(entities: List<LauncherItemEntity>): List<HomeItem> {
        val folderContents = entities.filter { it.container == FOLDER_CONTAINER }
            .groupBy { it.containerId }
            .mapValues { (_, list) -> list.sortedBy { it.position }.mapNotNull { AppKey.unflatten(it.appKey) } }
        return entities.filter { it.container != FOLDER_CONTAINER }.mapNotNull { e ->
            val container = when (e.container) {
                DOCK -> ItemContainer.Dock
                PAGE -> ItemContainer.Page(e.containerId.toInt())
                else -> return@mapNotNull null
            }
            when (e.type) {
                APP -> AppKey.unflatten(e.appKey)?.let { HomeItem.App(e.id, container, e.position, it) }
                FOLDER -> HomeItem.Folder(e.id, container, e.position, e.title.orEmpty(), folderContents[e.id].orEmpty())
                else -> null
            }
        }
    }

    private companion object {
        const val DOCK = "dock"
        const val PAGE = "page"
        const val FOLDER_CONTAINER = "folder"
        const val APP = "app"
        const val FOLDER = "folder"
    }
}
