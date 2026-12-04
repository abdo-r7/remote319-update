package com.noor.launcher.core.ai

import android.content.Context
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.answer.LocalAnswer
import com.noor.launcher.core.ai.cloud.ClaudeApi
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.CloudException
import com.noor.launcher.core.ai.cloud.CloudFailure
import com.noor.launcher.core.ai.cloud.NoorPrompt
import com.noor.launcher.core.ai.cloud.NoorTools
import com.noor.launcher.core.ai.cloud.StreamedReply
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ChatOrigin
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.conversation.PendingAttachment
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.ai.local.NoorIntent
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.HijriNames
import com.noor.launcher.core.model.AiSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** What the assistant is doing while it answers, for the screen. */
enum class AssistantActivity { THINKING, WRITING, QURAN, ADHKAR, APPS, PAGES, TASKS, TOOLS }

/** An answer being written: [reply] so far, in conversation [conversationId]. */
data class Working(
    val conversationId: Long,
    val question: String,
    val reply: String,
    val activity: AssistantActivity,
    val online: Boolean,
)

/** The last question of [conversationId] ([questionId]) got no answer, because of [failure]. */
data class Failure(val conversationId: Long, val questionId: Long, val failure: CloudFailure)

data class AssistantState(val working: Working? = null, val failure: Failure? = null)

/** An app or page a reply opens, done by the screen showing the conversation. */
data class Perform(val conversationId: Long, val target: AnswerAction.Target)

/**
 * NOOR AI. A message is answered on the phone when NOOR understands it ([LocalAssistant]);
 * otherwise by the online assistant (Claude, with the user's own key) when the user turned it on,
 * accepted what it sends and added a key; otherwise NOOR says what it can do. Files always need
 * the online assistant.
 *
 * One answer at a time, in the app's scope, so closing the panel doesn't lose it.
 */
@Singleton
class NoorAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val local: LocalAssistant,
    private val store: ConversationStore,
    private val attachments: Attachments,
    private val keys: ApiKeyStore,
    private val settings: SettingsRepository,
    private val client: ClaudeClient,
    private val tools: NoorTools,
    private val hijri: HijriConverter,
    private val time: TimeSource,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private val _performs = MutableSharedFlow<Perform>(extraBufferCapacity = 4)

    /** Apps and pages to open, for the screen that is showing; dropped when none is. */
    val performs: SharedFlow<Perform> = _performs.asSharedFlow()

    private val sending = Mutex()
    private var job: Job? = null

    /**
     * Sends [text] with [files] in [conversationId] (a new conversation when null or gone) and
     * answers it in the background. Returns the conversation's id at once.
     */
    suspend fun send(conversationId: Long?, text: String, files: List<PendingAttachment> = emptyList()): Long = sending.withLock {
        val question = text.trim()
        require(question.isNotEmpty() || files.isNotEmpty()) { "nothing to send" }
        job?.cancelAndJoin()
        val id = conversationId?.takeIf { store.exists(it) } ?: store.create(question.ifEmpty { files.first().name })
        _state.value = AssistantState(working = Working(id, question, reply = "", AssistantActivity.THINKING, online = false))
        job = scope.launch { guarded { answer(id, question, files.take(Attachments.MAX_FILES)) } }
        id
    }

    /** Answers again question [questionId], whose answer failed, if nothing came after it. */
    suspend fun retry(conversationId: Long, questionId: Long): Boolean = sending.withLock {
        job?.cancelAndJoin()
        if (!store.restore(conversationId, questionId)) return@withLock false
        _state.value = AssistantState(working = Working(conversationId, question = "", reply = "", AssistantActivity.THINKING, online = true))
        job = scope.launch {
            guarded {
                try {
                    val ready = cloud()
                    if (ready == null) {
                        store.withdraw(questionId)
                        fail(conversationId, questionId, CloudFailure.KEY_UNREADABLE)
                    } else {
                        answerOnline(conversationId, questionId, ready.first, ready.second)
                    }
                } finally {
                    _state.update { it.copy(working = null) }
                }
            }
        }
        true
    }

    /** An answer that fails in an unexpected way ends quietly: it must never take the launcher down. */
    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w(TAG, "NOOR AI answer failed", e)
        }
    }

    /** Stops the answer being written; what was written so far stays, marked as stopped. */
    suspend fun stop() {
        job?.cancelAndJoin()
    }

    /** Forgets a failure once the screen showed it, or the user moved on. */
    fun dismissFailure() = _state.update { it.copy(failure = null) }

    /** For tests: answers in the caller's coroutine. */
    internal suspend fun answer(id: Long, question: String, files: List<PendingAttachment>) {
        try {
            val ready = cloud()
            val intent = if (files.isEmpty()) local.understand(question) else null
            val nearby = intent?.let { local.answer(it, handOff = ready != null) }
            when {
                nearby != null -> answerLocally(id, question, intent, nearby)
                files.isNotEmpty() && ready == null -> {
                    // Not kept: files go only to the online assistant, when the user sends them to it.
                    files.forEach { attachments.discard(it) }
                    answerLocally(
                        id, question.ifEmpty { files.joinToString("، ") { it.name } }, null,
                        LocalAnswer(
                            context.getString(R.string.ai_files_need_cloud),
                            actions = listOf(AnswerAction(context.getString(R.string.ai_action_enable_cloud), AnswerAction.Target.AiSettings)),
                        ),
                    )
                }
                ready != null -> {
                    _state.update { it.copy(working = it.working?.copy(online = true)) }
                    val message = JSONObject().put("role", "user").put("content", userContent(question, files, dateLine()))
                    val questionId = store.appendUser(id, ChatOrigin.CLOUD, question, JSONArray().put(message))
                    answerOnline(id, questionId, ready.first, ready.second)
                }
                else -> answerLocally(id, question, null, local.notUnderstood(question, cloudOff = true))
            }
        } finally {
            _state.update { it.copy(working = null) }
        }
    }

    /** The key and settings when the online assistant may answer; null when it may not. */
    private suspend fun cloud(): Pair<String, AiSettings>? {
        val ai = settings.settings.first().ai
        if (!ai.cloudAllowed) return null
        val key = keys.read() ?: return null
        return key to ai
    }

    private suspend fun answerLocally(id: Long, question: String, intent: NoorIntent?, answer: LocalAnswer) {
        val salam = intent !is NoorIntent.Greeting && local.startsWithSalam(question)
        val prefix = if (salam) context.getString(R.string.ai_salam_reply) + "\n" else ""
        val asked = JSONObject().put("role", "user").put("content", JSONArray().put(text(question)))
        store.appendUser(id, ChatOrigin.LOCAL, question, JSONArray().put(asked))
        val said = JSONObject().put("role", "assistant").put("content", JSONArray().put(text(prefix + answer.context.ifBlank { answer.text })))
        store.appendAssistant(id, ChatOrigin.LOCAL, prefix + answer.text, answer.cards, answer.actions, JSONArray().put(said))
        answer.perform?.let { _performs.tryEmit(Perform(id, it)) }
    }

    /**
     * The online assistant answers question [questionId], calling NOOR's tools as it needs, for at
     * most [MAX_ROUNDS] rounds. The question and everything the answer adds are kept only when it
     * completes; a failure, a stop or a decline leaves them out of the conversation it reads later.
     */
    private suspend fun answerOnline(id: Long, questionId: Long, key: String, ai: AiSettings) {
        val turn = mutableListOf<JSONObject>()
        val shown = StringBuilder()
        val cards = mutableListOf<AnswerCard>()
        val actions = mutableListOf<AnswerAction>()
        var perform: AnswerAction.Target? = null
        var reply: StreamedReply? = null
        try {
            repeat(MAX_ROUNDS) {
                val round = StreamedReply().also { reply = it }
                val messages = JSONArray().apply { (store.history(id) + turn).forEach { put(expand(it)) } }
                client.stream(key, request(ai, messages), betas(ai)) { event ->
                    round.accept(event)
                    if (event.optString("type") == "content_block_delta") {
                        val writing = joined(shown, round.text())
                        _state.update { s -> s.copy(working = s.working?.copy(reply = writing, activity = AssistantActivity.WRITING)) }
                    }
                }
                if (!round.complete) throw CloudException(CloudFailure.OFFLINE)
                when (round.stopReason) {
                    "refusal" -> {
                        declined(id, questionId)
                        return
                    }
                    "tool_use" -> {
                        val calls = round.toolCalls()
                        if (calls.isNotEmpty()) {
                            turn += round.message()
                            val written = joined(shown, round.text())
                            shown.setLength(0)
                            shown.append(written)
                            val results = JSONArray()
                            for (call in calls) {
                                val doing = ACTIVITY[call.name] ?: AssistantActivity.THINKING
                                _state.update { s -> s.copy(working = s.working?.copy(activity = doing)) }
                                val outcome = tools.run(call)
                                results.put(outcome.result(call.id))
                                outcome.answer?.let {
                                    cards += it.cards
                                    actions += it.actions
                                    perform = it.perform ?: perform
                                }
                            }
                            turn += JSONObject().put("role", "user").put("content", results)
                            _state.update { s -> s.copy(working = s.working?.copy(activity = AssistantActivity.THINKING)) }
                            return@repeat
                        }
                        finish(id, turn, round, shown, cards, actions, perform, note = null)
                        return
                    }
                    "max_tokens", "model_context_window_exceeded" -> {
                        if (round.hasToolUse()) throw CloudException(CloudFailure.INCOMPLETE)
                        finish(id, turn, round, shown, cards, actions, perform, note = context.getString(R.string.ai_cloud_cut_note))
                        return
                    }
                    else -> {
                        finish(id, turn, round, shown, cards, actions, perform, note = null)
                        return
                    }
                }
            }
            throw CloudException(CloudFailure.INCOMPLETE)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                store.withdraw(questionId)
                val partial = joined(shown, reply?.text().orEmpty())
                if (partial.isNotBlank()) {
                    store.appendAssistant(id, ChatOrigin.CLOUD, partial.trim() + "\n\n" + context.getString(R.string.ai_cloud_stopped_note), cards, actions, null)
                }
            }
            throw e
        } catch (e: Exception) {
            // A failure of the API (CloudException) or of NOOR: either way the question has no answer.
            if (e !is CloudException) android.util.Log.w(TAG, "NOOR AI online answer failed", e)
            store.withdraw(questionId)
            val partial = joined(shown, reply?.text().orEmpty())
            if (partial.isNotBlank()) store.appendAssistant(id, ChatOrigin.CLOUD, partial.trim(), cards, actions, null)
            fail(id, questionId, (e as? CloudException)?.failure ?: CloudFailure.UNEXPECTED)
        }
    }

    private suspend fun finish(
        id: Long,
        turn: MutableList<JSONObject>,
        last: StreamedReply,
        shown: StringBuilder,
        cards: List<AnswerCard>,
        actions: List<AnswerAction>,
        perform: AnswerAction.Target?,
        note: String?,
    ) {
        val message = last.message()
        val written = joined(shown, last.text()).trim()
        // A reply with nothing but thinking (it only ended the turn) isn't taken back by the API without text.
        val content = message.getJSONArray("content")
        if ((0 until content.length()).none { content.optJSONObject(it)?.optString("type") in SAID }) content.put(text(DONE))
        turn += message
        val display = buildString {
            append(written.ifEmpty { if (cards.isEmpty()) context.getString(R.string.ai_done) else "" })
            if (note != null) append(if (isEmpty()) note else "\n\n$note")
        }
        store.appendAssistant(
            id, ChatOrigin.CLOUD, display, cards.distinct(),
            actions.distinctBy { it.target }.take(MAX_ACTIONS), JSONArray(turn),
        )
        perform?.let { _performs.tryEmit(Perform(id, it)) }
    }

    /** The model declined: say so, and leave the question and the reply out of what it reads later. */
    private suspend fun declined(id: Long, questionId: Long) {
        store.withdraw(questionId)
        store.appendAssistant(id, ChatOrigin.CLOUD, context.getString(R.string.ai_cloud_declined), emptyList(), emptyList(), null)
    }

    private fun fail(id: Long, questionId: Long, failure: CloudFailure) {
        _state.update { it.copy(failure = Failure(id, questionId, failure)) }
    }

    private fun request(ai: AiSettings, messages: JSONArray): JSONObject = JSONObject()
        .put("model", ai.model.apiId)
        .put("max_tokens", ai.depth.maxTokens)
        .put("stream", true)
        .put("system", JSONArray().put(text(NoorPrompt.SYSTEM).put("cache_control", ephemeral())))
        .put("tools", tools.definitions())
        .put("messages", messages)
        .put("output_config", JSONObject().put("effort", ai.depth.effort))
        .put("cache_control", ephemeral())
        .apply { if (ai.model.serverFallback) put("fallbacks", "default") }

    private fun betas(ai: AiSettings): List<String> = if (ai.model.serverFallback) listOf(ClaudeApi.FALLBACK_BETA) else emptyList()

    /** A stored message as it is sent: each attached file's placeholder replaced by the file. */
    private fun expand(message: JSONObject): JSONObject {
        val content = message.optJSONArray("content") ?: return message
        if ((0 until content.length()).none { content.optJSONObject(it)?.optString("type") == ConversationStore.FILE_BLOCK }) return message
        val expanded = JSONArray()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i)
            expanded.put(if (block?.optString("type") == ConversationStore.FILE_BLOCK) attachments.expand(block) else content.get(i))
        }
        return JSONObject(message.toString()).put("content", expanded)
    }

    /** The question's content: the date and time on the phone, the files, then the text. */
    private fun userContent(question: String, files: List<PendingAttachment>, date: String): JSONArray = JSONArray().apply {
        put(text(date))
        files.forEach { put(attachments.placeholder(it)) }
        if (question.isNotEmpty()) put(text(question))
    }

    /** "[Phone: Thursday 3 December 2026, 10:22 · 23 Jumada al-Akhirah 1448 AH]": no place, no time zone. */
    private suspend fun dateLine(): String {
        val now = time.now()
        val adjustment = settings.settings.first().prayer.hijriAdjustmentDays
        val h = hijri.toHijri(now.toLocalDate(), adjustment)
        val day = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH))
        return "[Phone: $day · ${h.day} ${HijriNames.monthEnglish(h.month)} ${h.year} AH]"
    }

    private companion object {
        const val MAX_ROUNDS = 6
        const val MAX_ACTIONS = 4
        const val DONE = "Done."
        const val TAG = "NoorAssistant"
        val SAID = setOf("text", "tool_use")

        val ACTIVITY = mapOf(
            "open_app" to AssistantActivity.APPS,
            "open_noor_page" to AssistantActivity.PAGES,
            "quran_ayahs" to AssistantActivity.QURAN,
            "surah_info" to AssistantActivity.QURAN,
            "quran_search" to AssistantActivity.QURAN,
            "adhkar_search" to AssistantActivity.ADHKAR,
            "tasks_list" to AssistantActivity.TASKS,
            "tasks_add" to AssistantActivity.TASKS,
            "tasks_complete" to AssistantActivity.TASKS,
            "smart_tools_suggest" to AssistantActivity.TOOLS,
        )

        fun text(value: String): JSONObject = JSONObject().put("type", "text").put("text", value)

        fun ephemeral(): JSONObject = JSONObject().put("type", "ephemeral")

        /** Text written in earlier rounds, then this round's, a paragraph apart. */
        fun joined(before: CharSequence, now: String): String = when {
            before.isBlank() -> now
            now.isBlank() -> before.toString()
            else -> before.toString().trimEnd() + "\n\n" + now.trimStart()
        }
    }
}
