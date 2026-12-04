package com.noor.launcher.feature.appdrawer

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeHomeLayoutRepository
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class AppLibraryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val time = FakeTimeSource()
    private val now = time.now().toInstant().toEpochMilli()
    private val quran = testApp("com.quran", "القرآن", AppCategory.ISLAMIC, installedAt = now - 2 * 86_400_000L)
    private val bank = testApp("com.bank", "Bank", AppCategory.SHOPPING_FINANCE, installedAt = now - 90 * 86_400_000L)
    private val chat = testApp("com.chat", "Chat", AppCategory.SOCIAL, installedAt = now - 90 * 86_400_000L)
    private val apps = FakeAppsRepository(listOf(quran, bank, chat))
    private val hidden = FakeHiddenAppsRepository()
    private val usage = FakeUsageRepository()
    private val history = FakeSearchHistoryRepository()
    private val layout = FakeHomeLayoutRepository()
    private val actions = FakeAppActions()

    private fun viewModel(settings: FakeSettingsRepository = FakeSettingsRepository()) =
        AppLibraryViewModel(apps, hidden, usage, settings, layout, actions, history, time, HomeGrid())

    @Test
    fun `hidden apps are left out of every list`() = runTest {
        hidden.hide(bank.key)
        val vm = viewModel()
        vm.onQueryChange("bank")
        vm.uiState.test {
            val state = awaitUntil { !it.isLoading && it.query == "bank" }
            assertThat(state.categories.flatMap { it.apps }).containsExactly(quran, chat)
            assertThat(state.letters.flatMap { it.apps }).doesNotContain(bank)
            assertThat(state.results).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a recently installed app is marked new`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitUntil { !it.isLoading }.newApps).containsExactly(quran.key)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `launching from a search records the query, Go opens the top result`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.onQueryChange("cha")
            awaitUntil { it.results == listOf(chat) }
            assertThat(vm.launchTopResult(null)).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(actions.launched).containsExactly(chat.key)
        assertThat(history.recent(5).first()).containsExactly("cha")
    }

    @Test
    fun `recent apps are hidden when usage history is off`() = runTest {
        usage.recordLaunch(chat.key)
        val off = viewModel(FakeSettingsRepository(NoorSettings(privacy = PrivacySettings(recordUsageForSuggestions = false))))
        off.uiState.test {
            assertThat(awaitUntil { !it.isLoading }.recents).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
        val on = viewModel()
        on.uiState.test {
            assertThat(awaitUntil { it.recents.isNotEmpty() }.recents).containsExactly(chat)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `closing the library resets the query and the open category`() = runTest {
        val vm = viewModel()
        vm.onQueryChange("x")
        vm.expand(AppCategory.SOCIAL)
        vm.reset()
        vm.uiState.test {
            val state = awaitUntil { !it.isLoading }
            assertThat(state.query).isEmpty()
            assertThat(state.expandedCategory).isNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `adding to a full dock is reported`() = runTest {
        layout.seedDockIfEmpty(listOf(testApp("a").key, testApp("b").key, testApp("c").key, testApp("d").key))
        val vm = viewModel()
        vm.libraryEvents.test {
            vm.addToDock(quran)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.DockFull)
            vm.addToHome(quran)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.AddedToHome(quran.label))
        }
    }
}
