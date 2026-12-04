package com.noor.launcher.core.data.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.TransactionTooLargeException
import android.os.UserHandle
import android.os.UserManager
import android.util.SizeF
import android.widget.RemoteViews
import com.noor.launcher.core.model.AppWidgetSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A widget another app offers, as the widget gallery lists it. */
data class WidgetProvider(
    val component: ComponentName,
    val userSerial: Long,
    /** The widget's own name ("Weather", "Now playing"). */
    val label: String,
    /** The app it belongs to. */
    val appLabel: String,
    /** Its description (Android 12 and later), when the app gives one. */
    val description: String?,
    val spec: AppWidgetSpec,
    /** Whether the app wants to set the widget up first, and whether it lets that be skipped. */
    val configures: Boolean,
    val configurationOptional: Boolean,
) {
    val packageName: String get() = component.packageName

    /** Stored in the widget's row: which app's widget it is. */
    val flattened: String get() = component.flattenToString()
}

/** How the gallery shows a widget before it is added. */
sealed interface WidgetPreview {
    /** The app's own live preview layout (Android 12+) or Android 15's generated preview. */
    data class Layout(val views: RemoteViews) : WidgetPreview

    /** A picture the app ships. */
    data class Image(val drawable: Drawable) : WidgetPreview

    /** Nothing to show but the app's icon. */
    data class Icon(val drawable: Drawable) : WidgetPreview
}

/**
 * NOOR's side of Android's widget hosting (AppWidgetHost and AppWidgetManager). Android keeps the
 * widgets themselves: an id per widget, bound to NOOR's host, that survives restarts. NOOR keeps
 * which ids it shows and where ([SmartToolsRepository]).
 *
 * Binding needs the user's consent: Android asks once ("Allow NOOR to create widgets and access
 * their data?"), unless they ticked "Always allow" before. NOOR never holds BIND_APPWIDGET, which
 * only system apps can.
 */
interface WidgetHost {
    /** Ticks when an app that offers widgets is installed, updated or removed. */
    val providersChanged: Flow<Unit>

    /** The widgets every app on the phone offers, in every profile. */
    fun providers(): List<WidgetProvider>

    fun provider(component: ComponentName, userSerial: Long): WidgetProvider?

    /** A new id for NOOR's host; it shows nothing until it is bound. */
    fun allocateId(): Int

    /** Binds [appWidgetId] to [provider] if the user already allowed NOOR to: true when done. */
    fun bindIfAllowed(appWidgetId: Int, provider: WidgetProvider): Boolean

    /** Android's own consent dialog for binding [appWidgetId], for when [bindIfAllowed] said no. */
    fun bindRequest(appWidgetId: Int, provider: WidgetProvider): Intent

    /** Whether a widget is bound to [appWidgetId]: false when never bound, or when its app is gone. */
    fun isBound(appWidgetId: Int): Boolean

    /** Whether the widget must be set up in its app's screen before it is shown. */
    fun needsConfiguration(appWidgetId: Int): Boolean

    /** Whether its app lets the user change its setup later (Android 12 and later). */
    fun canReconfigure(appWidgetId: Int): Boolean

    /** Opens the widget's setup screen for a result to [activity]; false when it could not open. */
    fun startConfiguration(activity: Activity, appWidgetId: Int, requestCode: Int): Boolean

    /** Gives [appWidgetId] back to Android: the widget is gone. */
    fun delete(appWidgetId: Int)

    /** Every id Android holds for NOOR's host, shown or not. */
    fun allocatedIds(): IntArray

    /** Widgets update only while listening: while Smart Tools is on screen. Counted, so nested calls pair up. */
    fun startListening()
    fun stopListening()

    /** The view that shows [appWidgetId], or null when nothing is bound to it. */
    fun createView(context: Context, appWidgetId: Int): AppWidgetHostView?

    /** Tells the widget the space it has, in dp, so its app can lay it out for that size. */
    fun updateSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float)

    /** What the gallery shows for [provider]; loads images, so call it off the main thread. */
    fun preview(provider: WidgetProvider, density: Int): WidgetPreview?

    /** A view that shows a [WidgetPreview.Layout] of [provider], or null when the app is gone. */
    fun createPreviewView(context: Context, provider: WidgetProvider, preview: WidgetPreview.Layout): AppWidgetHostView?
}

/** NOOR's AppWidgetHost: reports provider changes to [onChange]. */
private class NoorAppWidgetHost(context: Context, private val onChange: () -> Unit) : AppWidgetHost(context, HOST_ID) {
    override fun onProvidersChanged() {
        onChange()
    }

    companion object {
        /** Any number works; it only has to stay the same, as Android files NOOR's widgets under it. */
        const val HOST_ID = 0x4E4F
    }
}

@Singleton
class AndroidWidgetHost @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : WidgetHost {
    private val manager = AppWidgetManager.getInstance(context)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val host = NoorAppWidgetHost(context) { changes.tryEmit(Unit) }
    private var listeners = 0

    override val providersChanged: Flow<Unit> = changes.asSharedFlow()

    private fun profiles(): List<UserHandle> = launcherApps?.profiles.orEmpty().ifEmpty { listOf(android.os.Process.myUserHandle()) }

    private fun serialOf(user: UserHandle): Long = userManager?.getSerialNumberForUser(user) ?: 0L

    private fun userOf(serial: Long): UserHandle? = userManager?.getUserForSerialNumber(serial)

    override fun providers(): List<WidgetProvider> = profiles().flatMap { user ->
        val serial = serialOf(user)
        manager.getInstalledProvidersForProfile(user).filter { it.isForHomeScreen() }.map { it.toProvider(serial) }
    }

    /** Lock-screen-only widgets, and those their app hides from pickers, are not offered. */
    private fun AppWidgetProviderInfo.isForHomeScreen(): Boolean {
        if (widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0) return false
        val hidden = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0
        return !hidden
    }

    override fun provider(component: ComponentName, userSerial: Long): WidgetProvider? {
        val user = userOf(userSerial) ?: return null
        return manager.getInstalledProvidersForProfile(user).firstOrNull { it.provider == component }?.toProvider(userSerial)
    }

    private fun infoOf(provider: WidgetProvider): AppWidgetProviderInfo? {
        val user = userOf(provider.userSerial) ?: return null
        return manager.getInstalledProvidersForProfile(user).firstOrNull { it.provider == provider.component }
    }

    private fun AppWidgetProviderInfo.toProvider(serial: Long): WidgetProvider {
        val density = context.resources.displayMetrics.density
        val pm = context.packageManager
        val features = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) widgetFeatures else 0
        return WidgetProvider(
            component = provider,
            userSerial = serial,
            label = loadLabel(pm)?.toString().orEmpty().ifBlank { provider.shortClassName },
            appLabel = appLabelOf(this, serial),
            description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) loadDescription(context)?.toString()?.takeIf { it.isNotBlank() } else null,
            spec = AppWidgetSpec(
                minWidth = minWidth / density,
                minHeight = minHeight / density,
                resizeMinWidth = minResizeWidth / density,
                resizeMinHeight = minResizeHeight / density,
                resizesHorizontally = resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
                resizesVertically = resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
                targetColumns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) targetCellWidth else 0,
                targetRows = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) targetCellHeight else 0,
            ),
            configures = configure != null,
            configurationOptional = configure != null && features and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0,
        )
    }

    private fun appLabelOf(info: AppWidgetProviderInfo, serial: Long): String {
        val pm = context.packageManager
        val app = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.activityInfo.applicationInfo
        } else {
            userOf(serial)?.let { user -> runCatching { launcherApps?.getApplicationInfo(info.provider.packageName, 0, user) }.getOrNull() }
        }
        return app?.loadLabel(pm)?.toString() ?: info.provider.packageName
    }

    override fun allocateId(): Int = host.allocateAppWidgetId()

    override fun bindIfAllowed(appWidgetId: Int, provider: WidgetProvider): Boolean {
        val user = userOf(provider.userSerial) ?: return false
        return manager.bindAppWidgetIdIfAllowed(appWidgetId, user, provider.component, null)
    }

    override fun bindRequest(appWidgetId: Int, provider: WidgetProvider): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.component)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, userOf(provider.userSerial))

    override fun isBound(appWidgetId: Int): Boolean = manager.getAppWidgetInfo(appWidgetId) != null

    override fun needsConfiguration(appWidgetId: Int): Boolean {
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return false
        if (info.configure == null) return false
        val features = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.widgetFeatures else 0
        return features and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0
    }

    override fun canReconfigure(appWidgetId: Int): Boolean {
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return false
        if (info.configure == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
    }

    override fun startConfiguration(activity: Activity, appWidgetId: Int, requestCode: Int): Boolean = try {
        host.startAppWidgetConfigureActivityForResult(activity, appWidgetId, 0, requestCode, null)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    override fun delete(appWidgetId: Int) {
        host.deleteAppWidgetId(appWidgetId)
    }

    override fun allocatedIds(): IntArray = host.appWidgetIds

    override fun startListening() {
        if (listeners++ == 0) {
            try {
                host.startListening()
            } catch (e: RuntimeException) {
                // Many widgets at once can overflow the binder; Android delivers them as they update.
                if (e.cause !is TransactionTooLargeException) throw e
            }
        }
    }

    override fun stopListening() {
        if (listeners > 0 && --listeners == 0) host.stopListening()
    }

    override fun createView(context: Context, appWidgetId: Int): AppWidgetHostView? {
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return null
        return host.createView(context, appWidgetId, info)
    }

    override fun updateSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
        } else {
            val w = widthDp.toInt()
            val h = heightDp.toInt()
            @Suppress("DEPRECATION")
            view.updateAppWidgetSize(null, w, h, w, h)
        }
    }

    override fun preview(provider: WidgetProvider, density: Int): WidgetPreview? {
        val info = infoOf(provider) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val user = userOf(provider.userSerial)
            val generated = user?.let {
                runCatching { manager.getWidgetPreview(provider.component, it, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) }.getOrNull()
            }
            if (generated != null) return WidgetPreview.Layout(generated)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) {
            return WidgetPreview.Layout(RemoteViews(provider.packageName, info.previewLayout))
        }
        info.loadPreviewImage(context, density)?.let { return WidgetPreview.Image(it) }
        return info.loadIcon(context, density)?.let(WidgetPreview::Icon)
    }

    override fun createPreviewView(context: Context, provider: WidgetProvider, preview: WidgetPreview.Layout): AppWidgetHostView? {
        val info = infoOf(provider) ?: return null
        return AppWidgetHostView(context).apply {
            // No id: a preview is never bound and never updates.
            setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, info)
            updateAppWidget(preview.views)
        }
    }
}
