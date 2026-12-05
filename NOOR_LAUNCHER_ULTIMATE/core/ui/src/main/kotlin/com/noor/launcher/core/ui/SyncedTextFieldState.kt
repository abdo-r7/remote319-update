package com.noor.launcher.core.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop

/**
 * A text field's own state for a text kept outside it, in a view model: the user's edits go out
 * through [onValueChange], and a change made outside the field (a search cleared after use, a message
 * sent, words dictated) comes into it. A [value] that is only the echo of the user's own typing,
 * arriving after newer typing, is recognised as such and does not undo what was typed since.
 */
@Composable
fun rememberSyncedTextFieldState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(value) }
    val echoes = remember { TextEchoes() }
    val report by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.drop(1).collect { text ->
            echoes.sent(text)
            report(text)
        }
    }
    LaunchedEffect(value) {
        if (!echoes.isEcho(value) && value != state.text.toString()) state.setTextAndPlaceCursorAtEnd(value)
    }
    return state
}

/**
 * The texts a field reported and has not yet seen come back, oldest first. Values come back in the
 * order they were sent, some skipped when they change faster than the screen is drawn.
 */
internal class TextEchoes {
    private val pending = ArrayDeque<String>()

    fun sent(text: String) {
        pending.addLast(text)
        if (pending.size > MAX_PENDING) pending.removeFirst()
    }

    /**
     * True when [value] is one the field sent: it, and any sent before it, have come back. Otherwise
     * it was set outside the field, and what is still pending no longer matters.
     */
    fun isEcho(value: String): Boolean {
        val at = pending.indexOf(value)
        if (at < 0) {
            pending.clear()
            return false
        }
        repeat(at + 1) { pending.removeFirst() }
        return true
    }

    private companion object {
        const val MAX_PENDING = 64
    }
}
