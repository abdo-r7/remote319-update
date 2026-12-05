package com.noor.launcher.ai

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.NoorAppTheme
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.feature.ai.NoorAiSettingsRoute
import com.noor.launcher.feature.privacy.SettingsGate
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * NOOR AI's settings, opened from NOOR's settings (`NoorScreens.noorAiSettings`). The assistant
 * itself lives in the home activity, as the panel right of the home screen; this activity shows
 * only its settings, on the same night sky, and Back returns to NOOR's settings.
 */
@AndroidEntryPoint
class NoorAiActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        // NOOR AI is always on the night sky: light bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            val settings by remember { settingsRepository.settings }.collectAsStateWithLifecycle(initialValue = null)
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            val current = settings ?: return@setContent
            val reduceMotion = current.performance.reduceMotion || powerSave || deviceConditions.systemAnimationsDisabled()
            NoorAppTheme(current, icons, reduceMotion, darkTheme = true) {
                // Part of NOOR's settings: behind NOOR's lock when they are.
                SettingsGate {
                    NoorAiSettingsRoute(onBack = ::finish)
                }
            }
        }
    }
}
