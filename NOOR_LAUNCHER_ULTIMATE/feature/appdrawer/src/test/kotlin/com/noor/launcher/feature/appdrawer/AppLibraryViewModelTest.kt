package com.noor.launcher.feature.appdrawer

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.home.HomeGrid
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppCategoryOverrides
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeHomeLayoutRepository
import com.noor.launcher.core.testing.FakeShortcutsRepository
import com.noor.launcher.core.testing.FakeSearchHistoryRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.FakeUsageRepository
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.testing.testShortcut
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.search.SearchEngine
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import kotlinx.coroutines.Dispatchers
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
    private val categories = FakeAppCategoryOverrides()
    private val shortcuts = FakeShortcutsRepository()

    /** Another source, answering from a fixed list. */
    private class Source(override val source: SearchSource, val results: List<SearchResult>) : SearchProvider {
        var prepared = 0
        override suspend fun search(query: SearchQuery) = results.filter { it.title.contains(query.text, ignoreCase = true) }
        override suspend fun prepare() {
            prepared++
        }
    }

    private fun setting(title: String, rank: MatchRank) =
        SearchResult("s:$title", SearchSource.SETTINGS, title, null, rank, SearchTarget.NoorSettings(title), SearchGlyph.SETTINGS)

    private val settingsSource = Source(
        SearchSource.SETTINGS,
        listOf(setting("Chat bubbles", MatchRank.PREFIX), setting("Banking", MatchRank.EXACT)),
    )

    private fun viewModel(settings: FakeSettingsRepository = FakeSettingsRepository()) = AppLibraryViewModel(
        apps, hidden, usage, settings, layout, actions, history, time, HomeGrid(), categories, shortcuts,
        SearchEngine(setOf(settingsSource), settings, Dispatchers.Unconfined),
    )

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
    fun `moving an app keeps the choice, and NOOR's own category removes it`() = runTest {
        val vm = viewModel()
        vm.libraryEvents.test {
            vm.setCategory(bank, AppCategory.PRODUCTIVITY)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.CategoryChanged("Bank", AppCategory.PRODUCTIVITY))
            assertThat(categories.current).containsExactly("com.bank", AppCategory.PRODUCTIVITY)

            // The automatic row names NOOR's category; choosing it by name is the same as "automatic".
            val moved = bank.copy(category = AppCategory.PRODUCTIVITY)
            vm.setCategory(moved, AppCategory.SHOPPING_FINANCE)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.CategoryChanged("Bank", AppCategory.SHOPPING_FINANCE))
            assertThat(categories.current).isEmpty()

            vm.setCategory(chat, AppCategory.COMMUNICATION)
            vm.setCategory(chat.copy(category = AppCategory.COMMUNICATION), null)
            assertThat(awaitItem().let { (it as LibraryEvent.CategoryChanged).category }).isEqualTo(AppCategory.COMMUNICATION)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.CategoryChanged("Chat", AppCategory.SOCIAL))
            assertThat(categories.current).isEmpty()
        }
    }

    @Test
    fun `an app's menu offers its shortcuts only while NOOR is the default home app`() = runTest {
        val newChat = testShortcut(chat, "new", "New chat")
        shortcuts.shortcuts = listOf(newChat, testShortcut(bank, "pay", "Pay"))
        val vm = viewModel()
        assertThat(vm.shortcutsFor(chat)).containsExactly(newChat)
        shortcuts.available = false
        assertThat(vm.shortcutsFor(chat)).isEmpty()
    }

    @Test
    fun `a shortcut that fails to start is reported`() = runTest {
        val newChat = testShortcut(chat, "new", "New chat")
        val vm = viewModel()
        vm.libraryEvents.test {
            vm.launchShortcut(newChat)
            shortcuts.launchSucceeds = false
            vm.launchShortcut(newChat)
            assertThat(awaitItem()).isEqualTo(LibraryEvent.LaunchFailed("New chat"))
        }
        assertThat(shortcuts.launched).containsExactly(newChat, newChat)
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
    fun `launching from a search records the query`() = runTest {
        val vm = viewModel()
        vm.onQueryChange("cha")
        vm.launch(chat, null, null)
        assertThat(actions.launched).containsExactly(chat.key)
        assertThat(history.recent(5).first()).containsExactly("cha")
    }

    @Test
    fun `other sources join the apps, and Go opens whatever is shown first`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            // "Cha": the app's name starts with it, as does a setting; apps win ties.
            vm.onQueryChange("Cha")
            val state = awaitUntil { it.searchBlocks.size == 2 }
            assertThat(state.searchBlocks.first()).isEqualTo(SearchBlock.Apps(listOf(chat)))
            assertThat(vm.topHit()).isEqualTo(TopHit.App(chat))

            // "Banking" names a setting exactly and no app: the setting comes first, and Go opens it.
            vm.onQueryChange("Banking")
            val banking = awaitUntil { it.query == "Banking" && it.searchBlocks.isNotEmpty() }
            assertThat(banking.results).isEmpty()
            val top = vm.topHit()
            assertThat((top as TopHit.Result).result.title).isEqualTo("Banking")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `opening the library reads ahead for the sources that are on`() = runTest {
        viewModel().onOpen()
        assertThat(settingsSource.prepared).isEqualTo(1)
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
