package com.noor.launcher.feature.ai

import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.NoorAssistant
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.NoorTools
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ChatRole
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyCipher
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.DiskIslamicAssets
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The chat's state over a real conversation store and NOOR's own answers (the online assistant is off). */
@RunWith(RobolectricTestRunner::class)
class NoorAiViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
    private val time = FakeTimeSource()
    private val hijri = JavaTimeHijriConverter()
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val settings = FakeSettingsRepository(NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN)))
    private val quran = AssetQuranRepository(DiskIslamicAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
    private val whatsapp = testApp("com.whatsapp", "WhatsApp")
    private val tasks = FakeTasksRepository()
    private val tools = FakeSmartToolsRepository()
    private val actions = FakeAppActions()
    private val local = LocalAssistant(
        context, quran, AssetAdhkarRepository(DiskIslamicAssets, Dispatchers.Unconfined),
        PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), hijri,
        FakeAppsRepository(listOf(whatsapp)), FakeHiddenAppsRepository(), tasks, tools, FakeBatteryStatus(), settings, time,
    )
    private val store = ConversationStore(db.aiDao(), time, context)
    private val attachments = Attachments(context, store)
    private val keys = ApiKeyStore(context, PlainCipher)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Nothing here goes online: the client points nowhere and the online assistant is off.
    private val assistant = NoorAssistant(
        context, local, store, attachments, keys, settings, ClaudeClient("http://127.0.0.1:9") { },
        NoorTools(local, quran), hijri, time, scope,
    )
    // Made once the test's main dispatcher is in place (the rule runs after the fields are set):
    // the view model's scope takes the main dispatcher it finds when it is first used.
    private val vm by lazy { NoorAiViewModel(assistant, store, attachments, keys, settings, tasks, tools, actions, time, SavedStateHandle(), scope) }
    private val screen = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The screen collects the state; so does the test, for as long as it runs. */
    @Before
    fun show() {
        screen.launch { vm.uiState.collect { } }
    }

    @After
    fun close() {
        screen.cancel()
        scope.cancel()
        db.close()
        File(context.filesDir, "ai").deleteRecursively()
        File(context.noBackupFilesDir, "ai").deleteRecursively()
    }

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(TIMEOUT_MS) { block() } }

    private fun answered(count: Int = 1) = await {
        vm.uiState.first { state -> state.working == null && state.messages.count { it.role == ChatRole.ASSISTANT } >= count }
    }

    @Test
    fun `a question is answered in a conversation of its own`() {
        vm.send("٢:٢٥٥")
        val state = answered()
        assertThat(state.conversationId).isNotNull()
        assertThat(state.messages.map { it.role }).containsExactly(ChatRole.USER, ChatRole.ASSISTANT).inOrder()
        assertThat(state.messages.first().text).isEqualTo("٢:٢٥٥")
        assertThat(state.asked).isNull()
    }

    @Test
    fun `the next question goes on in the same conversation`() {
        vm.send("٢:٢٥٥")
        val first = answered()
        vm.send("سورة الإخلاص")
        val second = answered(count = 2)
        assertThat(second.conversationId).isEqualTo(first.conversationId)
        assertThat(second.messages).hasSize(4)
    }

    @Test
    fun `a question from search or a widget starts a new conversation`() {
        vm.send("٢:٢٥٥")
        val first = answered()
        vm.ask("سورة الإخلاص")
        val second = await { vm.uiState.first { it.conversationId != first.conversationId && it.working == null && it.messages.size == 2 } }
        assertThat(second.messages.first().text).isEqualTo("سورة الإخلاص")
        assertThat(await { store.conversations.first() }).hasSize(2)
    }

    @Test
    fun `a conversation left over half an hour ago gives way to a new one`() {
        vm.send("٢:٢٥٥")
        val first = answered()
        time.advanceMinutes(10)
        vm.onShown()
        await { delay(SETTLE_MS) }
        assertThat(vm.uiState.value.conversationId).isEqualTo(first.conversationId)

        time.advanceMinutes(25)
        vm.onShown()
        val fresh = await { vm.uiState.first { it.conversationId == null } }
        assertThat(fresh.messages).isEmpty()
        // The old conversation is kept, in the list.
        assertThat(await { store.conversations.first() }.map { it.id }).containsExactly(first.conversationId)
    }

    @Test
    fun `deleting the conversation on screen leaves a new one`() {
        vm.send("٢:٢٥٥")
        val id = answered().conversationId!!
        vm.delete(id)
        assertThat(await { vm.uiState.first { it.conversationId == null } }.messages).isEmpty()
        assertThat(await { store.conversations.first { it.isEmpty() } }).isEmpty()
    }

    @Test
    fun `an app asked for is opened while its conversation is on screen`() {
        val opened = scope.async(start = CoroutineStart.UNDISPATCHED) { withTimeout(TIMEOUT_MS) { vm.performs.first() } }
        vm.send("افتح واتساب")
        assertThat(runBlocking { opened.await() }).isEqualTo(Target.LaunchApp(whatsapp.key.flatten()))
    }

    @Test
    fun `a tool is added to Smart Tools once, at its medium size`() {
        val notice = scope.async(start = CoroutineStart.UNDISPATCHED) { withTimeout(TIMEOUT_MS) { vm.notice.first() } }
        vm.addTool(NoorWidgetKind.AI.id)
        assertThat(runBlocking { notice.await() }).isEqualTo(ChatNotice.TOOL_ADDED)
        await { vm.uiState.first { NoorWidgetKind.AI.id in it.addedTools } }
        vm.addTool(NoorWidgetKind.AI.id)
        vm.addTool("no-such-tool")
        await { delay(SETTLE_MS) }
        assertThat(tools.current).containsExactly(SmartWidget.Noor(tools.current.single().id, NoorWidgetKind.AI, WidgetSize.MEDIUM))
    }

    @Test
    fun `an app that is gone is not opened and NOOR says so`() {
        val notice = scope.async(start = CoroutineStart.UNDISPATCHED) { withTimeout(TIMEOUT_MS) { vm.notice.first() } }
        actions.launchSucceeds = false
        assertThat(vm.launchApp(whatsapp.key.flatten())).isFalse()
        assertThat(runBlocking { notice.await() }).isEqualTo(ChatNotice.APP_MISSING)
        assertThat(vm.launchApp("not an app")).isFalse()

        actions.launchSucceeds = true
        assertThat(vm.launchApp(whatsapp.key.flatten())).isTrue()
        assertThat(actions.launched).containsExactly(whatsapp.key)
    }

    @Test
    fun `with the online assistant off the chat says so and offers no files`() {
        val state = await { vm.uiState.first { it.loaded } }
        assertThat(state.cloud).isEqualTo(CloudReadiness.OFF)
    }

    private object PlainCipher : KeyCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.copyOf()
        override fun decrypt(sealed: ByteArray): ByteArray = sealed.copyOf()
        override fun forget() = Unit
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val SETTLE_MS = 400L
    }
}
