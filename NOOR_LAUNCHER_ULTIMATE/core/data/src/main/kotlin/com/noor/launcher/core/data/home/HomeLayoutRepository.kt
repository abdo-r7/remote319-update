package com.noor.launcher.core.data.home

import com.noor.launcher.core.database.dao.FirstRunDao
import com.noor.launcher.core.database.dao.LauncherItemDao
import com.noor.launcher.core.database.entity.FirstRunEntity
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

    /** Fills the dock with [defaults] if the home screen is empty. */
    suspend fun seedDockIfEmpty(defaults: List<AppKey>)

    /**
     * Fills an empty dock on this database's first run only: a new install, cleared data, or a
     * phone restored from a cloud backup (which brings the settings back but not the layout).
     * Never again after, so a dock the user emptied stays empty. [defaults] is asked only then.
     */
    suspend fun seedFirstRunDock(defaults: suspend () -> List<AppKey>)

    suspend fun addToDock(app: AppKey): Boolean
    suspend fun addToHome(app: AppKey, pageCapacity: Int): Int
    suspend fun remove(itemId: Long)

    /**
     * Removes [itemIds] from the home screen in one go, a folder with its contents: a whole page
     * removed from the page overview. The apps stay installed and in the App Library.
     */
    suspend fun removeItems(itemIds: Collection<Long>)
    suspend fun removeApp(app: AppKey)
    suspend fun removePackage(packageName: String)
    suspend fun reorder(container: ItemContainer, orderedIds: List<Long>)
    suspend fun createFolder(title: String, apps: List<AppKey>, pageCapacity: Int): Long
    suspend fun renameFolder(folderId: Long, title: String)
    suspend fun removeFromFolder(folderId: Long, app: AppKey)

    /**
     * Saves the arrangement the user sees after a drag: item ids per home page, in order, and the
     * dock. Folders keep their contents; a page that would hold more than [pageCapacity] items
     * passes the rest on to the next page. Items that are not listed (hidden apps) keep a place
     * at the end, so unhiding them later brings them back.
     */
    suspend fun arrange(pages: List<List<Long>>, dock: List<Long>, pageCapacity: Int)

    /**
     * Drops the app item [draggedId] on [targetId], an item on a home page. Onto an app it makes a
     * folder named [title] in the target's place; onto a folder it joins it. Returns the folder
     * id, or null when refused (a folder can't go into a folder, nor an app onto itself).
     */
    suspend fun mergeIntoFolder(draggedId: Long, targetId: Long, title: String): Long?

    /** Takes [app] out of the folder and places it on the home page right after the folder. */
    suspend fun moveOutOfFolder(folderId: Long, app: AppKey, pageCapacity: Int)

    companion object {
        const val DOCK_CAPACITY = 4
    }
}

@Singleton
class RoomHomeLayoutRepository @Inject constructor(
    private val dao: LauncherItemDao,
    private val firstRun: FirstRunDao,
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

    override suspend fun seedFirstRunDock(defaults: suspend () -> List<AppKey>) {
        if (firstRun.isDone(FirstRunEntity.HOME_DOCK)) return
        seedDockIfEmpty(defaults())
        firstRun.markDone(FirstRunEntity(FirstRunEntity.HOME_DOCK))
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

    override suspend fun remove(itemId: Long) = transaction {
        val item = dao.getAll().firstOrNull { it.id == itemId } ?: return@transaction
        if (item.type == FOLDER) dao.deleteFolderContents(item.id)
        dao.delete(item.id)
        dao.compact(item.container, item.containerId)
        cleanupFolders()
        compactPages()
    }

    override suspend fun removeItems(itemIds: Collection<Long>) = transaction {
        val ids = itemIds.toSet()
        val targets = dao.getAll().filter { it.id in ids && it.container != FOLDER_CONTAINER }
        if (targets.isEmpty()) return@transaction
        targets.forEach { item ->
            if (item.type == FOLDER) dao.deleteFolderContents(item.id)
            dao.delete(item.id)
        }
        targets.map { it.container to it.containerId }.distinct().forEach { (container, id) -> dao.compact(container, id) }
        cleanupFolders()
        compactPages()
    }

    override suspend fun removeApp(app: AppKey) = transaction {
        dao.deleteByAppKey(app.flatten())
        cleanupFolders()
        compactAll()
    }

    override suspend fun removePackage(packageName: String) = transaction {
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
        var folderId = 0L
        dao.inTransaction { folderId = insertFolder(title, apps, pageCapacity) }
        folderId
    }

    private suspend fun insertFolder(title: String, apps: List<AppKey>, pageCapacity: Int): Long {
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
        return folderId
    }

    override suspend fun renameFolder(folderId: Long, title: String) = mutex.withLock {
        dao.getAll().firstOrNull { it.id == folderId && it.type == FOLDER }?.let { dao.update(listOf(it.copy(title = title))) }
        Unit
    }

    override suspend fun removeFromFolder(folderId: Long, app: AppKey) = transaction {
        dao.inContainer(FOLDER_CONTAINER, folderId).firstOrNull { it.appKey == app.flatten() }?.let { dao.delete(it.id) }
        dao.compact(FOLDER_CONTAINER, folderId)
        cleanupFolders()
        compactPages()
    }

    override suspend fun arrange(pages: List<List<Long>>, dock: List<Long>, pageCapacity: Int) = transaction {
        val surface = dao.getAll().filter { it.container == PAGE || it.container == DOCK }
        val byId = surface.associateBy { it.id }
        val placed = mutableSetOf<Long>()
        val updates = mutableListOf<LauncherItemEntity>()
        dock.filter { byId[it]?.type == APP && it !in placed }
            .take(HomeLayoutRepository.DOCK_CAPACITY)
            .forEachIndexed { index, id ->
                placed += id
                updates += byId.getValue(id).copy(container = DOCK, containerId = 0, position = index)
            }
        var pageIndex = 0L
        for (ids in pages) {
            val valid = ids.filter { it in byId && placed.add(it) }
            if (valid.isEmpty()) continue
            valid.forEachIndexed { position, id ->
                updates += byId.getValue(id).copy(container = PAGE, containerId = pageIndex, position = position)
            }
            pageIndex++
        }
        // Not listed (hidden or not yet cleaned up): keep them, after everything the user placed.
        val lastPage = (pageIndex - 1).coerceAtLeast(0)
        var lastPageSize = updates.count { it.container == PAGE && it.containerId == lastPage }
        var dockSize = updates.count { it.container == DOCK }
        surface.filter { it.id !in placed }
            .sortedWith(compareBy({ it.container != DOCK }, { it.containerId }, { it.position }))
            .forEach { item ->
                updates += if (item.container == DOCK && dockSize < HomeLayoutRepository.DOCK_CAPACITY) {
                    item.copy(position = dockSize++)
                } else {
                    item.copy(container = PAGE, containerId = lastPage, position = lastPageSize++)
                }
            }
        dao.update(updates)
        cascade(pageCapacity)
        compactPages()
    }

    override suspend fun mergeIntoFolder(draggedId: Long, targetId: Long, title: String): Long? = mutex.withLock {
        var result: Long? = null
        dao.inTransaction {
            val all = dao.getAll()
            val dragged = all.firstOrNull { it.id == draggedId } ?: return@inTransaction
            val target = all.firstOrNull { it.id == targetId } ?: return@inTransaction
            if (dragged.id == target.id || dragged.type != APP || target.container != PAGE) return@inTransaction
            if (dragged.container != PAGE && dragged.container != DOCK) return@inTransaction
            val folderId = when (target.type) {
                APP -> {
                    if (target.appKey == dragged.appKey) return@inTransaction
                    val id = dao.insert(
                        LauncherItemEntity(
                            container = PAGE, containerId = target.containerId, position = target.position,
                            type = FOLDER, title = title,
                        ),
                    )
                    dao.update(
                        listOf(
                            target.copy(container = FOLDER_CONTAINER, containerId = id, position = 0),
                            dragged.copy(container = FOLDER_CONTAINER, containerId = id, position = 1),
                        ),
                    )
                    id
                }
                FOLDER -> {
                    val contents = all.filter { it.container == FOLDER_CONTAINER && it.containerId == target.id }
                    if (contents.any { it.appKey == dragged.appKey }) {
                        dao.delete(dragged.id) // already inside: the dragged copy just merges away
                    } else {
                        dao.update(listOf(dragged.copy(container = FOLDER_CONTAINER, containerId = target.id, position = contents.size)))
                    }
                    target.id
                }
                else -> return@inTransaction
            }
            dao.compact(dragged.container, dragged.containerId)
            compactPages()
            result = folderId
        }
        result
    }

    override suspend fun moveOutOfFolder(folderId: Long, app: AppKey, pageCapacity: Int) = transaction {
        val folder = dao.getAll().firstOrNull { it.id == folderId && it.type == FOLDER && it.container == PAGE } ?: return@transaction
        val entry = dao.inContainer(FOLDER_CONTAINER, folderId).firstOrNull { it.appKey == app.flatten() } ?: return@transaction
        val after = dao.inContainer(PAGE, folder.containerId).filter { it.position > folder.position }
        dao.update(after.map { it.copy(position = it.position + 1) } + entry.copy(container = PAGE, containerId = folder.containerId, position = folder.position + 1))
        dao.compact(FOLDER_CONTAINER, folderId)
        cleanupFolders()
        cascade(pageCapacity)
        compactPages()
    }

    /** Runs [block] under the lock and in one database transaction. */
    private suspend fun transaction(block: suspend () -> Unit) = mutex.withLock { dao.inTransaction(block) }

    /**
     * An empty folder is removed; a folder left with one app turns back into that app, in the
     * folder's place.
     */
    private suspend fun cleanupFolders() {
        val all = dao.getAll()
        all.filter { it.type == FOLDER }.forEach { folder ->
            val contents = all.filter { it.container == FOLDER_CONTAINER && it.containerId == folder.id }
            when (contents.size) {
                0 -> dao.delete(folder.id)
                1 -> {
                    dao.update(listOf(contents.single().copy(container = folder.container, containerId = folder.containerId, position = folder.position)))
                    dao.delete(folder.id)
                }
            }
        }
    }

    /** A page holding more than [pageCapacity] items passes its last items to the next page. */
    private suspend fun cascade(pageCapacity: Int) {
        if (pageCapacity <= 0) return
        val pages = dao.getAll().filter { it.container == PAGE }
            .groupBy { it.containerId }.toSortedMap().values
            .map { it.sortedBy { item -> item.position }.toMutableList() }
            .toMutableList()
        var changed = false
        var i = 0
        while (i < pages.size) {
            while (pages[i].size > pageCapacity) {
                val last = pages[i].removeAt(pages[i].lastIndex)
                if (i + 1 == pages.size) pages.add(mutableListOf())
                pages[i + 1].add(0, last)
                changed = true
            }
            i++
        }
        if (changed) {
            dao.update(pages.flatMapIndexed { page, items -> items.mapIndexed { position, item -> item.copy(containerId = page.toLong(), position = position) } })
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
