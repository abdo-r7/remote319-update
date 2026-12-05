package com.noor.launcher.feature.privacy

import android.content.Intent
import android.graphics.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.security.Biometrics
import com.noor.launcher.core.data.security.DeviceAuth
import com.noor.launcher.core.data.security.DeviceAuthState
import com.noor.launcher.core.data.security.NoorPermission
import com.noor.launcher.core.data.security.NoorPermissions
import com.noor.launcher.core.data.security.PermissionStatus
import com.noor.launcher.core.data.security.PinHasher
import com.noor.launcher.core.data.security.canCheck
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.model.RelockAfter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What NOOR AI keeps on the phone, behind an interface so the privacy center can be tested alone. */
interface AiData {
    val conversations: Flow<Int>
    val hasKey: Flow<Boolean>
    suspend fun refresh()
    suspend fun deleteConversations()
    suspend fun removeKey()
}

@Singleton
class NoorAiData @Inject constructor(
    private val store: ConversationStore,
    private val key: ApiKeyStore,
) : AiData {
    override val conversations: Flow<Int> = store.conversations.map { it.size }
    override val hasKey: Flow<Boolean> = key.status.map { it is KeyStatus.Stored || it is KeyStatus.Unreadable }
    override suspend fun refresh() = key.refresh()
    override suspend fun deleteConversations() = store.deleteAll()
    override suspend fun removeKey() = key.clear()
}

@Module
@InstallIn(SingletonComponent::class)
interface PrivacyBindings {
    @Binds fun aiData(impl: NoorAiData): AiData
}

/** One-off notes for the privacy center to show. */
enum class PrivacyEvent { CLEARED, PIN_SAVED, PIN_REMOVED, NEEDS_SCREEN_LOCK }

data class PrivacyUiState(
    val loaded: Boolean = false,
    val privacy: PrivacySettings = PrivacySettings(),
    val lock: LockSettings = LockSettings(),
    val device: DeviceAuthState = DeviceAuthState(screenLock = false, biometrics = Biometrics.NONE),
    val permissions: List<PermissionStatus> = emptyList(),
    val hiddenApps: List<LauncherApp> = emptyList(),
    /** One row per app (package) that can be locked: locked ones first. */
    val lockableApps: List<LauncherApp> = emptyList(),
    val searches: Int = 0,
    val conversations: Int = 0,
    val aiKey: Boolean = false,
) {
    /** The lock can check someone: a screen lock for the phone's way, a PIN for NOOR's. */
    val canCheck: Boolean get() = lock.canCheck(device)
    val lockedCount: Int get() = lockableApps.count { it.packageName in lock.lockedApps }
}

/**
 * NOOR's privacy center: what it may use and keeps, the lock and the hidden apps. Everything
 * shown is read from the phone; every switch changes what NOOR really does.
 */
@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val lock: AppLock,
    private val device: DeviceAuth,
    private val permissions: NoorPermissions,
    private val apps: AppsRepository,
    private val hidden: HiddenAppsRepository,
    private val usage: UsageRepository,
    private val searchHistory: SearchHistoryRepository,
    private val ai: AiData,
    private val actions: AppActions,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val phone = MutableStateFlow(Snapshot(device.state(), permissions.read()))
    private val events = Channel<PrivacyEvent>(Channel.BUFFERED)
    val privacyEvents: Flow<PrivacyEvent> = events.receiveAsFlow()

    private data class Snapshot(val device: DeviceAuthState, val permissions: List<PermissionStatus>)

    private val appLists: Flow<Pair<List<LauncherApp>, List<LauncherApp>>> =
        combine(apps.catalog, hidden.hidden) { catalog, hiddenKeys ->
            val hiddenApps = catalog.apps.filter { it.key in hiddenKeys }
            // NOOR itself can't be locked from NOOR: its settings have their own switch.
            val lockable = catalog.apps.filter { it.key !in hiddenKeys && !isNoor(it.packageName) }.distinctBy { it.packageName }
            hiddenApps to lockable
        }.flowOn(io)

    private val counts: Flow<Triple<Int, Int, Boolean>> =
        combine(searchHistory.recent(COUNT_LIMIT), ai.conversations, ai.hasKey) { searches, conversations, key ->
            Triple(searches.size, conversations, key)
        }

    val uiState: StateFlow<PrivacyUiState> = combine(
        settings.settings, lock.settings, phone, appLists, counts,
    ) { noor, lockSettings, snapshot, (hiddenApps, lockable), (searches, conversations, key) ->
        val current = lockSettings ?: LockSettings()
        PrivacyUiState(
            loaded = lockSettings != null,
            privacy = noor.privacy,
            lock = current,
            device = snapshot.device,
            permissions = snapshot.permissions,
            hiddenApps = hiddenApps,
            lockableApps = lockable.sortedBy { if (it.packageName in current.lockedApps) 0 else 1 },
            searches = searches,
            conversations = conversations,
            aiKey = key,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PrivacyUiState())

    init {
        viewModelScope.launch { ai.refresh() }
    }

    /** Reads the phone again: the owner may have changed a permission or the screen lock. */
    fun refresh() {
        phone.value = Snapshot(device.state(), permissions.read())
    }

    fun pages(permission: NoorPermission): List<Intent> = permissions.pages(permission)

    fun setUsage(on: Boolean) = edit { it.copy(recordUsageForSuggestions = on) }
    fun setSearchHistory(on: Boolean) = edit { it.copy(keepSearchHistory = on) }

    private fun edit(block: (PrivacySettings) -> PrivacySettings) {
        viewModelScope.launch { settings.update { it.copy(privacy = block(it.privacy)) } }
    }

    fun clearUsage() = clear { usage.clear() }
    fun clearSearchHistory() = clear { searchHistory.clear() }
    fun deleteConversations() = clear { ai.deleteConversations() }
    fun removeKey() = clear { ai.removeKey() }

    private fun clear(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            events.send(PrivacyEvent.CLEARED)
        }
    }

    fun unhide(app: LauncherApp) {
        viewModelScope.launch { hidden.unhide(app.key) }
    }

    /** Opens a hidden app from its page: the one place in NOOR it still opens from. */
    fun open(app: LauncherApp, bounds: Rect?) {
        actions.launch(app.key, bounds)
    }

    /** Locks or unlocks [app]. Nothing is locked while the lock has nothing to check with. */
    fun setLocked(app: LauncherApp, locked: Boolean) {
        if (locked && !uiState.value.canCheck) return
        updateLock { s -> s.copy(lockedApps = if (locked) s.lockedApps + app.packageName else s.lockedApps - app.packageName) }
    }

    /**
     * The phone's way needs a screen lock. NOOR's way needs a PIN: the page sends the owner to
     * create one first, and the method changes when it is saved.
     */
    fun setMethod(method: LockMethod) {
        val state = uiState.value
        when (method) {
            LockMethod.PHONE -> if (!state.device.screenLock) {
                viewModelScope.launch { events.send(PrivacyEvent.NEEDS_SCREEN_LOCK) }
                return
            }
            LockMethod.NOOR_PIN -> if (!state.lock.hasPin) return
        }
        updateLock { it.copy(method = method) }
    }

    fun setFingerprintWithPin(on: Boolean) = updateLock { it.copy(fingerprintWithPin = on) }
    fun setRelock(relock: RelockAfter) = updateLock { it.copy(relock = relock) }
    fun setLockHidden(on: Boolean) = updateLock { it.copy(lockHiddenApps = on) }

    /** NOOR's settings ask first; turning it on needs a way to check. */
    fun setLockSettings(on: Boolean) {
        if (on && !uiState.value.canCheck) return
        updateLock { it.copy(lockSettings = on) }
    }

    /**
     * Changes the lock from one of its open pages. The owner is here, so NOOR's pages stay open:
     * locking the first app must not lock the page under their finger.
     */
    private fun updateLock(transform: (LockSettings) -> LockSettings) {
        viewModelScope.launch {
            lock.update(transform)
            lock.unlocked(LockTarget.LockPage)
        }
    }

    /**
     * Saves [pin] as the NOOR PIN and makes it the way to unlock. Whoever just set it is the owner
     * for now: NOOR's own pages stay open.
     */
    fun savePin(pin: String): Boolean {
        if (!PinHasher.isValid(pin) || isWeak(pin)) return false
        viewModelScope.launch {
            lock.setPin(pin)
            lock.update { it.copy(method = LockMethod.NOOR_PIN) }
            lock.unlocked(LockTarget.LockPage)
            events.send(PrivacyEvent.PIN_SAVED)
        }
        return true
    }

    fun removePin() {
        viewModelScope.launch {
            lock.removePin()
            events.send(PrivacyEvent.PIN_REMOVED)
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val COUNT_LIMIT = 500
        private const val NOOR_PACKAGE = "com.noor.launcher"

        /** NOOR, or its debug build next to it. */
        private fun isNoor(packageName: String): Boolean =
            packageName == NOOR_PACKAGE || packageName.startsWith("$NOOR_PACKAGE.")

        /** One digit throughout, or a straight run up or down: the first PINs anyone tries. */
        fun isWeak(pin: String): Boolean {
            if (pin.length < 2) return true
            val steps = pin.zipWithNext { a, b -> b - a }.toSet()
            return steps == setOf(0) || steps == setOf(1) || steps == setOf(-1)
        }
    }
}
