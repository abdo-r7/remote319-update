package com.noor.launcher.feature.controlcenter

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.controls.ControlPage
import com.noor.launcher.core.data.controls.ControlPages
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.launchOptions
import com.noor.launcher.core.ui.toAndroidRect
import com.noor.launcher.core.ui.R as UiR

/**
 * The Control Center over the home screen. [open] turns false the moment it starts to close.
 * What an app may switch it switches; for the rest it opens Android's own panel or page, and comes
 * back to the panel with the new state read.
 */
@Composable
fun ControlCenterRoute(
    open: Boolean,
    onClose: () -> Unit,
    onOpenSettings: (destination: String) -> Unit,
    onOpenIslamic: (destination: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ControlCenterViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val current by rememberUpdatedState(state)
    BackHandler(enabled = open, onBack = onClose)
    // Each time the panel shows, and on coming back from Android's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onShown() }

    // Settings panels float over NOOR and read who opened them, so they are started for a result.
    val panels = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun openPage(intents: List<Intent>) {
        val opened = intents.any { intent ->
            try {
                if (ControlPages.isPanel(intent)) panels.launch(intent) else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (e: ActivityNotFoundException) {
                false
            } catch (e: SecurityException) {
                false
            }
        }
        if (!opened) context.toast(R.string.cc_page_missing)
    }
    fun open(page: ControlPage) = openPage(ControlPages.intents(page, context.packageName))
    fun tap() {
        if (haptics) view.click()
    }

    val actions = ControlCenterActions(
        onClose = onClose,
        onAirplane = { tap(); open(ControlPage.AIRPLANE) },
        onMobileData = { tap(); open(ControlPage.INTERNET) },
        onWifi = { tap(); open(ControlPage.WIFI) },
        onBluetooth = { tap(); open(ControlPage.BLUETOOTH) },
        onTorch = {
            when {
                viewModel.toggleTorch() -> tap()
                !current.torch.present -> context.toast(UiR.string.flashlight_missing)
                else -> context.toast(UiR.string.flashlight_busy)
            }
        },
        onDarkTheme = {
            tap()
            if (!viewModel.toggleDarkTheme()) {
                if (!current.switches.darkThemeScheduled) context.toast(R.string.cc_dark_theme_android)
                open(ControlPage.DARK_THEME)
            }
        },
        onRotationLock = {
            if (viewModel.toggleRotationLock()) {
                tap()
            } else {
                context.toast(R.string.cc_needs_write_settings)
                open(ControlPage.WRITE_SETTINGS)
            }
        },
        onLocation = { tap(); open(ControlPage.LOCATION) },
        onBatterySaver = { tap(); open(ControlPage.BATTERY_SAVER) },
        onBrightness = viewModel::setBrightness,
        onVolume = viewModel::setVolume,
        onBrightnessLocked = {
            context.toast(R.string.cc_needs_write_settings)
            open(ControlPage.WRITE_SETTINGS)
        },
        onVolumeLocked = {
            context.toast(R.string.cc_volume_fixed)
            open(ControlPage.VOLUME)
        },
        onMedia = { command ->
            tap()
            viewModel.media(command)
        },
        onOpenPlayer = {
            // As an app first, so a locked player asks; a player outside NOOR's apps by its own intent.
            val opened = viewModel.launchPlayer(null, null) ?: viewModel.playerIntent()?.let { context.startSafely(it) } ?: false
            if (opened) onClose()
        },
        onMediaAccess = { onOpenSettings(ControlCenterDestinations.SETTINGS_CONTROL_CENTER) },
        onPrayer = {
            if (current.prayer is PrayerState.NeedsLocation) {
                onOpenSettings(ControlCenterDestinations.SETTINGS_LOCATION)
            } else {
                onOpenIslamic(ControlCenterDestinations.ISLAMIC_PRAYERS)
            }
        },
        onQuickApp = { app, bounds ->
            if (viewModel.launch(app, bounds?.toAndroidRect(), launchOptions(view, bounds))) {
                onClose()
            } else {
                context.toast(resources.getString(R.string.cc_launch_failed, app.label))
            }
        },
        onCustomize = { onOpenSettings(ControlCenterDestinations.SETTINGS_CONTROL_CENTER) },
        onSystemQuickSettings = {
            if (viewModel.openSystemQuickSettings()) onClose() else context.toast(R.string.cc_quick_settings_failed)
        },
    )
    ControlCenterScreen(state, actions, modifier)
}

private fun View.click() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}

private fun Context.toast(@StringRes text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

private fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

private fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
