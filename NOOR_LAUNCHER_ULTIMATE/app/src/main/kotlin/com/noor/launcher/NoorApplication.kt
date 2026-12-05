package com.noor.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.StrictMode
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.alarm.AlarmEngine
import com.noor.launcher.core.data.alarm.AlarmNotifier
import com.noor.launcher.core.data.alarm.DirectBoot
import com.noor.launcher.core.data.apps.PackageJanitor
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.islamic.IslamicShortcuts
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltAndroidApp
class NoorApplication : Application() {

    @Inject lateinit var packageJanitor: PackageJanitor

    @Inject @field:ApplicationScope
    lateinit var appScope: CoroutineScope

    @Inject @field:IoDispatcher
    lateinit var io: CoroutineDispatcher

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var prayerAlerts: PrayerAlertScheduler
    @Inject lateinit var prayerNotifier: PrayerNotifier
    @Inject lateinit var alarmEngine: AlarmEngine
    @Inject lateinit var alarmNotifier: AlarmNotifier

    private val unlockedWorkStarted = AtomicBoolean(false)

    override fun onCreate() {
        if (BuildConfig.DEBUG) {
            // Debug builds log (never crash on) main-thread disk/network access and leaks, so
            // jank sources are caught during development: unclosed files and databases, screens
            // kept after they closed, and receivers or services never unregistered.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .detectActivityLeaks()
                    .detectLeakedRegistrationObjects()
                    .penaltyLog()
                    .build(),
            )
        }
        super.onCreate()
        // Channels live in the system, not in NOOR's storage: safe before the first unlock.
        appScope.launch(io) { alarmNotifier.ensureChannels() }
        // After a restart, an alarm can start NOOR before the phone is unlocked (Direct Boot).
        // Its settings, apps and shortcuts are in storage that opens with the first unlock, so
        // the work that reads them waits for it.
        if (DirectBoot.isUnlocked(this)) startUnlockedWork() else startAfterUnlock()
    }

    private fun startUnlockedWork() {
        if (!unlockedWorkStarted.compareAndSet(false, true)) return
        packageJanitor.start()
        appScope.launch(io) { IslamicShortcuts.publish(this@NoorApplication) }
        appScope.launch(io) {
            prayerNotifier.ensureChannels()
            // The next prayer alert follows the settings: location, method, offsets and the
            // alerts themselves. Set once at start too (after an update or a process restart).
            settingsRepository.settings.map { it.prayer }.distinctUntilChanged().collectLatest { prayerAlerts.reschedule() }
        }
        appScope.launch(io) {
            // The alarms follow their settings, the prayer times they are set around, and the
            // numerals and clock their notifications are written in.
            settingsRepository.settings
                .map { AlarmInputs(it.alarms, it.prayer, it.appearance.numerals, it.appearance.use24HourClock) }
                .distinctUntilChanged()
                .collectLatest { alarmEngine.reschedule() }
        }
    }

    private fun startAfterUnlock() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                runCatching { unregisterReceiver(this) }
                startUnlockedWork()
            }
        }
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Unlocked between the check and the registration: the broadcast is already gone.
        if (DirectBoot.isUnlocked(this)) startUnlockedWork()
    }

    private data class AlarmInputs(
        val alarms: AlarmSettings,
        val prayer: PrayerSettings,
        val numerals: NumeralStyle,
        val use24HourClock: Boolean?,
    )
}
