package com.noor.launcher.core.data.apps

import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.database.dao.HiddenAppDao
import com.noor.launcher.core.database.entity.HiddenAppEntity
import com.noor.launcher.core.model.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Apps the user chose not to see in NOOR's surfaces. This is a *display preference*, not a
 * security boundary: the app stays installed, visible in system Settings and launchable by other
 * apps (see docs/PERMISSIONS.md §Privacy limits).
 */
interface HiddenAppsRepository {
    val hidden: Flow<Set<AppKey>>
    suspend fun hide(key: AppKey)
    suspend fun unhide(key: AppKey)
}

@Singleton
class RoomHiddenAppsRepository @Inject constructor(
    private val dao: HiddenAppDao,
    private val time: TimeSource,
) : HiddenAppsRepository {
    override val hidden: Flow<Set<AppKey>> =
        dao.observeAll().map { list -> list.mapNotNull { AppKey.unflatten(it.appKey) }.toSet() }

    override suspend fun hide(key: AppKey) =
        dao.hide(HiddenAppEntity(key.flatten(), time.now().toInstant().toEpochMilli()))

    override suspend fun unhide(key: AppKey) = dao.unhide(key.flatten())
}
