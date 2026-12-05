package com.noor.launcher.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.tasks.RoomTasksRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tasks NOOR AI, the tasks page and the tasks widget share: their order, ticking off, deleting
 * and putting back, and clearing the completed ones.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TasksRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
    private val time = FakeTimeSource()
    private val repository = RoomTasksRepository(db.taskDao(), time)

    @After
    fun close() = db.close()

    private suspend fun titles(): List<String> = repository.tasks.first().map { it.title }

    private suspend fun add(title: String): Long {
        val id = repository.add(title)!!
        time.advanceMinutes(1)
        return id
    }

    @Test
    fun `a task keeps its words without the spaces around them, and an empty one is not added`() = runTest {
        assertThat(repository.add("   ")).isNull()
        add("  شراء الخبز  ")
        assertThat(titles()).containsExactly("شراء الخبز")
    }

    @Test
    fun `open tasks come first, oldest first, and a ticked task goes below them`() = runTest {
        val bread = add("الخبز")
        add("الدواء")
        add("الفاتورة")
        repository.setDone(bread, true)
        assertThat(titles()).containsExactly("الدواء", "الفاتورة", "الخبز").inOrder()
        repository.setDone(bread, false)
        assertThat(titles()).containsExactly("الخبز", "الدواء", "الفاتورة").inOrder()
    }

    @Test
    fun `a deleted task put back returns to its place with its own id`() = runTest {
        add("الخبز")
        val medicine = add("الدواء")
        add("الفاتورة")
        val deleted: NoorTask = repository.tasks.first().first { it.id == medicine }
        repository.delete(medicine)
        assertThat(titles()).containsExactly("الخبز", "الفاتورة").inOrder()
        repository.restore(deleted)
        assertThat(repository.tasks.first()).contains(deleted)
        assertThat(titles()).containsExactly("الخبز", "الدواء", "الفاتورة").inOrder()
        // A task added after the undo gets a new id, never the restored one.
        assertThat(add("الماء")).isGreaterThan(medicine)
    }

    @Test
    fun `clearing removes only the completed tasks and says how many went`() = runTest {
        val bread = add("الخبز")
        val bill = add("الفاتورة")
        add("الدواء")
        repository.setDone(bread, true)
        repository.setDone(bill, true)
        assertThat(repository.clearCompleted()).isEqualTo(2)
        assertThat(titles()).containsExactly("الدواء")
        assertThat(repository.clearCompleted()).isEqualTo(0)
    }
}
