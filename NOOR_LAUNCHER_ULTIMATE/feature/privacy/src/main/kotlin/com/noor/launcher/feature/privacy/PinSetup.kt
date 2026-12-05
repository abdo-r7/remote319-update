package com.noor.launcher.feature.privacy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.ui.SecureWindow
import com.noor.launcher.feature.privacy.unlock.LockBadge
import com.noor.launcher.feature.privacy.unlock.PinDots
import com.noor.launcher.feature.privacy.unlock.PinKeypad
import kotlinx.coroutines.delay

/** Where setting a PIN stands. The digits live only here, never in saved state. */
private class PinEntry {
    var length by mutableIntStateOf(LockSettings.pinLengths.first())
    var digits by mutableStateOf("")
    var first by mutableStateOf<String?>(null)
    var error by mutableStateOf<Int?>(null)
    var shakes by mutableIntStateOf(0)

    /** The dots stay full for a moment before the next step, as on iOS. */
    var settling by mutableStateOf(false)

    fun fail(message: Int, startOver: Boolean) {
        error = message
        digits = ""
        if (startOver) first = null
        shakes++
    }
}

/**
 * A new NOOR PIN: typed, then typed again. A PIN anyone would try first (one digit throughout, a
 * straight run) is refused. [onSave] stores it; the page closes once it is saved. Without a
 * [phoneLock] nothing can open NOOR's lock if the PIN is forgotten, and the page says so first.
 */
@Composable
internal fun PinSetupPage(phoneLock: Boolean, onSave: (String) -> Boolean) {
    // Neither a screenshot nor Recents may catch the PIN being chosen.
    SecureWindow()
    val entry = remember { PinEntry() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(entry.shakes) { if (entry.shakes > 0) haptics.performHapticFeedback(HapticFeedbackType.Reject) }
    // Full: check after a short beat, so the last dot is seen filling.
    LaunchedEffect(entry.settling) {
        if (!entry.settling) return@LaunchedEffect
        delay(SETTLE_MILLIS)
        val pin = entry.digits
        val first = entry.first
        when {
            first == null && PrivacyViewModel.isWeak(pin) -> entry.fail(R.string.pin_weak, startOver = false)
            first == null -> {
                entry.first = pin
                entry.digits = ""
            }
            first != pin -> entry.fail(R.string.pin_mismatch, startOver = true)
            !onSave(pin) -> entry.fail(R.string.pin_weak, startOver = true)
        }
        entry.settling = false
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = screen).padding(vertical = NoorSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LockBadge()
                Spacer(Modifier.height(NoorSpacing.lg))
                Text(
                    stringResource(if (entry.first == null) R.string.pin_new_title else R.string.pin_confirm_title),
                    style = Noor.type.title,
                    color = Noor.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = NoorSpacing.xl).semantics { heading() },
                )
                Spacer(Modifier.height(NoorSpacing.xxl))
                PinDots(entry.length, entry.digits.length, entry.shakes)
                Text(
                    entry.error?.let { stringResource(it) }.orEmpty(),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.danger,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
                )
                PinKeypad(
                    onDigit = { d ->
                        if (!entry.settling && entry.digits.length < entry.length) {
                            entry.digits += d
                            entry.error = null
                            if (entry.digits.length == entry.length) entry.settling = true
                        }
                    },
                    onDelete = { if (!entry.settling) entry.digits = entry.digits.dropLast(1) },
                    canDelete = entry.digits.isNotEmpty(),
                    enabled = !entry.settling,
                )
                // The length is chosen before the first digit of the first PIN, never mid-way.
                if (entry.first == null) {
                    val other = LockSettings.pinLengths.first { it != entry.length }
                    Text(
                        stringResource(if (other == 4) R.string.pin_use_four else R.string.pin_use_six),
                        style = Noor.type.body,
                        color = Noor.colors.accentGlow,
                        modifier = Modifier
                            .padding(top = NoorSpacing.lg)
                            .clip(NoorShapes.small)
                            .clickable(role = Role.Button) {
                                entry.length = other
                                entry.digits = ""
                                entry.error = null
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.md),
                    )
                }
            }
            Text(
                stringResource(if (phoneLock) R.string.pin_note else R.string.pin_note_no_phone_lock),
                style = Noor.type.caption,
                color = Noor.colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.lg),
            )
        }
    }
}

private const val SETTLE_MILLIS = 160L
