package com.noor.launcher.core.testing

import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserHandle
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.data.apps.AppCategoryOverrides
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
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
    override fun peekShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap? = null
    override suspend fun loadShortcut(shortcut: AppShortcut, sizePx: Int): Bitmap? = null
}

/** Shortcuts as the default home app would see them; [available] false is "NOOR is not the default". */
class FakeShortcutsRepository(
    var shortcuts: List<AppShortcut> = emptyList(),
    var available: Boolean = true,
) : ShortcutsRepository {
    val launched = mutableListOf<AppShortcut>()
    var launchSucceeds = true

    override fun isAvailable(): Boolean = available

    override suspend fun shortcutsFor(app: AppKey): List<AppShortcut> =
        if (!available) emptyList()
        else shortcuts.filter { it.packageName == app.packageName && it.userSerial == app.userSerial && (it.activity ?: app.className) == app.className }
            .take(ShortcutsRepository.MAX_PER_APP)

    override suspend fun all(): List<AppShortcut> = if (available) shortcuts else emptyList()

    override fun launch(shortcut: AppShortcut, sourceBounds: Rect?, options: Bundle?): Boolean {
        launched += shortcut
        return launchSucceeds
    }

    override suspend fun iconDrawable(shortcut: AppShortcut, densityDpi: Int): Drawable? = null
}

fun testShortcut(app: LauncherApp, id: String, label: String, longLabel: String? = null) =
    AppShortcut(app.packageName, id, app.key.userSerial, app.key.className, label, longLabel)

class FakeHiddenAppsRepository : HiddenAppsRepository {
    private val state = MutableStateFlow<Set<AppKey>>(emptySet())
    override val hidden: Flow<Set<AppKey>> = state
    override suspend fun hide(key: AppKey) { state.value = state.value + key }
    override suspend fun unhide(key: AppKey) { state.value = state.value - key }
}

class FakeAppCategoryOverrides : AppCategoryOverrides {
    private val state = MutableStateFlow<Map<String, AppCategory>>(emptyMap())
    val current: Map<String, AppCategory> get() = state.value
    override val overrides: Flow<Map<String, AppCategory>> = state
    override suspend fun set(packageName: String, category: AppCategory?) {
        state.value = if (category == null) state.value - packageName else state.value + (packageName to category)
    }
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

    /** Whether this layout's first run has been done, as the database records it. */
    var firstRunDone = false

    override suspend fun seedFirstRunDock(defaults: suspend () -> List<AppKey>) {
        if (firstRunDone) return
        seedDockIfEmpty(defaults())
        firstRunDone = true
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
    override suspend fun removeItems(itemIds: Collection<Long>) { state.value = state.value.filterNot { it.id in itemIds } }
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

    /** Last arrangement saved through [arrange], for assertions. */
    var lastArrangement: Pair<List<List<Long>>, List<Long>>? = null
        private set

    override suspend fun arrange(pages: List<List<Long>>, dock: List<Long>, pageCapacity: Int) {
        lastArrangement = pages to dock
        val byId = state.value.associateBy { it.id }
        val placed = mutableSetOf<Long>()
        val dockItems = dock.filter { byId[it] is HomeItem.App && placed.add(it) }
            .take(HomeLayoutRepository.DOCK_CAPACITY)
            .mapIndexed { i, id -> (byId.getValue(id) as HomeItem.App).copy(container = ItemContainer.Dock, position = i) }
        val pageItems = pages.map { ids -> ids.filter { it in byId && placed.add(it) } }
            .filter { it.isNotEmpty() }
            .flatMapIndexed { page, ids -> ids.mapIndexed { pos, id -> byId.getValue(id).moved(ItemContainer.Page(page), pos) } }
        state.value = dockItems + pageItems + state.value.filter { it.id !in placed }
    }

    override suspend fun mergeIntoFolder(draggedId: Long, targetId: Long, title: String): Long? {
        val dragged = state.value.firstOrNull { it.id == draggedId } as? HomeItem.App ?: return null
        val target = state.value.firstOrNull { it.id == targetId } ?: return null
        if (dragged.id == target.id || target.container !is ItemContainer.Page) return null
        return when (target) {
            is HomeItem.App -> {
                if (target.appKey == dragged.appKey) return null
                val id = nextId++
                state.value = state.value.filterNot { it.id == dragged.id || it.id == target.id } +
                    HomeItem.Folder(id, target.container, target.position, title, listOf(target.appKey, dragged.appKey))
                id
            }
            is HomeItem.Folder -> {
                state.value = state.value.filterNot { it.id == dragged.id }.map {
                    if (it.id == target.id) target.copy(apps = (target.apps + dragged.appKey).distinct()) else it
                }
                target.id
            }
        }
    }

    override suspend fun moveOutOfFolder(folderId: Long, app: AppKey, pageCapacity: Int) {
        val folder = state.value.firstOrNull { it.id == folderId } as? HomeItem.Folder ?: return
        if (app !in folder.apps) return
        val remaining = folder.apps - app
        val moved = HomeItem.App(nextId++, folder.container, folder.position + 1, app)
        val others = state.value.filterNot { it.id == folderId }.map {
            if (it.container == folder.container && it.position > folder.position) it.moved(it.container, it.position + 1) else it
        }
        val replacement = when (remaining.size) {
            0 -> emptyList()
            1 -> listOf(HomeItem.App(nextId++, folder.container, folder.position, remaining.single()))
            else -> listOf(folder.copy(apps = remaining))
        }
        state.value = others + replacement + moved
    }

    private fun HomeItem.moved(container: ItemContainer, position: Int): HomeItem = when (this) {
        is HomeItem.App -> copy(container = container, position = position)
        is HomeItem.Folder -> copy(container = container, position = position)
    }
}

class FakeDefaultHomeManager(var isDefault: Boolean = false) : com.noor.launcher.core.data.system.DefaultHomeManager {
    override fun isDefaultHome(): Boolean = isDefault
    override fun requestRoleIntent(): android.content.Intent? = null
    override fun homeSettingsIntent(): android.content.Intent = android.content.Intent("android.settings.HOME_SETTINGS")
}

class FakeDefaultAppsResolver(
    private val packages: List<String> = emptyList(),
    private val controlCenter: List<String> = emptyList(),
    private val navigation: String? = null,
    private val music: String? = null,
    private val voiceAssistant: Boolean = false,
) : com.noor.launcher.core.data.system.DefaultAppsResolver {
    override fun dockPackages(): List<String> = packages
    override fun controlCenterPackages(): List<String> = controlCenter
    override fun navigationPackage(): String? = navigation
    override fun musicPackage(): String? = music
    override fun hasVoiceAssistant(): Boolean = voiceAssistant
}

class FakeAppActions(var launchSucceeds: Boolean = true) : com.noor.launcher.core.data.system.AppActions {
    val launched = mutableListOf<AppKey>()
    val infoOpened = mutableListOf<AppKey>()
    override fun launch(key: AppKey, sourceBounds: android.graphics.Rect?, options: android.os.Bundle?): Boolean {
        if (launchSucceeds) launched += key
        return launchSucceeds
    }
    /** What [open] was asked to open, in order. */
    val opened = mutableListOf<android.content.Intent>()
    override fun open(intent: android.content.Intent, options: android.os.Bundle?): Boolean {
        if (launchSucceeds) opened += intent
        return launchSucceeds
    }
    override fun openAppInfo(key: AppKey, sourceBounds: android.graphics.Rect?): Boolean { infoOpened += key; return true }
    override fun canUninstall(app: LauncherApp): Boolean = !app.isSystemApp
    override fun uninstallIntent(key: AppKey): android.content.Intent? = null
}

class FakeGestureService(on: Boolean = false) : com.noor.launcher.core.data.system.GestureService {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(on)
    override val isOn: kotlinx.coroutines.flow.StateFlow<Boolean> = state
    val performed = mutableListOf<com.noor.launcher.core.data.system.SystemAction>()
    var on: Boolean
        get() = state.value
        set(value) { state.value = value }

    override fun perform(action: com.noor.launcher.core.data.system.SystemAction): Boolean {
        if (!state.value) return false
        performed += action
        return true
    }

    override fun turnOff(): Boolean {
        val was = state.value
        state.value = false
        return was
    }

    override fun settingsIntent(): android.content.Intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)

    override fun appInfoIntent(): android.content.Intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
}
