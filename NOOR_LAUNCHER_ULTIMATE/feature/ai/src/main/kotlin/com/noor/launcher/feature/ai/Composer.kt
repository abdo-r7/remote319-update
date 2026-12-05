package com.noor.launcher.feature.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.ai.conversation.PendingAttachment
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorVoiceWave
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.rememberSyncedTextFieldState

/** What the composer shows besides the text. */
internal data class ComposerState(
    val pending: List<PendingAttachment>,
    /** Files can go only to the online assistant. */
    val canAttach: Boolean,
    val working: Boolean,
    val listening: Boolean,
    val voiceLevel: Float,
    val heard: String,
)

internal class ComposerCallbacks(
    val onText: (String) -> Unit,
    val onSend: () -> Unit,
    val onStop: () -> Unit,
    val onAttach: () -> Unit,
    val onRemove: (PendingAttachment) -> Unit,
    val onMic: () -> Unit,
    val onDoneListening: () -> Unit,
    val onCancelListening: () -> Unit,
)

/**
 * The question box, one floating bar: files waiting to go sit above it; inside it are the attach
 * button (online only), the text (or, while NOOR listens, the voice and what it heard) and one round
 * button that is Send, Stop or the microphone as fits the moment. The microphone listens only once
 * it is tapped.
 */
@Composable
internal fun Composer(
    text: String,
    state: ComposerState,
    callbacks: ComposerCallbacks,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = Noor.colors
    val motion = Noor.motion
    Column(modifier.fillMaxWidth().padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm)) {
        if (state.pending.isNotEmpty()) {
            LazyRow(
                Modifier.fillMaxWidth().padding(bottom = NoorSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
            ) {
                items(state.pending, key = { it.path }) { file -> PendingChip(file) { callbacks.onRemove(file) } }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .glass(colors, NoorShapes.extraLarge, floating = true)
                .padding(BarInset),
            verticalAlignment = Alignment.Bottom,
        ) {
            val attach = state.canAttach && !state.listening
            if (attach) {
                NoorIconButton(NoorIcons.Attach, stringResource(R.string.ai_attach), tint = colors.textSecondary, onClick = callbacks.onAttach)
            }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = NoorSizes.touchTarget),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.listening) {
                    Listening(state, callbacks)
                } else {
                    val placeholder = stringResource(R.string.ai_composer_hint)
                    val field = rememberSyncedTextFieldState(text, callbacks.onText)
                    BasicTextField(
                        state = field,
                        textStyle = Noor.type.body.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accentGlow),
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = MAX_LINES),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                        onKeyboardAction = { if (!state.working) callbacks.onSend() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                            .semantics { contentDescription = placeholder }
                            .padding(start = if (attach) NoorSpacing.xs else NoorSpacing.md, end = NoorSpacing.sm, top = NoorSpacing.md, bottom = NoorSpacing.md),
                        decorator = { inner ->
                            Box {
                                if (field.text.isEmpty()) Text(placeholder, style = Noor.type.body, color = colors.textTertiary, maxLines = 1)
                                inner()
                            }
                        },
                    )
                }
            }
            val ready = text.isNotBlank() || state.pending.isNotEmpty()
            val action = when {
                state.working -> ComposerAction.STOP
                state.listening -> ComposerAction.DONE_LISTENING
                ready -> ComposerAction.SEND
                else -> ComposerAction.MIC
            }
            AnimatedContent(
                targetState = action,
                transitionSpec = { fadeIn(motion.quick()) togetherWith fadeOut(motion.quick()) },
                label = "composerAction",
            ) { shown ->
                when (shown) {
                    ComposerAction.SEND -> RoundButton(NoorIcons.Send, stringResource(R.string.ai_send), filled = true, onClick = callbacks.onSend)
                    ComposerAction.STOP -> RoundButton(NoorIcons.Stop, stringResource(R.string.ai_stop), filled = false, onClick = callbacks.onStop)
                    ComposerAction.MIC -> RoundButton(NoorIcons.Mic, stringResource(R.string.ai_speak), filled = false, onClick = callbacks.onMic)
                    ComposerAction.DONE_LISTENING ->
                        RoundButton(NoorIcons.Check, stringResource(R.string.ai_listening_done), filled = true, onClick = callbacks.onDoneListening)
                }
            }
        }
    }
}

/** The room between the bar's edge and the buttons inside it. */
private val BarInset = 4.dp

private enum class ComposerAction { SEND, STOP, MIC, DONE_LISTENING }

@Composable
private fun Listening(state: ComposerState, callbacks: ComposerCallbacks) {
    Row(
        Modifier.fillMaxWidth().padding(start = NoorSpacing.md, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        NoorVoiceWave(state.voiceLevel, Modifier.width(WAVE_WIDTH.dp).height(WAVE_HEIGHT.dp))
        Text(
            state.heard.ifEmpty { stringResource(R.string.ai_listening) },
            style = Noor.type.body,
            color = if (state.heard.isEmpty()) Noor.colors.textSecondary else Noor.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        NoorIconButton(NoorIcons.Close, stringResource(R.string.ai_listening_cancel), tint = Noor.colors.textSecondary, onClick = callbacks.onCancelListening)
    }
}

/** The bar's action: Send and Done on the accent; Stop and the microphone sit plainly in the bar. */
@Composable
private fun RoundButton(icon: ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    val colors = Noor.colors
    Box(
        Modifier
            .size(NoorSizes.touchTarget)
            .clip(NoorShapes.pill)
            .then(if (filled) Modifier.background(colors.accent) else Modifier)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) colors.onAccent else colors.textPrimary, modifier = Modifier.size(NoorSizes.icon))
    }
}

@Composable
private fun PendingChip(file: PendingAttachment, onRemove: () -> Unit) {
    val colors = Noor.colors
    Row(
        Modifier
            .heightIn(min = NoorSizes.touchTarget)
            .glass(colors, NoorShapes.pill)
            .padding(start = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (file.isImage) NoorIcons.Image else NoorIcons.Document, contentDescription = null, tint = colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall))
        Text(
            file.name,
            style = Noor.type.bodySmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = CHIP_TEXT.dp).padding(start = NoorSpacing.sm),
        )
        NoorIconButton(NoorIcons.Close, stringResource(R.string.ai_attachment_remove, file.name), tint = colors.textSecondary, onClick = onRemove)
    }
}

/** A file that went with a question, as the conversation shows it. */
@Composable
internal fun AttachmentLabel(name: String, image: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier
            .glass(Noor.colors, NoorShapes.pill)
            .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
    ) {
        Icon(if (image) NoorIcons.Image else NoorIcons.Document, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall))
        Text(name, style = Noor.type.bodySmall, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val MAX_LINES = 5
private const val WAVE_WIDTH = 44
private const val WAVE_HEIGHT = 24
private const val CHIP_TEXT = 160
