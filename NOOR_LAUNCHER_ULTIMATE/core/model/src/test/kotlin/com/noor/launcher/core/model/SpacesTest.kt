package com.noor.launcher.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** NOOR's spaces: only the built ones show, and each keeps the id gestures and search save. */
class SpacesTest {
    @Test
    fun `every space survives being saved by its id, and the ids are distinct`() {
        NoorSpace.entries.forEach { assertThat(NoorSpace.fromId(it.id)).isEqualTo(it) }
        assertThat(NoorSpace.entries.map { it.id }.toSet()).hasSize(NoorSpace.entries.size)
        assertThat(NoorSpace.fromId("no_such_space")).isNull()
        assertThat(NoorSpace.fromId(null)).isNull()
    }

    @Test
    fun `only spaces that are built show, driving first, and no button leads to a planned one`() {
        assertThat(NoorSpace.shown).containsExactly(NoorSpace.DRIVING, NoorSpace.NIGHT_SCREEN, NoorSpace.TRAVEL, NoorSpace.ENTERTAINMENT, NoorSpace.TASKS).inOrder()
        NoorSpace.entries.filterNot { it.built }.forEach { assertThat(NoorSpace.shown).doesNotContain(it) }
    }

    @Test
    fun `the brief's spaces are all there, built or planned`() {
        assertThat(NoorSpace.entries.map { it.id }).containsAtLeast(
            "driving", "night_screen", "travel", "entertainment", "tasks", "maps_radar", "smart_home",
            "work_permits", "family", "health", "learning", "finance", "documents",
        )
    }

    @Test
    fun `driving mode starts with no app of its own choosing and keeps the screen on`() {
        val defaults = NoorSettings().driving
        assertThat(defaults.navigationApp).isNull()
        assertThat(defaults.mediaApp).isNull()
        assertThat(defaults.carApp).isNull()
        assertThat(defaults.keepScreenOn).isTrue()
    }
}
