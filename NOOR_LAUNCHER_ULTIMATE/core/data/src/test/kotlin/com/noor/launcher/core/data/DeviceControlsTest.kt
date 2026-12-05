package com.noor.launcher.core.data

import android.app.AppOpsManager
import android.app.Application
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.telephony.TelephonyManager
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.AndroidDeviceControls
import com.noor.launcher.core.data.controls.AndroidMediaControls
import com.noor.launcher.core.data.controls.AndroidTorch
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.data.controls.ControlPage
import com.noor.launcher.core.data.controls.ControlPages
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.WifiState
import com.noor.launcher.core.testing.FakeDeviceConditions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSubscriptionManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceControlsTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val conditions = FakeDeviceConditions()
    private val controls = AndroidDeviceControls(context, conditions)

    private fun allowSystemSettings(allowed: Boolean) {
        shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode(
            AppOpsManager.OPSTR_WRITE_SETTINGS,
            Process.myUid(),
            context.packageName,
            if (allowed) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_ERRORED,
        )
    }

    @Test
    fun `connectivity reads airplane mode, Wi-Fi, Bluetooth and mobile data`() = runTest {
        Settings.Global.putInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        @Suppress("DEPRECATION") // Robolectric's way to turn Wi-Fi on for the test; NOOR itself never switches it.
        context.getSystemService(WifiManager::class.java).isWifiEnabled = true
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        ShadowSubscriptionManager.setDefaultDataSubscriptionId(3)
        val telephony = context.getSystemService(TelephonyManager::class.java)
        shadowOf(telephony).setTelephonyManagerForSubscriptionId(3, telephony)
        shadowOf(telephony).setSimState(TelephonyManager.SIM_STATE_READY)
        shadowOf(telephony).setDataEnabled(true)

        val now = controls.connectivity.first()
        assertThat(now.airplane).isTrue()
        assertThat(now.wifi).isEqualTo(WifiState.ON)
        assertThat(now.bluetooth).isTrue()
        assertThat(now.mobileData).isTrue()
    }

    @Test
    fun `no SIM ready means no mobile data tile state, not a false off`() = runTest {
        ShadowSubscriptionManager.setDefaultDataSubscriptionId(-1)
        assertThat(controls.connectivity.first().mobileData).isNull()
    }

    @Test
    fun `switches read location, battery saver and rotation lock`() = runTest {
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        conditions.setPowerSave(true)
        Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        val now = controls.switches.first()
        assertThat(now.location).isTrue()
        assertThat(now.batterySaver).isTrue()
        assertThat(now.rotationLocked).isTrue()
    }

    @Test
    fun `brightness and rotation change only with Modify system settings access`() = runTest {
        allowSystemSettings(false)
        assertThat(controls.brightness.first().canWrite).isFalse()
        assertThat(controls.setBrightness(200)).isFalse()
        assertThat(controls.setRotationLocked(true)).isFalse()

        allowSystemSettings(true)
        assertThat(controls.setBrightness(400)).isTrue()
        assertThat(controls.setAutoBrightness(true)).isTrue()
        val now = controls.brightness.first()
        assertThat(now.canWrite).isTrue()
        assertThat(now.level).isEqualTo(Brightness.MAX_LEVEL)
        assertThat(now.auto).isTrue()
        assertThat(controls.setRotationLocked(true)).isTrue()
        assertThat(Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION)).isEqualTo(0)
    }

    @Test
    fun `media volume is set within the stream's range`() = runTest {
        val audio = context.getSystemService(AudioManager::class.java)
        assertThat(controls.setVolume(99)).isTrue()
        val now = controls.volume.first()
        assertThat(now.index).isEqualTo(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        assertThat(now.fraction).isEqualTo(1f)
        assertThat(controls.setVolume(-3)).isTrue()
        assertThat(controls.volume.first().index).isEqualTo(audio.getStreamMinVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun `a scheduled dark theme is left to Android's page`() {
        val ui = context.getSystemService(android.app.UiModeManager::class.java)
        ui.nightMode = android.app.UiModeManager.MODE_NIGHT_AUTO
        assertThat(controls.setDarkTheme(true)).isFalse()
    }

    @Test
    fun `pages fall back from the panel to the full page, and panels are recognised`() {
        val wifi = ControlPages.intents(ControlPage.WIFI, context.packageName)
        assertThat(wifi.map { it.action }).containsExactly(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS).inOrder()
        assertThat(ControlPages.isPanel(wifi[0])).isTrue()
        assertThat(ControlPages.isPanel(wifi[1])).isFalse()
        val write = ControlPages.intents(ControlPage.WRITE_SETTINGS, context.packageName)
        assertThat(write[0].action).isEqualTo(Settings.ACTION_MANAGE_WRITE_SETTINGS)
        assertThat(write[0].data.toString()).isEqualTo("package:${context.packageName}")
        ControlPage.entries.forEach { page -> assertThat(ControlPages.intents(page, context.packageName)).isNotEmpty() }
    }

    @Test
    fun `the flashlight is the back camera's flash, and switches without a camera permission`() = runTest {
        val cameras = context.getSystemService(CameraManager::class.java)
        val front = ShadowCameraCharacteristics.newCameraCharacteristics().also {
            shadowOf(it).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
            shadowOf(it).set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_FRONT)
        }
        val back = ShadowCameraCharacteristics.newCameraCharacteristics().also {
            shadowOf(it).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
            shadowOf(it).set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_BACK)
        }
        shadowOf(cameras).addCamera("1", front)
        shadowOf(cameras).addCamera("0", back)
        val torch = AndroidTorch(context)

        assertThat(torch.state.first().available).isTrue()
        assertThat(torch.set(true)).isTrue()
        assertThat(shadowOf(cameras).getTorchMode("0")).isTrue()
        assertThat(torch.state.first().on).isTrue()
        assertThat(torch.toggle()).isTrue()
        ShadowLooper.idleMainLooper()
        assertThat(shadowOf(cameras).getTorchMode("0")).isFalse()
    }

    @Test
    fun `no flash, no flashlight`() = runTest {
        val torch = AndroidTorch(context)
        assertThat(torch.state.first().available).isFalse()
        assertThat(torch.set(true)).isFalse()
        assertThat(torch.toggle()).isFalse()
    }

    @Test
    fun `without notification access the media keys go to the app that played last`() = runTest {
        val media = AndroidMediaControls(context)
        assertThat(media.hasAccess()).isFalse()
        val now = media.nowPlaying.first()
        assertThat(now.detailed).isFalse()
        assertThat(now.title).isNull()

        assertThat(media.send(MediaCommand.NEXT)).isTrue()
        val keys = shadowOf(context.getSystemService(AudioManager::class.java)).dispatchedMediaKeyEvents
        assertThat(keys.map { it.keyCode to it.action }).containsExactly(
            KeyEvent.KEYCODE_MEDIA_NEXT to KeyEvent.ACTION_DOWN,
            KeyEvent.KEYCODE_MEDIA_NEXT to KeyEvent.ACTION_UP,
        ).inOrder()
        assertThat(media.playerIntent()).isNull()
    }

    @Test
    fun `the access page points at NOOR's own listener`() {
        val component = ComponentName(context.packageName, "com.noor.launcher.media.NoorMediaListener")
        shadowOf(context.packageManager).apply {
            addServiceIfNotPresent(component)
            addIntentFilterForService(component, IntentFilter(NotificationListenerService.SERVICE_INTERFACE))
        }
        val media = AndroidMediaControls(context)
        val pages = media.accessPages()
        assertThat(pages.map { it.action }).containsExactly(
            Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS,
            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
        ).inOrder()
        assertThat(pages[0].getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME)).isEqualTo(component.flattenToString())

        assertThat(media.hasAccess()).isFalse()
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(component, true)
        assertThat(media.hasAccess()).isTrue()
    }
}
