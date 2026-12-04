package com.noor.launcher.core.testing

import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.os.UserHandle
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.HomeItem
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.ItemContainer
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.time.ZonedDateTime

/** Builds a test app with sensible defaults. */
fun testApp(
    packageName: String,
    label: String = packageName.substringAfterLast('.'),
    category: AppCategory = AppCategory.OTHER,
    userSerial: Long = 0,
    installedAt: Long = 0,
    isSystem: Boolean = false,
) = LauncherApp(
    key = AppKey(packageName, "$packageName.MainActivity", userSerial),
    label = label,
    searchKey = com.noor.launcher.core.common.text.ArabicText.normalize(label),
    category = category,
    isWorkProfile = userSerial != 0L,
    isSystemApp = isSystem,
    firstInstallTime = installedAt,
    lastUpdateTime = installedAt,
)

class FakeTimeSource(
    start: ZonedDateTime = ZonedDateTime.of(2026, 12, 3, 10, 22, 0, 0, ZoneId.of("Africa/Cairo")),
) : TimeSource {
    private val current = MutableStateFlow(start)
    override fun now(): ZonedDateTime = current.value
    override val minuteTicks: Flow<ZonedDateTime> = current
    fun set(time: ZonedDateTime) { current.value = time }
    fun advanceMinutes(minutes: Long) { current.value = current.value.plusMinutes(minutes) }
}

class FakeDeviceConditions(powerSave: Boolean = false, var animationsOff: Boolean = false) : DeviceConditions {
    private val state = MutableStateFlow(powerSave)
    override val powerSaveMode: Flow<Boolean> = state
    override fun isPowerSaveMode(): Boolean = state.value
    override fun systemAnimationsDisabled(): Boolean = animationsOff
    fun setPowerSave(value: Boolean) { state.value = value }
}

class FakeSettingsRepository(initial: NoorSettings = NoorSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    val current: NoorSettings get() = state.value
    override val settings: Flow<NoorSettings> = state
    override suspend fun update(transform: (NoorSettings) -> NoorSettings) { state.value = transform(state.value) }
}

class FakeAppsRepository(apps: List<LauncherApp> = emptyList(), loaded: Boolean = true) : AppsRepository {
    private val state = MutableStateFlow(AppCatalog(apps, loaded))
    private val changes = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val catalog: StateFlow<AppCatalog> = state.asStateFlow()
    override val packageChanges: SharedFlow<String> = changes
    var reloads = 0
        private set
    fun setApps(apps: List<LauncherApp>) { state.value = AppCatalog(apps, true) }
    fun emitChange(packageName: String) { changes.tryEmit(packageName) }
    override fun userHandle(serial: Long): UserHandle? = null
    override fun activityInfo(key: AppKey): LauncherActivityInfo? = null
    override fun reload() { reloads++ }
}

class FakeIconRepository : IconRepository {
    override fun peek(key: AppKey, sizePx: Int, shape: IconShape): Bitmap? = null
    override suspend fun load(key: AppKey, sizePx: Int, shape: IconShape): Bitmap? = null
}

class FakeHiddenAppsRepository : HiddenAppsRepository {
    private val state = MutableStateFlow<Set<AppKey>>(emptySet())
    override val hidden: Flow<Set<AppKey>> = state
    override suspend fun hide(key: AppKey) { state.value = state.value + key }
    override suspend fun unhide(key: AppKey) { state.value = state.value - key }
}

class FakeUsageRepository : UsageRepository {
    val launches = mutableListOf<AppKey>()
    private val recent = MutableStateFlow<List<AppKey>>(emptyList())
    private val suggested = MutableStateFlow<List<AppKey>>(emptyList())
    fun setSuggestions(keys: List<AppKey>) { suggested.value = keys }
    override suspend fun recordLaunch(app: AppKey) {
        launches += app
        recent.value = (listOf(app) + recent.value).distinct()
    }
    override fun recentApps(limit: Int): Flow<List<AppKey>> = recent.map { it.take(limit) }
    override fun suggestions(limit: Int): Flow<List<AppKey>> = suggested.map { it.take(limit) }
    override suspend fun clear() { launches.clear(); recent.value = emptyList(); suggested.value = emptyList() }
    override suspend fun forgetPackage(packageName: String) {
        recent.value = recent.value.filterNot { it.packageName == packageName }
    }
}

class FakeSearchHistoryRepository : SearchHistoryRepository {
    private val state = MutableStateFlow<List<String>>(emptyList())
    override fun recent(limit: Int): Flow<List<String>> = state.map { it.take(limit) }
    override suspend fun record(query: String) { state.value = (listOf(query.trim()) + state.value).distinct() }
    override suspend fun delete(query: String) { state.value = state.value - query }
    override suspend fun clear() { state.value = emptyList() }
}

/** In-memory layout with the same rules as the Room implementation (dock capacity, pages). */
class FakeHomeLayoutRepository : HomeLayoutRepository {
    private var nextId = 1L
    private val state = MutableStateFlow<List<HomeItem>>(emptyList())
    override val items: Flow<List<HomeItem>> = state
    val snapshot: List<HomeItem> get() = state.value

    override suspend fun seedDockIfEmpty(defaults: List<AppKey>) {
        if (state.value.isNotEmpty()) return
        state.value = defaults.distinct().take(HomeLayoutRepository.DOCK_CAPACITY)
            .mapIndexed { i, key -> HomeItem.App(nextId++, ItemContainer.Dock, i, key) }
    }

    override suspend fun addToDock(app: AppKey): Boolean {
        val dock = state.value.filter { it.container == ItemContainer.Dock }
        if (dock.any { it is HomeItem.App && it.appKey == app }) return true
        if (dock.size >= HomeLayoutRepository.DOCK_CAPACITY) return false
        state.value = state.value + HomeItem.App(nextId++, ItemContainer.Dock, dock.size, app)
        return true
    }

    override suspend fun addToHome(app: AppKey, pageCapacity: Int): Int {
        val pages = state.value.mapNotNull { (it.container as? ItemContainer.Page)?.page }
        val last = pages.maxOrNull() ?: 0
        val used = state.value.count { it.container == ItemContainer.Page(last) }
        val page = if (used < pageCapacity) last else last + 1
        val position = state.value.count { it.container == ItemContainer.Page(page) }
        state.value = state.value + HomeItem.App(nextId++, ItemContainer.Page(page), position, app)
        return page
    }

    override suspend fun remove(itemId: Long) { state.value = state.value.filterNot { it.id == itemId } }
    override suspend fun removeApp(app: AppKey) { state.value = state.value.filterNot { it is HomeItem.App && it.appKey == app } }
    override suspend fun removePackage(packageName: String) {
        state.value = state.value.filterNot { it is HomeItem.App && it.appKey.packageName == packageName }
    }
    override suspend fun reorder(container: ItemContainer, orderedIds: List<Long>) {
        val others = state.value.filterNot { it.container == container }
        val inContainer = state.value.filter { it.container == container }.associateBy { it.id }
        val ordered = orderedIds.mapNotNull { inContainer[it] }.mapIndexed { i, item ->
            when (item) {
                is HomeItem.App -> item.copy(position = i)
                is HomeItem.Folder -> item.copy(position = i)
            }
        }
        state.value = others + ordered
    }
    override suspend fun createFolder(title: String, apps: List<AppKey>, pageCapacity: Int): Long {
        val id = nextId++
        state.value = state.value.filterNot { it is HomeItem.App && it.container is ItemContainer.Page && it.appKey in apps } +
            HomeItem.Folder(id, ItemContainer.Page(0), state.value.count { it.container == ItemContainer.Page(0) }, title, apps)
        return id
    }
    override suspend fun renameFolder(folderId: Long, title: String) {
        state.value = state.value.map { if (it is HomeItem.Folder && it.id == folderId) it.copy(title = title) else it }
    }
    override suspend fun removeFromFolder(folderId: Long, app: AppKey) {
        state.value = state.value.mapNotNull {
            if (it is HomeItem.Folder && it.id == folderId) {
                val remaining = it.apps - app
                if (remaining.isEmpty()) null else it.copy(apps = remaining)
            } else {
                it
            }
        }
    }
}

class FakeDefaultHomeManager(var isDefault: Boolean = false) : com.noor.launcher.core.data.system.DefaultHomeManager {
    override fun isDefaultHome(): Boolean = isDefault
    override fun requestRoleIntent(): android.content.Intent? = null
    override fun homeSettingsIntent(): android.content.Intent = android.content.Intent("android.settings.HOME_SETTINGS")
}

class FakeDefaultAppsResolver(private val packages: List<String> = emptyList()) : com.noor.launcher.core.data.system.DefaultAppsResolver {
    override fun dockPackages(): List<String> = packages
}

class FakeAppActions(var launchSucceeds: Boolean = true) : com.noor.launcher.core.data.system.AppActions {
    val launched = mutableListOf<AppKey>()
    val infoOpened = mutableListOf<AppKey>()
    override fun launch(key: AppKey, sourceBounds: android.graphics.Rect?, options: android.os.Bundle?): Boolean {
        if (launchSucceeds) launched += key
        return launchSucceeds
    }
    override fun openAppInfo(key: AppKey, sourceBounds: android.graphics.Rect?): Boolean { infoOpened += key; return true }
    override fun canUninstall(app: LauncherApp): Boolean = !app.isSystemApp
    override fun uninstallIntent(key: AppKey): android.content.Intent? = null
}
