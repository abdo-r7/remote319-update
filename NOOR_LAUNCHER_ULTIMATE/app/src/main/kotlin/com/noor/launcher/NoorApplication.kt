package com.noor.launcher

import android.app.Application
import android.os.StrictMode
import com.noor.launcher.core.data.apps.PackageJanitor
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NoorApplication : Application() {

    @Inject lateinit var packageJanitor: PackageJanitor

    override fun onCreate() {
        if (BuildConfig.DEBUG) {
            // Debug builds log (never crash on) main-thread disk/network access and leaks, so
            // jank sources are caught during development.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
        }
        super.onCreate()
        packageJanitor.start()
    }
}
