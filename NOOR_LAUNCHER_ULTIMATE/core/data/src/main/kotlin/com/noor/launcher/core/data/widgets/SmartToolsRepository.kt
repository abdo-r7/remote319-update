package com.noor.launcher.core.data.widgets

import com.noor.launcher.core.database.dao.FirstRunDao
import com.noor.launcher.core.database.dao.SmartToolDao
import com.noor.launcher.core.database.entity.FirstRunEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartToolsLayout
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The widgets of Smart Tools, in order: NOOR's own and other apps' (see [WidgetHost]). Stored in
 * NOOR's database, so they survive restarts and updates; an app widget's row holds the id Android
 * keeps for it.
 */
interface SmartToolsRepository {
    val widgets: Flow<List<SmartWidget>>

    /**
     * Fills an empty Smart Tools with NOOR's first-run widgets, once per database (a new install,
     * cleared data, or a phone restored from a cloud backup): widgets the user removed stay removed.
     */
    suspend fun seedIfNeeded()

    /** Adds a NOOR widget at the top, where the user will see it. */
    suspend fun addNoor(kind: NoorWidgetKind, size: WidgetSize): Long

    /** Adds a bound app widget at the top. */
    suspend fun addApp(appWidgetId: Int, provider: String, userSerial: Long, size: WidgetSize): Long

    /** Removes a widget; an app widget's id goes back to Android. */
    suspend fun remove(id: Long)

    suspend fun resize(id: Long, size: WidgetSize)

    /** The new order, top to bottom. */
    suspend fun reorder(ids: List<Long>)

    /** Ids handed out for widgets still being added: [reconcile] leaves them alone. */
    fun markPending(appWidgetId: Int)
    fun clearPending(appWidgetId: Int)

    /**
     * Brings NOOR's list and Android's in line: an app widget whose app was removed (or that a
     * backup brought from another phone) leaves the list, and an id Android still holds for NOOR
     * that no widget uses (a crash while adding one) goes back to Android.
     */
    suspend fun reconcile()
}

@Singleton
class RoomSmartToolsRepository @Inject constructor(
    private val dao: SmartToolDao,
    private val firstRun: FirstRunDao,
    private val host: WidgetHost,
) : SmartToolsRepository {
    private val mutex = Mutex()
    private val pending = mutableSetOf<Int>()

    override val widgets: Flow<List<SmartWidget>> = dao.observeAll()
        .map { rows -> rows.mapNotNull { it.toWidget() } }
        .distinctUntilChanged()

    override suspend fun seedIfNeeded() = mutex.withLock {
        if (firstRun.isDone(FirstRunEntity.SMART_TOOLS)) return@withLock
        // A database that already holds widgets keeps them.
        if (dao.getAll().isEmpty()) {
            SmartToolsLayout.defaults.forEachIndexed { index, (kind, size) ->
                dao.insert(SmartToolEntity(position = index, kind = kind.id, size = size.name))
            }
        }
        firstRun.markDone(FirstRunEntity(FirstRunEntity.SMART_TOOLS))
    }

    override suspend fun addNoor(kind: NoorWidgetKind, size: WidgetSize): Long = mutex.withLock {
        require(size in kind.sizes) { "$kind has no $size size" }
        insertOnTop(SmartToolEntity(position = 0, kind = kind.id, size = size.name))
    }

    override suspend fun addApp(appWidgetId: Int, provider: String, userSerial: Long, size: WidgetSize): Long = mutex.withLock {
        val id = insertOnTop(
            SmartToolEntity(position = 0, kind = KIND_APP, size = size.name, appWidgetId = appWidgetId, provider = provider, userSerial = userSerial),
        )
        synchronized(pending) { pending.remove(appWidgetId) }
        id
    }

    private suspend fun insertOnTop(entity: SmartToolEntity): Long {
        val others = dao.getAll().map { it.id }
        val id = dao.insert(entity)
        dao.reorder(listOf(id) + others)
        return id
    }

    override suspend fun remove(id: Long) = mutex.withLock {
        val row = dao.get(id) ?: return@withLock
        dao.delete(id)
        row.appWidgetId?.let(host::delete)
        dao.reorder(dao.getAll().map { it.id })
    }

    override suspend fun resize(id: Long, size: WidgetSize) = mutex.withLock {
        val row = dao.get(id) ?: return@withLock
        val kind = NoorWidgetKind.fromId(row.kind)
        if (kind != null && size !in kind.sizes) return@withLock
        dao.setSize(id, size.name)
    }

    override suspend fun reorder(ids: List<Long>) = mutex.withLock {
        val existing = dao.getAll().map { it.id }
        // Ids that are gone are dropped; any widget the caller didn't list keeps its turn at the end.
        val ordered = ids.filter { it in existing } + existing.filterNot { it in ids }
        dao.reorder(ordered)
    }

    override fun markPending(appWidgetId: Int) {
        synchronized(pending) { pending += appWidgetId }
    }

    override fun clearPending(appWidgetId: Int) {
        synchronized(pending) { pending -= appWidgetId }
    }

    override suspend fun reconcile() = mutex.withLock {
        val rows = dao.getAll()
        val gone = rows.mapNotNull { it.appWidgetId }.filterNot(host::isBound)
        if (gone.isNotEmpty()) {
            dao.deleteAppWidgets(gone)
            gone.forEach(host::delete)
            dao.reorder(dao.getAll().map { it.id })
        }
        val used = rows.mapNotNull { it.appWidgetId }.toSet()
        val waiting = synchronized(pending) { pending.toSet() }
        host.allocatedIds().filter { it !in used && it !in waiting }.forEach(host::delete)
    }

    private fun SmartToolEntity.toWidget(): SmartWidget? {
        val size = WidgetSize.entries.firstOrNull { it.name == size } ?: return null
        return if (kind == KIND_APP) {
            val appWidgetId = appWidgetId ?: return null
            SmartWidget.App(id, appWidgetId, provider.orEmpty(), userSerial ?: 0L, size)
        } else {
            val noorKind = NoorWidgetKind.fromId(kind) ?: return null
            // A size this version doesn't draw for the widget reads as its smallest one.
            SmartWidget.Noor(id, noorKind, if (size in noorKind.sizes) size else noorKind.sizes.first())
        }
    }

    private companion object {
        const val KIND_APP = "app"
    }
}
