package com.noor.launcher.feature.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.controls.Brightness
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultAppsResolver
import com.noor.launcher.core.testing.FakeDeviceControls
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeMediaControls
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ControlCenterSettingsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val camera = testApp("com.phone.camera", "Camera")
    private val calculator = testApp("com.phone.calculator", "Calculator")
    private val clock = testApp("com.phone.clock", "Clock")
    private val calendar = testApp("com.phone.calendar", "Calendar")
    private val notes = testApp("com.example.notes", "Notes")
    private val quran = testApp("com.example.quran", "Quran")

    private val settings = FakeSettingsRepository()
    private val apps = FakeAppsRepository(listOf(camera, calculator, clock, calendar, notes, quran))
    private val hidden = FakeHiddenAppsRepository()
    private val controls = FakeDeviceControls(brightness = Brightness(canWrite = false))
    private val media = FakeMediaControls(access = false)

    private fun viewModel() = ControlCenterSettingsViewModel(
        settingsRepository = settings,
        apps = apps,
        hidden = hidden,
        defaultApps = FakeDefaultAppsResolver(controlCenter = listOf(camera, calculator, clock, calendar).map { it.packageName }),
        controls = controls,
        media = media,
        io = Dispatchers.Unconfined,
    )

    private suspend fun chosen() = settings.settings.first().controlCenter.quickApps

    @Test
    fun `NOOR's choice shows until the user picks, and the first pick changes only that app`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val start = awaitUntil { it.quickApps.size == 4 }
            assertThat(start.customQuickApps).isFalse()
            assertThat(start.quickApps).containsExactly(camera, calculator, clock, calendar).inOrder()

            vm.toggle(calculator)
            val picked = awaitUntil { it.customQuickApps }
            assertThat(picked.quickApps).containsExactly(camera, clock, calendar).inOrder()
            assertThat(chosen()).containsExactly(camera.key, clock.key, calendar.key).inOrder()

            vm.toggle(quran)
            assertThat(awaitUntil { quran in it.quickApps }.quickApps).containsExactly(camera, clock, calendar, quran).inOrder()
        }
    }

    @Test
    fun `four at most, and the user may keep none`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val start = awaitUntil { it.quickApps.size == 4 }
            vm.toggle(notes)
            // Full: nothing more goes in.
            assertThat(chosen()).isNull()

            var last = start
            listOf(camera, calculator, clock, calendar).forEach { app ->
                vm.toggle(app)
                last = awaitUntil { app !in it.quickApps }
            }
            assertThat(last.customQuickApps).isTrue()
            assertThat(last.quickApps).isEmpty()
            assertThat(chosen()).isEmpty()

            vm.restoreNoorChoice()
            assertThat(awaitUntil { !it.customQuickApps }.quickApps).hasSize(4)
            assertThat(chosen()).isNull()
        }
    }

    @Test
    fun `hidden apps can neither show nor be picked`() = runTest {
        hidden.hide(notes.key)
        hidden.hide(clock.key)
        val vm = viewModel()
        vm.uiState.test {
            val state = awaitUntil { it.apps.isNotEmpty() && it.quickApps.isNotEmpty() }
            assertThat(state.apps).containsNoneOf(notes, clock)
            assertThat(state.quickApps).containsExactly(camera, calculator, calendar).inOrder()
        }
    }

    @Test
    fun `what the user allowed in Android's settings is read again on return`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val before = awaitUntil { it.apps.isNotEmpty() }
            assertThat(before.mediaAccess).isFalse()
            assertThat(before.canWriteSettings).isFalse()

            media.access = true
            controls.brightnessState.value = Brightness(canWrite = true)
            vm.refresh()
            val after = awaitUntil { it.mediaAccess }
            assertThat(after.canWriteSettings).isTrue()
        }
    }

    @Test
    fun `the page names the gestures that open the Control Center`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitUntil { it.openedBy.isNotEmpty() }.openedBy).containsExactly(HomeGesture.TWO_FINGER_SWIPE_DOWN)
            settings.update { it.copy(gestures = it.gestures.copy(doubleTap = GestureAction.OpenControlCenter, twoFingerSwipeDown = GestureAction.None)) }
            assertThat(awaitUntil { HomeGesture.DOUBLE_TAP in it.openedBy }.openedBy).containsExactly(HomeGesture.DOUBLE_TAP)
        }
    }
}
