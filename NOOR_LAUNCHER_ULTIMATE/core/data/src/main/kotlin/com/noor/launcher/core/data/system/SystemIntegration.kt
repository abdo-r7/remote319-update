package com.noor.launcher.core.data.system

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LockTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Default-launcher status, through the official RoleManager API (Android 10+). */
interface DefaultHomeManager {
    fun isDefaultHome(): Boolean

    /** The system "default home app" dialog, or `null` if the role is unavailable or already held. */
    fun requestRoleIntent(): Intent?

    /** Fallback when the dialog was dismissed with "don't ask again". */
    fun homeSettingsIntent(): Intent
}

@Singleton
class RoleDefaultHomeManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DefaultHomeManager {
    private val roleManager: RoleManager? = context.getSystemService(RoleManager::class.java)

    override fun isDefaultHome(): Boolean =
        roleManager?.let { it.isRoleAvailable(RoleManager.ROLE_HOME) && it.isRoleHeld(RoleManager.ROLE_HOME) } ?: false

    override fun requestRoleIntent(): Intent? = roleManager
        ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) && !it.isRoleHeld(RoleManager.ROLE_HOME) }
        ?.createRequestRoleIntent(RoleManager.ROLE_HOME)

    override fun homeSettingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** The user's current default apps, used once to fill the first-run dock. */
interface DefaultAppsResolver {
    /** Dock order from the NOOR design: phone, messages, (App Library), browser, camera. */
    fun dockPackages(): List<String>

    /** The Control Center's apps until the user picks their own: camera, calculator, clock, calendar. */
    fun controlCenterPackages(): List<String>

    /** Driving mode's map until the user picks one: the app Android opens a place in. */
    fun navigationPackage(): String? = null

    /** Driving mode's music until the user picks one: Android's music app. */
    fun musicPackage(): String? = null

    /** Whether the phone has a voice assistant (the one its side key or "Hey…" opens). */
    fun hasVoiceAssistant(): Boolean = false
}

@Singleton
class PackageManagerDefaultAppsResolver @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DefaultAppsResolver {

    private fun dialerPackage(): String? =
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
            ?: resolve(Intent(Intent.ACTION_DIAL))

    private fun smsPackage(): String? =
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
            ?: resolve(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))

    private fun browserPackage(): String? =
        resolve(Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE))

    private fun cameraPackage(): String? =
        resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ?: resolve(Intent(MediaStore.ACTION_IMAGE_CAPTURE))

    override fun dockPackages(): List<String> =
        listOfNotNull(dialerPackage(), smsPackage(), browserPackage(), cameraPackage()).distinct()

    override fun controlCenterPackages(): List<String> = listOfNotNull(
        cameraPackage(),
        resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)),
        resolve(Intent(AlarmClock.ACTION_SHOW_ALARMS)),
        resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)),
    ).distinct()

    override fun navigationPackage(): String? = resolve(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))

    override fun musicPackage(): String? =
        resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))

    override fun hasVoiceAssistant(): Boolean = resolve(Intent(Intent.ACTION_VOICE_COMMAND)) != null

    private fun resolve(intent: Intent): String? {
        val pm = context.packageManager
        val defaultPkg = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        // "android" is the chooser (no default chosen): fall back to the first handler.
        if (defaultPkg != null && defaultPkg != "android") return defaultPkg
        return pm.queryIntentActivities(intent, 0).firstOrNull()?.activityInfo?.packageName
    }
}

/** Launching apps and opening their system pages. */
interface AppActions {
    /** Starts the app's main activity; [options] carries the launch animation. */
    fun launch(key: AppKey, sourceBounds: Rect? = null, options: Bundle? = null): Boolean

    /**
     * Opens [intent] in the app that handles it (a contact in the dialer, a file in its viewer, the
     * clock's alarms), behind NOOR's lock when that app is locked, as [launch] does. False if
     * nothing could open it.
     */
    fun open(intent: Intent, options: Bundle? = null): Boolean
    fun openAppInfo(key: AppKey, sourceBounds: Rect? = null): Boolean
    fun canUninstall(app: LauncherApp): Boolean

    /** System uninstall confirmation (needs REQUEST_DELETE_PACKAGES, a normal permission). */
    fun uninstallIntent(key: AppKey): Intent?
}

@Singleton
class LauncherAppActions @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apps: AppsRepository,
    private val usage: UsageRepository,
    private val settings: SettingsRepository,
    private val lock: AppLock,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AppActions {
    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)

    private fun askFirst(intent: Intent): Boolean =
        runCatching { context.startActivity(intent, NoorScreens.unlockAnimation(context)) }.isSuccess

    override fun launch(key: AppKey, sourceBounds: Rect?, options: Bundle?): Boolean {
        // A locked app opens behind NOOR's lock screen, which opens it again once unlocked.
        if (lock.isLocked(LockTarget.App(key.packageName))) {
            return askFirst(NoorScreens.unlockApp(context, key, sourceBounds))
        }
        val user = apps.userHandle(key.userSerial) ?: return false
        val component = ComponentName(key.packageName, key.className)
        return try {
            launcherApps?.startMainActivity(component, user, sourceBounds, options) ?: return false
            scope.launch {
                if (settings.settings.first().privacy.recordUsageForSuggestions) usage.recordLaunch(key)
            }
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    override fun open(intent: Intent, options: Bundle?): Boolean {
        val target = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val handler = handlerOf(target)
        if (handler != null && lock.isLocked(LockTarget.App(handler))) {
            return askFirst(NoorScreens.unlockIntent(context, target, handler))
        }
        return try {
            context.startActivity(target, options)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    /**
     * The one app [intent] will open in, or null when Android will ask which (no app is the
     * default) or none can. When Android asks, the app the owner picks there opens as Android
     * opens it, which docs/FEATURES.md section 9 says.
     */
    private fun handlerOf(intent: Intent): String? {
        intent.component?.let { return it.packageName }
        intent.`package`?.let { return it }
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION") context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()?.activityInfo ?: return null
        val chooser = info.packageName == "android" || info.packageName == INTENT_RESOLVER || info.name.contains("Resolver")
        return info.packageName.takeUnless { chooser }
    }

    override fun openAppInfo(key: AppKey, sourceBounds: Rect?): Boolean {
        val user = apps.userHandle(key.userSerial) ?: return false
        return runCatching {
            launcherApps?.startAppDetailsActivity(ComponentName(key.packageName, key.className), user, sourceBounds, null)
        }.isSuccess
    }

    override fun canUninstall(app: LauncherApp): Boolean = !app.isSystemApp

    override fun uninstallIntent(key: AppKey): Intent? {
        val user = apps.userHandle(key.userSerial) ?: return null
        return Intent(Intent.ACTION_DELETE, Uri.fromParts("package", key.packageName, null))
            .putExtra(Intent.EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
        /** Android 14+'s "open with" chooser, in a module of its own. */
        const val INTENT_RESOLVER = "com.android.intentresolver"
    }
}
