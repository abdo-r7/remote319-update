package com.noor.launcher.feature.privacy.unlock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.SecureWindow
import com.noor.launcher.feature.privacy.R
import kotlinx.coroutines.flow.first

/** Makes the lock screen's view models. In the app Hilt does; screenshot tests give their own. */
fun interface UnlockViewModels {
    fun create(key: String): UnlockViewModel
}

val LocalUnlockViewModels = staticCompositionLocalOf<UnlockViewModels?> { null }

@Composable
private fun unlockViewModel(key: String): UnlockViewModel = LocalUnlockViewModels.current?.create(key) ?: hiltViewModel(key = key)

/** "0:30", "5:00": the wait, in the numerals the owner chose. */
@Composable
private fun waitText(seconds: Int): String {
    val text = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
    return Numerals.format(text, LocalAppearance.current.numerals)
}

/** The line under the dots: why the last try failed, or how long to wait. Keeps its height. */
@Composable
private fun UnlockMessageLine(message: UnlockMessage?) {
    val numerals = LocalAppearance.current.numerals
    val text = when (message) {
        null -> ""
        is UnlockMessage.WrongPin ->
            if (message.triesLeft in 1..2) {
                pluralStringResource(R.plurals.unlock_wrong_tries, message.triesLeft, Numerals.format(message.triesLeft.toString(), numerals))
            } else {
                stringResource(R.string.unlock_wrong)
            }
        is UnlockMessage.Wait -> stringResource(R.string.unlock_wait, waitText(message.seconds))
        UnlockMessage.FingerprintLockedOut -> stringResource(R.string.unlock_fingerprint_locked)
    }
    Text(
        text,
        style = Noor.type.bodySmall,
        color = if (message is UnlockMessage.WrongPin || message is UnlockMessage.Wait) Noor.colors.danger else Noor.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = NoorSpacing.xl),
    )
}

/**
 * The lock screen's body, the same for an app and for NOOR's own pages: [header] (the app's icon,
 * or a lock), the title, then the PIN pad, the fingerprint button, or why nothing can be checked.
 */
@Composable
fun UnlockPanel(
    state: UnlockUiState,
    title: String,
    header: @Composable () -> Unit,
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    onRetryPrompt: () -> Unit,
    onUsePhoneLock: () -> Unit,
    onSetScreenLock: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
    onOpenAnyway: (() -> Unit)? = null,
) {
    val step = state.step
    if (step == UnlockStep.Pin) SecureWindow()
    // Centred on a tall screen, scrollable on a short one (landscape, large text).
    BoxWithConstraints(modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = screen).padding(vertical = NoorSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(NoorSpacing.sm))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                header()
                Spacer(Modifier.height(NoorSpacing.lg))
                Text(
                    title,
                    style = Noor.type.title,
                    color = Noor.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = NoorSpacing.xl).semantics { heading() },
                )
                val subtitle = when (step) {
                    UnlockStep.Pin -> stringResource(R.string.unlock_enter_pin)
                    UnlockStep.CantCheck, UnlockStep.Loading, UnlockStep.Open -> null
                    else -> stringResource(R.string.unlock_locked_app)
                }
                if (subtitle != null) {
                    Text(subtitle, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, modifier = Modifier.padding(top = NoorSpacing.xs))
                }
                Spacer(Modifier.height(NoorSpacing.xxl))
                when (step) {
                    UnlockStep.Pin -> PinBody(state, onDigit, onBackspace, onRetryPrompt)
                    is UnlockStep.Prompt, UnlockStep.Idle -> PromptBody(state, onRetryPrompt)
                    UnlockStep.CantCheck -> CantCheckBody(onSetScreenLock, onOpenAnyway)
                    UnlockStep.Loading, UnlockStep.Open -> Unit
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.canUsePhoneLock && step == UnlockStep.Pin) {
                    TextAction(stringResource(R.string.unlock_forgot), onUsePhoneLock)
                } else {
                    Spacer(Modifier.size(1.dp))
                }
                if (onCancel != null) TextAction(stringResource(R.string.unlock_cancel), onCancel)
            }
        }
    }
}

@Composable
private fun ColumnScope.PinBody(state: UnlockUiState, onDigit: (Int) -> Unit, onBackspace: () -> Unit, onFingerprint: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.shakes) { if (state.shakes > 0) haptics.performHapticFeedback(HapticFeedbackType.Reject) }
    PinDots(state.pinLength, state.entered, state.shakes)
    Spacer(Modifier.height(NoorSpacing.md))
    UnlockMessageLine(state.message)
    Spacer(Modifier.height(NoorSpacing.md))
    PinKeypad(
        onDigit = onDigit,
        onDelete = onBackspace,
        canDelete = state.entered > 0,
        enabled = !state.waiting,
        onFingerprint = if (state.fingerprint) onFingerprint else null,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
}

@Composable
private fun PromptBody(state: UnlockUiState, onRetry: () -> Unit) {
    Box(
        Modifier
            .size(84.dp)
            .clip(NoorShapes.pill)
            .background(Noor.colors.glassStrong)
            .clickable(role = Role.Button, onClick = onRetry),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (state.method == LockMethod.PHONE) NoorIcons.Fingerprint else NoorIcons.Lock,
            contentDescription = stringResource(R.string.unlock_open),
            tint = Noor.colors.accentGlow,
            modifier = Modifier.size(40.dp),
        )
    }
    Spacer(Modifier.height(NoorSpacing.md))
    TextAction(stringResource(R.string.unlock_open), onRetry)
    UnlockMessageLine(state.message)
}

@Composable
private fun CantCheckBody(onSetScreenLock: () -> Unit, onOpenAnyway: (() -> Unit)?) {
    Text(
        stringResource(R.string.unlock_cant_title),
        style = Noor.type.titleSmall,
        color = Noor.colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = NoorSpacing.xl),
    )
    Spacer(Modifier.height(NoorSpacing.sm))
    Text(
        stringResource(R.string.unlock_cant_body),
        style = Noor.type.bodySmall,
        color = Noor.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = NoorSpacing.xxl),
    )
    Spacer(Modifier.height(NoorSpacing.xl))
    NoorPrimaryButton(stringResource(R.string.applock_set_screen_lock), onSetScreenLock, icon = NoorIcons.Lock)
    if (onOpenAnyway != null) {
        Spacer(Modifier.height(NoorSpacing.sm))
        NoorSecondaryButton(stringResource(R.string.unlock_open_anyway), onOpenAnyway)
    }
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = Noor.type.body,
        color = Noor.colors.accentGlow,
        modifier = Modifier
            .clip(NoorShapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.md),
    )
}

/** Shows Android's prompt whenever the step asks for it, once NOOR is in front. */
@Composable
private fun PromptEffect(state: UnlockUiState, promptTitle: String, onResult: (PromptResult) -> Unit) {
    val context = LocalContext.current
    val prompter = LocalBiometricPrompter.current ?: remember(context) { PlatformBiometricPrompter(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val subtitle = stringResource(R.string.unlock_prompt_subtitle)
    val usePin = stringResource(R.string.unlock_use_pin)
    val step = state.step
    LaunchedEffect(step) {
        if (step !is UnlockStep.Prompt) return@LaunchedEffect
        // Android shows its prompt only for the app in front: wait until NOOR is.
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        prompter.show(step.kind, promptTitle, subtitle, usePin, onResult)
    }
    DisposableEffect(prompter) { onDispose { prompter.cancel() } }
}

/**
 * The whole lock screen for [target]: starts unlocking, shows Android's prompt or the PIN pad,
 * and calls [onOpen] once (unlocked, or nothing to unlock after all).
 */
@Composable
fun UnlockRoute(
    target: LockTarget,
    title: String,
    promptTitle: String,
    header: @Composable () -> Unit,
    onOpen: () -> Unit,
    onSetScreenLock: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
    onOpenAnyway: (() -> Unit)? = null,
    viewModel: UnlockViewModel = unlockViewModel("unlock:" + target.sessionKey),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(target) { viewModel.start(target) }
    LaunchedEffect(state.step) { if (state.step == UnlockStep.Open) onOpen() }
    PromptEffect(state, promptTitle, viewModel::onPrompt)
    UnlockPanel(
        state = state,
        title = title,
        header = header,
        onDigit = viewModel::digit,
        onBackspace = viewModel::backspace,
        onRetryPrompt = viewModel::retryPrompt,
        onUsePhoneLock = viewModel::usePhoneLock,
        onSetScreenLock = onSetScreenLock,
        onCancel = onCancel,
        onOpenAnyway = onOpenAnyway,
        modifier = modifier,
    )
}

/** A lock in a circle: the header of NOOR's own locked pages. */
@Composable
fun LockBadge(modifier: Modifier = Modifier) {
    Box(modifier.size(72.dp).clip(NoorShapes.pill).background(Noor.colors.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(NoorIcons.Lock, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(34.dp))
    }
}

/**
 * Shows [content] only once [target] is unlocked, and locks it again when NOOR's lock says so
 * (the screen turned off, or NOOR was away too long). When nothing can be checked (no screen lock,
 * no PIN), the content shows with `unprotected` true, so the page can say so: hiding it would
 * protect nothing and only lock the owner out.
 */
@Composable
fun LockGate(
    target: LockTarget,
    title: String,
    promptTitle: String,
    onSetScreenLock: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UnlockViewModel = unlockViewModel("gate:" + target.sessionKey),
    content: @Composable (unprotected: Boolean) -> Unit,
) {
    val lockedFlow = remember(target, viewModel) { viewModel.locked(target) }
    val locked by lockedFlow.collectAsStateWithLifecycle(initialValue = null)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    when (locked) {
        null -> Box(modifier.fillMaxSize())
        false -> content(false)
        true -> {
            LaunchedEffect(Unit) { viewModel.start(target) }
            if (state.target == target && state.step == UnlockStep.CantCheck) {
                content(true)
            } else {
                PromptEffect(state, promptTitle, viewModel::onPrompt)
                UnlockPanel(
                    state = state,
                    title = title,
                    header = { LockBadge() },
                    onDigit = viewModel::digit,
                    onBackspace = viewModel::backspace,
                    onRetryPrompt = viewModel::retryPrompt,
                    onUsePhoneLock = viewModel::usePhoneLock,
                    onSetScreenLock = onSetScreenLock,
                    modifier = modifier,
                )
            }
        }
    }
}
