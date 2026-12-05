package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A title over a row of pills, one of them chosen: for a handful of short options that all fit
 * on the row (it scrolls sideways if they do not). Lives on a [GlassGroup] like the other rows.
 */
@Composable
fun ChipsRow(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    Column(modifier.fillMaxWidth().padding(top = NoorSpacing.md, bottom = NoorSpacing.xs)) {
        Row(Modifier.padding(horizontal = NoorSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(NoorSizes.iconSmall))
                Spacer(Modifier.width(NoorSpacing.sm))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Noor.type.body, color = Noor.colors.textPrimary)
                if (!subtitle.isNullOrEmpty()) Text(subtitle, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = NoorSpacing.md)
                .selectableGroup(),
        ) {
            options.forEachIndexed { index, label -> NoorChip(label, onClick = { onSelect(index) }, selected = index == selected) }
        }
    }
}

/**
 * NOOR's compact pill, for a choice or an action. With [selected] it is one option of a group: the
 * chosen one is filled with the accent, and TalkBack hears a radio button and whether it is chosen
 * (put the chips in a `selectableGroup`). Without it, it is an action such as a suggested question:
 * a quiet glass pill with an optional [icon]. Either way the touch area is 48 dp tall and the pill
 * drawn inside it is smaller, so a row of chips stays light.
 */
@Composable
fun NoorChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    icon: ImageVector? = null,
) {
    val colors = Noor.colors
    val chosen = selected == true
    val container by animateColorAsState(if (chosen) colors.accent else colors.glassStrong, Noor.motion.quick(), label = "chip")
    val content = when {
        chosen -> colors.onAccent
        selected == null -> colors.textPrimary
        else -> colors.textSecondary
    }
    val interaction = if (selected != null) {
        Modifier.selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Box(
        modifier
            .heightIn(min = NoorSizes.touchTarget)
            .then(interaction)
            .padding(horizontal = ChipInset),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(NoorShapes.pill)
                .background(container)
                .heightIn(min = ChipHeight)
                .widthIn(min = ChipMinWidth)
                .padding(start = if (icon != null) NoorSpacing.sm else NoorSpacing.md, end = NoorSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (chosen) content else colors.accentGlow, modifier = Modifier.size(ChipIcon))
                Spacer(Modifier.width(NoorSpacing.xs))
            }
            Text(label, style = Noor.type.label, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

private val ChipHeight = 34.dp
private val ChipMinWidth = 44.dp
private val ChipIcon = 16.dp
private val ChipInset = 4.dp

/**
 * Title, value and two round buttons that step through a list (a minus and a plus). Pass null
 * for a side that has nowhere to go: its button dims.
 */
@Composable
fun StepperRow(
    title: String,
    value: String,
    onDecrease: (() -> Unit)?,
    onIncrease: (() -> Unit)?,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.sm, top = NoorSpacing.sm, bottom = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.body, color = Noor.colors.textPrimary)
            Text(value, style = Noor.type.titleSmall, color = Noor.colors.accentGlow)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        StepButton(NoorIcons.Minus, decreaseLabel, onDecrease)
        StepButton(NoorIcons.Plus, increaseLabel, onIncrease)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: (() -> Unit)?) {
    Box(
        Modifier
            .size(NoorSizes.touchTarget)
            .clickable(enabled = onClick != null, role = Role.Button, onClickLabel = label) { onClick?.invoke() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).clip(NoorShapes.pill).background(Noor.colors.glassStrong),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (onClick != null) Noor.colors.textPrimary else Noor.colors.textTertiary,
                modifier = Modifier.size(NoorSizes.iconSmall),
            )
        }
    }
}

/**
 * The days of the week as round toggles, like the repeat days of an iOS alarm. [labels] are the
 * short names in the order to show (the caller starts the week where the user's locale does);
 * [descriptions] are the full names read by TalkBack.
 */
@Composable
fun WeekdayPicker(
    labels: List<String>,
    descriptions: List<String>,
    selected: List<Boolean>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = NoorSpacing.md, vertical = NoorSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        labels.forEachIndexed { index, label ->
            val on = selected.getOrElse(index) { false }
            val container by animateColorAsState(if (on) Noor.colors.accent else Noor.colors.glassStrong, Noor.motion.quick(), label = "day")
            Box(
                Modifier
                    .size(NoorSizes.touchTarget)
                    .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle(index) })
                    .semantics { contentDescription = descriptions.getOrElse(index) { label } },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(40.dp).clip(NoorShapes.pill).background(container), contentAlignment = Alignment.Center) {
                    Text(label, style = Noor.type.label, color = if (on) Noor.colors.onAccent else Noor.colors.textSecondary, maxLines = 1)
                }
            }
        }
    }
}

/**
 * A drum of values that snaps to the middle line, as in iOS pickers. [cyclic] wheels go round
 * (minutes after 59 come back to 00). TalkBack treats it as a slider: swipe up or down to step.
 */
@Composable
fun NoorWheel(
    values: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
) {
    val count = values.size
    if (count == 0) return
    val total = if (cyclic) count * CYCLIC_REPEAT else count
    val middle = if (cyclic) count * (CYCLIC_REPEAT / 2) else 0
    val state = rememberLazyListState(initialFirstVisibleItemIndex = middle + selected.coerceIn(0, count - 1))
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val itemPx = with(LocalDensity.current) { WheelItemHeight.toPx() }
    val latestSelect by rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val centered by remember {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0 }
    }
    // Ticks under the finger, and the choice once the drum stops.
    LaunchedEffect(state) {
        snapshotFlow { centered }.distinctUntilChanged().drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.filter { !it }.collect { latestSelect(centered.mod(count)) }
    }
    // A choice made elsewhere (or restored) turns the drum.
    LaunchedEffect(selected) {
        if (!state.isScrollInProgress && centered.mod(count) != selected) {
            val base = if (cyclic) centered - centered.mod(count) else 0
            state.scrollToItem(base + selected.coerceIn(0, count - 1))
        }
    }
    Box(
        modifier
            .height(WheelItemHeight * WHEEL_VISIBLE)
            // The drum's turn is its own: the page's large title does not fold with it.
            .holdsTopBar(turning = state.isScrollInProgress)
            .semantics {
                contentDescription = label
                stateDescription = values[selected.coerceIn(0, count - 1)]
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..(count - 1).toFloat(), steps = (count - 2).coerceAtLeast(0))
                setProgress { target ->
                    val index = target.roundToInt().coerceIn(0, count - 1)
                    scope.launch { state.scrollToItem((if (cyclic) centered - centered.mod(count) else 0) + index) }
                    latestSelect(index)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The selection band behind the middle row.
        Box(
            Modifier
                .fillMaxWidth()
                .height(WheelItemHeight)
                .clip(NoorShapes.small)
                .background(Noor.colors.glassStrong),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = WheelItemHeight * (WHEEL_VISIBLE / 2)),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        ) {
            items(total) { index ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(WheelItemHeight)
                        .graphicsLayer {
                            val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                            val center = state.layoutInfo.viewportStartOffset + state.layoutInfo.viewportSize.height / 2f
                            val distance = info?.let { abs(it.offset + it.size / 2f - center) / itemPx } ?: WHEEL_VISIBLE.toFloat()
                            alpha = (1f - distance * WHEEL_FADE).coerceIn(WHEEL_MIN_ALPHA, 1f)
                            val scale = (1f - distance * WHEEL_SHRINK).coerceIn(WHEEL_MIN_SCALE, 1f)
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(values[index.mod(count)], style = Noor.type.title, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Clip)
                }
            }
        }
    }
}

/**
 * A time of day on wheels: hours and minutes (always laid out left to right, as clocks are), and
 * the morning and evening wheel in 12-hour time. [minuteOfDay] counts from midnight; [number]
 * writes a number in the user's numerals.
 */
@Composable
fun NoorTimeWheel(
    minuteOfDay: Int,
    use24Hour: Boolean,
    onChange: (Int) -> Unit,
    number: (Int) -> String,
    amLabel: String,
    pmLabel: String,
    hourLabel: String,
    minuteLabel: String,
    modifier: Modifier = Modifier,
) {
    val hour = minuteOfDay / MINUTES_PER_HOUR
    val minute = minuteOfDay % MINUTES_PER_HOUR
    val latest by rememberUpdatedState(minuteOfDay)
    val hours = remember(use24Hour) {
        if (use24Hour) (0 until HOURS_PER_DAY).map { number(it).padStart(2, number(0).first()) } else (1..HALF_DAY).map { number(it) }
    }
    val minutes = remember { (0 until MINUTES_PER_HOUR).map { number(it).padStart(2, number(0).first()) } }
    Row(modifier.fillMaxWidth().padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                val hourIndex = if (use24Hour) hour else (hour + HALF_DAY - 1) % HALF_DAY
                NoorWheel(hours, hourIndex, { picked ->
                    val current = latest / MINUTES_PER_HOUR
                    val nextHour = if (use24Hour) picked else (picked + 1) % HALF_DAY + if (current >= HALF_DAY) HALF_DAY else 0
                    onChange(nextHour * MINUTES_PER_HOUR + latest % MINUTES_PER_HOUR)
                }, hourLabel, Modifier.weight(1f), cyclic = true)
                Text(":", style = Noor.type.title, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.xs))
                NoorWheel(minutes, minute, { picked ->
                    onChange(latest / MINUTES_PER_HOUR * MINUTES_PER_HOUR + picked)
                }, minuteLabel, Modifier.weight(1f), cyclic = true)
            }
        }
        if (!use24Hour) {
            Spacer(Modifier.width(NoorSpacing.sm))
            NoorWheel(listOf(amLabel, pmLabel), if (hour >= HALF_DAY) 1 else 0, { picked ->
                val h = latest / MINUTES_PER_HOUR % HALF_DAY + picked * HALF_DAY
                onChange(h * MINUTES_PER_HOUR + latest % MINUTES_PER_HOUR)
            }, "$amLabel / $pmLabel", Modifier.width(72.dp))
        }
    }
}

/**
 * A button that acts only when held: it fills from its start edge over [holdMillis], and acts
 * when full. Letting go early empties it. TalkBack users activate it with a double tap, as a
 * long hold is hard to do with a screen reader.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    hint: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 2_500,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latest by rememberUpdatedState(onConfirm)
    var done by remember { mutableStateOf(false) }
    val fill = Noor.colors.accent
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .heightIn(min = 60.dp)
            .fillMaxWidth()
            .clip(NoorShapes.pill)
            .background(Noor.colors.glassStrong)
            .drawBehind {
                val width = size.width * progress.value
                val left = if (rtl) size.width - width else 0f
                drawRoundRect(fill, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        if (done) return@detectTapGestures
                        val fillUp = scope.launch {
                            progress.animateTo(1f, tween(((1f - progress.value) * holdMillis).toInt(), easing = LinearEasing))
                            done = true
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            latest()
                        }
                        tryAwaitRelease()
                        if (!done) {
                            fillUp.cancel()
                            scope.launch { progress.animateTo(0f, tween(RELEASE_MILLIS)) }
                        }
                    },
                )
            }
            .semantics {
                contentDescription = "$text. $hint"
                onClick(label = text) {
                    latest()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            Text(hint, style = Noor.type.caption, color = Noor.colors.textSecondary)
        }
    }
}

private val WheelItemHeight = 44.dp
private const val WHEEL_VISIBLE = 5
private const val WHEEL_FADE = 0.32f
private const val WHEEL_MIN_ALPHA = 0.18f
private const val WHEEL_SHRINK = 0.08f
private const val WHEEL_MIN_SCALE = 0.8f
private const val CYCLIC_REPEAT = 400
private const val RELEASE_MILLIS = 220
private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
private const val HALF_DAY = 12

/**
 * A choice between a few views of the same thing, as iOS's segmented control: the options side by
 * side in a glass pill, the chosen one on an accent thumb that slides across when another is
 * picked, with a light tick. TalkBack reads each option as a tab, and which one is selected.
 */
@Composable
fun NoorSegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val colors = Noor.colors
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumb by animateFloatAsState(selected.coerceIn(0, options.lastIndex).toFloat(), Noor.motion.responsive(), label = "segment")
    Row(
        modifier
            .fillMaxWidth()
            .glass(colors, NoorShapes.pill)
            .padding(SegmentInset)
            .selectableGroup()
            .drawBehind {
                val width = size.width / options.size
                val along = if (rtl) options.lastIndex - thumb else thumb
                drawRoundRect(colors.accent, topLeft = Offset(along * width, 0f), size = Size(width, size.height), cornerRadius = CornerRadius(size.height / 2))
            },
    ) {
        options.forEachIndexed { index, label ->
            val chosen = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = SegmentHeight)
                    .clip(NoorShapes.pill)
                    .selectable(selected = chosen, interactionSource = null, indication = null, role = Role.Tab) {
                        if (!chosen) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(index)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = Noor.type.label,
                    color = if (chosen) colors.onAccent else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = NoorSpacing.sm),
                )
            }
        }
    }
}

private val SegmentInset = 4.dp
private val SegmentHeight = 40.dp

