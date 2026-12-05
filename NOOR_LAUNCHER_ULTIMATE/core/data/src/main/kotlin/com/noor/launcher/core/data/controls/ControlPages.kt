package com.noor.launcher.core.data.controls

import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Android pages the Control Center opens for what an app may not switch itself. */
enum class ControlPage { WIFI, INTERNET, AIRPLANE, BLUETOOTH, LOCATION, BATTERY_SAVER, DARK_THEME, DISPLAY, WRITE_SETTINGS, VOLUME, APP_INFO }

object ControlPages {
    /** Android's own name for its dark theme page; not in the SDK, so tried before the display page. */
    const val ACTION_DARK_THEME_SETTINGS = "android.settings.DARK_THEME_SETTINGS"

    /**
     * The intents for [page], best first: a phone without the first opens the next. Settings panels
     * (Android 10 and later) open over NOOR, so the user switches and comes straight back.
     */
    fun intents(page: ControlPage, packageName: String): List<Intent> = when (page) {
        ControlPage.WIFI -> listOf(Intent(Settings.Panel.ACTION_WIFI), Intent(Settings.ACTION_WIFI_SETTINGS))
        ControlPage.INTERNET -> listOf(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        ControlPage.AIRPLANE -> listOf(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        ControlPage.BLUETOOTH -> listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        ControlPage.LOCATION -> listOf(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        ControlPage.BATTERY_SAVER -> listOf(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        ControlPage.DARK_THEME -> listOf(Intent(ACTION_DARK_THEME_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS))
        ControlPage.DISPLAY -> listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        ControlPage.WRITE_SETTINGS -> listOf(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", packageName, null)),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        )
        ControlPage.VOLUME -> listOf(Intent(Settings.Panel.ACTION_VOLUME), Intent(Settings.ACTION_SOUND_SETTINGS))
        // NOOR's own app info: where Android 13 and later let a restricted setting be allowed.
        ControlPage.APP_INFO -> listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    /** Settings panels must be started for a result: they read who opened them. */
    fun isPanel(intent: Intent): Boolean = intent.action?.startsWith(PANEL_PREFIX) == true

    private const val PANEL_PREFIX = "android.settings.panel.action."
}
