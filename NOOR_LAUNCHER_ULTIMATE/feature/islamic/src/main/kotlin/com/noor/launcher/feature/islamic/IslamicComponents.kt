package com.noor.launcher.feature.islamic

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.rememberSyncedTextFieldState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A page of the Islamic Center: NOOR's top bar over the page's content, inside the safe area. */
@Composable
internal fun IslamicPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Noor.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        NoorTopBar(title, onBack = onBack, backLabel = stringResource(R.string.islamic_back), actions = actions)
        content()
    }
}

@Composable
internal fun IslamicList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = NoorSpacing.xxxl),
        content = content,
    )
}

/** Shrinks a little while pressed, the way a card answers a finger. */
@Composable
internal fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) PRESSED_SCALE else 1f, Noor.motion.quick(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private const val PRESSED_SCALE = 0.97f

/**
 * A number in an eight-pointed star: two overlapping squares, the medallion that marks surah
 * and juz numbers in many printed mushafs.
 */
@Composable
internal fun StarBadge(text: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val tint = Noor.colors.islamic
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val path = eightPointStar(center, this.size.minDimension / 2f * 0.94f)
            drawPath(path, tint.copy(alpha = 0.10f))
            drawPath(path, tint, style = Stroke(width = 1.4.dp.toPx()))
        }
        Text(text, style = Noor.type.label, color = Noor.colors.textPrimary, maxLines = 1)
    }
}

/** Two squares turned 45° to each other, traced as one outline. */
internal fun eightPointStar(center: Offset, radius: Float): Path {
    val inner = radius * 0.79f
    return Path().apply {
        for (i in 0 until 16) {
            val r = if (i % 2 == 0) radius else inner
            val a = -PI / 2 + i * PI / 8
            val x = center.x + r * cos(a).toFloat()
            val y = center.y + r * sin(a).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** NOOR's search pill: glass, a magnifier and a clear button once something is typed. */
@Composable
internal fun IslamicSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = Noor.type.body,
) {
    val focus = LocalFocusManager.current
    Row(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .heightIn(min = NoorSizes.searchBarHeight)
            .glass(Noor.colors, NoorShapes.pill)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Search, null, tint = Noor.colors.textSecondary, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
        Spacer(Modifier.width(NoorSpacing.sm))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(hint, style = Noor.type.body, color = Noor.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                state = rememberSyncedTextFieldState(value, onValueChange),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = textStyle.copy(color = Noor.colors.textPrimary),
                cursorBrush = SolidColor(Noor.colors.accentGlow),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            )
        }
        if (value.isNotEmpty()) {
            NoorIconButton(NoorIcons.Close, stringResource(R.string.quran_clear_search), tint = Noor.colors.textSecondary) { onValueChange("") }
        } else {
            Spacer(Modifier.size(NoorSizes.touchTarget))
        }
    }
}

/** An Apple-style segmented control: a glass track with a thumb that slides to the choice. */
@Composable
internal fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .glass(Noor.colors, NoorShapes.pill)
            .padding(3.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by animateDpAsState(segment * selected, Noor.motion.gentleSpring(), label = "segment")
        Box(
            Modifier
                .offset { IntOffset(offset.roundToPx(), 0) }
                .width(segment)
                .heightIn(min = 34.dp)
                .clip(NoorShapes.pill)
                .background(Noor.colors.accent),
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(NoorShapes.pill)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = Noor.type.label,
                        color = if (isSelected) Noor.colors.onAccent else Noor.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A tool of the hub: a tinted glyph, a name and one line of what it does. */
@Composable
internal fun ToolTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(interaction)
            .heightIn(min = 120.dp)
            .glass(Noor.colors, NoorShapes.large)
            .clip(NoorShapes.large)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(NoorSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
    ) {
        GlyphCircle(icon)
        Spacer(Modifier.weight(1f, fill = false).heightIn(min = NoorSpacing.sm))
        Text(title, style = Noor.type.titleSmall, color = Noor.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = Noor.type.caption, color = Noor.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GlyphCircle(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(NoorShapes.pill).background(Noor.colors.islamic.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Noor.colors.islamic, modifier = Modifier.size(size * 0.55f))
    }
}

/** A caption that names where a text comes from, under the text. */
@Composable
internal fun SourceNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Noor.type.caption,
        color = Noor.colors.textTertiary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.lg),
    )
}

/** A loading placeholder that keeps the page's height steady, read as "loading" by TalkBack. */
@Composable
internal fun LoadingBlock(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 200.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(8.dp).clip(NoorShapes.pill).background(Noor.colors.islamic.copy(alpha = 0.6f)))
    }
}

/** A row that fills the page's width with two equal cells. */
@Composable
internal fun TwoColumns(
    modifier: Modifier = Modifier,
    start: @Composable (Modifier) -> Unit,
    end: (@Composable (Modifier) -> Unit)?,
) {
    Row(
        modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.md),
    ) {
        start(Modifier.weight(1f).fillMaxHeight())
        if (end != null) end(Modifier.weight(1f).fillMaxHeight()) else Spacer(Modifier.weight(1f))
    }
}

/** Formats a count with the user's numerals. */
@Composable
internal fun num(value: Int): String = NoorFormat.number(value.toLong(), LocalAppearance.current.numerals)

/** Ayah numbers inside the Quran text always use Arabic-Indic digits, as the mushaf does. */
internal fun mushafNumber(value: Int): String = NoorFormat.number(value.toLong(), NumeralStyle.EASTERN_ARABIC)

/** A light tick, when the user left touch feedback on. */
internal fun View.tick(enabled: Boolean) {
    if (enabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

/** A firmer confirmation: a round or a dhikr completed, the Qibla found. */
internal fun View.confirm(enabled: Boolean) {
    if (!enabled) return
    val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
    performHapticFeedback(type)
}

@Composable
internal fun hapticsOn(): Boolean = LocalHapticsEnabled.current

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun Context.copyText(label: String, text: String) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun Context.shareText(text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
