package com.noor.launcher.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): NoorDatabase =
        Room.databaseBuilder(context, NoorDatabase::class.java, NoorDatabase.NAME).build()

    @Provides fun launcherItemDao(db: NoorDatabase) = db.launcherItemDao()
    @Provides fun usageDao(db: NoorDatabase) = db.usageDao()
    @Provides fun launchEventDao(db: NoorDatabase) = db.launchEventDao()
    @Provides fun hiddenAppDao(db: NoorDatabase) = db.hiddenAppDao()
    @Provides fun lockedAppDao(db: NoorDatabase) = db.lockedAppDao()
    @Provides fun appOverrideDao(db: NoorDatabase) = db.appOverrideDao()
    @Provides fun searchHistoryDao(db: NoorDatabase) = db.searchHistoryDao()
    @Provides fun quranUserDao(db: NoorDatabase) = db.quranUserDao()
    @Provides fun tasbihDao(db: NoorDatabase) = db.tasbihDao()
    @Provides fun taskDao(db: NoorDatabase) = db.taskDao()
    @Provides fun smartToolDao(db: NoorDatabase) = db.smartToolDao()
    @Provides fun firstRunDao(db: NoorDatabase) = db.firstRunDao()
    @Provides fun aiDao(db: NoorDatabase) = db.aiDao()
    @Provides fun backupDao(db: NoorDatabase) = db.backupDao()
}
