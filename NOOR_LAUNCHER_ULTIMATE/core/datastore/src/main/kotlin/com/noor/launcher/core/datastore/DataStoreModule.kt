package com.noor.launcher.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun preferencesDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(scope.coroutineContext + io),
        produceFile = { context.preferencesDataStoreFile("noor_settings") },
    )

    /**
     * The lock's store lives in `no_backup`, which Android never backs up or transfers: the NOOR
     * PIN's hash is only good with the Keystore key of this phone anyway.
     */
    @Provides
    @Singleton
    @LockStore
    fun lockDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(scope.coroutineContext + io),
        produceFile = { File(context.noBackupFilesDir, "lock/noor_lock.preferences_pb") },
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreBindings {
    @Binds
    abstract fun lockDataSource(impl: DataStoreLockDataSource): LockDataSource
}
