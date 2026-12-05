package com.noor.launcher.core.data.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LockTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Apps' icon shortcuts ("New chat", "Scan a code"). Android shows them only to the default home
 * app, so everything here is empty while NOOR is not the default.
 */
interface ShortcutsRepository {
    fun isAvailable(): Boolean

    /** The shortcuts on [app]'s icon: the ones in its manifest first, then the app's own order. */
    suspend fun shortcutsFor(app: AppKey): List<AppShortcut>

    /** Every app's shortcuts, for search. Kept in memory until an app changes its shortcuts. */
    suspend fun all(): List<AppShortcut>

    fun launch(shortcut: AppShortcut, sourceBounds: Rect? = null, options: Bundle? = null): Boolean

    /** The shortcut's icon as the app drew it. Reads the other app's resources: off the main thread. */
    suspend fun iconDrawable(shortcut: AppShortcut, densityDpi: Int): Drawable?

    companion object {
        /** As on most launchers: a menu with more is hard to scan. */
        const val MAX_PER_APP = 4
    }
}

@Singleton
class LauncherShortcutsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apps: AppsRepository,
    private val lock: AppLock,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ShortcutsRepository {

    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager? = context.getSystemService(UserManager::class.java)
    private val mutex = Mutex()

    @Volatile private var cached: List<AppShortcut>? = null
    @Volatile private var cachedAt = 0L

    /** The platform objects behind the models: icons and launching need them. */
    private val infos = ConcurrentHashMap<String, ShortcutInfo>()

    private val callback = object : LauncherApps.Callback() {
        override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) = invalidate()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = invalidate()
        override fun onPackageAdded(packageName: String, user: UserHandle) = invalidate()
        override fun onPackageChanged(packageName: String, user: UserHandle) = invalidate()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = invalidate()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = invalidate()
    }

    init {
        launcherApps?.registerCallback(callback, Handler(Looper.getMainLooper()))
    }

    private fun invalidate() {
        cached = null
    }

    override fun isAvailable(): Boolean = try {
        launcherApps?.hasShortcutHostPermission() == true
    } catch (e: IllegalStateException) {
        false // the profile is locked
    } catch (e: SecurityException) {
        false
    }

    override suspend fun shortcutsFor(app: AppKey): List<AppShortcut> = withContext(io) {
        if (!isAvailable()) return@withContext emptyList()
        val user = apps.userHandle(app.userSerial) ?: return@withContext emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setQueryFlags(FLAGS)
            .setPackage(app.packageName)
            .setActivity(ComponentName(app.packageName, app.className))
        fetch(query, user, app.userSerial).take(ShortcutsRepository.MAX_PER_APP)
    }

    override suspend fun all(): List<AppShortcut> = withContext(io) {
        if (!isAvailable()) return@withContext emptyList()
        fresh()?.let { return@withContext it }
        mutex.withLock {
            fresh()?.let { return@withLock it }
            val users = runCatching { launcherApps?.profiles }.getOrNull().orEmpty()
            val result = users.flatMap { user ->
                val serial = userManager?.getSerialNumberForUser(user) ?: return@flatMap emptyList()
                fetch(LauncherApps.ShortcutQuery().setQueryFlags(FLAGS), user, serial)
            }
            cached = result
            cachedAt = SystemClock.elapsedRealtime()
            result
        }
    }

    // Changes are announced only to the default home app: if NOOR stopped being the default for a
    // while, it may have missed some. The age limit bounds how long a missed change can show.
    private fun fresh(): List<AppShortcut>? = cached?.takeIf { SystemClock.elapsedRealtime() - cachedAt < MAX_AGE_MS }

    private fun fetch(query: LauncherApps.ShortcutQuery, user: UserHandle, serial: Long): List<AppShortcut> {
        val found = try {
            launcherApps?.getShortcuts(query, user).orEmpty()
        } catch (e: IllegalStateException) {
            emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
        return found
            .filter { it.isEnabled }
            .sortedWith(compareByDescending<ShortcutInfo> { it.isDeclaredInManifest }.thenBy { it.rank })
            .map { info ->
                val shortcut = AppShortcut(
                    packageName = info.`package`,
                    id = info.id,
                    userSerial = serial,
                    activity = info.activity?.className,
                    shortLabel = info.shortLabel?.toString()?.trim().orEmpty().ifEmpty { info.id },
                    longLabel = info.longLabel?.toString()?.trim()?.ifEmpty { null },
                )
                infos[shortcut.key] = info
                shortcut
            }
    }

    override fun launch(shortcut: AppShortcut, sourceBounds: Rect?, options: Bundle?): Boolean {
        // A shortcut of a locked app is the app: NOOR's lock screen opens it once unlocked.
        if (lock.isLocked(LockTarget.App(shortcut.packageName))) {
            val intent = NoorScreens.unlockShortcut(context, shortcut, sourceBounds)
            return runCatching { context.startActivity(intent, NoorScreens.unlockAnimation(context)) }.isSuccess
        }
        val user = apps.userHandle(shortcut.userSerial) ?: return false
        return try {
            val la = launcherApps ?: return false
            la.startShortcut(shortcut.packageName, shortcut.id, sourceBounds, options, user)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: IllegalStateException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    override suspend fun iconDrawable(shortcut: AppShortcut, densityDpi: Int): Drawable? = withContext(io) {
        val info = infos[shortcut.key] ?: run {
            val user = apps.userHandle(shortcut.userSerial) ?: return@withContext null
            val query = LauncherApps.ShortcutQuery().setQueryFlags(FLAGS).setPackage(shortcut.packageName).setShortcutIds(listOf(shortcut.id))
            fetch(query, user, shortcut.userSerial)
            infos[shortcut.key]
        } ?: return@withContext null
        try {
            launcherApps?.getShortcutIconDrawable(info, densityDpi)
        } catch (e: IllegalStateException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    private companion object {
        const val FLAGS = LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
        const val MAX_AGE_MS = 10 * 60 * 1000L
    }
}
