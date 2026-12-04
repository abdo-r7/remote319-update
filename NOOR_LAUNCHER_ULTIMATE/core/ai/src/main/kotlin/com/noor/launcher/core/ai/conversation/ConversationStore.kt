package com.noor.launcher.core.ai.conversation

import android.content.Context
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.answer.AnswerCard
import com.noor.launcher.core.ai.answer.AnswerCodec
import com.noor.launcher.core.ai.cloud.NoorPrompt
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.database.dao.AiDao
import com.noor.launcher.core.database.entity.AiConversationEntity
import com.noor.launcher.core.database.entity.AiMessageEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ConversationSummary(val id: Long, val title: String, val updatedAt: Long)

enum class ChatRole { USER, ASSISTANT }

/** Who answered: NOOR on the phone, or the online assistant. */
enum class ChatOrigin { LOCAL, CLOUD }

/** A file the user attached, kept on the phone with the conversation. */
data class ChatAttachment(val name: String, val mediaType: String)

data class ChatMessage(
    val id: Long,
    val role: ChatRole,
    val origin: ChatOrigin,
    val text: String,
    val cards: List<AnswerCard>,
    val actions: List<AnswerAction>,
    val attachments: List<ChatAttachment>,
    /**
     * Whether the online assistant reads this message when the conversation goes on: false for a
     * question whose answer failed or was stopped, and for what was shown in its place.
     */
    val inContext: Boolean,
    val createdAt: Long,
)

/**
 * NOOR AI's conversations, on the phone only (Room, not backed up). Each message keeps, beside what
 * the screen shows, the exact messages it adds to the online assistant's history ([payload]), so
 * a conversation is sent back as it was: append-only, as the Claude API needs for its thinking and
 * its prompt cache.
 */
@Singleton
class ConversationStore @Inject constructor(
    private val dao: AiDao,
    private val time: TimeSource,
    @ApplicationContext private val context: Context,
) {
    val conversations: Flow<List<ConversationSummary>> = dao.observeConversations().map { rows ->
        rows.map { ConversationSummary(it.id, it.title, it.updatedAt) }
    }

    fun messages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { rows -> rows.map(::toMessage) }

    suspend fun exists(conversationId: Long): Boolean = dao.conversation(conversationId) != null

    suspend fun create(firstMessage: String): Long {
        val now = time.now().toInstant().toEpochMilli()
        return dao.insertConversation(AiConversationEntity(title = titleFrom(firstMessage), createdAt = now, updatedAt = now))
    }

    suspend fun rename(conversationId: Long, title: String) {
        val clean = title.trim().take(MAX_TITLE)
        if (clean.isNotEmpty()) dao.rename(conversationId, clean)
    }

    /** The user's message; [messages] are the API messages it adds (null: shown only). */
    suspend fun appendUser(conversationId: Long, origin: ChatOrigin, text: String, messages: JSONArray?): Long =
        dao.append(
            AiMessageEntity(
                conversationId = conversationId,
                position = 0,
                role = ROLE_USER,
                origin = origin.wire,
                text = text,
                payload = messages?.let(::wrap),
                replay = messages != null,
                createdAt = now(),
            ),
        )

    /** A reply; [messages] are the API messages it adds, or null for a reply that is not sent back. */
    suspend fun appendAssistant(
        conversationId: Long,
        origin: ChatOrigin,
        text: String,
        cards: List<AnswerCard>,
        actions: List<AnswerAction>,
        messages: JSONArray?,
    ): Long = dao.append(
        AiMessageEntity(
            conversationId = conversationId,
            position = 0,
            role = ROLE_ASSISTANT,
            origin = origin.wire,
            text = text,
            cards = AnswerCodec.encode(cards, actions),
            payload = messages?.let(::wrap),
            replay = messages != null,
            createdAt = now(),
        ),
    )

    /** Leaves a message out of what is sent back: a question whose answer failed or was stopped. */
    suspend fun withdraw(messageId: Long) = dao.setReplay(messageId, false)

    /**
     * Puts question [messageId] back into the conversation to answer it again: only when nothing
     * the assistant reads comes after it. False if something does.
     */
    suspend fun restore(conversationId: Long, messageId: Long): Boolean {
        val rows = dao.messages(conversationId)
        val question = rows.firstOrNull { it.id == messageId && it.role == ROLE_USER && it.payload != null } ?: return false
        if (rows.any { it.position > question.position && it.replay }) return false
        dao.setReplay(messageId, true)
        return true
    }

    /**
     * The conversation as the online assistant reads it: every message that has its answer, in
     * order. Thinking from an earlier version of NOOR's instructions is left out, the same way on
     * every request, since the API ties thinking to the instructions it was made under.
     */
    suspend fun history(conversationId: Long): List<JSONObject> = dao.messages(conversationId)
        .filter { it.replay && it.payload != null }
        .flatMap { row ->
            val stored = runCatching { JSONObject(row.payload!!) }.getOrNull() ?: return@flatMap emptyList()
            val current = stored.optInt("v") == PROMPT_VERSION
            val messages = stored.optJSONArray("messages") ?: return@flatMap emptyList()
            (0 until messages.length()).mapNotNull { messages.optJSONObject(it) }.map { if (current) it else withoutThinking(it) }
        }

    suspend fun delete(conversationId: Long) {
        attachmentsOf(dao.messages(conversationId)).forEach { File(context.filesDir, it).delete() }
        dao.deleteConversation(conversationId)
    }

    suspend fun deleteAll() {
        dao.deleteAll()
        File(context.filesDir, ATTACHMENTS_DIR).deleteRecursively()
    }

    /** Where an attachment is kept: under the app's own files, never backed up with the key. */
    fun attachmentFile(relativePath: String): File = File(context.filesDir, relativePath)

    fun newAttachmentPath(extension: String): String =
        "$ATTACHMENTS_DIR/${java.util.UUID.randomUUID()}.${extension.lowercase().filter(Char::isLetterOrDigit).take(5)}"

    private fun now(): Long = time.now().toInstant().toEpochMilli()

    private fun wrap(messages: JSONArray): String = JSONObject().put("v", PROMPT_VERSION).put("messages", messages).toString()

    private fun toMessage(row: AiMessageEntity): ChatMessage {
        val (cards, actions) = AnswerCodec.decode(row.cards)
        return ChatMessage(
            id = row.id,
            role = if (row.role == ROLE_USER) ChatRole.USER else ChatRole.ASSISTANT,
            origin = if (row.origin == ChatOrigin.CLOUD.wire) ChatOrigin.CLOUD else ChatOrigin.LOCAL,
            text = row.text,
            cards = cards,
            actions = actions,
            attachments = files(row.payload).map { ChatAttachment(it.optString("name"), it.optString("media_type")) },
            inContext = row.replay,
            createdAt = row.createdAt,
        )
    }

    private fun attachmentsOf(rows: List<AiMessageEntity>): List<String> =
        rows.flatMap { files(it.payload) }.map { it.optString("path") }.filter { it.startsWith("$ATTACHMENTS_DIR/") }

    companion object {
        /** The version of NOOR AI's instructions a message was sent under (see NoorPrompt.VERSION). */
        const val PROMPT_VERSION = NoorPrompt.VERSION

        /** A content block standing for a file the user attached, expanded when it is sent. */
        const val FILE_BLOCK = "noor_file"

        const val ATTACHMENTS_DIR = "ai/attachments"
        private const val ROLE_USER = "user"
        private const val ROLE_ASSISTANT = "assistant"
        private const val MAX_TITLE = 60

        private val ChatOrigin.wire: String get() = name.lowercase()

        /** The first line of the first message, shortened at a word. */
        fun titleFrom(text: String): String {
            val line = text.trim().lineSequence().firstOrNull().orEmpty().trim()
            if (line.length <= MAX_TITLE) return line
            val cut = line.take(MAX_TITLE)
            val space = cut.lastIndexOf(' ')
            return (if (space > MAX_TITLE / 2) cut.substring(0, space) else cut).trimEnd() + "…"
        }

        private fun files(payload: String?): List<JSONObject> {
            val messages = payload?.let { runCatching { JSONObject(it).optJSONArray("messages") }.getOrNull() } ?: return emptyList()
            return (0 until messages.length()).mapNotNull { messages.optJSONObject(it)?.optJSONArray("content") }
                .flatMap { content -> (0 until content.length()).mapNotNull { content.optJSONObject(it) } }
                .filter { it.optString("type") == FILE_BLOCK }
        }

        private fun withoutThinking(message: JSONObject): JSONObject {
            val content = message.optJSONArray("content") ?: return message
            val kept = JSONArray()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i)
                val type = block?.optString("type")
                if (type != "thinking" && type != "redacted_thinking") kept.put(content.get(i))
            }
            return JSONObject(message.toString()).put("content", kept)
        }
    }
}
