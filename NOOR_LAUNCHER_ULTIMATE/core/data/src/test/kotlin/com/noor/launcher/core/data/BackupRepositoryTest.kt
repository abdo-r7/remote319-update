@file:OptIn(ExperimentalCoroutinesApi::class)

package com.noor.launcher.core.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.backup.BackupCodec
import com.noor.launcher.core.data.backup.BackupPreview
import com.noor.launcher.core.data.backup.BackupProblem
import com.noor.launcher.core.data.backup.BackupRead
import com.noor.launcher.core.data.backup.DefaultBackupRepository
import com.noor.launcher.core.data.backup.ImportResult
import com.noor.launcher.core.data.home.RoomHomeLayoutRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.AppUsageEntity
import com.noor.launcher.core.database.entity.HiddenAppEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.datastore.SettingsDataSource
import com.noor.launcher.core.model.HomeItem
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.ItemContainer
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databases = mutableListOf<NoorDatabase>()

    private class Phone(val db: NoorDatabase, val settings: SettingsDataSource, val repo: DefaultBackupRepository) {
        val home = RoomHomeLayoutRepository(db.launcherItemDao(), db.firstRunDao())
    }

    private fun TestScope.phone(name: String, apps: List<LauncherApp>): Phone {
        val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
        databases += db
        val file = tmp.newFile("$name.preferences_pb").also { it.delete() }
        val settings = SettingsDataSource(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }))
        return Phone(db, settings, DefaultBackupRepository(context, settings, db.backupDao(), FakeAppsRepository(apps), FakeTimeSource()))
    }

    @After
    fun tearDown() = databases.forEach { it.close() }

    private fun app(name: String) = testApp("com.example.$name")
    private fun key(name: String) = app(name).key.flatten()

    private suspend fun Phone.addApp(container: String, containerId: Long, position: Int, name: String) =
        db.launcherItemDao().insert(LauncherItemEntity(container = container, containerId = containerId, position = position, type = "app", appKey = key(name)))

    /** The home screen as names: the dock, then each page, a folder as `title(apps)`. */
    private suspend fun Phone.homeNames(): List<List<String>> {
        val items = home.items.first()
        fun name(item: HomeItem) = when (item) {
            is HomeItem.App -> item.appKey.packageName.substringAfterLast('.')
            is HomeItem.Folder -> item.title + item.apps.joinToString(",", "(", ")") { it.packageName.substringAfterLast('.') }
        }
        val dock = items.filter { it.container == ItemContainer.Dock }.sortedBy { it.position }.map(::name)
        val pages = items.filter { it.container is ItemContainer.Page }
            .groupBy { (it.container as ItemContainer.Page).page }.toSortedMap().values
            .map { page -> page.sortedBy { it.position }.map(::name) }
        return listOf(dock) + pages
    }

    /** Phone A: a dock, two pages with a folder, widgets, the Quran, tasbih, a task, a category and choices. */
    private suspend fun Phone.fill() {
        addApp("dock", 0, 0, "a")
        addApp("dock", 0, 1, "b")
        addApp("page", 0, 0, "c")
        val folder = db.launcherItemDao().insert(LauncherItemEntity(container = "page", containerId = 0, position = 1, type = "folder", title = "العمل"))
        addApp("folder", folder, 0, "d")
        addApp("folder", folder, 1, "e")
        addApp("page", 1, 0, "f")
        val dao = db.backupDao()
        dao.insertSmartTools(
            listOf(
                SmartToolEntity(position = 0, kind = NoorWidgetKind.PRAYER.id, size = WidgetSize.LARGE.name),
                SmartToolEntity(position = 1, kind = "app", size = WidgetSize.MEDIUM.name, appWidgetId = 7, provider = "com.other/.Weather", userSerial = 0),
                SmartToolEntity(position = 2, kind = NoorWidgetKind.TASKS.id, size = WidgetSize.MEDIUM.name),
            ),
        )
        dao.insertQuranProgress(QuranProgressEntity(surah = 18, ayah = 10, updatedAt = 5))
        dao.insertBookmarks(listOf(QuranBookmarkEntity(surah = 2, ayah = 255, createdAt = 6)))
        dao.insertTasbih(listOf(TasbihCounterEntity(id = "subhanallah", count = 12, target = 33, totalCount = 1_000, updatedAt = 7)))
        dao.insertTasks(listOf(TaskEntity(title = "اشترِ الخبز", done = false, createdAt = 8, dueAt = 9)))
        dao.insertCategories(listOf(AppOverrideEntity("com.example.f", "GAMES")))
        db.hiddenAppDao().hide(HiddenAppEntity(key("secret"), hiddenAt = 1))
        db.searchHistoryDao().upsert(SearchHistoryEntity("بحث خاص", lastUsedAt = 1, useCount = 1))
        settings.update { it.copy(appearance = it.appearance.copy(iconShape = IconShape.CIRCLE), ai = it.ai.copy(cloudEnabled = true, consentVersion = 1)) }
    }

    private suspend fun DefaultBackupRepository.preview(text: String): BackupPreview {
        val read = readText(text)
        assertThat(read).isInstanceOf(BackupRead.Ready::class.java)
        return (read as BackupRead.Ready).preview
    }

    private suspend fun DefaultBackupRepository.problem(text: String): BackupProblem? = (readText(text) as? BackupRead.Failed)?.problem

    @Test
    fun `a backup moves the home screen, widgets, Quran, tasbih, tasks, categories and choices to another phone`() = runTest(UnconfinedTestDispatcher()) {
        val a = phone("a", listOf("a", "b", "c", "d", "e", "f", "secret").map(::app))
        a.fill()
        val text = a.repo.exportText()

        // Phone B has no app "e", and its own home, widgets, tasks, hidden apps and usage.
        val b = phone("b", listOf("a", "b", "c", "d", "f", "x").map(::app))
        b.addApp("dock", 0, 0, "x")
        b.db.backupDao().insertSmartTools(
            listOf(
                SmartToolEntity(position = 0, kind = "app", size = WidgetSize.SMALL.name, appWidgetId = 42, provider = "com.other/.Clock", userSerial = 0),
                SmartToolEntity(position = 1, kind = NoorWidgetKind.CLOCK.id, size = WidgetSize.SMALL.name),
            ),
        )
        b.db.backupDao().insertTasks(listOf(TaskEntity(title = "مهمة قديمة", done = true, createdAt = 1)))
        b.db.hiddenAppDao().hide(HiddenAppEntity(key("x"), hiddenAt = 2))
        b.db.usageDao().upsert(AppUsageEntity(key("x"), launchCount = 3, lastLaunchedAt = 4))

        val preview = b.repo.preview(text)
        assertThat(preview.summary.pages).isEqualTo(2)
        assertThat(preview.summary.apps).isEqualTo(6)
        assertThat(preview.summary.missingApps).isEqualTo(1)
        assertThat(preview.summary.folders).isEqualTo(1)
        assertThat(preview.summary.widgets).isEqualTo(2)
        assertThat(preview.summary.hasQuranPosition).isTrue()
        assertThat(preview.summary.bookmarks).isEqualTo(1)
        assertThat(preview.summary.tasbih).isEqualTo(1)
        assertThat(preview.summary.tasks).isEqualTo(1)
        assertThat(preview.summary.categories).isEqualTo(1)
        assertThat(preview.summary.settings).isGreaterThan(50)

        val result = b.repo.import(preview)
        assertThat(result).isEqualTo(ImportResult(settings = preview.summary.settings, apps = 5, skippedApps = 1))

        // The folder lost "e", which is not on this phone, and became the one app left in it.
        assertThat(b.homeNames()).containsExactly(listOf("a", "b"), listOf("c", "d"), listOf("f")).inOrder()
        val tools = b.db.backupDao().smartTools()
        assertThat(tools.map { it.kind to it.size }).containsExactly(
            NoorWidgetKind.PRAYER.id to WidgetSize.LARGE.name,
            NoorWidgetKind.TASKS.id to WidgetSize.MEDIUM.name,
            "app" to WidgetSize.SMALL.name,
        ).inOrder()
        // The other app's widget is this phone's own: it stays, after NOOR's widgets.
        assertThat(tools.last().appWidgetId).isEqualTo(42)
        assertThat(tools.map { it.position }).containsExactly(0, 1, 2).inOrder()

        val dao = b.db.backupDao()
        assertThat(dao.quranProgress()?.let { it.surah to it.ayah }).isEqualTo(18 to 10)
        assertThat(dao.bookmarks().map { it.surah to it.ayah }).containsExactly(2 to 255)
        assertThat(dao.tasbih().single().let { it.id to it.totalCount }).isEqualTo("subhanallah" to 1_000L)
        assertThat(dao.tasks().map { it.title to it.dueAt }).containsExactly("اشترِ الخبز" to 9L)
        assertThat(dao.categories()).containsExactly(AppOverrideEntity("com.example.f", "GAMES"))

        // Choices come across; the online assistant stays as it was on this phone.
        val settings = b.settings.settings.first()
        assertThat(settings.appearance.iconShape).isEqualTo(IconShape.CIRCLE)
        assertThat(settings.ai.cloudEnabled).isFalse()

        // What a backup does not carry is untouched.
        assertThat(b.db.hiddenAppDao().observeAll().first().map { it.appKey }).containsExactly(key("x"))
        assertThat(b.db.usageDao().get(key("x"))?.launchCount).isEqualTo(3)
    }

    @Test
    fun `a backup holds no hidden apps, history, AI consent or folders granted to the files search`() = runTest(UnconfinedTestDispatcher()) {
        val a = phone("a", listOf("a", "b", "c", "d", "e", "f", "secret").map(::app))
        a.fill()
        a.settings.update { it.copy(search = it.search.copy(files = true, fileFolders = listOf("content://docs/tree/primary%3APrivate"))) }
        val text = a.repo.exportText()
        assertThat(text).doesNotContain("secret")
        assertThat(text).doesNotContain("بحث خاص")
        assertThat(text).doesNotContain("ai.cloud_enabled")
        assertThat(text).doesNotContain("ai.consent_version")
        assertThat(text).doesNotContain("primary%3APrivate")
        assertThat(text).doesNotContain("com.other/.Weather")
        val root = JSONObject(text)
        assertThat(root.getString("format")).isEqualTo("noor-backup")
        assertThat(root.getInt("version")).isEqualTo(1)
    }

    @Test
    fun `apps past the dock's four spaces go to the first page`() = runTest(UnconfinedTestDispatcher()) {
        val b = phone("b", listOf("a", "b", "c", "d", "e", "f", "g").map(::app))
        val dock = listOf("a", "b", "c", "d", "e", "f").joinToString(",") { """{"app":"${key(it)}"}""" }
        val text = """{"format":"noor-backup","version":1,"home":{"dock":[$dock],"pages":[[{"app":"${key("g")}"}]]}}"""
        b.repo.import(b.repo.preview(text))
        assertThat(b.homeNames()).containsExactly(listOf("a", "b", "c", "d"), listOf("g", "e", "f")).inOrder()
    }

    @Test
    fun `a file that is not a NOOR backup, is from a newer NOOR or was changed is refused before anything changes`() = runTest(UnconfinedTestDispatcher()) {
        val b = phone("b", listOf(app("a")))
        b.addApp("dock", 0, 0, "a")
        val repo = b.repo
        assertThat(repo.problem("not json")).isEqualTo(BackupProblem.NOT_A_BACKUP)
        assertThat(repo.problem("""["noor-backup"]""")).isEqualTo(BackupProblem.NOT_A_BACKUP)
        assertThat(repo.problem("""{"format":"other","version":1,"home":{}}""")).isEqualTo(BackupProblem.NOT_A_BACKUP)
        assertThat(repo.problem("""{"format":"noor-backup","version":2,"home":{}}""")).isEqualTo(BackupProblem.NEWER_VERSION)
        assertThat(repo.problem("""{"format":"noor-backup","home":{}}""")).isEqualTo(BackupProblem.DAMAGED)
        assertThat(repo.problem("""{"format":"noor-backup","version":0,"home":{}}""")).isEqualTo(BackupProblem.DAMAGED)
        assertThat(repo.problem("""{"format":"noor-backup","version":1}""")).isEqualTo(BackupProblem.DAMAGED)
        assertThat(repo.problem("""{"format":"noor-backup","version":1,"home":{},"tasks":"all"}""")).isEqualTo(BackupProblem.DAMAGED)
        // A file of nothing but brackets would run the JSON reader out of stack.
        assertThat(repo.problem("[".repeat(200_000))).isEqualTo(BackupProblem.NOT_A_BACKUP)
        assertThat(repo.problem("""{"format":"noor-backup","version":1,"home":{},"x":${"[".repeat(20)}${"]".repeat(20)}}""")).isEqualTo(BackupProblem.NOT_A_BACKUP)
        // Nothing was changed by reading.
        assertThat(b.homeNames()).containsExactly(listOf("a"))
    }

    @Test
    fun `an entry NOOR would not write is left out and the rest is kept`() = runTest(UnconfinedTestDispatcher()) {
        val b = phone("b", listOf(app("a"), app("b")))
        val text = """
            {"format":"noor-backup","version":1,
             "settings":[{"k":"appearance.icon_shape","t":"s","v":"CIRCLE"},{"k":"home.grid_columns","t":"i","v":"five"},{"k":"x","t":"?","v":1}],
             "home":{"dock":[{"app":"${key("a")}"},{"app":"not a key"},{"app":"../../data/x#0"},{"folder":"empty","apps":["bad"]},{"widget":1}],
                     "pages":[[{"folder":"  Two  ","apps":["${key("a")}","${key("b")}","${key("a")}"]}]]},
             "widgets":[{"kind":"prayer","size":"SLIM"},{"kind":"radar","size":"SMALL"},{"kind":"tasks"}],
             "quran":{"surah":115,"ayah":1},
             "bookmarks":[{"surah":2,"ayah":255},{"surah":2,"ayah":255},{"surah":1,"ayah":300}],
             "tasbih":[{"id":"subhanallah","count":3},{"id":"   "}],
             "tasks":[{"title":"  تمرين  "},{"title":""},{"title":5}],
             "categories":[{"package":"com.example.a","category":"GAMES"},{"package":"com.example.b","category":"NOPE"},{"package":"bad","category":null}]}
        """.trimIndent()
        val preview = b.repo.preview(text)
        assertThat(preview.summary.settings).isEqualTo(1)
        assertThat(preview.summary.apps).isEqualTo(3)
        assertThat(preview.summary.folders).isEqualTo(1)
        assertThat(preview.summary.widgets).isEqualTo(2)
        assertThat(preview.summary.hasQuranPosition).isFalse()
        assertThat(preview.summary.bookmarks).isEqualTo(1)
        assertThat(preview.summary.tasbih).isEqualTo(1)
        assertThat(preview.summary.tasks).isEqualTo(1)
        assertThat(preview.summary.categories).isEqualTo(1)

        b.repo.import(preview)
        assertThat(b.homeNames()).containsExactly(listOf("a"), listOf("Two(a,b)")).inOrder()
        val dao = b.db.backupDao()
        // A size the widget is not drawn at becomes its smallest; a widget without one, too.
        assertThat(dao.smartTools().map { it.kind to it.size }).containsExactly(
            NoorWidgetKind.PRAYER.id to WidgetSize.SMALL.name,
            NoorWidgetKind.TASKS.id to WidgetSize.SMALL.name,
        ).inOrder()
        assertThat(dao.tasks().map { it.title }).containsExactly("تمرين")
        assertThat(b.settings.settings.first().appearance.iconShape).isEqualTo(IconShape.CIRCLE)
    }

    @Test
    fun `a backup is written to and read from the file the user picks`() = runTest(UnconfinedTestDispatcher()) {
        val a = phone("a", listOf("a", "b", "c", "d", "e", "f", "secret").map(::app))
        a.fill()
        val file = File(tmp.root, "NOOR-backup.json")
        assertThat(a.repo.exportTo(Uri.fromFile(file))).isNull()
        assertThat(file.readText()).isEqualTo(a.repo.exportText())

        val read = a.repo.readFrom(Uri.fromFile(file))
        assertThat((read as BackupRead.Ready).preview.summary.apps).isEqualTo(6)
        assertThat(a.repo.suggestedFileName()).isEqualTo("NOOR-backup-2026-12-03.json")
    }

    @Test
    fun `a file too large or missing is refused`() = runTest(UnconfinedTestDispatcher()) {
        val a = phone("a", emptyList())
        val large = File(tmp.root, "large.json").apply { writeText(" ".repeat(BackupCodec.MAX_BYTES + 1)) }
        assertThat((a.repo.readFrom(Uri.fromFile(large)) as BackupRead.Failed).problem).isEqualTo(BackupProblem.TOO_LARGE)
        val missing = File(tmp.root, "missing.json")
        assertThat((a.repo.readFrom(Uri.fromFile(missing)) as BackupRead.Failed).problem).isEqualTo(BackupProblem.UNREADABLE)
        val folder = tmp.newFolder("folder")
        assertThat(a.repo.exportTo(Uri.fromFile(File(folder, "no/such/dir.json")))).isEqualTo(BackupProblem.UNWRITABLE)
    }
}
