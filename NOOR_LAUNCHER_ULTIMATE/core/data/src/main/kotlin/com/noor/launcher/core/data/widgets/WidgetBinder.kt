package com.noor.launcher.core.data.widgets

import android.content.Intent
import com.noor.launcher.core.model.WidgetSize
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adding another app's widget, in the steps Android sets: an id from NOOR's host, the user's
 * consent to bind it (Android's own dialog, unless they allowed NOOR before), then the app's own
 * setup screen when it has one it needs. Only a widget that passed every step is shown; one
 * cancelled on the way gives its id back, so nothing is left bound behind the user's back.
 *
 * The screens themselves are started by the caller (an activity), which hands each result back.
 */
@Singleton
class WidgetBinder @Inject constructor(
    private val host: WidgetHost,
    private val tools: SmartToolsRepository,
) {
    sealed interface Step {
        /** Start [request] (Android's consent dialog) for a result, then call [afterConsent]. */
        data class AskConsent(val appWidgetId: Int, val request: Intent) : Step

        /** Start the widget's setup screen ([WidgetHost.startConfiguration]), then call [afterSetup]. */
        data class SetUp(val appWidgetId: Int) : Step

        /** The widget is in Smart Tools. */
        data class Added(val appWidgetId: Int) : Step

        data object Cancelled : Step
    }

    suspend fun begin(provider: WidgetProvider, size: WidgetSize): Step {
        val id = host.allocateId()
        tools.markPending(id)
        return if (host.bindIfAllowed(id, provider)) afterBinding(id, provider, size) else Step.AskConsent(id, host.bindRequest(id, provider))
    }

    suspend fun afterConsent(appWidgetId: Int, provider: WidgetProvider, size: WidgetSize, granted: Boolean): Step =
        if (granted && host.isBound(appWidgetId)) afterBinding(appWidgetId, provider, size) else cancel(appWidgetId)

    suspend fun afterSetup(appWidgetId: Int, provider: WidgetProvider, size: WidgetSize, done: Boolean): Step =
        if (done && host.isBound(appWidgetId)) add(appWidgetId, provider, size) else cancel(appWidgetId)

    /** Gives the id back: the user left before the widget was added. */
    fun cancel(appWidgetId: Int): Step {
        host.delete(appWidgetId)
        tools.clearPending(appWidgetId)
        return Step.Cancelled
    }

    private suspend fun afterBinding(appWidgetId: Int, provider: WidgetProvider, size: WidgetSize): Step =
        if (host.needsConfiguration(appWidgetId)) Step.SetUp(appWidgetId) else add(appWidgetId, provider, size)

    private suspend fun add(appWidgetId: Int, provider: WidgetProvider, size: WidgetSize): Step {
        tools.addApp(appWidgetId, provider.flattened, provider.userSerial, size)
        return Step.Added(appWidgetId)
    }
}
