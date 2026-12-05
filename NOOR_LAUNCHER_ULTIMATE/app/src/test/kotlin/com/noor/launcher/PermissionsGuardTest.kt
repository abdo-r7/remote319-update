package com.noor.launcher

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element

/**
 * NOOR asks for few permissions and says why for each. This fails the build if the shipped
 * manifest gains one (a library can add its own), or if docs/PERMISSIONS.md stops naming one.
 */
class PermissionsGuardTest {
    private val manifest = File(System.getProperty("noor.releaseManifest") ?: error("Run through Gradle: it passes the release manifest."))

    private val requested: List<String> by lazy {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(manifest)
        val nodes = document.getElementsByTagName("uses-permission")
        (0 until nodes.length).map { nodes.item(it).attributes.getNamedItemNS(ANDROID, "name").nodeValue }
    }

    @Test
    fun `the app ships with exactly the permissions it documents`() {
        assertThat(requested).containsExactly(
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.REQUEST_DELETE_PACKAGES",
            // Prayer alerts and alarms, which are off until the user turns them on.
            "android.permission.POST_NOTIFICATIONS",
            // Exact alarms: SCHEDULE_EXACT_ALARM up to Android 12L, USE_EXACT_ALARM from 13 on.
            "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            // A ringing alarm only: its sound, screen and vibration, for ten minutes at most.
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
            "android.permission.USE_FULL_SCREEN_INTENT",
            "android.permission.VIBRATE",
            "android.permission.WAKE_LOCK",
            // Added by AndroidX Core; signature-protected, so only NOOR itself holds it.
            "com.noor.launcher.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            // NOOR AI: the online assistant, only once the user turns it on with their own key...
            "android.permission.INTERNET",
            // ...and voice input, asked for on the first tap of the microphone.
            "android.permission.RECORD_AUDIO",
            // Control Center: whether Wi-Fi, mobile data and Bluetooth are on (it switches none)...
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.BLUETOOTH",
            // ...and brightness and rotation, once the user allows it on Android's own page.
            "android.permission.WRITE_SETTINGS",
            // NOOR's lock: Android's own fingerprint and screen-lock prompt. Without it Android
            // refuses the prompt, so the lock depends on it being here.
            "android.permission.USE_BIOMETRIC",
        )
        // What NOOR says on its own screens: no storage, no background location, no service but a
        // ringing alarm's, and Do Not Disturb left as the user set it.
        assertThat(requested).containsNoneOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.QUERY_ALL_PACKAGES",
            "android.permission.ACCESS_NOTIFICATION_POLICY",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.DISABLE_KEYGUARD",
            // The Control Center switches no radio itself: Android's panels do.
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_ADMIN",
            "android.permission.READ_PHONE_STATE",
            "android.permission.CAMERA",
            "android.permission.MEDIA_CONTENT_CONTROL",
            "android.permission.WRITE_SECURE_SETTINGS",
            // The lock asks Android's prompt; it reads no fingerprint itself, and the old API is gone.
            "android.permission.USE_FINGERPRINT",
        )
        // Bluetooth's state needs a permission on Android 10 and 11 only.
        assertThat(maxSdk("android.permission.BLUETOOTH")).isEqualTo("30")
    }

    @Test
    fun `NOOR's two optional services can be bound by Android alone`() {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(manifest)
        val services = document.getElementsByTagName("service")
        val bound = (0 until services.length).map { services.item(it) as Element }
            .filter { it.getAttributeNS(ANDROID, "exported") == "true" }
            .associate { it.getAttributeNS(ANDROID, "name").substringAfterLast('.') to it.getAttributeNS(ANDROID, "permission") }
        assertThat(bound).containsExactly(
            "NoorGestureService", "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "NoorMediaListener", "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
        )
    }

    @Test
    fun `every permission is explained in the permissions document`() {
        val doc = File(manifest.findProjectRoot(), "docs/PERMISSIONS.md").readText()
        // Section 1 is the table of permissions NOOR asks for, each with why and when.
        val asked = doc.substringAfter("## 1.").substringBefore("## 2.")
        requested.forEach { permission ->
            assertWithMessage("docs/PERMISSIONS.md section 1 explains $permission").that(asked).contains(permission.substringAfterLast('.'))
        }
    }

    private fun maxSdk(permission: String): String? {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(manifest)
        val nodes = document.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .firstOrNull { it.getAttributeNS(ANDROID, "name") == permission }
            ?.getAttributeNS(ANDROID, "maxSdkVersion")?.ifEmpty { null }
    }

    private fun File.findProjectRoot(): File =
        generateSequence(absoluteFile.parentFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
