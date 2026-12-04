package com.noor.launcher.core.data.settings

import com.noor.launcher.core.datastore.SettingsDataSource
import com.noor.launcher.core.model.NoorSettings
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

interface SettingsRepository {
    val settings: Flow<NoorSettings>
    suspend fun update(transform: (NoorSettings) -> NoorSettings)
}

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataSource: SettingsDataSource,
) : SettingsRepository {
    override val settings: Flow<NoorSettings> = dataSource.settings
    override suspend fun update(transform: (NoorSettings) -> NoorSettings) = dataSource.update(transform)
}
