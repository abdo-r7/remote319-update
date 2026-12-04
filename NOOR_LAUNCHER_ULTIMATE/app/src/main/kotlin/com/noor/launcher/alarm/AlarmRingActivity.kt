package com.noor.launcher.alarm

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmIntents
import com.noor.launcher.core.data.alarm.AlarmPlanner
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.alarm.AlarmVault
import com.noor.launcher.core.data.alarm.RingPurpose
import com.noor.launcher.core.data.alarm.RingSpec
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.feature.alarms.ring.AlarmRingRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject

/**
 * The ringing alarm's screen: it shows over the lock screen and turns the screen on, opened by the
 * ring's full-screen notification. It runs before the first unlock too (Direct Boot), so it reads
 * nothing from NOOR's settings: the numerals and clock come from [AlarmVault].
 */
@AndroidEntryPoint
class AlarmRingActivity : ComponentActivity() {

    @Inject lateinit var ringing: AlarmRinging
    @Inject lateinit var engine: AlarmEngine
    @Inject lateinit var vault: AlarmVault
    @Inject lateinit var deviceConditions: DeviceConditions
    @Inject lateinit var time: TimeSource

    /** The ring this screen was opened for, from its intent. */
    private var opened by mutableStateOf<RingSpec?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        opened = specOf(intent)
        // Opened by the fallback notification (the ring service could not start from the
        // background): start the ring from here, once, while it is still due.
        if (savedInstanceState == null) startIfNotRinging(opened)
        keepScreenOnWhileRinging()
        val appearance = vault.read().let { AppearanceSettings(numerals = it.numerals, use24HourClock = it.use24HourClock) }
        setContent {
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            CompositionLocalProvider(LocalAppearance provides appearance) {
                NoorTheme(darkTheme = true, reduceMotion = powerSave || deviceConditions.systemAnimationsDisabled()) {
                    AlarmRingRoute(initialSpec = opened, onFinish = ::finish, onOpenIslamic = ::openIslamic)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Another ring: the screen follows AlarmRinging, which the ring service has updated.
        opened = specOf(intent)
    }

    private fun specOf(intent: Intent): RingSpec? =
        RingSpec.fromJson(intent.getStringExtra(AlarmIntents.EXTRA_SPEC))?.takeIf(::isDue)

    private fun isDue(spec: RingSpec): Boolean =
        spec.purpose == RingPurpose.PREVIEW ||
            time.now().toInstant().toEpochMilli() - spec.at <= Duration.ofMinutes(AlarmPlanner.LATE_LIMIT_MINUTES).toMillis()

    private fun startIfNotRinging(spec: RingSpec?) {
        if (spec != null && ringing.state.value == AlarmRinging.State.Idle) engine.startRing(spec)
    }

    private fun keepScreenOnWhileRinging() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ringing.state.collect { state ->
                    if (state is AlarmRinging.State.Ringing) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
    }

    /** Opens the Islamic Center once the phone is unlocked: it shows the user's own reading. */
    private fun openIslamic(destination: String) {
        val open = {
            startActivity(NoorScreens.islamic(this, destination))
            finish()
        }
        val keyguard = getSystemService<KeyguardManager>()
        if (keyguard?.isKeyguardLocked == true) {
            keyguard.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = open()
                },
            )
        } else {
            open()
        }
    }
}
