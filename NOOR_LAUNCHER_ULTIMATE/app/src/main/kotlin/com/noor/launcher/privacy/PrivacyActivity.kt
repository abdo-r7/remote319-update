package com.noor.launcher.privacy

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
import com.noor.launcher.NoorAppTheme
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.feature.privacy.PrivacyRoute
import com.noor.launcher.feature.privacy.privacyPage
import com.noor.launcher.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * NOOR's privacy center (`NoorScreens.privacy`): the lock, the hidden apps, NOOR's permissions and
 * what it keeps. Opened from NOOR's settings and from search; Back returns there.
 */
@AndroidEntryPoint
class PrivacyActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = privacyPage(intent.getStringExtra(NoorScreens.EXTRA_PRIVACY_PAGE))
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
                PrivacyRoute(startPage = start, onFinish = ::finish)
            }
        }
    }
}
