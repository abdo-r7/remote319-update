package com.noor.launcher.feature.ai

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.ai.Failure
import com.noor.launcher.core.ai.NoorAssistant
import com.noor.launcher.core.ai.Working
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.conversation.AttachmentImport
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ChatMessage
import com.noor.launcher.core.ai.conversation.ChatRole
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.conversation.ConversationSummary
import com.noor.launcher.core.ai.conversation.PendingAttachment
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Whether the online assistant can answer, and if not, what is missing. */
enum class CloudReadiness {
    /** Turned off (or its "what is sent" text not accepted): NOOR answers on the phone. */
    OFF,

    /** On, but no API key was added. */
    NO_KEY,

    /** On, but the stored key can't be read (the Keystore lost it): add it again. */
    KEY_UNREADABLE,
    READY,
}

@Immutable
data class ChatUiState(
    val loaded: Boolean = false,
    /** Null: a new conversation, not yet started. */
    val conversationId: Long? = null,
    val messages: List<ChatMessage> = emptyList(),
    /** The answer being written for this conversation. */
    val working: Working? = null,
    /** Why this conversation's last question has no answer. */
    val failure: Failure? = null,
    /** Files that go with the next message. */
    val pending: List<PendingAttachment> = emptyList(),
    /** The question just sent, shown until the conversation has it. */
    val asked: AskedQuestion? = null,
    val cloud: CloudReadiness = CloudReadiness.OFF,
    val voiceAutoSend: Boolean = true,
    /** The user's tasks as they are now, by id: a Tasks card shows them live. */
    val tasks: Map<Long, NoorTask> = emptyMap(),
    /** NOOR widgets already in Smart Tools, by kind id. */
    val addedTools: Set<String> = emptySet(),
)

/** A question on its way: [files] are the names of the files that went with it. */
@Immutable
data class AskedQuestion(val text: String, val files: List<PendingAttachment>)

/** Something to tell the user once, briefly. */
enum class ChatNotice { FILE_UNSUPPORTED, FILE_TOO_LARGE, FILE_UNREADABLE, TOO_MANY_FILES, APP_MISSING, TOOL_ADDED }

/**
 * NOOR AI's conversation screen. The answering itself is [NoorAssistant]'s, in the application's
 * scope: closing the panel doesn't stop an answer, and it is there when the panel opens again.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class NoorAiViewModel @Inject constructor(
    private val assistant: NoorAssistant,
    private val store: ConversationStore,
    private val attachments: Attachments,
    private val keys: ApiKeyStore,
    private val settingsRepository: SettingsRepository,
    private val tasksRepository: TasksRepository,
    private val smartTools: SmartToolsRepository,
    private val appActions: AppActions,
    private val time: TimeSource,
    private val savedState: SavedStateHandle,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val current: StateFlow<Long?> = savedState.getStateFlow(KEY_CONVERSATION, null)
    private val pending = MutableStateFlow<List<PendingAttachment>>(emptyList())
    private val asking = MutableStateFlow<Asking?>(null)
    private val notices = Channel<ChatNotice>(Channel.BUFFERED)

    /** One-shot notices, in order. */
    val notice: Flow<ChatNotice> = notices.receiveAsFlow()

    private val messages: Flow<Pair<Long?, List<ChatMessage>>> = current.flatMapLatest { id ->
        if (id == null) flowOf(null to emptyList()) else store.messages(id).map { id to it }
    }

    private val cloud: Flow<Pair<CloudReadiness, AiSettings>> =
        combine(settingsRepository.settings.map { it.ai }.distinctUntilChanged(), keys.status) { ai, key ->
            val readiness = when {
                !ai.cloudAllowed -> CloudReadiness.OFF
                key == KeyStatus.Unreadable -> CloudReadiness.KEY_UNREADABLE
                key is KeyStatus.Stored -> CloudReadiness.READY
                else -> CloudReadiness.NO_KEY
            }
            readiness to ai
        }

    private val extras: Flow<Pair<Map<Long, NoorTask>, Set<String>>> = combine(
        tasksRepository.tasks.map { list -> list.associateBy { it.id } },
        smartTools.widgets.map { widgets -> widgets.mapNotNullTo(HashSet()) { (it as? SmartWidget.Noor)?.kind?.id } },
    ) { tasks, tools -> tasks to tools }

    private val composing: Flow<Pair<List<PendingAttachment>, Asking?>> = combine(pending, asking) { files, ask -> files to ask }

    val uiState: StateFlow<ChatUiState> = combine(messages, assistant.state, composing, cloud, extras) { (id, list), state, (files, ask), (readiness, ai), (tasks, tools) ->
        val asked = ask?.takeIf { it.conversationId == id && list.count { m -> m.role == ChatRole.USER } <= it.usersBefore }
        ChatUiState(
            loaded = true,
            conversationId = id,
            messages = list,
            working = state.working?.takeIf { it.conversationId == id },
            failure = state.failure?.takeIf { it.conversationId == id },
            pending = files,
            asked = asked?.let { AskedQuestion(it.text, it.files) },
            cloud = readiness,
            voiceAutoSend = ai.voiceAutoSend,
            tasks = tasks,
            addedTools = tools,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChatUiState())

    val conversations: StateFlow<List<ConversationSummary>?> =
        store.conversations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** What NOOR does as a reply in the conversation on screen appears: the app or page asked for. */
    val performs: Flow<AnswerAction.Target> = assistant.performs.filter { it.conversationId == current.value }.map { it.target }

    init {
        viewModelScope.launch { keys.refresh() }
        // A question that never reached the conversation (NOOR failed before storing it) is not
        // left on screen once the answering is over.
        viewModelScope.launch {
            assistant.state.map { it.working != null }.distinctUntilChanged().collect { busy ->
                if (!busy && asking.value != null) {
                    delay(ASKED_GRACE_MS)
                    if (assistant.state.value.working == null) asking.value = null
                }
            }
        }
    }

    /** NOOR's clock, which stamps every message: "today" in the list of conversations. */
    fun now(): ZonedDateTime = time.now()

    /** The panel opened. A conversation left a while ago gives way to a new one, as a fresh start. */
    fun onShown() {
        val id = current.value ?: return
        viewModelScope.launch {
            if (assistant.state.value.working?.conversationId == id) return@launch
            val last = store.messages(id).first().lastOrNull()?.createdAt ?: return@launch
            if (time.now().toInstant().toEpochMilli() - last > FRESH_START_MS) select(null)
        }
    }

    fun send(text: String) {
        val files = pending.value
        if (text.isBlank() && files.isEmpty()) return
        pending.value = emptyList()
        val into = current.value
        val state = uiState.value
        val usersBefore = if (into != null && state.conversationId == into) state.messages.count { it.role == ChatRole.USER } else 0
        asking.value = Asking(into, text.trim(), files, usersBefore)
        viewModelScope.launch {
            val id = assistant.send(into, text, files)
            asking.update { it?.copy(conversationId = id) }
            select(id)
        }
    }

    /** A question from outside the panel (search, a widget): a new conversation of its own. */
    fun ask(text: String) {
        if (text.isBlank()) return
        select(null)
        send(text)
    }

    fun stop() {
        viewModelScope.launch { assistant.stop() }
    }

    fun retry(failure: Failure) {
        viewModelScope.launch { assistant.retry(failure.conversationId, failure.questionId) }
    }

    fun dismissFailure() = assistant.dismissFailure()

    fun newConversation() = select(null)

    fun open(conversationId: Long) = select(conversationId)

    fun delete(conversationId: Long) {
        if (current.value == conversationId) select(null)
        viewModelScope.launch {
            if (assistant.state.value.working?.conversationId == conversationId) assistant.stop()
            store.delete(conversationId)
        }
    }

    fun attach(uri: Uri) {
        if (pending.value.size >= Attachments.MAX_FILES) {
            notices.trySend(ChatNotice.TOO_MANY_FILES)
            return
        }
        viewModelScope.launch {
            when (val result = attachments.import(uri)) {
                is AttachmentImport.Ready -> {
                    if (pending.value.size >= Attachments.MAX_FILES) {
                        attachments.discard(result.attachment)
                        notices.trySend(ChatNotice.TOO_MANY_FILES)
                    } else {
                        pending.update { it + result.attachment }
                    }
                }
                AttachmentImport.Unsupported -> notices.trySend(ChatNotice.FILE_UNSUPPORTED)
                AttachmentImport.TooLarge -> notices.trySend(ChatNotice.FILE_TOO_LARGE)
                AttachmentImport.Unreadable -> notices.trySend(ChatNotice.FILE_UNREADABLE)
            }
        }
    }

    fun removeAttachment(attachment: PendingAttachment) {
        pending.update { it - attachment }
        viewModelScope.launch { attachments.discard(attachment) }
    }

    fun setTaskDone(id: Long, done: Boolean) {
        viewModelScope.launch { tasksRepository.setDone(id, done) }
    }

    fun addTool(kindId: String) {
        val kind = NoorWidgetKind.fromId(kindId) ?: return
        viewModelScope.launch {
            if (uiState.value.addedTools.contains(kindId)) return@launch
            smartTools.addNoor(kind, if (WidgetSize.MEDIUM in kind.sizes) WidgetSize.MEDIUM else kind.sizes.first())
            notices.trySend(ChatNotice.TOOL_ADDED)
        }
    }

    /** Starts the app [flattenedKey]; false (and a notice) if it is gone. */
    fun launchApp(flattenedKey: String): Boolean {
        val key = AppKey.unflatten(flattenedKey)
        val started = key != null && appActions.launch(key)
        if (!started) notices.trySend(ChatNotice.APP_MISSING)
        return started
    }

    private fun select(conversationId: Long?) {
        if (conversationId != current.value) asking.update { ask -> ask?.takeIf { it.conversationId == conversationId } }
        savedState[KEY_CONVERSATION] = conversationId
    }

    /** A question sent into [conversationId] (null: a new one), which then had [usersBefore] questions. */
    private data class Asking(val conversationId: Long?, val text: String, val files: List<PendingAttachment>, val usersBefore: Int)

    override fun onCleared() {
        // Files picked but never sent would otherwise stay in NOOR's storage.
        val left = pending.value
        if (left.isNotEmpty()) appScope.launch { left.forEach { attachments.discard(it) } }
    }

    private companion object {
        const val KEY_CONVERSATION = "conversation"
        const val STOP_TIMEOUT_MS = 5_000L
        const val ASKED_GRACE_MS = 1_500L

        /** A conversation untouched this long is left for a new one when the panel opens. */
        const val FRESH_START_MS = 30L * 60 * 1000
    }
}
