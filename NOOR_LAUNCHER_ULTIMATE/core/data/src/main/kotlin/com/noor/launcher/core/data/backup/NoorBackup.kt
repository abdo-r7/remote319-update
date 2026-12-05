package com.noor.launcher.core.data.backup

import com.noor.launcher.core.database.dao.BackupRows
import com.noor.launcher.core.datastore.StoredSetting

/** A NOOR backup file, read and checked: when it was made, by which version, and what it holds. */
internal class NoorBackup(
    val createdAt: Long,
    val appVersion: String,
    val settings: List<StoredSetting>,
    val rows: BackupRows,
)

/** Why a backup file could not be written or used. */
enum class BackupProblem {
    /** The file is not a NOOR backup (another file was picked). */
    NOT_A_BACKUP,

    /** A newer NOOR made it; this version does not know all it holds. */
    NEWER_VERSION,

    /** A NOOR backup, but damaged or edited into something NOOR does not read. */
    DAMAGED,

    /** Larger than any backup NOOR makes. */
    TOO_LARGE,

    /** Android could not open the file to read it. */
    UNREADABLE,

    /** Android could not open the file to write it. */
    UNWRITABLE,
}

/**
 * What a backup file holds, counted for the user to see before it replaces anything. [missingApps] of
 * the [apps] on its home pages and dock are not on this phone: they are left out. [createdAt] is 0
 * when the file does not say.
 */
data class BackupSummary(
    val createdAt: Long,
    val appVersion: String,
    val settings: Int,
    val pages: Int,
    val apps: Int,
    val missingApps: Int,
    val folders: Int,
    val widgets: Int,
    val hasQuranPosition: Boolean,
    val bookmarks: Int,
    val tasbih: Int,
    val tasks: Int,
    val categories: Int,
)

/** A backup file read and checked, with its [summary]: what the user agrees to before it is imported. */
interface BackupPreview {
    val summary: BackupSummary
}

/** A preview [DefaultBackupRepository] made, holding the backup it imports. */
internal class LoadedBackup(override val summary: BackupSummary, val backup: NoorBackup) : BackupPreview

/** A backup file read: ready to import, after the user has seen [BackupPreview], or not usable. */
sealed interface BackupRead {
    data class Ready(val preview: BackupPreview) : BackupRead
    data class Failed(val problem: BackupProblem) : BackupRead
}

/** What an import put in place: [settings] values, and [apps] on the home pages and dock. */
data class ImportResult(val settings: Int, val apps: Int, val skippedApps: Int)

internal class BackupException(val problem: BackupProblem) : Exception(problem.name)
