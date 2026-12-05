package com.noor.launcher.feature.spaces

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.NoorFormat
import kotlinx.coroutines.delay

/**
 * The user's tasks, the same ones NOOR AI adds and the tasks widget shows: add with the keyboard,
 * tick off with a tap, delete with a swipe (and undo it), clear the completed ones. They stay in
 * NOOR's database on the phone.
 */
@Composable
internal fun TasksPage(state: SpacesUiState, adding: Boolean, onBack: () -> Unit, actions: SpacesActions) {
    val open = state.openTasks
    val done = state.doneTasks
    val motion = Noor.motion
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    SpacePage(stringResource(R.string.space_tasks), onBack) {
        Box(Modifier.weight(1f)) {
            SpaceList {
                item(key = "summary") { TasksSummary(open.size, done.size, Modifier.padding(top = NoorSpacing.sm)) }
                item(key = "new") { NewTaskField(adding, actions.onAddTask, Modifier.padding(top = NoorSpacing.md)) }
                val tasks = state.tasks
                when {
                    tasks == null -> Unit
                    tasks.isEmpty() -> item(key = "empty") { TasksEmpty(Modifier.padding(top = NoorSpacing.lg)) }
                    else -> {
                        item(key = "open") {
                            SectionHeader(stringResource(if (open.isEmpty()) R.string.tasks_all_done else R.string.tasks_open), Modifier.animateItem(motion.quick(), motion.emphasized(), motion.quick()))
                        }
                        items(open, key = { "task|${it.id}" }) { task ->
                            TaskRow(task, actions, Modifier.animateItem(motion.quick(), motion.emphasized(), motion.quick()))
                        }
                        if (done.isNotEmpty()) {
                            item(key = "done") {
                                DoneHeader(done.size, onClear = { confirmClear = true }, Modifier.animateItem(motion.quick(), motion.emphasized(), motion.quick()))
                            }
                            items(done, key = { "task|${it.id}" }) { task ->
                                TaskRow(task, actions, Modifier.animateItem(motion.quick(), motion.emphasized(), motion.quick()))
                            }
                        }
                    }
                }
                if (!tasks.isNullOrEmpty()) item(key = "note") { Note(stringResource(R.string.tasks_note), Modifier.padding(top = NoorSpacing.md)) }
            }
            UndoBar(state.deletedTask, actions.onUndoDelete, actions.onForgetDeleted, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (confirmClear) {
        NoorConfirmDialog(
            title = stringResource(R.string.tasks_clear_title),
            message = pluralStringResource(R.plurals.tasks_clear_message, done.size, number(done.size)),
            confirmLabel = stringResource(R.string.tasks_clear),
            dismissLabel = stringResource(R.string.tasks_cancel),
            onConfirm = {
                confirmClear = false
                actions.onClearCompleted()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun number(value: Int): String = NoorFormat.number(value.toLong(), LocalAppearance.current.numerals)

/** How the list stands: a ring that fills as tasks are done, and how many are left. */
@Composable
private fun TasksSummary(open: Int, done: Int, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val total = open + done
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, Noor.motion.standard(), label = "tasks-progress")
    val title = pluralStringResource(R.plurals.tasks_open_count, open, number(open))
    val subtitle = when {
        total == 0 -> stringResource(R.string.tasks_summary_start)
        open == 0 -> stringResource(R.string.tasks_summary_all_done)
        else -> stringResource(R.string.tasks_summary_done, number(done), number(total))
    }
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(colors, NoorShapes.extraLarge, strong = true)
            .padding(NoorSpacing.xl)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            val track = colors.glassStrong
            val tint = colors.accentGlow
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                val arc = Size(size.minDimension - stroke, size.minDimension - stroke)
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                if (progress > 0f) drawArc(tint, -90f, 360f * progress, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Icon(NoorIcons.Checklist, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(NoorSpacing.lg))
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.headline, color = colors.textPrimary)
            Text(subtitle, style = Noor.type.bodySmall, color = colors.textSecondary)
        }
    }
}

/** No tasks yet: what the page is for, and the two ways to fill it. */
@Composable
private fun TasksEmpty(modifier: Modifier = Modifier) {
    val colors = Noor.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(NoorShapes.pill).background(colors.glass), contentAlignment = Alignment.Center) {
            Icon(NoorIcons.Checklist, null, tint = colors.accentGlow, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(NoorSpacing.lg))
        Text(stringResource(R.string.tasks_empty_title), style = Noor.type.title, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(stringResource(R.string.tasks_empty), style = Noor.type.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
    }
}

/**
 * The line a new task is written on. Enter adds it and keeps the keyboard up for the next one, as
 * a shopping list is written. [focus] puts the cursor there as the page opens.
 */
@Composable
private fun NewTaskField(focus: Boolean, onAdd: (String) -> Boolean, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val text = rememberTextFieldState()
    val requester = remember { FocusRequester() }
    val hint = stringResource(R.string.tasks_new_hint)
    val add = {
        if (onAdd(text.text.toString())) text.clearText()
    }
    if (focus) LaunchedEffect(Unit) { requester.requestFocus() }
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight)
            .glass(colors, NoorShapes.pill)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Plus, null, tint = colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.text.isEmpty()) {
                Text(hint, style = Noor.type.body, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                state = text,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = Noor.type.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accentGlow),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { add() },
                modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = hint },
            )
        }
        if (text.text.isNotBlank()) {
            AddButton(onClick = add)
        } else {
            Spacer(Modifier.size(NoorSizes.touchTarget))
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    val colors = Noor.colors
    val label = stringResource(R.string.tasks_add)
    Box(
        Modifier
            .size(NoorSizes.touchTarget)
            .clip(NoorShapes.pill)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).clip(NoorShapes.pill).background(colors.accent), contentAlignment = Alignment.Center) {
            Icon(NoorIcons.Check, null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * One task on its own glass: its circle (a tap ticks it off or opens it again) and its words.
 * Swiping it towards the start deletes it; TalkBack offers the same as an action.
 */
@Composable
private fun TaskRow(task: NoorTask, actions: SpacesActions, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val dismiss = rememberSwipeToDismissBoxState()
    val deleteLabel = stringResource(R.string.tasks_delete)
    val toggle = {
        if (hapticsOn) haptics.performHapticFeedback(if (task.done) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
        actions.onTaskDone(task.id, !task.done)
    }
    SwipeToDismissBox(
        state = dismiss,
        backgroundContent = { DeleteBackground(visible = dismiss.dismissDirection == SwipeToDismissBoxValue.EndToStart) },
        modifier = modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs),
        enableDismissFromStartToEnd = false,
        onDismiss = { actions.onDeleteTask(task) },
    ) {
        val stateText = stringResource(if (task.done) R.string.tasks_state_done else R.string.tasks_state_open)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(NoorShapes.large)
                // The page's own colour under the glass, so the delete colour shows only once the task moves.
                .background(colors.background)
                .glass(colors, NoorShapes.large)
                .clickable(role = Role.Checkbox, onClick = toggle)
                .semantics(mergeDescendants = true) {
                    toggleableState = if (task.done) ToggleableState.On else ToggleableState.Off
                    stateDescription = stateText
                    customActions = listOf(CustomAccessibilityAction(deleteLabel) { actions.onDeleteTask(task); true })
                }
                .heightIn(min = 60.dp)
                .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TaskCircle(task.done)
            Spacer(Modifier.width(NoorSpacing.md))
            Text(
                task.title,
                style = Noor.type.body,
                color = if (task.done) colors.textTertiary else colors.textPrimary,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The circle of a task: an empty ring while open, filled with a tick once done. */
@Composable
internal fun TaskCircle(done: Boolean, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val colors = Noor.colors
    val fill by animateColorAsState(if (done) colors.accent else colors.accent.copy(alpha = 0f), Noor.motion.quick(), label = "task-fill")
    val ring by animateColorAsState(if (done) colors.accent else colors.textTertiary, Noor.motion.quick(), label = "task-ring")
    Box(
        modifier
            .size(size)
            .clip(NoorShapes.pill)
            .background(fill)
            .border(2.dp, ring, NoorShapes.pill),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(NoorIcons.Check, null, tint = colors.onAccent, modifier = Modifier.size(size * 0.62f))
    }
}

/** What shows under a task as it is swiped away: the danger colour and a bin at its end. */
@Composable
private fun DeleteBackground(visible: Boolean) {
    if (!visible) return
    val colors = Noor.colors
    Box(
        Modifier.fillMaxSize().clip(NoorShapes.large).background(colors.danger).padding(horizontal = NoorSpacing.xl),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(NoorIcons.Trash, null, tint = colors.onDanger, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun DoneHeader(count: Int, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        SectionHeader(stringResource(R.string.tasks_done, number(count)), Modifier.weight(1f))
        Text(
            stringResource(R.string.tasks_clear),
            style = Noor.type.label,
            color = Noor.colors.accentGlow,
            modifier = Modifier
                .padding(end = NoorSpacing.sm)
                .clip(NoorShapes.pill)
                .clickable(role = Role.Button, onClick = onClear)
                .padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
        )
    }
}

/**
 * "Deleted" with an Undo, at the bottom for a few seconds after a delete. Gone on its own, or at
 * the next delete (which replaces it).
 */
@Composable
private fun UndoBar(task: NoorTask?, onUndo: () -> Unit, onTimeout: () -> Unit, modifier: Modifier = Modifier) {
    val motion = Noor.motion
    LaunchedEffect(task) {
        if (task != null) {
            delay(UNDO_MILLIS)
            onTimeout()
        }
    }
    // Keeps the last task's words while the bar slides away.
    var shown by remember { mutableStateOf(task) }
    if (task != null) shown = task
    AnimatedVisibility(
        visible = task != null,
        modifier = modifier,
        enter = slideInVertically(motion.emphasized()) { it } + fadeIn(motion.standard()),
        exit = slideOutVertically(motion.standard()) { it } + fadeOut(motion.quick()),
    ) {
        val colors = Noor.colors
        Row(
            Modifier
                .navigationBarsPadding()
                .padding(NoorSpacing.lg)
                .fillMaxWidth()
                .glass(colors, NoorShapes.pill, strong = true)
                .padding(start = NoorSpacing.xl, end = NoorSpacing.xs)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        ) {
            Text(
                stringResource(R.string.tasks_deleted, shown?.title.orEmpty()),
                style = Noor.type.bodySmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.tasks_undo),
                style = Noor.type.label,
                color = colors.accentGlow,
                modifier = Modifier
                    .clip(NoorShapes.pill)
                    .clickable(role = Role.Button, onClick = onUndo)
                    .heightIn(min = NoorSizes.touchTarget)
                    .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
            )
        }
    }
}

private const val UNDO_MILLIS = 5_000L
