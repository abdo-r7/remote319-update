package com.noor.launcher.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.home.RoomHomeLayoutRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.HomeItem
import com.noor.launcher.core.model.ItemContainer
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
class HomeLayoutRepositoryTest {
    private lateinit var db: NoorDatabase
    private lateinit var repo: RoomHomeLayoutRepository

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NoorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomHomeLayoutRepository(db.launcherItemDao())
    }

    @After
    fun tearDown() = db.close()

    private suspend fun dock(): List<String> = repo.items.first()
        .filter { it.container == ItemContainer.Dock }
        .sortedBy { it.position }
        .map { (it as HomeItem.App).appKey.packageName }

    private suspend fun pages(): Map<Int, List<String>> = repo.items.first()
        .filter { it.container is ItemContainer.Page }
        .groupBy { (it.container as ItemContainer.Page).page }
        .mapValues { (_, items) ->
            items.sortedBy { it.position }.map {
                when (it) {
                    is HomeItem.App -> it.appKey.packageName
                    is HomeItem.Folder -> "folder:${it.title}"
                }
            }
        }
        .toSortedMap()

    @Test
    fun `dock is seeded once, without duplicates and up to four apps`() = runTest {
        repo.seedDockIfEmpty(listOf(key("a"), key("b"), key("a"), key("c"), key("d"), key("e")))
        assertThat(dock()).containsExactly("a", "b", "c", "d").inOrder()

        repo.seedDockIfEmpty(listOf(key("z")))
        assertThat(dock()).containsExactly("a", "b", "c", "d").inOrder()
    }

    @Test
    fun `a full dock refuses a new app but accepts one already there`() = runTest {
        repo.seedDockIfEmpty(listOf(key("a"), key("b"), key("c"), key("d")))
        assertThat(repo.addToDock(key("e"))).isFalse()
        assertThat(repo.addToDock(key("b"))).isTrue()
        assertThat(dock()).containsExactly("a", "b", "c", "d").inOrder()
    }

    @Test
    fun `home pages fill to capacity and continue on the next page`() = runTest {
        assertThat(repo.addToHome(key("a"), pageCapacity = 2)).isEqualTo(0)
        assertThat(repo.addToHome(key("b"), pageCapacity = 2)).isEqualTo(0)
        assertThat(repo.addToHome(key("c"), pageCapacity = 2)).isEqualTo(1)
        assertThat(pages()).containsExactly(0, listOf("a", "b"), 1, listOf("c")).inOrder()
    }

    @Test
    fun `removing items keeps positions contiguous and drops empty pages`() = runTest {
        listOf("a", "b", "c").forEach { repo.addToHome(key(it), pageCapacity = 2) }
        val c = repo.items.first().first { it is HomeItem.App && it.appKey.packageName == "c" }
        val a = repo.items.first().first { it is HomeItem.App && it.appKey.packageName == "a" }

        repo.remove(c.id)
        assertThat(pages()).containsExactly(0, listOf("a", "b"))

        repo.remove(a.id)
        val remaining = repo.items.first().single()
        assertThat(remaining.position).isEqualTo(0)
        assertThat(pages()).containsExactly(0, listOf("b"))
    }

    @Test
    fun `a folder takes its apps off the page and disappears with its last app`() = runTest {
        listOf("a", "b", "c").forEach { repo.addToHome(key(it), pageCapacity = 24) }
        val folderId = repo.createFolder("Work", listOf(key("a"), key("b")), pageCapacity = 24)
        assertThat(pages()).containsExactly(0, listOf("c", "folder:Work"))
        val folder = repo.items.first().filterIsInstance<HomeItem.Folder>().single()
        assertThat(folder.apps.map { it.packageName }).containsExactly("a", "b").inOrder()

        repo.removeFromFolder(folderId, key("a"))
        repo.removeFromFolder(folderId, key("b"))
        assertThat(repo.items.first().filterIsInstance<HomeItem.Folder>()).isEmpty()
        assertThat(pages()).containsExactly(0, listOf("c"))
    }

    @Test
    fun `uninstalling a package removes it from the dock, pages and folders`() = runTest {
        repo.seedDockIfEmpty(listOf(key("gone"), key("stay")))
        repo.addToHome(key("gone"), pageCapacity = 24)
        repo.createFolder("F", listOf(key("gone")), pageCapacity = 24)

        repo.removePackage("gone")

        assertThat(dock()).containsExactly("stay")
        assertThat(repo.items.first().filterIsInstance<HomeItem.Folder>()).isEmpty()
        assertThat(pages()).isEmpty()
    }
}
