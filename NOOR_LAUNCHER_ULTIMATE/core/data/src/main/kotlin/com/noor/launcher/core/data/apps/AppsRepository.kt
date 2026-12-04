package com.noor.launcher.core.data.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.database.dao.AppOverrideDao
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Source of truth for launchable apps across all profiles NOOR is allowed to see. */
interface AppsRepository {
    val catalog: StateFlow<AppCatalog>

    /** Package names whose activities changed (added, removed, updated, (un)suspended). */
    val packageChanges: SharedFlow<String>

    fun userHandle(serial: Long): UserHandle?
    fun activityInfo(key: AppKey): LauncherActivityInfo?
    fun reload()
}

@Singleton
class LauncherAppsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    overrideDao: AppOverrideDao,
) : AppsRepository {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val mutex = Mutex()

    /** Raw entries keyed by AppKey; [LauncherActivityInfo] is kept for icons and launching. */
    private val entries = ConcurrentHashMap<AppKey, Pair<LauncherApp, LauncherActivityInfo>>()
    private val raw = MutableStateFlow(AppCatalog.Loading)
    private val changes = MutableSharedFlow<String>(extraBufferCapacity = 64)

    override val packageChanges: SharedFlow<String> = changes.asSharedFlow()

    override val catalog: StateFlow<AppCatalog> = combine(raw, overrideDao.observeAll()) { catalog, overrides ->
        if (overrides.isEmpty()) return@combine catalog
        val byPackage = overrides.associate { it.packageName to it.category }
        catalog.copy(
            apps = catalog.apps.map { app ->
                val override = byPackage[app.packageName]?.let { name -> AppCategory.entries.firstOrNull { it.name == name } }
                if (override != null) app.copy(category = override) else app
            },
        )
    }.stateIn(scope, SharingStarted.Eagerly, AppCatalog.Loading)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(packageName, user)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach { refresh(it, user) }
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach { refresh(it, user) }
        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) =
            packageNames.forEach { refresh(it, user) }
        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) =
            packageNames.forEach { refresh(it, user) }
    }

    init {
        launcherApps?.registerCallback(callback, Handler(Looper.getMainLooper()))
        // Profiles appearing/disappearing (work profile paused, private space locked) and
        // locale changes (labels) require a full reload.
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
        }
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) = reload()
            },
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        reload()
    }

    override fun reload() {
        scope.launch(io) {
            mutex.withLock {
                val la = launcherApps ?: return@withLock publish()
                entries.clear()
                for (user in visibleProfiles()) {
                    runCatching { la.getActivityList(null, user) }.getOrDefault(emptyList())
                        .forEach { info -> toEntry(info, user)?.let { entries[it.first.key] = it } }
                }
                publish()
            }
        }
    }

    private fun refresh(packageName: String, user: UserHandle) {
        scope.launch(io) {
            mutex.withLock {
                val serial = userManager?.getSerialNumberForUser(user) ?: return@withLock
                entries.keys.removeAll { it.packageName == packageName && it.userSerial == serial }
                runCatching { launcherApps?.getActivityList(packageName, user) }.getOrNull().orEmpty()
                    .forEach { info -> toEntry(info, user)?.let { entries[it.first.key] = it } }
                publish()
            }
            changes.tryEmit(packageName)
        }
    }

    private fun visibleProfiles(): List<UserHandle> =
        runCatching { launcherApps?.profiles }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(Process.myUserHandle())

    private fun toEntry(info: LauncherActivityInfo, user: UserHandle): Pair<LauncherApp, LauncherActivityInfo>? {
        val component = info.componentName
        // Never list NOOR's own home activity in its App Library.
        if (component.packageName == context.packageName) return null
        val serial = userManager?.getSerialNumberForUser(user) ?: return null
        val appInfo: ApplicationInfo = info.applicationInfo
        val label = info.label?.toString()?.trim().orEmpty().ifEmpty { component.packageName }
        val isSystem = appInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val packageInfo = runCatching { context.packageManager.getPackageInfo(component.packageName, 0) }.getOrNull()
        val app = LauncherApp(
            key = AppKey(component.packageName, component.className, serial),
            label = label,
            searchKey = ArabicText.normalize(label),
            category = AppCategorizer.categorize(component.packageName, appInfo.category, label, isSystem),
            isWorkProfile = user != Process.myUserHandle(),
            isSystemApp = isSystem,
            firstInstallTime = packageInfo?.firstInstallTime ?: 0L,
            lastUpdateTime = packageInfo?.lastUpdateTime ?: 0L,
            isSuspended = appInfo.flags and ApplicationInfo.FLAG_SUSPENDED != 0,
        )
        return app to info
    }

    private fun publish() {
        val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
        val sorted = entries.values.map { it.first }
            .map { collator.getCollationKey(it.label) to it }
            .sortedWith { a, b -> a.first.compareTo(b.first).takeIf { c -> c != 0 } ?: a.second.key.flatten().compareTo(b.second.key.flatten()) }
            .map { it.second }
        raw.value = AppCatalog(sorted, isLoaded = true)
    }

    override fun userHandle(serial: Long): UserHandle? = userManager?.getUserForSerialNumber(serial)

    override fun activityInfo(key: AppKey): LauncherActivityInfo? = entries[key]?.second
}
