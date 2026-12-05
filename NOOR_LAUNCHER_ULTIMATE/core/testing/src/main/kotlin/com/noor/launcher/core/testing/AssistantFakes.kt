package com.noor.launcher.core.testing

import com.noor.launcher.core.data.islamic.IslamicAssets
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** The bundled Islamic texts, read from the source tree as the APK reads its assets. */
object DiskIslamicAssets : IslamicAssets {
    private val dir: File by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        File(root, "core/data/src/main/assets/islamic")
    }

    override fun read(name: String): String = File(dir, name).readText()
}

class FakeTasksRepository(initial: List<NoorTask> = emptyList()) : TasksRepository {
    private val state = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0) + 1
    override val tasks: Flow<List<NoorTask>> = state

    val current: List<NoorTask> get() = state.value

    override suspend fun add(title: String): Long? {
        val clean = title.trim()
        if (clean.isEmpty()) return null
        val id = nextId++
        state.value = state.value + NoorTask(id, clean, done = false, createdAt = id)
        return id
    }

    override suspend fun setDone(id: Long, done: Boolean) {
        state.value = state.value.map { if (it.id == id) it.copy(done = done) else it }
    }

    override suspend fun delete(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun restore(task: NoorTask) {
        state.value = (state.value.filterNot { it.id == task.id } + task).sortedWith(ORDER)
    }

    override suspend fun clearCompleted(): Int {
        val done = state.value.count { it.done }
        state.value = state.value.filterNot { it.done }
        return done
    }

    private companion object {
        /** The real store's order: open tasks first, oldest first. */
        val ORDER = compareBy<NoorTask>({ it.done }, { it.createdAt })
    }
}

/** Smart Tools in memory: the newest widget on top, as the real store keeps them. */
class FakeSmartToolsRepository(initial: List<SmartWidget> = emptyList()) : SmartToolsRepository {
    private val state = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0) + 1
    override val widgets: Flow<List<SmartWidget>> = state

    val current: List<SmartWidget> get() = state.value

    override suspend fun seedIfNeeded() = Unit

    override suspend fun addNoor(kind: NoorWidgetKind, size: WidgetSize): Long {
        val id = nextId++
        state.value = listOf(SmartWidget.Noor(id, kind, size)) + state.value
        return id
    }

    override suspend fun addApp(appWidgetId: Int, provider: String, userSerial: Long, size: WidgetSize): Long {
        val id = nextId++
        state.value = listOf(SmartWidget.App(id, appWidgetId, provider, userSerial, size)) + state.value
        return id
    }

    override suspend fun remove(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun resize(id: Long, size: WidgetSize) {
        state.value = state.value.map {
            when {
                it.id != id -> it
                it is SmartWidget.Noor -> it.copy(size = size)
                it is SmartWidget.App -> it.copy(size = size)
                else -> it
            }
        }
    }

    override suspend fun reorder(ids: List<Long>) {
        val byId = state.value.associateBy { it.id }
        state.value = ids.mapNotNull { byId[it] } + state.value.filterNot { it.id in ids }
    }

    override fun markPending(appWidgetId: Int) = Unit

    override fun clearPending(appWidgetId: Int) = Unit

    override suspend fun reconcile() = Unit
}
