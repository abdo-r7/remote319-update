package com.noor.launcher.feature.ai

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.ai.NoorAssistant
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.CloudFailure
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.model.AiDepth
import com.noor.launcher.core.model.AiModel
import com.noor.launcher.core.model.AiSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The last check of the key against the chosen model. */
sealed interface KeyCheck {
    data object None : KeyCheck
    data object Checking : KeyCheck
    data object Works : KeyCheck
    data class Failed(val failure: CloudFailure) : KeyCheck
}

@Immutable
data class AiSettingsUiState(
    val loaded: Boolean = false,
    val ai: AiSettings = AiSettings(),
    /** Null until the key store was read. */
    val key: KeyStatus? = null,
    val check: KeyCheck = KeyCheck.None,
) {
    /** The online assistant is on and its "what is sent" text accepted. */
    val cloudOn: Boolean get() = ai.cloudAllowed
}

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val keys: ApiKeyStore,
    private val client: ClaudeClient,
    private val store: ConversationStore,
    private val assistant: NoorAssistant,
) : ViewModel() {
    private val check = MutableStateFlow<KeyCheck>(KeyCheck.None)
    private var checking: Job? = null

    val uiState: StateFlow<AiSettingsUiState> = combine(settingsRepository.settings.map { it.ai }, keys.status, check) { ai, key, check ->
        AiSettingsUiState(loaded = true, ai = ai, key = key, check = check)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AiSettingsUiState())

    init {
        viewModelScope.launch { keys.refresh() }
    }

    /** Turns the online assistant off, or on when its current "what is sent" text was accepted before. */
    fun setCloudEnabled(enabled: Boolean) = update { it.copy(cloudEnabled = enabled) }

    /** The user read what the online assistant sends and turned it on. */
    fun acceptAndEnable() = update { it.copy(cloudEnabled = true, consentVersion = AiSettings.CONSENT_VERSION) }

    fun setModel(model: AiModel) {
        update { it.copy(model = model) }
        check.value = KeyCheck.None
    }

    fun setDepth(depth: AiDepth) = update { it.copy(depth = depth) }

    fun setVoiceAutoSend(on: Boolean) = update { it.copy(voiceAutoSend = on) }

    /**
     * Stores [key], and checks it when the online assistant is on: while it is off, nothing goes to
     * Anthropic, not even the key. False if it doesn't look like an API key (nothing is stored).
     */
    suspend fun saveKey(key: String): Boolean {
        if (!keys.save(key)) return false
        if (settingsRepository.settings.first().ai.cloudAllowed) checkKey()
        return true
    }

    /** Asks the API about the chosen model with the stored key: free, and shows the key works. */
    fun checkKey() {
        checking?.cancel()
        checking = viewModelScope.launch {
            check.value = KeyCheck.Checking
            val key = keys.read()
            if (key == null) {
                check.value = KeyCheck.Failed(CloudFailure.KEY_UNREADABLE)
                return@launch
            }
            val model = settingsRepository.settings.first().ai.model
            check.value = client.check(key, model.apiId)?.let { KeyCheck.Failed(it) } ?: KeyCheck.Works
        }
    }

    fun removeKey() {
        checking?.cancel()
        check.value = KeyCheck.None
        viewModelScope.launch { keys.clear() }
    }

    /** Deletes every conversation and its files. */
    fun deleteAllConversations() {
        viewModelScope.launch {
            assistant.stop()
            store.deleteAll()
        }
    }

    private fun update(transform: (AiSettings) -> AiSettings) {
        viewModelScope.launch { settingsRepository.update { it.copy(ai = transform(it.ai)) } }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
