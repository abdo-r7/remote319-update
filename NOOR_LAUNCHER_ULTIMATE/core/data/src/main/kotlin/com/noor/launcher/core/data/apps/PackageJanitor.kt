package com.noor.launcher.core.data.apps

import android.content.Context
import android.content.pm.PackageManager
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.data.home.HomeLayoutRepository
import com.noor.launcher.core.data.usage.UsageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Whether a package is still installed for this user. */
fun interface PackagePresence {
    fun isInstalled(packageName: String): Boolean
}

class PackageManagerPresence @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PackagePresence {
    override fun isInstalled(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}

/**
 * Removes every trace of an uninstalled app: its home/dock/folder entries and its local launch
 * history. Updates, (un)suspension and SD-card unmounts are ignored because the package is
 * still installed. Hidden-app choices are kept on purpose so a reinstalled app stays hidden.
 */
@Singleton
class PackageJanitor @Inject constructor(
    private val apps: AppsRepository,
    private val layout: HomeLayoutRepository,
    private val usage: UsageRepository,
    private val presence: PackagePresence,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private var job: Job? = null

    fun start() {
        if (job != null) return
        job = scope.launch {
            apps.packageChanges.collect { packageName ->
                if (!presence.isInstalled(packageName)) {
                    layout.removePackage(packageName)
                    usage.forgetPackage(packageName)
                }
            }
        }
    }
}
