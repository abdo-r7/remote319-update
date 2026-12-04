package com.noor.launcher.alarm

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
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.feature.alarms.AlarmsRoute
import com.noor.launcher.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * NOOR's alarms: Fajr, Jumu'ah and work. Always on the night sky, as a clock at night is, and
 * opened from settings, the Islamic Center, search and the alarm notifications.
 */
@AndroidEntryPoint
class AlarmsActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val start = intent.getStringExtra(NoorScreens.EXTRA_ALARM)?.let { name -> AlarmKind.entries.firstOrNull { it.name == name } }
        setContent {
            val settings by remember { settingsRepository.settings }.collectAsStateWithLifecycle(initialValue = null)
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            val current = settings ?: return@setContent
            val reduceMotion = current.performance.reduceMotion || powerSave || deviceConditions.systemAnimationsDisabled()
            NoorAppTheme(current, icons, reduceMotion, darkTheme = true) {
                AlarmsRoute(
                    start = start,
                    onBack = ::finish,
                    onOpenSettings = { destination -> startActivity(SettingsActivity.intent(this, destination)) },
                )
            }
        }
    }
}
