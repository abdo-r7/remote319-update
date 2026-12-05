package com.noor.launcher.core.data

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.data.controls.QuickApps
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.testing.testApp
import org.junit.Test

class QuickAppsTest {
    private val camera = testApp("com.phone.camera", "Camera")
    private val calculator = testApp("com.phone.calculator", "Calculator")
    private val clock = testApp("com.phone.clock", "Clock")
    private val calendar = testApp("com.phone.calendar", "Calendar")
    private val notes = testApp("com.example.notes", "Notes")
    private val workCamera = testApp("com.phone.camera", "Camera", userSerial = 10)
    private val catalog = AppCatalog(listOf(workCamera, camera, calculator, clock, calendar, notes), isLoaded = true)
    private val defaults = listOf(camera, calculator, clock, calendar).map { it.packageName }

    @Test
    fun `with no choice made, NOOR's choice is the phone's own apps, in the personal profile`() {
        val apps = QuickApps.resolve(null, defaults, catalog, hidden = emptySet())
        assertThat(apps).containsExactly(camera, calculator, clock, calendar).inOrder()
    }

    @Test
    fun `a phone without some of them shows the ones it has`() {
        val apps = QuickApps.resolve(null, listOf("com.phone.camera", "com.missing.calculator", "com.phone.clock"), catalog, emptySet())
        assertThat(apps).containsExactly(camera, clock).inOrder()
    }

    @Test
    fun `the user's picks keep their order, and an uninstalled pick just drops out`() {
        val gone = AppKey("com.removed.app", "com.removed.app.Main", 0)
        val apps = QuickApps.resolve(listOf(notes.key, gone, camera.key), defaults, catalog, emptySet())
        assertThat(apps).containsExactly(notes, camera).inOrder()
    }

    @Test
    fun `choosing none shows none, and hidden apps never show`() {
        assertThat(QuickApps.resolve(emptyList(), defaults, catalog, emptySet())).isEmpty()
        assertThat(QuickApps.resolve(null, defaults, catalog, hidden = setOf(calculator.key))).containsExactly(camera, clock, calendar).inOrder()
        assertThat(QuickApps.resolve(listOf(notes.key, clock.key), defaults, catalog, hidden = setOf(notes.key))).containsExactly(clock)
    }

    @Test
    fun `four at most`() {
        val picks = listOf(notes, camera, calculator, clock, calendar).map { it.key }
        assertThat(QuickApps.resolve(picks, defaults, catalog, emptySet())).hasSize(4)
    }

    @Test
    fun `a tap removes an app that is in, and adds one at the end while there is room`() {
        val shown = listOf(camera, calculator, clock, calendar).map { it.key }
        // Full: nothing more goes in, but any app comes out.
        assertThat(QuickApps.toggle(shown, notes.key)).isEqualTo(shown)
        val three = QuickApps.toggle(shown, calculator.key)
        assertThat(three).containsExactly(camera.key, clock.key, calendar.key).inOrder()
        assertThat(QuickApps.toggle(three, notes.key)).containsExactly(camera.key, clock.key, calendar.key, notes.key).inOrder()
        assertThat(QuickApps.toggle(emptyList(), notes.key)).containsExactly(notes.key)
    }
}
