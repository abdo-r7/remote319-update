package com.noor.launcher.islamic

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
import androidx.lifecycle.lifecycleScope
import com.noor.launcher.NoorAppTheme
import com.noor.launcher.NoorShortcuts
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.feature.islamic.IslamicRoute
import com.noor.launcher.isDarkTheme
import com.noor.launcher.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * NOOR's Islamic Center: Quran, adhkar, tasbih, prayer times, Qibla, Hijri calendar and the night
 * screen. Its own task (and its own icon, the `IslamicCenterLauncher` alias), so it sits in Recents
 * beside the apps the user opens from NOOR.
 */
@AndroidEntryPoint
class IslamicActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = intent.getStringExtra(EXTRA_DESTINATION)
        if (savedInstanceState == null) {
            IslamicShortcuts.idFor(start)?.let { id -> lifecycleScope.launch(Dispatchers.IO) { NoorShortcuts.reportUsed(applicationContext, id) } }
        }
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
                IslamicRoute(
                    start = start,
                    onFinish = ::finish,
                    onOpenSettings = { destination -> startActivity(SettingsActivity.intent(this, destination)) },
                )
            }
        }
    }

    companion object {
        const val EXTRA_DESTINATION = NoorScreens.EXTRA_ISLAMIC_DESTINATION

        /**
         * Opens [destination] (an `IslamicDestinations` id) as a fresh Islamic Center task: Back
         * from that page returns to where the user was. Prayer alerts open it the same way.
         */
        fun intent(context: Context, destination: String?): Intent = NoorScreens.islamic(context, destination)
    }
}
