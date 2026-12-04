package com.noor.launcher

import android.app.Application
import android.os.StrictMode
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.data.apps.PackageJanitor
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.islamic.IslamicShortcuts
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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

    override fun onCreate() {
        if (BuildConfig.DEBUG) {
            // Debug builds log (never crash on) main-thread disk/network access and leaks, so
            // jank sources are caught during development.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
        }
        super.onCreate()
        packageJanitor.start()
        appScope.launch(io) { IslamicShortcuts.publish(this@NoorApplication) }
        appScope.launch(io) {
            prayerNotifier.ensureChannels()
            // The next prayer alert follows the settings: location, method, offsets and the
            // alerts themselves. Set once at start too (after an update or a process restart).
            settingsRepository.settings.map { it.prayer }.distinctUntilChanged().collectLatest { prayerAlerts.reschedule() }
        }
    }
}
