package com.noor.launcher.core.data

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.system.AccessibilityGestureService
import com.noor.launcher.core.data.system.SystemAction
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GestureServiceTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val gestures = AccessibilityGestureService(context)

    private class FakeConnection : AccessibilityGestureService.Connection {
        val actions = mutableListOf<Int>()
        var stopped = false
        override fun performGlobal(action: Int): Boolean {
            actions += action
            return true
        }
        override fun stop() {
            stopped = true
        }
    }

    @Test
    fun `nothing happens until Android connects the service`() {
        assertThat(gestures.isOn.value).isFalse()
        assertThat(gestures.perform(SystemAction.NOTIFICATIONS)).isFalse()
        assertThat(gestures.turnOff()).isFalse()
    }

    @Test
    fun `a connected service performs exactly the three global actions`() {
        val service = FakeConnection()
        gestures.attach(service)
        assertThat(gestures.isOn.value).isTrue()
        SystemAction.entries.forEach { assertThat(gestures.perform(it)).isTrue() }
        assertThat(service.actions).containsExactly(
            AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
        ).inOrder()
    }

    @Test
    fun `only the connected service can disconnect it`() {
        val first = FakeConnection()
        val second = FakeConnection()
        gestures.attach(first)
        gestures.attach(second)
        gestures.detach(first)
        assertThat(gestures.isOn.value).isTrue()
        gestures.perform(SystemAction.LOCK_SCREEN)
        assertThat(second.actions).containsExactly(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        assertThat(first.actions).isEmpty()
        gestures.detach(second)
        assertThat(gestures.isOn.value).isFalse()
        assertThat(gestures.perform(SystemAction.LOCK_SCREEN)).isFalse()
    }

    @Test
    fun `turning it off from NOOR asks the service to stop`() {
        val service = FakeConnection()
        gestures.attach(service)
        assertThat(gestures.turnOff()).isTrue()
        assertThat(service.stopped).isTrue()
    }

    @Test
    fun `the settings link opens accessibility settings, pointing at NOOR's service`() {
        val plain = gestures.settingsIntent()
        assertThat(plain.action).isEqualTo(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        assertThat(plain.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        assertThat(plain.hasExtra(":settings:fragment_args_key")).isFalse()

        val component = ComponentName(context.packageName, "com.noor.launcher.gestures.NoorGestureService")
        shadowOf(context.packageManager).apply {
            addServiceIfNotPresent(component)
            addIntentFilterForService(component, IntentFilter(AccessibilityService.SERVICE_INTERFACE))
        }
        val pointed = gestures.settingsIntent()
        assertThat(pointed.getStringExtra(":settings:fragment_args_key")).isEqualTo(component.flattenToString())
        assertThat(pointed.getBundleExtra(":settings:show_fragment_args")?.getString(":settings:fragment_args_key"))
            .isEqualTo(component.flattenToString())
    }

    @Test
    fun `the app info link opens NOOR's own page, for restricted settings`() {
        val intent = gestures.appInfoIntent()
        assertThat(intent.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(intent.data).isEqualTo(Uri.fromParts("package", context.packageName, null))
    }
}
