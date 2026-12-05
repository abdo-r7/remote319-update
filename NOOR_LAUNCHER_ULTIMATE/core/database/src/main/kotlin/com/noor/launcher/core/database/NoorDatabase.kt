package com.noor.launcher.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.noor.launcher.core.database.dao.AiDao
import com.noor.launcher.core.database.dao.AppOverrideDao
import com.noor.launcher.core.database.dao.BackupDao
import com.noor.launcher.core.database.dao.FirstRunDao
import com.noor.launcher.core.database.dao.HiddenAppDao
import com.noor.launcher.core.database.dao.LaunchEventDao
import com.noor.launcher.core.database.dao.LauncherItemDao
import com.noor.launcher.core.database.dao.LockedAppDao
import com.noor.launcher.core.database.dao.QuranUserDao
import com.noor.launcher.core.database.dao.SearchHistoryDao
import com.noor.launcher.core.database.dao.SmartToolDao
import com.noor.launcher.core.database.dao.TaskDao
import com.noor.launcher.core.database.dao.TasbihDao
import com.noor.launcher.core.database.dao.UsageDao
import com.noor.launcher.core.database.entity.AiConversationEntity
import com.noor.launcher.core.database.entity.AiMessageEntity
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.AppUsageEntity
import com.noor.launcher.core.database.entity.FirstRunEntity
import com.noor.launcher.core.database.entity.HiddenAppEntity
import com.noor.launcher.core.database.entity.LaunchEventEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.LockedAppEntity
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import com.noor.launcher.core.database.entity.SmartToolEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity

/**
 * NOOR's local database. All data stays on the device (see docs/PERMISSIONS.md).
 *
 * Versions: 1 (alpha01–06); 2 adds `smart_tools` (Smart Tools' widgets) and `first_run` (alpha07);
 * 3 adds NOOR AI's `ai_conversations` and `ai_messages` (alpha08).
 * Every step is a migration that keeps the user's data, checked by `NoorDatabaseMigrationTest`
 * against the committed schemas; there is no destructive fallback.
 */
@Database(
    entities = [
        LauncherItemEntity::class,
        AppUsageEntity::class,
        LaunchEventEntity::class,
        HiddenAppEntity::class,
        LockedAppEntity::class,
        AppOverrideEntity::class,
        SearchHistoryEntity::class,
        QuranProgressEntity::class,
        QuranBookmarkEntity::class,
        TasbihCounterEntity::class,
        TaskEntity::class,
        SmartToolEntity::class,
        FirstRunEntity::class,
        AiConversationEntity::class,
        AiMessageEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = NoorDatabase.From1To2::class),
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class NoorDatabase : RoomDatabase() {
    abstract fun launcherItemDao(): LauncherItemDao
    abstract fun usageDao(): UsageDao
    abstract fun launchEventDao(): LaunchEventDao
    abstract fun hiddenAppDao(): HiddenAppDao
    abstract fun lockedAppDao(): LockedAppDao
    abstract fun appOverrideDao(): AppOverrideDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun quranUserDao(): QuranUserDao
    abstract fun tasbihDao(): TasbihDao
    abstract fun taskDao(): TaskDao
    abstract fun smartToolDao(): SmartToolDao
    abstract fun firstRunDao(): FirstRunDao
    abstract fun aiDao(): AiDao
    abstract fun backupDao(): BackupDao

    /**
     * A database of alpha01–06 has had its first-run dock (or the user emptied the dock since): it
     * is not filled again. Smart Tools is new, so its first widgets are still to come.
     */
    class From1To2 : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT OR IGNORE INTO first_run (step) VALUES ('${FirstRunEntity.HOME_DOCK}')")
        }
    }

    companion object {
        const val NAME = "noor.db"
    }
}
