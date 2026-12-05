package com.noor.launcher.core.testing

import android.net.Uri
import com.noor.launcher.core.data.backup.BackupPreview
import com.noor.launcher.core.data.backup.BackupProblem
import com.noor.launcher.core.data.backup.BackupRead
import com.noor.launcher.core.data.backup.BackupRepository
import com.noor.launcher.core.data.backup.BackupSummary
import com.noor.launcher.core.data.backup.ImportResult
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime

/** A preview of a backup that holds [summary], for screens and view models. */
class FakeBackupPreview(override val summary: BackupSummary) : BackupPreview

/** A full phone's backup, made on the evening of 1 December 2026 in Cairo. */
fun sampleBackupSummary(missingApps: Int = 0) = BackupSummary(
    createdAt = ZonedDateTime.of(2026, 12, 1, 21, 40, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli(),
    appVersion = "1.0.0",
    settings = 89, // what a phone carries with its location, calculation method and quick apps chosen
    pages = 3,
    apps = 24,
    missingApps = missingApps,
    folders = 2,
    widgets = 4,
    hasQuranPosition = true,
    bookmarks = 3,
    tasbih = 2,
    tasks = 0,
    categories = 1,
)

/** Backups without files: what a write, a read and an import give is set by the test. */
class FakeBackupRepository(
    var exportProblem: BackupProblem? = null,
    var read: BackupRead = BackupRead.Ready(FakeBackupPreview(sampleBackupSummary())),
    var importFails: Boolean = false,
    var result: ImportResult = ImportResult(settings = 89, apps = 24, skippedApps = 0),
) : BackupRepository {
    val exported = mutableListOf<Uri>()
    val imported = mutableListOf<BackupPreview>()

    override fun suggestedFileName(): String = "NOOR-backup-2026-12-03.json"

    override suspend fun exportTo(uri: Uri): BackupProblem? {
        exported += uri
        return exportProblem
    }

    override suspend fun readFrom(uri: Uri): BackupRead = read

    override suspend fun import(preview: BackupPreview): ImportResult {
        if (importFails) throw IOException("No space left on device")
        imported += preview
        return result
    }
}
