package com.noor.launcher.core.testing

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.noor.launcher.core.data.widgets.BatteryState
import com.noor.launcher.core.data.widgets.BatteryStatus
import com.noor.launcher.core.data.widgets.NextAlarmSource
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetPreview
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.model.AppWidgetSpec
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant

/** A widget provider for tests: [columns] × [rows] of Android's old cells (70 × n − 30 dp). */
fun testWidgetProvider(
    packageName: String,
    label: String,
    appLabel: String = label,
    columns: Int = 2,
    rows: Int = 2,
    configures: Boolean = false,
    configurationOptional: Boolean = false,
    userSerial: Long = 0,
) = WidgetProvider(
    component = ComponentName(packageName, "$packageName.Widget"),
    userSerial = userSerial,
    label = label,
    appLabel = appLabel,
    description = null,
    spec = AppWidgetSpec(minWidth = 70f * columns - 30f, minHeight = 70f * rows - 30f, targetColumns = columns, targetRows = rows),
    configures = configures,
    configurationOptional = configurationOptional,
)

/**
 * Android's widget service as far as NOOR uses it: ids, consent, binding, setup screens and apps
 * being removed. [allowBinding] is the user's earlier "Always allow".
 */
class FakeWidgetHost(providers: List<WidgetProvider> = emptyList()) : WidgetHost {
    var installed: List<WidgetProvider> = providers
    var allowBinding = false
    var setupOpens = true
    private var nextId = 100
    val allocated = linkedSetOf<Int>()
    val bound = linkedMapOf<Int, WidgetProvider>()
    val deleted = mutableListOf<Int>()
    val setupRequests = mutableListOf<Int>()
    val sizes = mutableMapOf<AppWidgetHostView, Pair<Float, Float>>()
    var listeners = 0
        private set
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Makes the view for a bound widget; null shows NOOR's own "unavailable" card. */
    var viewFactory: (Context, Int, WidgetProvider) -> AppWidgetHostView? = { _, _, _ -> null }

    override val providersChanged = changes

    override fun providers(): List<WidgetProvider> = installed

    override fun provider(component: ComponentName, userSerial: Long): WidgetProvider? =
        installed.firstOrNull { it.component == component && it.userSerial == userSerial }

    override fun allocateId(): Int = nextId++.also { allocated += it }

    override fun bindIfAllowed(appWidgetId: Int, provider: WidgetProvider): Boolean {
        if (allowBinding) bound[appWidgetId] = provider
        return allowBinding
    }

    override fun bindRequest(appWidgetId: Int, provider: WidgetProvider): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.component)

    /** What Android's consent dialog does when the user taps "Create". */
    fun grant(appWidgetId: Int, provider: WidgetProvider) {
        bound[appWidgetId] = provider
    }

    /** Binds a widget as if it had been added before (for restoring a saved Smart Tools). */
    fun bindExisting(provider: WidgetProvider): Int = allocateId().also { bound[it] = provider }

    override fun isBound(appWidgetId: Int): Boolean = appWidgetId in bound

    override fun needsConfiguration(appWidgetId: Int): Boolean =
        bound[appWidgetId]?.let { it.configures && !it.configurationOptional } ?: false

    override fun canReconfigure(appWidgetId: Int): Boolean = false

    override fun startConfiguration(activity: Activity, appWidgetId: Int, requestCode: Int): Boolean {
        setupRequests += appWidgetId
        if (setupOpens) {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(Intent(SETUP_ACTION).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId), requestCode)
        }
        return setupOpens
    }

    override fun delete(appWidgetId: Int) {
        deleted += appWidgetId
        allocated -= appWidgetId
        bound -= appWidgetId
    }

    override fun allocatedIds(): IntArray = allocated.toIntArray()

    override fun startListening() {
        listeners++
    }

    override fun stopListening() {
        listeners--
    }

    override fun createView(context: Context, appWidgetId: Int): AppWidgetHostView? =
        bound[appWidgetId]?.let { viewFactory(context, appWidgetId, it) }

    override fun updateSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        sizes[view] = widthDp to heightDp
    }

    override fun preview(provider: WidgetProvider, density: Int): WidgetPreview? = null

    override fun createPreviewView(context: Context, provider: WidgetProvider, preview: WidgetPreview.Layout): AppWidgetHostView? = null

    /** The app is removed: Android drops its widgets and their ids, then tells hosts. */
    fun uninstall(packageName: String) {
        installed = installed.filterNot { it.packageName == packageName }
        val gone = bound.filterValues { it.packageName == packageName }.keys
        gone.forEach { bound -= it; allocated -= it }
        changes.tryEmit(Unit)
    }

    companion object {
        const val SETUP_ACTION = "test.WIDGET_SETUP"
    }
}

class FakeBatteryStatus(initial: BatteryState = BatteryState(percent = 76, charging = false, full = false, source = null, minutesToFull = null)) : BatteryStatus {
    override val state = MutableStateFlow(initial)
}

class FakeNextAlarm(initial: Instant? = null) : NextAlarmSource {
    override val nextAlarm = MutableStateFlow(initial)
}
