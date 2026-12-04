package com.noor.launcher.core.ai

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.ai.FakeClaude.Companion.end
import com.noor.launcher.core.ai.FakeClaude.Companion.error
import com.noor.launcher.core.ai.FakeClaude.Companion.start
import com.noor.launcher.core.ai.FakeClaude.Companion.text
import com.noor.launcher.core.ai.FakeClaude.Companion.thinking
import com.noor.launcher.core.ai.FakeClaude.Companion.toolUse
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.CloudFailure
import com.noor.launcher.core.ai.cloud.NoorPrompt
import com.noor.launcher.core.ai.cloud.NoorTools
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ChatMessage
import com.noor.launcher.core.ai.conversation.ChatOrigin
import com.noor.launcher.core.ai.conversation.ChatRole
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AiModel
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.DiskIslamicAssets
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** NOOR AI as a whole: on the phone first, online with the user's key, and what it keeps. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ar")
class NoorAssistantTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java).allowMainThreadQueries().build()
    private val time = FakeTimeSource()
    private val hijri = JavaTimeHijriConverter()
    private val cairo = PrayerLocation("القاهرة", 30.0444, 31.2357, "Africa/Cairo", LocationSource.CITY_LIST)
    private val online = AiSettings(cloudEnabled = true, consentVersion = AiSettings.CONSENT_VERSION)
    private val settings = FakeSettingsRepository(
        NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN), ai = online),
    )
    private val quran = AssetQuranRepository(DiskIslamicAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
    private val tasks = FakeTasksRepository()
    private val local = LocalAssistant(
        context, quran, AssetAdhkarRepository(DiskIslamicAssets, Dispatchers.Unconfined),
        PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), hijri,
        FakeAppsRepository(listOf(testApp("com.whatsapp", "WhatsApp"))), FakeHiddenAppsRepository(), tasks,
        FakeSmartToolsRepository(), FakeBatteryStatus(), settings, time,
    )
    private val api = FakeClaude()
    private val store = ConversationStore(db.aiDao(), time, context)
    private val cipher = FakeKeyCipher()
    private val keys = ApiKeyStore(context, cipher)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val assistant = NoorAssistant(
        context, local, store, Attachments(context, store), keys, settings, ClaudeClient(api.url) { },
        NoorTools(local, quran), hijri, time, scope,
    )

    @After
    fun close() {
        scope.cancel()
        api.close()
        db.close()
        File(context.noBackupFilesDir, "ai").deleteRecursively()
    }

    private fun withKey() = runBlocking { check(keys.save(KEY)) }

    private fun ask(text: String, conversation: Long? = null): Long = runBlocking {
        val id = conversation ?: store.create(text)
        assistant.answer(id, text, emptyList())
        id
    }

    private fun messages(id: Long): List<ChatMessage> = runBlocking { store.messages(id).first() }

    @Test
    fun `what NOOR understands is answered on the phone, never online`() {
        withKey()
        val id = ask("٢:٢٥٥")
        val (question, answer) = messages(id)
        assertThat(question.origin).isEqualTo(ChatOrigin.LOCAL)
        assertThat(answer.origin).isEqualTo(ChatOrigin.LOCAL)
        assertThat((answer.cards.single() as AnswerCard.Ayahs).from).isEqualTo(255)
        assertThat(api.requests).isEmpty()
    }

    @Test
    fun `with the online assistant off, NOOR says what it can do and how to turn it on`() = runBlocking {
        settings.update { it.copy(ai = AiSettings()) }
        withKey()
        val id = ask("ما الحكمة من الصيام؟")
        val answer = messages(id).last()
        assertThat(answer.actions.map { it.target }).contains(Target.AiSettings)
        assertThat(api.requests).isEmpty()
    }

    @Test
    fun `switched on and with a key, nothing is sent until the user accepts what is sent`() = runBlocking {
        // CONSENT_VERSION - 1: never accepted, or accepted before what is sent changed.
        settings.update { it.copy(ai = AiSettings(cloudEnabled = true, consentVersion = AiSettings.CONSENT_VERSION - 1)) }
        withKey()
        val id = ask("ما الحكمة من الصيام؟")
        assertThat(messages(id).last().actions.map { it.target }).contains(Target.AiSettings)
        assertThat(api.requests).isEmpty()
    }

    @Test
    fun `without a key nothing is sent even when the online assistant is on`() {
        val id = ask("ما الحكمة من الصيام؟")
        assertThat(messages(id).last().actions.map { it.target }).contains(Target.AiSettings)
        assertThat(api.requests).isEmpty()
    }

    @Test
    fun `a question goes online with the date on the phone and comes back in the next request unchanged`() {
        withKey()
        api.enqueue(FakeClaude.textReply("الصيام عبادة.", signature = "sig-first"), FakeClaude.textReply("نعم."))
        val id = ask("ما الحكمة من الصيام؟")
        ask("وضح أكثر", conversation = id)

        val first = api.requests[0].json()
        assertThat(first.getString("model")).isEqualTo(AiModel.OPUS.apiId)
        assertThat(first.getBoolean("stream")).isTrue()
        assertThat(first.getString("fallbacks")).isEqualTo("default")
        assertThat(api.requests[0].headers["anthropic-beta"]).isEqualTo("server-side-fallback-2026-07-01")
        assertThat(first.getJSONObject("output_config").getString("effort")).isEqualTo("low")
        assertThat(first.getJSONObject("cache_control").getString("type")).isEqualTo("ephemeral")
        val system = first.getJSONArray("system").getJSONObject(0)
        assertThat(system.getString("text")).isEqualTo(NoorPrompt.SYSTEM)
        assertThat(system.getJSONObject("cache_control").getString("type")).isEqualTo("ephemeral")
        for (absent in listOf("temperature", "top_p", "top_k", "thinking", "tool_choice")) assertThat(first.has(absent)).isFalse()
        val tools = first.getJSONArray("tools")
        assertThat((0 until tools.length()).all { tools.getJSONObject(it).getBoolean("eager_input_streaming") }).isTrue()

        val asked = first.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertThat(asked.getJSONObject(0).getString("text")).isEqualTo("[Phone: Thursday 3 December 2026, 10:22 · 23 Jumada al-Akhirah 1448 AH]")
        assertThat(asked.getJSONObject(1).getString("text")).isEqualTo("ما الحكمة من الصيام؟")

        val second = api.requests[1].json().getJSONArray("messages")
        assertThat(second.length()).isEqualTo(3)
        assertThat(second.getJSONObject(0).toString()).isEqualTo(first.getJSONArray("messages").getJSONObject(0).toString())
        val reply = second.getJSONObject(1)
        assertThat(reply.getString("role")).isEqualTo("assistant")
        assertThat(reply.getJSONArray("content").getJSONObject(0).toString())
            .isEqualTo("""{"type":"thinking","thinking":"","signature":"sig-first"}""")
        assertThat(reply.getJSONArray("content").getJSONObject(1).getString("text")).isEqualTo("الصيام عبادة.")
        assertThat(api.requests[0].json().getJSONArray("tools").toString()).isEqualTo(api.requests[1].json().getJSONArray("tools").toString())

        val shown = messages(id)
        assertThat(shown.map { it.role }).containsExactly(ChatRole.USER, ChatRole.ASSISTANT, ChatRole.USER, ChatRole.ASSISTANT).inOrder()
        assertThat(shown[1].text).isEqualTo("الصيام عبادة.")
        assertThat(shown.all { it.inContext && it.origin == ChatOrigin.CLOUD }).isTrue()
    }

    @Test
    fun `earlier answers NOOR gave on the phone are part of what the online assistant reads`() {
        withKey()
        api.enqueue(FakeClaude.textReply("هذه آية الكرسي."))
        val id = ask("آية الكرسي")
        ask("ما فضلها؟", conversation = id)
        val sent = api.requests.single().json().getJSONArray("messages")
        assertThat(sent.length()).isEqualTo(3)
        assertThat(sent.getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("text")).isEqualTo("آية الكرسي")
        assertThat(sent.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("text")).contains("(2:255)")
    }

    @Test
    fun `tools run on the phone, their results go back, and their cards come with the reply`() = runBlocking {
        withKey()
        api.enqueue(
            FakeClaude.Reply.Stream(
                listOf(start()) + thinking(0, "sig-t") + text(1, "سأعرضها.") +
                    toolUse(2, "toolu_1", "quran_ayahs", """{"surah": 1, """, """"from_ayah": 1, "to_ayah": 7}""") + end("tool_use"),
            ),
            FakeClaude.textReply("هذه سورة الفاتحة."),
        )
        val id = ask("اعرض لي سورة الفاتحة كاملة مع شرح بسيط")
        val second = api.requests[1].json().getJSONArray("messages")
        val toolTurn = second.getJSONObject(1).getJSONArray("content").getJSONObject(2)
        assertThat(toolTurn.getString("type")).isEqualTo("tool_use")
        assertThat(toolTurn.getJSONObject("input").getInt("to_ayah")).isEqualTo(7)
        val result = second.getJSONObject(2).getJSONArray("content").getJSONObject(0)
        assertThat(result.getString("tool_use_id")).isEqualTo("toolu_1")
        assertThat(result.has("is_error")).isFalse()
        assertThat(result.getString("content")).contains(quran.surah(1)[0].text)

        val answer = messages(id).last()
        assertThat(answer.text).isEqualTo("سأعرضها.\n\nهذه سورة الفاتحة.")
        val card = answer.cards.single() as AnswerCard.Ayahs
        assertThat(card.texts).isEqualTo(quran.surah(1).map { it.text })
        assertThat(answer.actions.single().target).isEqualTo(Target.Islamic("quran/1:1"))
    }

    @Test
    fun `a task added online is really added, and a broken tool input is never run`() = runBlocking {
        withKey()
        api.enqueue(
            FakeClaude.Reply.Stream(listOf(start()) + toolUse(0, "toolu_a", "tasks_add", """{"title": "شراء "الخبز"}""") + end("tool_use")),
            FakeClaude.Reply.Stream(listOf(start()) + toolUse(0, "toolu_b", "tasks_add", """{"title": "شراء الخبز"}""") + end("tool_use")),
            FakeClaude.textReply("أضفتها."),
        )
        ask("ذكرني اشتري الخبز بكرة الصبح")
        val retry = api.requests[1].json().getJSONArray("messages").getJSONObject(2).getJSONArray("content").getJSONObject(0)
        assertThat(retry.getBoolean("is_error")).isTrue()
        assertThat(JSONObject(retry.getString("content")).getString("INVALID_JSON")).isEqualTo("""{"title": "شراء "الخبز"}""")
        assertThat(tasks.current().map { it.title }).containsExactly("شراء الخبز")
        Unit
    }

    @Test
    fun `a declined question is left out of what the assistant reads later`() {
        withKey()
        api.enqueue(
            FakeClaude.Reply.Stream(listOf(start()) + text(0, "I") + end("refusal")),
            FakeClaude.textReply("أهلًا."),
        )
        val id = ask("سؤال مرفوض")
        val (question, reply) = messages(id)
        assertThat(question.inContext).isFalse()
        assertThat(reply.text).isEqualTo("عذرًا، لا أستطيع المساعدة في هذا الطلب.")
        assertThat(reply.inContext).isFalse()

        ask("ما الحكمة من الصيام؟", conversation = id)
        val sent = api.requests[1].json().getJSONArray("messages")
        assertThat(sent.length()).isEqualTo(1)
    }

    @Test
    fun `a failure leaves the question unanswered, and it can be answered again`() = runBlocking {
        withKey()
        api.enqueue(FakeClaude.Reply.Status(401, error("authentication_error")))
        val id = ask("ما الحكمة من الصيام؟")
        val failure = assistant.state.value.failure!!
        assertThat(failure.failure).isEqualTo(CloudFailure.BAD_KEY)
        val question = messages(id).single()
        assertThat(question.inContext).isFalse()
        assertThat(failure.questionId).isEqualTo(question.id)

        api.enqueue(FakeClaude.textReply("للتقوى."))
        assertThat(assistant.retry(id, question.id)).isTrue()
        withTimeout(10_000) { store.messages(id).first { it.size == 2 } }
        val (again, answer) = messages(id)
        assertThat(again.inContext).isTrue()
        assertThat(answer.text).isEqualTo("للتقوى.")
        assertThat(api.requests).hasSize(2)
        assertThat(api.requests[1].json().getJSONArray("messages").length()).isEqualTo(1)
    }

    @Test
    fun `stopping keeps what was written, marked as stopped, out of what the assistant reads`() = runBlocking {
        withKey()
        api.enqueue(FakeClaude.Reply.Stream(listOf(start()) + text(0, "بداية ", "الجواب", " والباقي"), hangAfter = 4))
        val id = assistant.send(null, "اشرح لي معنى الإحسان")
        withTimeout(10_000) { assistant.state.first { it.working?.reply == "بداية الجواب" } }
        assistant.stop()
        assertThat(assistant.state.value.working).isNull()
        val (question, partial) = messages(id)
        assertThat(question.inContext).isFalse()
        assertThat(partial.text).isEqualTo("بداية الجواب\n\n— توقّف الرد هنا.")
        assertThat(partial.inContext).isFalse()
    }

    @Test
    fun `the key is stored encrypted, outside backups, and shown masked`() = runBlocking {
        assertThat(keys.save("not a key")).isFalse()
        assertThat(keys.save(KEY)).isTrue()
        val file = File(context.noBackupFilesDir, "ai/key.bin")
        assertThat(file.exists()).isTrue()
        assertThat(file.readBytes().toString(Charsets.UTF_8)).doesNotContain("sk-ant")
        assertThat(keys.read()).isEqualTo(KEY)
        assertThat(keys.status.value).isEqualTo(KeyStatus.Stored("sk-ant-…WXYZ"))
        keys.clear()
        assertThat(file.exists()).isFalse()
        assertThat(cipher.forgotten).isTrue()
        assertThat(keys.read()).isNull()
        assertThat(keys.status.value).isEqualTo(KeyStatus.None)
    }

    @Test
    fun `deleting a conversation deletes its attached files`() = runBlocking {
        val id = store.create("ملف")
        val path = store.newAttachmentPath("pdf")
        store.attachmentFile(path).apply { parentFile?.mkdirs() }.writeText("%PDF-1.4")
        val placeholder = Attachments(context, store).placeholder(
            com.noor.launcher.core.ai.conversation.PendingAttachment(path, "report.pdf", Attachments.PDF),
        )
        store.appendUser(id, ChatOrigin.CLOUD, "لخص", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", org.json.JSONArray().put(placeholder))))
        assertThat(messages(id).single().attachments.single().name).isEqualTo("report.pdf")
        store.delete(id)
        assertThat(store.attachmentFile(path).exists()).isFalse()
        assertThat(store.exists(id)).isFalse()
    }

    @Test
    fun `titles are the first line of the first message, shortened at a word`() {
        assertThat(ConversationStore.titleFrom("  سؤال قصير  \nسطر ثان")).isEqualTo("سؤال قصير")
        val long = "كلمة ".repeat(30)
        val title = ConversationStore.titleFrom(long)
        assertThat(title.length).isAtMost(61)
        assertThat(title).endsWith("كلمة…")
    }

    private companion object {
        const val KEY = "sk-ant-api03-test-0000000000WXYZ"
    }
}
