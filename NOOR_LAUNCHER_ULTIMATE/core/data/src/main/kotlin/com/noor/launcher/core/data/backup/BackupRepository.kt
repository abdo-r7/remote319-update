package com.noor.launcher.core.data.backup

import android.content.Context
import android.net.Uri
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.database.dao.BackupDao
import com.noor.launcher.core.database.dao.BackupHomeItem
import com.noor.launcher.core.database.dao.BackupRows
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.datastore.SettingsDataSource
import com.noor.launcher.core.model.NoorWidgetKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Settings export and import, to a file the user picks with Android's document picker (no storage
 * permission). A backup carries the settings, the home pages and dock, NOOR's widgets in Smart Tools,
 * the Quran's reading position and bookmarks, the tasbih counters, the tasks and the categories chosen
 * for apps. It never carries the NOOR AI key, NOOR's lock and its PIN, the hidden apps, the history,
 * NOOR AI's conversations, or the online assistant's switch and consent.
 */
interface BackupRepository {
    /** A file name for a backup made at [TimeSource.now]: `NOOR-backup-2026-12-05.json`. */
    fun suggestedFileName(): String

    /** Writes a backup of NOOR on this phone to [uri], a document the user just created. Null when written. */
    suspend fun exportTo(uri: Uri): BackupProblem?

    /** Reads the backup in [uri] and counts what it holds, changing nothing. */
    suspend fun readFrom(uri: Uri): BackupRead

    /**
     * Puts the backup the user saw in [preview] in place of what a backup carries, all or nothing:
     * throws, with nothing changed, when Android cannot store it.
     */
    suspend fun import(preview: BackupPreview): ImportResult

    companion object {
        const val MIME_TYPE = "application/json"
    }
}

@Singleton
class DefaultBackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsDataSource,
    private val dao: BackupDao,
    private val apps: AppsRepository,
    private val time: TimeSource,
) : BackupRepository {

    override fun suggestedFileName(): String = "NOOR-backup-${time.now().format(DateTimeFormatter.ISO_LOCAL_DATE)}.json"

    override suspend fun exportTo(uri: Uri): BackupProblem? {
        val text = exportText()
        return withContext(Dispatchers.IO) {
            try {
                // A provider that cannot truncate refuses "wt" one way or another: the document was
                // just created and is empty, so plain "w" writes the same file.
                val stream = try {
                    context.contentResolver.openOutputStream(uri, "wt")
                } catch (e: IllegalArgumentException) {
                    null
                } catch (e: FileNotFoundException) {
                    null
                } ?: context.contentResolver.openOutputStream(uri, "w")
                stream?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: return@withContext BackupProblem.UNWRITABLE
                null
            } catch (e: IOException) {
                BackupProblem.UNWRITABLE
            } catch (e: SecurityException) {
                BackupProblem.UNWRITABLE
            } catch (e: IllegalArgumentException) {
                BackupProblem.UNWRITABLE
            }
        }
    }

    override suspend fun readFrom(uri: Uri): BackupRead {
        val text = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use(::readLimited)
            } catch (e: BackupException) {
                return@withContext e
            } catch (e: FileNotFoundException) {
                null
            } catch (e: IOException) {
                null
            } catch (e: SecurityException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        return when (text) {
            is BackupException -> BackupRead.Failed(text.problem)
            is String -> readText(text)
            else -> BackupRead.Failed(BackupProblem.UNREADABLE)
        }
    }

    private fun readLimited(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > BackupCodec.MAX_BYTES) throw BackupException(BackupProblem.TOO_LARGE)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** The backup of NOOR on this phone, as its file holds it. */
    internal suspend fun exportText(): String = BackupCodec.encode(
        NoorBackup(
            createdAt = time.now().toInstant().toEpochMilli(),
            appVersion = appVersion(),
            settings = settings.backupSettings(),
            rows = currentRows(),
        ),
    )

    /** Reads a backup file's [text] and counts what it holds. */
    internal suspend fun readText(text: String): BackupRead {
        val backup = try {
            withContext(Dispatchers.Default) { BackupCodec.decode(text) }
        } catch (e: BackupException) {
            return BackupRead.Failed(e.problem)
        }
        val installed = installedApps()
        val rows = backup.rows
        val keys = (rows.dock + rows.pages.flatten()).flatMap { it.appKeys() }
        val summary = BackupSummary(
            createdAt = backup.createdAt,
            appVersion = backup.appVersion,
            settings = backup.settings.size,
            pages = rows.pages.count { it.isNotEmpty() },
            apps = keys.size,
            missingApps = keys.count { it !in installed },
            folders = (rows.dock + rows.pages.flatten()).count { it is BackupHomeItem.Folder },
            widgets = rows.noorWidgets.size,
            hasQuranPosition = rows.quranProgress != null,
            bookmarks = rows.bookmarks.size,
            tasbih = rows.tasbih.size,
            tasks = rows.tasks.size,
            categories = rows.categories.size,
        )
        return BackupRead.Ready(LoadedBackup(summary, backup))
    }

    override suspend fun import(preview: BackupPreview): ImportResult {
        val backup = requireNotNull(preview as? LoadedBackup) { "A preview this repository did not read" }.backup
        val installed = installedApps()
        var kept = 0
        var skipped = 0

        /** Leaves out apps not on this phone: an empty folder goes, a folder of one becomes its app. */
        fun onThisPhone(items: List<BackupHomeItem>): List<BackupHomeItem> = items.mapNotNull { item ->
            val present = item.appKeys().filter { it in installed }
            skipped += item.appKeys().size - present.size
            kept += present.size
            when {
                present.isEmpty() -> null
                item is BackupHomeItem.Folder && present.size > 1 -> item.copy(appKeys = present)
                else -> BackupHomeItem.App(present.single())
            }
        }

        val dock = onThisPhone(backup.rows.dock)
        val dockKept = dock.take(HomeLayoutRepository.DOCK_CAPACITY)
        // Apps past the dock's four spaces go to the first page rather than being lost.
        val pages = backup.rows.pages.map(::onThisPhone).filter { it.isNotEmpty() }.toMutableList()
        val overflow = dock.drop(HomeLayoutRepository.DOCK_CAPACITY)
        if (overflow.isNotEmpty()) {
            if (pages.isEmpty()) pages.add(overflow) else pages[0] = pages[0] + overflow
        }
        // Settings first, kept aside: the database part is one transaction, and when it fails the
        // settings go back too, so a failed import leaves NOOR as it was.
        val before = settings.backupSettings()
        val settingsUsed = settings.restoreSettings(backup.settings)
        try {
            dao.replace(backup.rows.copy(dock = dockKept, pages = pages))
        } catch (e: Throwable) {
            withContext(NonCancellable) { settings.restoreSettings(before) }
            throw e
        }
        return ImportResult(settings = settingsUsed, apps = kept, skippedApps = skipped)
    }

    private suspend fun currentRows(): BackupRows {
        val items = dao.launcherItems()
        val folders = items.filter { it.container == FOLDER }.groupBy { it.containerId }
            .mapValues { (_, inside) -> inside.sortedBy { it.position }.mapNotNull { it.appKey } }

        fun item(entity: LauncherItemEntity): BackupHomeItem? = when (entity.type) {
            APP -> entity.appKey?.let(BackupHomeItem::App)
            FOLDER -> folders[entity.id]?.takeIf { it.isNotEmpty() }?.let { BackupHomeItem.Folder(entity.title.orEmpty(), it) }
            else -> null
        }

        val dock = items.filter { it.container == DOCK }.sortedBy { it.position }.mapNotNull(::item)
        val pages = items.filter { it.container == PAGE }.groupBy { it.containerId }.toSortedMap().values
            .map { page -> page.sortedBy { it.position }.mapNotNull(::item) }
        return BackupRows(
            dock = dock,
            pages = pages,
            noorWidgets = dao.smartTools().filter { NoorWidgetKind.fromId(it.kind) != null },
            quranProgress = dao.quranProgress(),
            bookmarks = dao.bookmarks(),
            tasbih = dao.tasbih(),
            tasks = dao.tasks(),
            categories = dao.categories(),
        )
    }

    /** The apps on this phone NOOR can show, by their stored key. */
    private suspend fun installedApps(): Set<String> =
        apps.catalog.first { it.isLoaded }.apps.mapTo(HashSet()) { it.key.flatten() }

    private fun appVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private fun BackupHomeItem.appKeys(): List<String> = when (this) {
        is BackupHomeItem.App -> listOf(appKey)
        is BackupHomeItem.Folder -> appKeys
    }

    private companion object {
        const val DOCK = "dock"
        const val PAGE = "page"
        const val FOLDER = "folder"
        const val APP = "app"
    }
}

