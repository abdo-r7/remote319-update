package com.noor.launcher.core.search

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.search.shortcuts.ShortcutsProvider
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeShortcutsRepository
import com.noor.launcher.core.testing.testApp
import com.noor.launcher.core.testing.testShortcut
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ShortcutsProviderTest {
    private val whatsapp = testApp("com.whatsapp", "واتساب", AppCategory.COMMUNICATION)
    private val bank = testApp("com.bank", "Bank")
    private val camera = testApp("com.camera", "الكاميرا")
    private val newChat = testShortcut(whatsapp, "new_chat", "محادثة جديدة")
    private val waCamera = testShortcut(whatsapp, "camera", "الكاميرا", longLabel = "تصوير وإرسال")
    private val transfer = testShortcut(bank, "transfer", "Transfer money")
    private val selfie = testShortcut(camera, "selfie", "سيلفي")

    private val hidden = FakeHiddenAppsRepository()
    private val repository = FakeShortcutsRepository(listOf(newChat, waCamera, transfer, selfie))
    private val provider = ShortcutsProvider(repository, FakeAppsRepository(listOf(whatsapp, bank, camera)), hidden)

    private suspend fun search(text: String) = provider.search(SearchQuery(text))

    @Test
    fun `a shortcut is found by its own name and opens as a shortcut of its app`() = runTest {
        val result = search("محادثة").single()
        assertThat(result.title).isEqualTo("محادثة جديدة")
        assertThat(result.subtitle).isEqualTo("واتساب")
        assertThat(result.app).isEqualTo(whatsapp.key)
        assertThat(result.target).isEqualTo(SearchTarget.Shortcut(newChat))
        assertThat(search("تصوير").single().id).isEqualTo("shortcut:${waCamera.key}")
    }

    @Test
    fun `results rank the exact name first, then the app's name with the shortcut's`() = runTest {
        val results = search("الكاميرا")
        assertThat(results.map { it.target }).containsExactly(SearchTarget.Shortcut(waCamera), SearchTarget.Shortcut(selfie)).inOrder()
        assertThat(results.map { it.rank }).containsExactly(MatchRank.EXACT, MatchRank.PREFIX).inOrder()
        // The app's name and the shortcut's name together.
        assertThat(search("واتساب محادثة").single().target).isEqualTo(SearchTarget.Shortcut(newChat))
    }

    @Test
    fun `nothing while NOOR is not the default home app`() = runTest {
        repository.available = false
        assertThat(search("محادثة")).isEmpty()
    }

    @Test
    fun `a hidden app's shortcuts stay hidden`() = runTest {
        hidden.hide(bank.key)
        assertThat(search("transfer")).isEmpty()
        assertThat(search("محادثة")).hasSize(1)
    }
}
