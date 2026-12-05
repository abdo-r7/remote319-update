package com.noor.launcher.core.data.tasks

import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.database.dao.TaskDao
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.model.NoorTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The user's tasks, kept in NOOR's database on the phone: open ones first, oldest first. */
interface TasksRepository {
    val tasks: Flow<List<NoorTask>>

    suspend fun current(): List<NoorTask> = tasks.first()

    /** Adds a task; returns its id. A blank title is not added and returns null. */
    suspend fun add(title: String): Long?

    suspend fun setDone(id: Long, done: Boolean)

    suspend fun delete(id: Long)

    /** Puts back a task just deleted (the page's "Undo"), with its own id, title and place. */
    suspend fun restore(task: NoorTask)

    /** Deletes every completed task; returns how many went. */
    suspend fun clearCompleted(): Int
}

@Singleton
class RoomTasksRepository @Inject constructor(
    private val dao: TaskDao,
    private val time: TimeSource,
) : TasksRepository {
    override val tasks: Flow<List<NoorTask>> = dao.observeAll().map { rows ->
        rows.map { NoorTask(id = it.id, title = it.title, done = it.done, createdAt = it.createdAt) }
    }

    override suspend fun add(title: String): Long? {
        val clean = title.trim().take(MAX_TITLE)
        if (clean.isEmpty()) return null
        return dao.insert(TaskEntity(title = clean, done = false, createdAt = time.now().toInstant().toEpochMilli()))
    }

    override suspend fun setDone(id: Long, done: Boolean) = dao.setDone(id, done)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun restore(task: NoorTask) =
        dao.restore(TaskEntity(id = task.id, title = task.title, done = task.done, createdAt = task.createdAt))

    override suspend fun clearCompleted(): Int = dao.deleteCompleted()

    private companion object {
        const val MAX_TITLE = 200
    }
}
