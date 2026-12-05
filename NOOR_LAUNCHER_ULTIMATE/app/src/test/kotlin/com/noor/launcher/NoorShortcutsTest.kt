package com.noor.launcher

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.feature.islamic.IslamicDestinations
import com.noor.launcher.feature.spaces.SpacesDestinations
import com.noor.launcher.islamic.IslamicActivity
import com.noor.launcher.islamic.IslamicShortcuts
import com.noor.launcher.spaces.SpacesActivity
import com.noor.launcher.spaces.SpacesShortcuts
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The shortcuts of NOOR's own icons. Android keeps one list per app, so the Islamic Center's and
 * the spaces' go out together: their ids must not collide, and each icon keeps within the four
 * shortcuts every launcher shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar")
class NoorShortcutsTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `the Islamic Center's and the spaces' shortcuts go out together, with distinct ids`() {
        val all = IslamicShortcuts.shortcuts(context) + SpacesShortcuts.shortcuts(context)
        assertThat(all.map { it.id }.toSet()).hasSize(all.size)
        all.groupBy { it.activity }.values.forEach { perIcon -> assertThat(perIcon.size).isAtMost(4) }
    }

    @Test
    fun `the spaces' shortcuts open driving mode first, then travel, entertainment and a new task`() {
        val spaces = SpacesShortcuts.shortcuts(context)
        assertThat(spaces.map { it.intent.getStringExtra(NoorScreens.EXTRA_SPACE) })
            .containsExactly(NoorSpace.DRIVING.id, NoorSpace.TRAVEL.id, NoorSpace.ENTERTAINMENT.id, SpacesDestinations.TASKS_NEW).inOrder()
        assertThat(spaces.last().shortLabel.toString()).isEqualTo("مهمة جديدة")
        spaces.forEach { assertThat(it.intent.component?.className).isEqualTo(SpacesActivity::class.java.name) }
        assertThat(spaces.first().shortLabel.toString()).isEqualTo("القيادة")
        assertThat(spaces.map { it.activity?.className }.toSet()).containsExactly("com.noor.launcher.SpacesLauncher")
    }

    @Test
    fun `the Islamic Center's shortcuts still open its own pages`() {
        IslamicShortcuts.shortcuts(context).forEach { assertThat(it.intent.component?.className).isEqualTo(IslamicActivity::class.java.name) }
    }

    /** A page a shortcut opens counts as that shortcut's use, however it was reached; other pages count as none. */
    @Test
    fun `each page a shortcut opens names that shortcut, so its use can be reported`() {
        IslamicShortcuts.shortcuts(context).forEach { shortcut ->
            assertThat(IslamicShortcuts.idFor(shortcut.intent.getStringExtra(IslamicActivity.EXTRA_DESTINATION))).isEqualTo(shortcut.id)
        }
        SpacesShortcuts.shortcuts(context).forEach { shortcut ->
            assertThat(SpacesShortcuts.idFor(shortcut.intent.getStringExtra(NoorScreens.EXTRA_SPACE))).isEqualTo(shortcut.id)
        }
        assertThat(IslamicShortcuts.idFor(IslamicDestinations.HUB)).isNull()
        assertThat(IslamicShortcuts.idFor(null)).isNull()
        assertThat(SpacesShortcuts.idFor(null)).isNull()
        assertThat(SpacesShortcuts.idFor(NoorSpace.TASKS.id)).isNull() // the tasks page; the shortcut adds a task
    }
}
