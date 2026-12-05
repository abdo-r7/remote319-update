package com.noor.launcher.core.data.security

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.noor.launcher.core.data.controls.ControlPage
import com.noor.launcher.core.data.controls.ControlPages
import com.noor.launcher.core.data.controls.DeviceControls
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.system.DefaultHomeManager
import com.noor.launcher.core.data.system.GestureService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What NOOR may use, each asked for only when a feature that needs it is turned on. */
enum class NoorPermission {
    /** Prayer times for where the owner is (coarse: a city, never a street). */
    LOCATION,

    /** Contacts in search. */
    CONTACTS,

    /** Prayer alerts, alarms and NOOR AI's replies. */
    NOTIFICATIONS,

    /** Speaking to NOOR AI, only while the mic button is held on. */
    MICROPHONE,

    /** Alarms and prayer alerts on the minute. */
    EXACT_ALARMS,

    /** An alarm's screen over the lock screen. */
    FULL_SCREEN,

    /** What plays, in the Control Center. */
    NOTIFICATION_ACCESS,

    /** Brightness and rotation from the Control Center. */
    SYSTEM_SETTINGS,

    /** The optional gesture service: Recents, notifications, lock screen. */
    ACCESSIBILITY,

    /** NOOR as the home app: apps' icon shortcuts, and the home screen Android returns to. */
    DEFAULT_HOME,
}

data class PermissionStatus(val permission: NoorPermission, val allowed: Boolean)

/** Reads what NOOR is allowed now and opens Android's page for each; a test puts a fake in. */
interface NoorPermissions {
    fun read(): List<PermissionStatus>

    /** Android's pages for [permission], best first: a phone without one opens the next. */
    fun pages(permission: NoorPermission): List<Intent>
}

@Singleton
class AndroidNoorPermissions @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val controls: DeviceControls,
    private val media: MediaControls,
    private val gestures: GestureService,
    private val home: DefaultHomeManager,
) : NoorPermissions {

    override fun read(): List<PermissionStatus> = NoorPermission.entries.map { PermissionStatus(it, allowed(it)) }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun allowed(permission: NoorPermission): Boolean = when (permission) {
        NoorPermission.LOCATION -> granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        NoorPermission.CONTACTS -> granted(Manifest.permission.READ_CONTACTS)
        NoorPermission.NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS))
        NoorPermission.MICROPHONE -> granted(Manifest.permission.RECORD_AUDIO)
        NoorPermission.EXACT_ALARMS -> Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        NoorPermission.FULL_SCREEN -> Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
        NoorPermission.NOTIFICATION_ACCESS -> media.hasAccess()
        NoorPermission.SYSTEM_SETTINGS -> controls.canWriteSettings()
        NoorPermission.ACCESSIBILITY -> gestures.isOn.value
        NoorPermission.DEFAULT_HOME -> home.isDefaultHome()
    }

    override fun pages(permission: NoorPermission): List<Intent> {
        val pkg = context.packageName
        val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
        val pages = when (permission) {
            NoorPermission.LOCATION, NoorPermission.CONTACTS, NoorPermission.MICROPHONE -> listOf(appInfo)
            NoorPermission.NOTIFICATIONS -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg), appInfo)
            NoorPermission.EXACT_ALARMS ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", pkg, null)), appInfo)
                } else {
                    listOf(appInfo)
                }
            NoorPermission.FULL_SCREEN ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", pkg, null)), appInfo)
                } else {
                    listOf(appInfo)
                }
            NoorPermission.NOTIFICATION_ACCESS -> media.accessPages() + appInfo
            NoorPermission.SYSTEM_SETTINGS -> ControlPages.intents(ControlPage.WRITE_SETTINGS, pkg)
            NoorPermission.ACCESSIBILITY -> listOf(gestures.settingsIntent(), gestures.appInfoIntent())
            NoorPermission.DEFAULT_HOME -> listOf(home.homeSettingsIntent())
        }
        return pages.map { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }
}
