package com.noor.launcher.spaces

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
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.feature.spaces.SpacesLinks
import com.noor.launcher.feature.spaces.SpacesRoute
import com.noor.launcher.isDarkTheme
import com.noor.launcher.islamic.IslamicActivity
import com.noor.launcher.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * NOOR's spaces: driving mode, travel and entertainment. Its own task, so driving mode sits in
 * Recents beside the maps it opens. Nothing of it loads with the home: only when it is opened.
 */
@AndroidEntryPoint
class SpacesActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = intent.getStringExtra(NoorScreens.EXTRA_SPACE)
        // The night screen is the Islamic Center's: open it there rather than a copy of it here.
        if (start == NoorSpace.NIGHT_SCREEN.id && savedInstanceState == null) {
            startActivity(IslamicActivity.intent(this, SpacesLinks.ISLAMIC_NIGHT))
            finish()
            return
        }
        if (savedInstanceState == null) {
            SpacesShortcuts.idFor(start)?.let { id -> lifecycleScope.launch(Dispatchers.IO) { NoorShortcuts.reportUsed(applicationContext, id) } }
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
                SpacesRoute(
                    start = start,
                    onFinish = ::finish,
                    // On top of the space, so Back from the Qibla returns to the trip.
                    onOpenIslamic = { destination ->
                        startActivity(Intent(this, IslamicActivity::class.java).putExtra(IslamicActivity.EXTRA_DESTINATION, destination))
                    },
                    onOpenSettings = { destination -> startActivity(SettingsActivity.intent(this, destination)) },
                )
            }
        }
    }

    companion object {
        /** Opens [space] (a [NoorSpace] id; the hub when null) as a fresh task of its own. */
        fun intent(context: Context, space: String?): Intent = NoorScreens.spaces(context, space)
    }
}
