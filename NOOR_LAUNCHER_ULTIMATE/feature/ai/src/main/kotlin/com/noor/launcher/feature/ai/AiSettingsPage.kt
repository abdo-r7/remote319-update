package com.noor.launcher.feature.ai

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPage
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.RowIcon
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AiDepth
import com.noor.launcher.core.model.AiModel
import com.noor.launcher.core.ui.NoorBottomSheet
import com.noor.launcher.core.ui.NoorConfirmDialog
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Where the user creates an API key for NOOR AI. */
internal const val CONSOLE_KEYS_URL = "https://platform.claude.com/settings/keys"

internal class AiSettingsCallbacks(
    val onCloud: (Boolean) -> Unit,
    val onAccept: () -> Unit,
    val onSaveKey: suspend (String) -> Boolean,
    val onCheckKey: () -> Unit,
    val onRemoveKey: () -> Unit,
    val onModel: (AiModel) -> Unit,
    val onDepth: (AiDepth) -> Unit,
    val onVoiceAutoSend: (Boolean) -> Unit,
    val onDeleteAll: () -> Unit,
)

/**
 * NOOR AI's settings: the assistant on the phone (always on), the optional online assistant
 * (Claude, with the user's own key, after they read what it sends), voice, and the conversations.
 */
@Composable
internal fun AiSettingsPage(
    state: AiSettingsUiState,
    callbacks: AiSettingsCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var consent by rememberSaveable { mutableStateOf(false) }
    var keySheet by rememberSaveable { mutableStateOf(false) }
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    val motion = Noor.motion
    NoorPage(stringResource(R.string.ai_settings_title), onBack = onBack, backLabel = stringResource(R.string.ai_back), modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NoorSpacing.xxxl)) {
            SectionHeader(stringResource(R.string.ai_settings_local))
            GlassGroup {
                InfoRow(NoorIcons.Lock, stringResource(R.string.ai_settings_local_title), stringResource(R.string.ai_settings_local_body))
            }

            SectionHeader(stringResource(R.string.ai_settings_cloud))
            GlassGroup {
                ToggleRow(
                    title = stringResource(R.string.ai_settings_cloud_toggle),
                    subtitle = stringResource(R.string.ai_settings_cloud_toggle_body),
                    checked = state.cloudOn,
                    icon = NoorIcons.Sparkle,
                    onCheckedChange = { on ->
                        when {
                            !on -> callbacks.onCloud(false)
                            state.ai.consentVersion >= com.noor.launcher.core.model.AiSettings.CONSENT_VERSION -> callbacks.onCloud(true)
                            else -> consent = true
                        }
                    },
                )
                GroupDivider()
                NavigationRow(
                    title = stringResource(R.string.ai_settings_key),
                    icon = NoorIcons.Key,
                    value = when (val key = state.key) {
                        is KeyStatus.Stored -> key.masked
                        KeyStatus.Unreadable -> stringResource(R.string.ai_settings_key_unreadable)
                        KeyStatus.None, null -> stringResource(R.string.ai_settings_key_none)
                    },
                    onClick = { keySheet = true },
                )
                // Checking asks Anthropic, so it is offered only while the online assistant is on.
                if (state.cloudOn && state.key is KeyStatus.Stored) {
                    GroupDivider()
                    ButtonRow(
                        title = stringResource(R.string.ai_settings_key_check),
                        icon = NoorIcons.Refresh,
                        value = when (state.check) {
                            KeyCheck.None -> null
                            KeyCheck.Checking -> stringResource(R.string.ai_settings_key_checking)
                            KeyCheck.Works -> stringResource(R.string.ai_settings_key_works)
                            is KeyCheck.Failed -> stringResource(R.string.ai_settings_key_failed)
                        },
                        valueColor = if (state.check is KeyCheck.Failed) Noor.colors.danger else Noor.colors.textSecondary,
                        enabled = state.check != KeyCheck.Checking,
                        onClick = callbacks.onCheckKey,
                    )
                }
                GroupDivider()
                NavigationRow(
                    title = stringResource(R.string.ai_settings_what_is_sent),
                    icon = NoorIcons.Shield,
                    onClick = { consent = true },
                )
            }
            val failed = state.check as? KeyCheck.Failed
            if (state.cloudOn && failed != null) {
                Text(
                    stringResource(failed.failure.messageRes()),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.danger,
                    modifier = Modifier.padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.sm),
                )
            }

            // The model and the depth only matter to the online assistant: they unfold when it is on.
            AnimatedVisibility(
                visible = state.cloudOn,
                enter = fadeIn(motion.standard()) + expandVertically(motion.standard()),
                exit = fadeOut(motion.quick()) + shrinkVertically(motion.standard()),
            ) {
                Column {
                    SectionHeader(stringResource(R.string.ai_settings_model))
                    GlassGroup {
                        AiModel.entries.forEachIndexed { i, model ->
                            if (i > 0) GroupDivider()
                            ChoiceRow(
                                title = stringResource(model.titleRes()),
                                subtitle = stringResource(model.aboutRes()),
                                selected = state.ai.model == model,
                                onSelect = { callbacks.onModel(model) },
                            )
                        }
                    }

                    SectionHeader(stringResource(R.string.ai_settings_depth))
                    GlassGroup {
                        AiDepth.entries.forEachIndexed { i, depth ->
                            if (i > 0) GroupDivider()
                            ChoiceRow(
                                title = stringResource(depth.titleRes()),
                                subtitle = stringResource(depth.aboutRes()),
                                selected = state.ai.depth == depth,
                                onSelect = { callbacks.onDepth(depth) },
                            )
                        }
                    }
                }
            }

            SectionHeader(stringResource(R.string.ai_settings_voice))
            GlassGroup {
                ToggleRow(
                    title = stringResource(R.string.ai_settings_voice_send),
                    subtitle = stringResource(R.string.ai_settings_voice_send_body),
                    checked = state.ai.voiceAutoSend,
                    icon = NoorIcons.Mic,
                    onCheckedChange = callbacks.onVoiceAutoSend,
                )
            }
            Footnote(stringResource(R.string.ai_settings_voice_note))

            SectionHeader(stringResource(R.string.ai_conversations))
            GlassGroup {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = NoorSizes.touchTarget + NoorSpacing.sm)
                        .clickable(role = Role.Button) { deleteAll = true }
                        .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
                ) {
                    Icon(NoorIcons.Trash, contentDescription = null, tint = Noor.colors.danger, modifier = Modifier.size(NoorSizes.icon))
                    Text(stringResource(R.string.ai_settings_delete_all), style = Noor.type.body, color = Noor.colors.danger)
                }
            }
            Footnote(stringResource(R.string.ai_settings_privacy_note))
        }
    }

    if (consent) {
        ConsentSheet(
            alreadyOn = state.cloudOn,
            onAccept = {
                consent = false
                callbacks.onAccept()
                if (state.key !is KeyStatus.Stored) keySheet = true
            },
            onDismiss = { consent = false },
        )
    }
    if (keySheet) {
        KeySheet(state.key, callbacks, onDismiss = { keySheet = false })
    }
    if (deleteAll) {
        NoorConfirmDialog(
            title = stringResource(R.string.ai_settings_delete_all_title),
            message = stringResource(R.string.ai_settings_delete_all_body),
            confirmLabel = stringResource(R.string.ai_delete),
            dismissLabel = stringResource(R.string.ai_cancel),
            onConfirm = {
                deleteAll = false
                callbacks.onDeleteAll()
            },
            onDismiss = { deleteAll = false },
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, Noor.colors.accentGlow)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xxs)) {
            Text(title, style = Noor.type.body, color = Noor.colors.textPrimary)
            Text(body, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
    }
}

@Composable
private fun Footnote(text: String) {
    Text(
        text,
        style = Noor.type.caption,
        color = Noor.colors.textSecondary,
        modifier = Modifier.padding(horizontal = NoorSpacing.screen + NoorSpacing.sm, vertical = NoorSpacing.sm),
    )
}

/** What the online assistant sends, read before it is turned on (and any time after). */
@Composable
private fun ConsentSheet(alreadyOn: Boolean, onAccept: () -> Unit, onDismiss: () -> Unit) {
    NoorBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.lg),
        ) {
            Text(
                stringResource(R.string.ai_consent_title),
                style = Noor.type.title,
                color = Noor.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            listOf(
                NoorIcons.Globe to R.string.ai_consent_sent,
                NoorIcons.Document to R.string.ai_consent_files,
                NoorIcons.Clock to R.string.ai_consent_time,
                NoorIcons.Apps to R.string.ai_consent_tools,
                NoorIcons.Lock to R.string.ai_consent_local,
                NoorIcons.Shield to R.string.ai_consent_anthropic,
                NoorIcons.Key to R.string.ai_consent_billing,
            ).forEach { (icon, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md)) {
                    Icon(icon, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.icon))
                    Text(stringResource(text), style = Noor.type.body, color = Noor.colors.textSecondary, modifier = Modifier.weight(1f))
                }
            }
            if (alreadyOn) {
                NoorSecondaryButton(stringResource(R.string.ai_close), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            } else {
                NoorPrimaryButton(stringResource(R.string.ai_consent_accept), onClick = onAccept, modifier = Modifier.fillMaxWidth())
                NoorSecondaryButton(stringResource(R.string.ai_consent_later), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(NoorSpacing.sm))
        }
    }
}

/** Adding, replacing or removing the API key. The key is never shown again once stored, only its ends. */
@Composable
private fun KeySheet(status: KeyStatus?, callbacks: AiSettingsCallbacks, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Not saveable: a key being typed stays in memory only, never in the saved state Android may write out.
    val key = remember { TextFieldState() }
    var visible by rememberSaveable { mutableStateOf(false) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(key) { snapshotFlow { key.text.toString() }.drop(1).collect { invalid = false } }
    NoorBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.lg),
        ) {
            Text(stringResource(R.string.ai_key_title), style = Noor.type.title, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.ai_key_body), style = Noor.type.body, color = Noor.colors.textSecondary)
            Text(
                stringResource(R.string.ai_key_console),
                style = Noor.type.label,
                color = Noor.colors.accentGlow,
                modifier = Modifier
                    .heightIn(min = NoorSizes.touchTarget)
                    .clickable(role = Role.Button) {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CONSOLE_KEYS_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: ActivityNotFoundException) {
                            // No browser: the address is in the text above.
                        }
                    }
                    .padding(vertical = NoorSpacing.md),
            )
            val hint = stringResource(if (status is KeyStatus.Stored) R.string.ai_key_replace_hint else R.string.ai_key_hint)
            Row(
                Modifier.fillMaxWidth().heightIn(min = NoorSizes.touchTarget).glass(Noor.colors, NoorShapes.medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicSecureTextField(
                    state = key,
                    inputTransformation = NoWhitespace,
                    textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                    textStyle = Noor.type.body.copy(color = Noor.colors.textPrimary, textDirection = TextDirection.Ltr),
                    cursorBrush = SolidColor(Noor.colors.accentGlow),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    modifier = Modifier.weight(1f).semantics { contentDescription = hint }.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
                    decorator = { inner ->
                        Box {
                            if (key.text.isEmpty()) Text(hint, style = Noor.type.body, color = Noor.colors.textTertiary, maxLines = 1)
                            inner()
                        }
                    },
                )
                NoorIconButton(
                    if (visible) NoorIcons.EyeOff else NoorIcons.Eye,
                    stringResource(if (visible) R.string.ai_key_hide else R.string.ai_key_show),
                    tint = Noor.colors.textSecondary,
                ) { visible = !visible }
            }
            if (invalid) Text(stringResource(R.string.ai_key_invalid), style = Noor.type.bodySmall, color = Noor.colors.danger)
            NoorPrimaryButton(
                stringResource(R.string.ai_key_save),
                enabled = key.text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        if (callbacks.onSaveKey(key.text.toString())) {
                            key.clearText()
                            onDismiss()
                        } else {
                            invalid = true
                        }
                    }
                },
            )
            if (status is KeyStatus.Stored || status == KeyStatus.Unreadable) {
                NoorSecondaryButton(
                    stringResource(R.string.ai_key_remove),
                    contentColor = Noor.colors.danger,
                    icon = NoorIcons.Trash,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        callbacks.onRemoveKey()
                        onDismiss()
                    },
                )
            }
            Text(stringResource(R.string.ai_key_storage_note), style = Noor.type.caption, color = Noor.colors.textSecondary)
            Spacer(Modifier.height(NoorSpacing.sm))
        }
    }
}

/** A key has no spaces: any around a pasted key, or a line break inside it, are dropped as they come in. */
private val NoWhitespace = InputTransformation {
    val typed = asCharSequence()
    if (typed.any(Char::isWhitespace)) replace(0, length, typed.filterNot(Char::isWhitespace))
}

private fun AiModel.titleRes(): Int = when (this) {
    AiModel.OPUS -> R.string.ai_model_opus
    AiModel.SONNET -> R.string.ai_model_sonnet
    AiModel.HAIKU -> R.string.ai_model_haiku
}

private fun AiModel.aboutRes(): Int = when (this) {
    AiModel.OPUS -> R.string.ai_model_opus_about
    AiModel.SONNET -> R.string.ai_model_sonnet_about
    AiModel.HAIKU -> R.string.ai_model_haiku_about
}

private fun AiDepth.titleRes(): Int = when (this) {
    AiDepth.FAST -> R.string.ai_depth_fast
    AiDepth.BALANCED -> R.string.ai_depth_balanced
    AiDepth.DEEP -> R.string.ai_depth_deep
}

private fun AiDepth.aboutRes(): Int = when (this) {
    AiDepth.FAST -> R.string.ai_depth_fast_about
    AiDepth.BALANCED -> R.string.ai_depth_balanced_about
    AiDepth.DEEP -> R.string.ai_depth_deep_about
}
