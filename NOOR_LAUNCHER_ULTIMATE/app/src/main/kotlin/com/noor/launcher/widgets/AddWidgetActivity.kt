package com.noor.launcher.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.noor.launcher.core.data.widgets.WidgetBinder
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.model.WidgetSize
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Adds another app's widget to Smart Tools, through the screens Android requires: its consent
 * dialog to bind the widget (shown once per app unless the user ticks "always allow"), then the
 * widget's own setup screen when it has one. Invisible itself; it finishes as soon as the widget
 * is added or the user backs out, and a widget not added gives its id back.
 *
 * AppWidgetHost starts setup screens with an activity and a request code, so their result comes
 * through [onActivityResult]; the consent dialog uses the Activity Result API.
 */
@AndroidEntryPoint
class AddWidgetActivity : ComponentActivity() {

    @Inject lateinit var host: WidgetHost
    @Inject lateinit var binder: WidgetBinder

    private lateinit var provider: WidgetProvider
    private lateinit var size: WidgetSize

    /** The id being added, until it is added or given back. */
    private var pendingId = NO_ID

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = pendingId
        if (id == NO_ID || !::provider.isInitialized) return@registerForActivityResult finish()
        lifecycleScope.launch { handle(binder.afterConsent(id, provider, size, granted = result.resultCode == RESULT_OK)) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingId = savedInstanceState?.getInt(STATE_ID, NO_ID) ?: NO_ID
        val component = intent.getStringExtra(EXTRA_PROVIDER)?.let(ComponentName::unflattenFromString)
        val serial = intent.getLongExtra(EXTRA_USER, 0L)
        val chosen = intent.getStringExtra(EXTRA_SIZE)?.let { name -> WidgetSize.entries.firstOrNull { it.name == name } }
        val found = component?.let { host.provider(it, serial) }
        if (found == null || chosen == null) {
            giveBack()
            finish()
            return
        }
        provider = found
        size = chosen
        if (savedInstanceState == null) lifecycleScope.launch { handle(binder.begin(provider, size)) }
    }

    private fun handle(step: WidgetBinder.Step) {
        when (step) {
            is WidgetBinder.Step.AskConsent -> {
                pendingId = step.appWidgetId
                consent.launch(step.request)
            }
            is WidgetBinder.Step.SetUp -> {
                pendingId = step.appWidgetId
                if (!host.startConfiguration(this, step.appWidgetId, REQUEST_SETUP)) {
                    // Its setup screen would not open: the widget cannot be used as its app intends.
                    lifecycleScope.launch { handle(binder.afterSetup(step.appWidgetId, provider, size, done = false)) }
                }
            }
            is WidgetBinder.Step.Added -> {
                pendingId = NO_ID
                setResult(RESULT_OK)
                finish()
            }
            WidgetBinder.Step.Cancelled -> {
                pendingId = NO_ID
                finish()
            }
        }
    }

    @Deprecated("AppWidgetHost.startAppWidgetConfigureActivityForResult reports here.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SETUP) return
        val id = pendingId
        if (id == NO_ID || !::provider.isInitialized) return finish()
        lifecycleScope.launch { handle(binder.afterSetup(id, provider, size, done = resultCode == RESULT_OK)) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_ID, pendingId)
    }

    override fun onDestroy() {
        // Gone before the widget was added (the system finished it): nothing stays bound.
        if (isFinishing) giveBack()
        super.onDestroy()
    }

    private fun giveBack() {
        val id = pendingId
        if (id != NO_ID) {
            pendingId = NO_ID
            binder.cancel(id)
        }
    }

    companion object {
        private const val EXTRA_PROVIDER = "com.noor.launcher.extra.WIDGET_PROVIDER"
        private const val EXTRA_USER = "com.noor.launcher.extra.WIDGET_USER"
        private const val EXTRA_SIZE = "com.noor.launcher.extra.WIDGET_SIZE"
        private const val STATE_ID = "pending_app_widget_id"
        private const val REQUEST_SETUP = 0x4E02
        private const val NO_ID = -1

        fun intent(context: Context, provider: WidgetProvider, size: WidgetSize): Intent =
            Intent(context, AddWidgetActivity::class.java)
                .putExtra(EXTRA_PROVIDER, provider.flattened)
                .putExtra(EXTRA_USER, provider.userSerial)
                .putExtra(EXTRA_SIZE, size.name)
    }
}
