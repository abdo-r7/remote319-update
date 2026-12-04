package com.noor.launcher.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.apps.AppCatalog
import com.noor.launcher.core.data.apps.RoomAppCategoryOverrides
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.database.entity.AppOverrideEntity
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppCategoryOverridesTest {
    private lateinit var db: NoorDatabase
    private lateinit var overrides: RoomAppCategoryOverrides

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NoorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        overrides = RoomAppCategoryOverrides(db.appOverrideDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `a choice is kept per package, replaced by the next one, and removed by automatic`() = runTest {
        overrides.set("com.bank", AppCategory.PRODUCTIVITY)
        overrides.set("com.chat", AppCategory.COMMUNICATION)
        overrides.set("com.bank", AppCategory.SHOPPING_FINANCE)
        assertThat(overrides.overrides.first())
            .containsExactly("com.bank", AppCategory.SHOPPING_FINANCE, "com.chat", AppCategory.COMMUNICATION)

        overrides.set("com.chat", null)
        assertThat(overrides.overrides.first()).containsExactly("com.bank", AppCategory.SHOPPING_FINANCE)
    }

    @Test
    fun `a stored category this version does not know is ignored, not guessed`() = runTest {
        db.appOverrideDao().upsert(AppOverrideEntity("com.old", "RETIRED"))
        db.appOverrideDao().upsert(AppOverrideEntity("com.none", null))
        db.appOverrideDao().upsert(AppOverrideEntity("com.quran", AppCategory.ISLAMIC.name))
        assertThat(overrides.overrides.first()).containsExactly("com.quran", AppCategory.ISLAMIC)
    }

    @Test
    fun `the catalog shows the chosen category and still knows NOOR's own`() {
        val quran = testApp("com.quran", "Quran")
        val quranWork = testApp("com.quran", "Quran", userSerial = 10)
        val chat = testApp("com.chat", "Chat", AppCategory.SOCIAL)
        val catalog = AppCatalog(listOf(quran, quranWork, chat), isLoaded = true)

        val moved = catalog.withCategoryOverrides(mapOf("com.quran" to AppCategory.ISLAMIC))

        // Every activity of the package moves, in both profiles; other apps keep theirs.
        assertThat(moved.apps.map { it.category })
            .containsExactly(AppCategory.ISLAMIC, AppCategory.ISLAMIC, AppCategory.SOCIAL).inOrder()
        assertThat(moved.apps.map { it.automaticCategory })
            .containsExactly(AppCategory.OTHER, AppCategory.OTHER, AppCategory.SOCIAL).inOrder()
        assertThat(moved.isLoaded).isTrue()
        assertThat(catalog.withCategoryOverrides(emptyMap())).isSameInstanceAs(catalog)
    }
}
