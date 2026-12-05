package com.noor.launcher.feature.ai

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.ai.AssistantActivity
import com.noor.launcher.core.ai.Failure
import com.noor.launcher.core.ai.Working
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.ai.cloud.CloudFailure
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ChatMessage
import com.noor.launcher.core.ai.conversation.ChatOrigin
import com.noor.launcher.core.ai.conversation.ChatRole
import com.noor.launcher.core.designsystem.component.NoorChip
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorOrb
import com.noor.launcher.core.designsystem.component.OrbState
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ai.R as AiR

/** What the conversation screen asks of its host. */
internal class ChatCallbacks(
    val onAction: (AnswerAction.Target) -> Unit,
    val onRetry: (Failure) -> Unit,
    val onDismissFailure: () -> Unit,
    val onCopy: (String) -> Unit,
    val onShare: (String) -> Unit,
    val onOpenSettings: () -> Unit,
    val cards: CardActions,
)

/** The top of the panel: conversations, the name and how it answers now, a new conversation, settings. */
@Composable
internal fun ChatTopBar(
    cloud: CloudReadiness,
    onConversations: () -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = TOP_BAR.dp).padding(horizontal = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoorIconButton(NoorIcons.Message, stringResource(R.string.ai_conversations), onClick = onConversations)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.ai_title), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            // Where answers come from now, said in words and by its mark: the lock for on the
            // phone, the spark once the cloud assistant may answer.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (cloud == CloudReadiness.READY) NoorIcons.Sparkle else NoorIcons.Lock,
                    contentDescription = null,
                    tint = if (cloud == CloudReadiness.READY) Noor.colors.accentGlow else Noor.colors.textSecondary,
                    modifier = Modifier.size(STATUS_ICON.dp),
                )
                Text(
                    stringResource(cloud.statusRes()),
                    style = Noor.type.caption,
                    color = Noor.colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(start = NoorSpacing.xs),
                )
            }
        }
        NoorIconButton(NoorIcons.Compose, stringResource(R.string.ai_new_conversation), onClick = onNew)
        NoorIconButton(NoorIcons.Settings, stringResource(R.string.ai_settings_title), onClick = onSettings)
    }
}

@StringRes
private fun CloudReadiness.statusRes(): Int = when (this) {
    CloudReadiness.OFF -> R.string.ai_status_local
    CloudReadiness.NO_KEY -> R.string.ai_status_no_key
    CloudReadiness.KEY_UNREADABLE -> R.string.ai_status_key_unreadable
    CloudReadiness.READY -> R.string.ai_status_cloud
}

/** A new conversation: NOOR's light, a greeting, and things to ask. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatWelcome(
    cloud: CloudReadiness,
    orb: OrbState,
    level: Float,
    onAsk: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val suggestions = listOf(
        AiR.string.ai_suggest_kursi, AiR.string.ai_suggest_prayer_times, AiR.string.ai_suggest_morning_adhkar,
        AiR.string.ai_suggest_qibla, AiR.string.ai_suggest_tasks, AiR.string.ai_suggest_calculation,
    ).map { stringResource(it) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = NoorSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(NoorSpacing.xl))
        NoorOrb(orb, Modifier.size(ORB_SIZE.dp), level = level)
        Spacer(Modifier.height(NoorSpacing.xl))
        Text(
            stringResource(R.string.ai_welcome_salam),
            style = Noor.type.headline,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.ai_welcome_question), style = Noor.type.body, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NoorSpacing.xl))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.xxs, Alignment.CenterHorizontally),
        ) {
            suggestions.forEach { text -> Chip(text, onClick = { onAsk(text) }) }
        }
        Spacer(Modifier.height(NoorSpacing.xxl))
        val (note, link) = when (cloud) {
            CloudReadiness.READY -> R.string.ai_welcome_cloud_on to null
            CloudReadiness.OFF -> R.string.ai_welcome_cloud_off to R.string.ai_welcome_enable
            CloudReadiness.NO_KEY -> R.string.ai_welcome_no_key to R.string.ai_welcome_add_key
            CloudReadiness.KEY_UNREADABLE -> R.string.ai_status_key_unreadable to R.string.ai_welcome_add_key
        }
        Text(stringResource(note), style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
        if (link != null) {
            Text(
                stringResource(link),
                style = Noor.type.label,
                color = Noor.colors.accentGlow,
                modifier = Modifier
                    .heightIn(min = NoorSizes.touchTarget)
                    .clip(NoorShapes.pill)
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.md),
            )
        }
        Spacer(Modifier.height(NoorSpacing.lg))
    }
}

/** A suggestion or an action under a reply: NOOR's compact chip. */
@Composable
internal fun Chip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    NoorChip(text, onClick = onClick, modifier = modifier)
}

/**
 * The conversation, newest at the bottom (a reversed list keeps the latest in view as it grows).
 * The answer being written and a failure come after the last message.
 */
@Composable
internal fun ChatMessages(
    state: ChatUiState,
    callbacks: ChatCallbacks,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val working = state.working
    val failure = state.failure
    val asked = state.asked
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = NoorSpacing.screen, vertical = NoorSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.xl),
    ) {
        if (failure != null) item(key = "failure") { FailureCard(failure, callbacks) }
        if (working != null) item(key = "working") { WorkingReply(working) }
        if (asked != null) {
            item(key = "asked") { UserMessage(asked.text, asked.files.map { it.name to it.isImage }) }
        }
        items(state.messages.asReversed(), key = { it.id }) { message ->
            when (message.role) {
                ChatRole.USER -> UserMessage(message.text, message.attachments.map { it.name to it.mediaType.startsWith("image/") })
                ChatRole.ASSISTANT -> AssistantMessage(message, state, callbacks)
            }
        }
        item(key = "note") { Disclaimer() }
    }
}

@Composable
private fun Disclaimer() {
    Row(
        Modifier.fillMaxWidth().padding(bottom = NoorSpacing.sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Info, contentDescription = null, tint = Noor.colors.textTertiary, modifier = Modifier.size(NoorSizes.iconSmall))
        Text(
            stringResource(R.string.ai_disclaimer),
            style = Noor.type.caption,
            color = Noor.colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(start = NoorSpacing.xs),
        )
    }
}

@Composable
private fun UserMessage(text: String, files: List<Pair<String, Boolean>>) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs)) {
        files.forEach { (name, image) -> AttachmentLabel(name, image, Modifier.widthIn(max = BUBBLE_MAX.dp)) }
        if (text.isNotBlank()) {
            SelectionContainer {
                // The question in a quiet raised tone, set apart from the answer by its place and
                // surface rather than by a loud colour.
                Text(
                    text,
                    style = Noor.type.body,
                    color = Noor.colors.textPrimary,
                    modifier = Modifier
                        .widthIn(max = BUBBLE_MAX.dp)
                        .clip(NoorShapes.large)
                        .background(Noor.colors.glassStrong)
                        .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessage(message: ChatMessage, state: ChatUiState, callbacks: ChatCallbacks) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
        if (message.text.isNotBlank()) SelectionContainer { ReplyText(message.text) }
        message.cards.forEach { card -> AnswerCardView(card, state.tasks, state.addedTools, callbacks.cards) }
        val actions = remember(message.cards, message.actions) { actionsBeside(message.cards, message.actions) }
        if (actions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm), verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                actions.forEach { action -> Chip(action.label) { callbacks.onAction(action.target) } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val local = message.origin == ChatOrigin.LOCAL
            Icon(
                if (local) NoorIcons.Lock else NoorIcons.Sparkle,
                contentDescription = null,
                tint = Noor.colors.textTertiary,
                modifier = Modifier.size(NoorSizes.iconSmall),
            )
            Text(
                stringResource(if (local) R.string.ai_origin_local else R.string.ai_origin_cloud),
                style = Noor.type.caption,
                color = Noor.colors.textTertiary,
                modifier = Modifier.padding(start = NoorSpacing.xs).weight(1f),
            )
            if (message.text.isNotBlank()) {
                NoorIconButton(NoorIcons.Copy, stringResource(R.string.ai_copy), tint = Noor.colors.textSecondary) { callbacks.onCopy(message.text) }
                NoorIconButton(NoorIcons.Share, stringResource(R.string.ai_share), tint = Noor.colors.textSecondary) { callbacks.onShare(message.text) }
            }
        }
    }
}

/** The answer on its way: what NOOR is doing, then the words as they come. */
@Composable
private fun WorkingReply(working: Working) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            NoorOrb(if (working.activity == AssistantActivity.WRITING) OrbState.Writing else OrbState.Thinking, Modifier.size(SMALL_ORB.dp))
            Text(stringResource(working.activity.labelRes()), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        if (working.reply.isNotBlank()) ReplyText(working.reply)
    }
}

@StringRes
private fun AssistantActivity.labelRes(): Int = when (this) {
    AssistantActivity.THINKING -> R.string.ai_activity_thinking
    AssistantActivity.WRITING -> R.string.ai_activity_writing
    AssistantActivity.QURAN -> R.string.ai_activity_quran
    AssistantActivity.ADHKAR -> R.string.ai_activity_adhkar
    AssistantActivity.APPS -> R.string.ai_activity_apps
    AssistantActivity.PAGES -> R.string.ai_activity_pages
    AssistantActivity.TASKS -> R.string.ai_activity_tasks
    AssistantActivity.TOOLS -> R.string.ai_activity_tools
}

@Composable
private fun FailureCard(failure: Failure, callbacks: ChatCallbacks) {
    val kind = failure.failure
    Column(
        Modifier
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .padding(NoorSpacing.lg)
            .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
            Icon(NoorIcons.Info, contentDescription = null, tint = Noor.colors.danger, modifier = Modifier.size(NoorSizes.icon))
            Text(stringResource(kind.messageRes()), style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
            if (kind.retryable) Chip(stringResource(R.string.ai_retry)) { callbacks.onRetry(failure) }
            if (kind.needsSettings) Chip(stringResource(R.string.ai_open_settings), onClick = callbacks.onOpenSettings)
            Chip(stringResource(R.string.ai_dismiss), onClick = callbacks.onDismissFailure)
        }
    }
}

private val CloudFailure.retryable: Boolean
    get() = this !in setOf(CloudFailure.BAD_KEY, CloudFailure.KEY_UNREADABLE, CloudFailure.BILLING, CloudFailure.FORBIDDEN, CloudFailure.SPEND_LIMIT)

private val CloudFailure.needsSettings: Boolean
    get() = this in setOf(CloudFailure.BAD_KEY, CloudFailure.KEY_UNREADABLE, CloudFailure.MODEL_UNAVAILABLE, CloudFailure.FORBIDDEN)

@StringRes
internal fun CloudFailure.messageRes(): Int = when (this) {
    CloudFailure.OFFLINE -> R.string.ai_failure_offline
    CloudFailure.TIMEOUT -> R.string.ai_failure_timeout
    CloudFailure.BAD_KEY -> R.string.ai_failure_bad_key
    CloudFailure.BILLING -> R.string.ai_failure_billing
    CloudFailure.FORBIDDEN -> R.string.ai_failure_forbidden
    CloudFailure.MODEL_UNAVAILABLE -> R.string.ai_failure_model
    CloudFailure.TOO_LARGE -> R.string.ai_failure_too_large
    CloudFailure.RATE_LIMITED -> R.string.ai_failure_rate_limited
    CloudFailure.SPEND_LIMIT -> R.string.ai_failure_spend_limit
    CloudFailure.OVERLOADED -> R.string.ai_failure_overloaded
    CloudFailure.SERVER -> R.string.ai_failure_server
    CloudFailure.BAD_REQUEST -> R.string.ai_failure_bad_request
    CloudFailure.INCOMPLETE -> R.string.ai_failure_incomplete
    CloudFailure.KEY_UNREADABLE -> R.string.ai_failure_key_unreadable
    CloudFailure.UNEXPECTED -> R.string.ai_failure_unexpected
}

/** What a [ChatNotice] says. The most files a message takes is counted as the user's language counts. */
internal fun ChatNotice.message(resources: Resources): String = when (this) {
    ChatNotice.FILE_UNSUPPORTED -> resources.getString(R.string.ai_notice_file_unsupported)
    ChatNotice.FILE_TOO_LARGE -> resources.getString(R.string.ai_notice_file_too_large)
    ChatNotice.FILE_UNREADABLE -> resources.getString(R.string.ai_notice_file_unreadable)
    ChatNotice.TOO_MANY_FILES -> resources.getQuantityString(R.plurals.ai_notice_too_many_files, MAX_FILES, MAX_FILES)
    ChatNotice.APP_MISSING -> resources.getString(R.string.ai_notice_app_missing)
    ChatNotice.TOOL_ADDED -> resources.getString(R.string.ai_notice_tool_added)
}

@StringRes
internal fun VoiceProblem.messageRes(): Int = when (this) {
    VoiceProblem.NOTHING_HEARD -> R.string.ai_voice_nothing_heard
    VoiceProblem.NO_CONNECTION -> R.string.ai_voice_no_connection
    VoiceProblem.LANGUAGE_UNAVAILABLE -> R.string.ai_voice_language
    VoiceProblem.BUSY -> R.string.ai_voice_busy
    VoiceProblem.NO_PERMISSION -> R.string.ai_voice_permission
    VoiceProblem.NO_SERVICE -> R.string.ai_voice_no_service
    VoiceProblem.FAILED -> R.string.ai_voice_failed
}

/** The largest number of files one message takes, for the notice that says so. */
internal const val MAX_FILES = Attachments.MAX_FILES

private const val TOP_BAR = 56
private const val ORB_SIZE = 112
private const val STATUS_ICON = 12
private const val SMALL_ORB = 28
private const val BUBBLE_MAX = 300
