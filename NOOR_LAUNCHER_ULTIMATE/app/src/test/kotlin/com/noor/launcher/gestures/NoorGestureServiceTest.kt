package com.noor.launcher.gestures

import android.accessibilityservice.AccessibilityService
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.data.system.GestureService
import com.noor.launcher.core.data.system.SystemAction
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import javax.inject.Inject
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.w3c.dom.Element

/**
 * The accessibility service end to end: Android connecting it switches NOOR's gestures on, the
 * gestures' actions reach Android as global actions, and its shipped configuration asks for
 * nothing beyond that.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
class NoorGestureServiceTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject
    lateinit var gestures: GestureService

    @Before
    fun setUp() = hilt.inject()

    @Test
    fun `connecting the service turns NOOR's system gestures on, and they reach Android`() {
        assertThat(gestures.isOn.value).isFalse()
        val controller = Robolectric.buildService(NoorGestureService::class.java)
        val service = controller.create().get()
        service.onServiceConnected()
        assertThat(gestures.isOn.value).isTrue()

        assertThat(gestures.perform(SystemAction.NOTIFICATIONS)).isTrue()
        assertThat(gestures.perform(SystemAction.QUICK_SETTINGS)).isTrue()
        assertThat(gestures.perform(SystemAction.LOCK_SCREEN)).isTrue()
        assertThat(shadowOf(service).globalActionsPerformed).containsExactly(
            AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
        ).inOrder()

        controller.destroy()
        assertThat(gestures.isOn.value).isFalse()
        assertThat(gestures.perform(SystemAction.LOCK_SCREEN)).isFalse()
    }

    @Test
    fun `only Android can bind the service, and it asks for no events or screen content`() {
        val manifest = File(System.getProperty("noor.releaseManifest") ?: error("Run through Gradle: it passes the release manifest."))
        val services = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(manifest).getElementsByTagName("service")
        val accessibility = (0 until services.length).map { services.item(it) as Element }.filter { service ->
            val actions = service.getElementsByTagName("action")
            (0 until actions.length).any { (actions.item(it) as Element).getAttributeNS(ANDROID, "name") == AccessibilityService.SERVICE_INTERFACE }
        }
        assertThat(accessibility).hasSize(1)
        assertThat(accessibility.single().getAttributeNS(ANDROID, "permission")).isEqualTo("android.permission.BIND_ACCESSIBILITY_SERVICE")

        val root = generateSequence(manifest.absoluteFile.parentFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val config = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File(root, "app/src/main/res/xml/noor_gesture_service.xml")).documentElement
        assertThat(config.getAttributeNS(ANDROID, "canRetrieveWindowContent")).isEqualTo("false")
        assertThat(config.getAttributeNS(ANDROID, "isAccessibilityTool")).isEqualTo("false")
        listOf(
            "accessibilityEventTypes", "accessibilityFlags", "packageNames", "canRequestFilterKeyEvents",
            "canPerformGestures", "canRequestTouchExplorationMode", "canTakeScreenshot",
            "canRequestFingerprintGestures", "canControlMagnification", "canRequestEnhancedWebAccessibility",
        ).forEach { attribute ->
            assertWithMessage("noor_gesture_service.xml must not set $attribute").that(config.hasAttributeNS(ANDROID, attribute)).isFalse()
        }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
