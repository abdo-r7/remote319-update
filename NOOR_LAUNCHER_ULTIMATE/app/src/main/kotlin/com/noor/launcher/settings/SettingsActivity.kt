package com.noor.launcher.settings

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.BuildConfig
import com.noor.launcher.NoorAppTheme
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.feature.settings.SettingsDestinations
import com.noor.launcher.feature.settings.SettingsRoute
import com.noor.launcher.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** NOOR settings. Also opened by the system "App settings" gear (APPLICATION_PREFERENCES). */
@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = SettingsDestinations.fromId(intent.getStringExtra(EXTRA_DESTINATION))
        setContent {
            val settings by remember { settingsRepository.settings }.collectAsStateWithLifecycle(initialValue = null)
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            val current = settings ?: return@setContent
            val dark = current.isDarkTheme()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val reduceMotion = current.performance.reduceMotion || powerSave || deviceConditions.systemAnimationsDisabled()
            NoorAppTheme(current, icons, reduceMotion, darkTheme = dark) {
                SettingsRoute(startPage = start, appVersion = BuildConfig.VERSION_NAME, onFinish = ::finish)
            }
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "com.noor.launcher.extra.SETTINGS_DESTINATION"

        fun intent(context: Context, destination: String?): Intent =
            Intent(context, SettingsActivity::class.java)
                .putExtra(EXTRA_DESTINATION, destination)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
