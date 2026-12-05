package com.noor.launcher.core.model

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.net.URLClassLoader
import org.junit.Test

class GestureSettingsTest {
    @Test
    fun `every action survives being saved by its id`() {
        GestureAction.simpleActions.forEach { assertThat(GestureAction.fromId(it.id)).isEqualTo(it) }
        val app = GestureAction.LaunchApp(AppKey("com.example", "com.example.Main", 10))
        assertThat(GestureAction.fromId(app.id)).isEqualTo(app)
        assertThat(GestureAction.fromId("no_such_action")).isNull()
        assertThat(GestureAction.fromId(null)).isNull()
    }

    @Test
    fun `every action is offered now that the Control Center and the flashlight exist`() {
        assertThat(GestureAction.offered).containsExactlyElementsIn(GestureAction.simpleActions)
        assertThat(GestureAction.isOffered(GestureAction.LaunchApp(AppKey("a", "a.Main", 0)))).isTrue()
    }

    @Test
    fun `two fingers down open NOOR's Control Center, as the brief says, without the gesture service`() {
        val defaults = GestureSettings()
        assertThat(defaults.actionFor(HomeGesture.TWO_FINGER_SWIPE_DOWN)).isEqualTo(GestureAction.OpenControlCenter)
        listOf(GestureAction.OpenControlCenter, GestureAction.ToggleFlashlight).forEach {
            assertThat(it.needsGestureService).isFalse()
        }
    }

    @Test
    fun `the Islamic Center's pages are offered since they exist`() {
        listOf(GestureAction.OpenIslamicCenter, GestureAction.OpenQibla, GestureAction.OpenNightScreen).forEach {
            assertThat(GestureAction.isOffered(it)).isTrue()
            assertThat(it.needsGestureService).isFalse()
        }
    }

    @Test
    fun `NOOR's spaces and driving mode are offered since they exist, without the gesture service`() {
        listOf(GestureAction.OpenSpaces, GestureAction.OpenDrivingMode).forEach {
            assertThat(GestureAction.isOffered(it)).isTrue()
            assertThat(it.needsGestureService).isFalse()
            assertThat(GestureAction.fromId(it.id)).isEqualTo(it)
        }
        // Not set on any gesture by default: the user chooses where driving mode lives.
        val defaults = GestureSettings()
        HomeGesture.entries.forEach { assertThat(defaults.actionFor(it)).isNotIn(listOf(GestureAction.OpenSpaces, GestureAction.OpenDrivingMode)) }
    }

    @Test
    fun `swiping right opens Smart Tools and swiping left NOOR AI, as the brief says`() {
        val defaults = GestureSettings()
        assertThat(defaults.actionFor(HomeGesture.EDGE_SWIPE_RIGHT)).isEqualTo(GestureAction.OpenSmartTools)
        assertThat(defaults.actionFor(HomeGesture.EDGE_SWIPE_LEFT)).isEqualTo(GestureAction.OpenNoorAi)
        listOf(GestureAction.OpenSmartTools, GestureAction.OpenNoorAi).forEach {
            assertThat(GestureAction.isOffered(it)).isTrue()
            assertThat(it.needsGestureService).isFalse()
        }
    }

    @Test
    fun `no default leads to a feature that isn't built`() {
        val defaults = GestureSettings()
        HomeGesture.entries.forEach { assertThat(GestureAction.isOffered(defaults.actionFor(it))).isTrue() }
    }

    @Test
    fun `only notifications, Quick Settings and locking the screen need the gesture service`() {
        val needing = GestureAction.simpleActions.filter { it.needsGestureService }
        assertThat(needing).containsExactly(GestureAction.OpenNotifications, GestureAction.OpenQuickSettings, GestureAction.LockScreen)
        assertThat(GestureSettings().needsGestureService).isFalse()
        assertThat(GestureSettings(twoFingerSwipeDown = GestureAction.OpenQuickSettings).needsGestureService).isTrue()
    }

    @Test
    fun `each gesture keeps its own action`() {
        var settings = GestureSettings()
        val actions = GestureAction.offered + GestureAction.LaunchApp(AppKey("a", "a.Main", 0))
        HomeGesture.entries.forEachIndexed { i, gesture -> settings = settings.with(gesture, actions[i % actions.size]) }
        HomeGesture.entries.forEachIndexed { i, gesture -> assertThat(settings.actionFor(gesture)).isEqualTo(actions[i % actions.size]) }
    }

    @Test
    fun `the action lists are complete whichever class the JVM happens to load first`() {
        // A fresh class loader, so this runs whatever the other tests already loaded. The settings
        // reader touches an action object before the lists; with eager lists that order left a
        // null in them and every settings read crashed.
        val classpath = System.getProperty("java.class.path").split(File.pathSeparator).map { File(it).toURI().toURL() }
        URLClassLoader(classpath.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { loader ->
            Class.forName("com.noor.launcher.core.model.GestureAction\$None", true, loader)
            val companion = Class.forName("com.noor.launcher.core.model.GestureAction", true, loader).getField("Companion").get(null)
            for (getter in listOf("getSimpleActions", "getOffered")) {
                val list = companion.javaClass.getMethod(getter).invoke(companion) as List<*>
                assertThat(list).isNotEmpty()
                assertThat(list).doesNotContain(null)
            }
        }
    }
}
