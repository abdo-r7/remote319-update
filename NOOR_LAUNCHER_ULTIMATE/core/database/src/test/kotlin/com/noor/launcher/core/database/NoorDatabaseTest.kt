package com.noor.launcher.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.database.entity.LaunchEventEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoorDatabaseTest {
    private lateinit var db: NoorDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NoorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `compact renumbers positions keeping order`() = runTest {
        val dao = db.launcherItemDao()
        listOf(5, 9, 2).forEach { dao.insert(LauncherItemEntity(container = "dock", containerId = 0, position = it, type = "app", appKey = "p$it/c#0")) }
        dao.compact("dock", 0)
        assertThat(dao.inContainer("dock", 0).map { it.appKey to it.position })
            .containsExactly("p2/c#0" to 0, "p5/c#0" to 1, "p9/c#0" to 2).inOrder()
    }

    @Test
    fun `deleting a package removes all its items but not similar package names`() = runTest {
        val dao = db.launcherItemDao()
        dao.insert(LauncherItemEntity(container = "page", containerId = 0, position = 0, type = "app", appKey = "com.a/com.a.Main#0"))
        dao.insert(LauncherItemEntity(container = "page", containerId = 0, position = 1, type = "app", appKey = "com.ab/com.ab.Main#0"))
        dao.deleteByPackage("com.a")
        assertThat(dao.getAll().map { it.appKey }).containsExactly("com.ab/com.ab.Main#0")
    }

    @Test
    fun `underscore in a package name is not a wildcard`() = runTest {
        val dao = db.launcherItemDao()
        dao.insert(LauncherItemEntity(container = "page", containerId = 0, position = 0, type = "app", appKey = "com.my_app/com.my_app.Main#0"))
        dao.insert(LauncherItemEntity(container = "page", containerId = 0, position = 1, type = "app", appKey = "com.myXapp/com.myXapp.Main#0"))
        dao.deleteByPackage("com.my_app")
        assertThat(dao.getAll().map { it.appKey }).containsExactly("com.myXapp/com.myXapp.Main#0")
    }

    @Test
    fun `usage counter increments`() = runTest {
        val dao = db.usageDao()
        dao.recordLaunch("x/y#0", 10)
        dao.recordLaunch("x/y#0", 20)
        val usage = dao.get("x/y#0")!!
        assertThat(usage.launchCount).isEqualTo(2)
        assertThat(usage.lastLaunchedAt).isEqualTo(20)
    }

    @Test
    fun `time-of-day aggregation counts only the window`() = runTest {
        val dao = db.launchEventDao()
        listOf(7, 7, 8, 21).forEachIndexed { i, hour ->
            dao.insert(LaunchEventEntity(appKey = if (hour == 21) "night/a#0" else "morning/a#0", timestamp = 1000L + i, hourOfDay = hour, dayOfWeek = 1))
        }
        val morning = dao.observeTopInHours(since = 0, fromHour = 6, toHour = 9, limit = 5).first()
        assertThat(morning.single().appKey).isEqualTo("morning/a#0")
        assertThat(morning.single().launches).isEqualTo(3)
    }

    @Test
    fun `search history keeps the most recent first`() = runTest {
        val dao = db.searchHistoryDao()
        dao.upsert(SearchHistoryEntity("قرآن", 1, 1))
        dao.upsert(SearchHistoryEntity("qibla", 2, 1))
        assertThat(dao.observeRecent(10).first().map { it.query }).containsExactly("qibla", "قرآن").inOrder()
        dao.clear()
        assertThat(dao.observeRecent(10).first()).isEmpty()
    }
}
