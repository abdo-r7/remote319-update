package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.apps.PackageJanitor
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeHomeLayoutRepository
import com.noor.launcher.core.testing.FakeUsageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PackageJanitorTest {
    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    @Test
    fun `an uninstalled package leaves the layout and the history`() = runTest {
        val apps = FakeAppsRepository()
        val layout = FakeHomeLayoutRepository()
        val usage = FakeUsageRepository()
        val installed = mutableSetOf("kept", "updated")
        layout.seedDockIfEmpty(listOf(key("gone"), key("kept"), key("updated")))
        usage.recordLaunch(key("gone"))
        usage.recordLaunch(key("updated"))
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        PackageJanitor(apps, layout, usage, { it in installed }, scope).start()

        installed.remove("gone")
        apps.emitChange("gone")
        apps.emitChange("updated") // an update: still installed, nothing is removed
        scope.cancel()

        assertThat(layout.snapshot.map { (it as com.noor.launcher.core.model.HomeItem.App).appKey.packageName })
            .containsExactly("kept", "updated")
        assertThat(usage.recentApps(5).first().map { it.packageName }).containsExactly("updated")
    }
}
