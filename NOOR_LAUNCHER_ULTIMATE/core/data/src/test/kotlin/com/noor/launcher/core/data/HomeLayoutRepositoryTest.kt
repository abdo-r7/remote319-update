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
        repo = RoomHomeLayoutRepository(db.launcherItemDao(), db.firstRunDao())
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
    fun `the first-run dock is filled once per database, asking for its apps only then`() = runTest {
        var asked = 0
        repo.seedFirstRunDock { asked++; listOf(key("a"), key("b")) }
        assertThat(dock()).containsExactly("a", "b").inOrder()

        // The user empties the dock: it is never filled again, and the apps are not even looked up.
        repo.items.first().forEach { repo.remove(it.id) }
        repo.seedFirstRunDock { asked++; listOf(key("c")) }

        assertThat(dock()).isEmpty()
        assertThat(asked).isEqualTo(1)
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
    fun `a folder takes its apps off the page and turns back into an app when one is left`() = runTest {
        listOf("a", "b", "c").forEach { repo.addToHome(key(it), pageCapacity = 24) }
        val folderId = repo.createFolder("Work", listOf(key("a"), key("b")), pageCapacity = 24)
        assertThat(pages()).containsExactly(0, listOf("c", "folder:Work"))
        val folder = repo.items.first().filterIsInstance<HomeItem.Folder>().single()
        assertThat(folder.apps.map { it.packageName }).containsExactly("a", "b").inOrder()

        repo.removeFromFolder(folderId, key("a"))
        assertThat(repo.items.first().filterIsInstance<HomeItem.Folder>()).isEmpty()
        assertThat(pages()).containsExactly(0, listOf("c", "b"))
    }

    @Test
    fun `removing a whole page takes its apps and folders off the home screen only`() = runTest {
        repo.seedDockIfEmpty(listOf(key("d")))
        listOf("a", "b", "c", "e", "f").forEach { repo.addToHome(key(it), pageCapacity = 3) }
        repo.createFolder("Work", listOf(key("e"), key("f")), pageCapacity = 3)
        assertThat(pages()).containsExactly(0, listOf("a", "b", "c"), 1, listOf("folder:Work"))
        val firstPage = repo.items.first().filter { it.container == ItemContainer.Page(0) }.map { it.id }

        repo.removeItems(firstPage)

        // The folder's page moves up to be the first; the dock and the folder's apps are untouched.
        assertThat(pages()).containsExactly(0, listOf("folder:Work"))
        assertThat(folder().apps.map { it.packageName }).containsExactly("e", "f").inOrder()
        assertThat(dock()).containsExactly("d")

        repo.removeItems(listOf(folder().id))
        assertThat(pages()).isEmpty()
        assertThat(repo.items.first().map { it.container }).containsExactly(ItemContainer.Dock)
    }

    private suspend fun idOf(pkg: String, container: ItemContainer? = null): Long = repo.items.first()
        .filterIsInstance<HomeItem.App>()
        .first { it.appKey.packageName == pkg && (container == null || it.container == container) }
        .id

    private suspend fun folder(): HomeItem.Folder = repo.items.first().filterIsInstance<HomeItem.Folder>().single()

    @Test
    fun `arrange saves what the user sees and keeps items that were not listed`() = runTest {
        repo.seedDockIfEmpty(listOf(key("d")))
        listOf("a", "b", "c", "hidden").forEach { repo.addToHome(key(it), pageCapacity = 24) }

        repo.arrange(
            pages = listOf(listOf(idOf("c"), idOf("a")), listOf(idOf("b"))),
            dock = listOf(idOf("d")),
            pageCapacity = 24,
        )

        assertThat(dock()).containsExactly("d")
        assertThat(pages()).containsExactly(0, listOf("c", "a"), 1, listOf("b", "hidden")).inOrder()
    }

    @Test
    fun `arrange moves apps between dock and pages and passes overflow on`() = runTest {
        repo.seedDockIfEmpty(listOf(key("d")))
        listOf("a", "b", "c").forEach { repo.addToHome(key(it), pageCapacity = 24) }

        repo.arrange(
            pages = listOf(listOf(idOf("d"), idOf("a"), idOf("c"))),
            dock = listOf(idOf("b")),
            pageCapacity = 2,
        )

        assertThat(dock()).containsExactly("b")
        assertThat(pages()).containsExactly(0, listOf("d", "a"), 1, listOf("c")).inOrder()
    }

    @Test
    fun `dropping an app on an app makes a folder in the target's place`() = runTest {
        listOf("a", "b", "c").forEach { repo.addToHome(key(it), pageCapacity = 24) }

        val folderId = repo.mergeIntoFolder(draggedId = idOf("c"), targetId = idOf("a"), title = "Tools")

        assertThat(folderId).isNotNull()
        assertThat(pages()).containsExactly(0, listOf("folder:Tools", "b"))
        assertThat(folder().apps.map { it.packageName }).containsExactly("a", "c").inOrder()
    }

    @Test
    fun `dropping on a folder adds the app, and a folder never goes into a folder`() = runTest {
        listOf("a", "b", "c", "x").forEach { repo.addToHome(key(it), pageCapacity = 24) }
        val folderId = repo.mergeIntoFolder(idOf("b"), idOf("a"), "F")!!

        assertThat(repo.mergeIntoFolder(idOf("c"), folderId, "ignored")).isEqualTo(folderId)
        assertThat(folder().apps.map { it.packageName }).containsExactly("a", "b", "c").inOrder()
        assertThat(pages()).containsExactly(0, listOf("folder:F", "x"))

        assertThat(repo.mergeIntoFolder(folderId, idOf("x"), "nested")).isNull()
        assertThat(pages()).containsExactly(0, listOf("folder:F", "x"))
    }

    @Test
    fun `a dock app dropped on a page app leaves the dock`() = runTest {
        repo.seedDockIfEmpty(listOf(key("d"), key("e")))
        repo.addToHome(key("a"), pageCapacity = 24)

        repo.mergeIntoFolder(idOf("d"), idOf("a"), "")

        assertThat(dock()).containsExactly("e")
        assertThat(folder().apps.map { it.packageName }).containsExactly("a", "d").inOrder()
    }

    @Test
    fun `moving an app out of a folder places it right after the folder`() = runTest {
        listOf("x", "a", "b", "c", "y").forEach { repo.addToHome(key(it), pageCapacity = 24) }
        val folderId = repo.mergeIntoFolder(idOf("b"), idOf("a"), "F")!!
        repo.mergeIntoFolder(idOf("c"), folderId, "F")
        assertThat(pages()).containsExactly(0, listOf("x", "folder:F", "y"))

        repo.moveOutOfFolder(folderId, key("c"), pageCapacity = 24)
        assertThat(pages()).containsExactly(0, listOf("x", "folder:F", "c", "y"))

        // One app left: the folder becomes that app, in the folder's place.
        repo.moveOutOfFolder(folderId, key("b"), pageCapacity = 24)
        assertThat(pages()).containsExactly(0, listOf("x", "a", "b", "c", "y"))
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
