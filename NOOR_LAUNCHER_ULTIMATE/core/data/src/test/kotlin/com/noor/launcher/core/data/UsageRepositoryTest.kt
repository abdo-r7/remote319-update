package com.noor.launcher.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.usage.RoomUsageRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.testing.FakeTimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageRepositoryTest {
    private lateinit var db: NoorDatabase
    private val time = FakeTimeSource(ZonedDateTime.of(2026, 12, 1, 8, 0, 0, 0, ZoneId.of("Africa/Cairo")))
    private lateinit var repo: RoomUsageRepository

    private fun key(pkg: String) = AppKey(pkg, "$pkg.Main", 0)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), NoorDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomUsageRepository(db.usageDao(), db.launchEventDao(), time)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `recent apps are ordered by last launch`() = runTest {
        repo.recordLaunch(key("a"))
        time.advanceMinutes(1)
        repo.recordLaunch(key("b"))
        time.advanceMinutes(1)
        repo.recordLaunch(key("a"))
        assertThat(repo.recentApps(5).first().map { it.packageName }).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `an app opened at this hour on several days is suggested first`() = runTest {
        // "quran" is opened every morning around 08:00, "game" many times but only in the evening.
        repeat(3) { day ->
            time.set(ZonedDateTime.of(2026, 12, 1 + day, 8, 5, 0, 0, ZoneId.of("Africa/Cairo")))
            repo.recordLaunch(key("quran"))
            time.set(ZonedDateTime.of(2026, 12, 1 + day, 21, 0, 0, 0, ZoneId.of("Africa/Cairo")))
            repeat(3) { repo.recordLaunch(key("game")) }
        }
        time.set(ZonedDateTime.of(2026, 12, 4, 8, 30, 0, 0, ZoneId.of("Africa/Cairo")))
        assertThat(repo.suggestions(2).first().map { it.packageName }).containsExactly("quran", "game").inOrder()
    }

    @Test
    fun `launch events older than 28 days are deleted`() = runTest {
        repo.recordLaunch(key("old"))
        time.set(time.now().plusDays(29))
        repo.recordLaunch(key("new"))
        assertThat(db.launchEventDao().count()).isEqualTo(1)
    }

    @Test
    fun `forgetting a package and clearing remove history`() = runTest {
        repo.recordLaunch(key("a"))
        repo.recordLaunch(key("b"))
        repo.forgetPackage("a")
        assertThat(repo.recentApps(5).first().map { it.packageName }).containsExactly("b")
        repo.clear()
        assertThat(repo.recentApps(5).first()).isEmpty()
    }
}
