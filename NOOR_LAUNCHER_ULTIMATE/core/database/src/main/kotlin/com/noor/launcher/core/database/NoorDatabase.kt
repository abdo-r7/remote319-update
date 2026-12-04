package com.noor.launcher.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.noor.launcher.core.database.dao.AppOverrideDao
import com.noor.launcher.core.database.dao.HiddenAppDao
import com.noor.launcher.core.database.dao.LaunchEventDao
import com.noor.launcher.core.database.dao.LauncherItemDao
import com.noor.launcher.core.database.dao.LockedAppDao
import com.noor.launcher.core.database.dao.QuranUserDao
import com.noor.launcher.core.database.dao.SearchHistoryDao
import com.noor.launcher.core.database.dao.TaskDao
import com.noor.launcher.core.database.dao.TasbihDao
import com.noor.launcher.core.database.dao.UsageDao
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.database.entity.AppUsageEntity
import com.noor.launcher.core.database.entity.HiddenAppEntity
import com.noor.launcher.core.database.entity.LaunchEventEntity
import com.noor.launcher.core.database.entity.LauncherItemEntity
import com.noor.launcher.core.database.entity.LockedAppEntity
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.SearchHistoryEntity
import com.noor.launcher.core.database.entity.TaskEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity

/** NOOR's local database. All data stays on the device (see docs/PERMISSIONS.md). */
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
    ],
    version = 1,
    exportSchema = true,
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

    companion object {
        const val NAME = "noor.db"
    }
}
