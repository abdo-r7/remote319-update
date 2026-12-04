package com.noor.launcher.core.data.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What NOOR's optional gesture service can do when a gesture asks for it. */
enum class SystemAction { NOTIFICATIONS, QUICK_SETTINGS, LOCK_SCREEN }

/**
 * NOOR's optional gesture service.
 *
 * Android offers a launcher no public way to pull down the notification shade, open Quick
 * Settings or lock the screen. An accessibility service can, through `performGlobalAction`, and
 * that is all NOOR's does: it asks for no accessibility events, cannot read what is on the screen
 * (`canRetrieveWindowContent` is false) and sends nothing anywhere. It runs only after the user
 * turns it on in Android's accessibility settings, and can be turned off there or from NOOR.
 */
interface GestureService {
    /** True while the user has the service on and Android has connected it. */
    val isOn: StateFlow<Boolean>

    /** Carries [action] out; false when the service is off (or Android refused). */
    fun perform(action: SystemAction): Boolean

    /** Turns the service off from inside NOOR. False when it is already off. */
    fun turnOff(): Boolean

    /** Android's accessibility settings, where the user turns the service on. */
    fun settingsIntent(): Intent

    /**
     * NOOR's App info page. Android 13 and later keep accessibility services of apps installed
     * from an APK file switched off until the user allows "restricted settings" there.
     */
    fun appInfoIntent(): Intent
}

/**
 * The [GestureService] behind NOOR's accessibility service. The service itself lives in the app
 * module (it needs the manifest entry); it [attach]es here when Android connects it.
 */
@Singleton
class AccessibilityGestureService @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : GestureService {

    /** The running service, as far as this class needs it. */
    interface Connection {
        fun performGlobal(action: Int): Boolean
        fun stop()
    }

    private var connection: WeakReference<Connection>? = null
    private val on = MutableStateFlow(false)
    override val isOn: StateFlow<Boolean> = on.asStateFlow()

    fun attach(service: Connection) {
        connection = WeakReference(service)
        on.value = true
    }

    fun detach(service: Connection) {
        if (connection?.get() === service) {
            connection = null
            on.value = false
        }
    }

    override fun perform(action: SystemAction): Boolean {
        val service = connection?.get() ?: return false
        return service.performGlobal(
            when (action) {
                SystemAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                SystemAction.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
                SystemAction.LOCK_SCREEN -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            },
        )
    }

    override fun turnOff(): Boolean {
        val service = connection?.get() ?: return false
        service.stop()
        return true
    }

    override fun settingsIntent(): Intent {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Android's own Settings app scrolls to and highlights the entry named by these extras;
        // other Settings apps ignore them and simply show the list.
        val component = ownService()?.flattenToString() ?: return intent
        return intent
            .putExtra(EXTRA_FRAGMENT_ARG_KEY, component)
            .putExtra(EXTRA_SHOW_FRAGMENT_ARGS, Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, component) })
    }

    override fun appInfoIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** NOOR's own accessibility service, found in its manifest rather than named here. */
    private fun ownService(): ComponentName? = context.packageManager
        .queryIntentServices(Intent(AccessibilityService.SERVICE_INTERFACE).setPackage(context.packageName), 0)
        .firstOrNull()
        ?.serviceInfo
        ?.let { ComponentName(it.packageName, it.name) }

    private companion object {
        const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
        const val EXTRA_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"
    }
}
