package com.noor.launcher.core.designsystem.component

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How far a page's large title has folded into its top bar. The title starts large under the bar;
 * as the page scrolls it slides up under the bar, whose own small title then fades in, as on iOS.
 * Scrolling back to the top unfolds it. A page whose content does not scroll keeps its large title.
 *
 * Connect [nestedScrollConnection] to the page's scrolling content ([NoorPage] does).
 */
@Stable
class NoorTopBarState internal constructor(initialFolded: Float) {

    /** Pixels folded so far: 0 is all large, [range] all folded. */
    internal var folded by mutableFloatStateOf(initialFolded)
        private set

    /** The large title's height, measured by the bar: how far there is to fold. */
    internal var range by mutableFloatStateOf(0f)

    /** The settle after a fling. Set from the theme's motion, so Reduce Motion makes it a snap. */
    internal var settleSpec: AnimationSpec<Float> = snap()

    /**
     * Parts of the page that scroll on their own (a picker's drum) and are under the finger or still
     * turning. Their scroll reaches the bar too; while any holds it, the bar leaves it alone.
     */
    internal var holds = 0

    /**
     * Whether the page's content has moved up under the bar since it was last at its top. An inline
     * bar (no large title) draws its hairline then, as on iOS.
     */
    internal var scrolledUnder by mutableStateOf(false)
        private set

    /** 0 while the title is large, 1 once it has folded into the bar. */
    val fraction: Float
        get() = if (range > 0f) (folded / range).coerceIn(0f, 1f) else 0f

    /** Folds by [delta] (a negative delta folds, a positive one unfolds); returns what it used. */
    internal fun fold(delta: Float): Float {
        val before = folded
        folded = (folded - delta).coerceIn(0f, max(range, 0f))
        return before - folded
    }

    /** Never left halfway: once the finger and the fling stop, the title goes to the nearer end. */
    internal suspend fun settle() {
        val end = if (fraction < 0.5f) 0f else range
        if (range <= 0f || folded == end) return
        animate(folded, end, animationSpec = settleSpec) { value, _ -> folded = value }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        // Moving down the page folds the title before the content moves...
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0f && holds == 0) Offset(0f, fold(available.y)) else Offset.Zero

        // ...and what is left of a pull once the content is back at its top unfolds it.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (holds > 0) return Offset.Zero
            when {
                consumed.y < 0f -> scrolledUnder = true
                available.y > 0f -> scrolledUnder = false
            }
            return if (available.y > 0f) Offset(0f, fold(available.y)) else Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            settle()
            return Velocity.Zero
        }
    }

    companion object {
        internal val Saver = Saver<NoorTopBarState, Float>(save = { it.folded }, restore = { NoorTopBarState(it) })
    }
}

/**
 * A top bar's fold, kept across configuration changes. Give [keys] that name the page where one bar
 * shows several pages in turn, so each page starts with its title large.
 */
@Composable
fun rememberNoorTopBarState(vararg keys: Any?): NoorTopBarState {
    val state = rememberSaveable(*keys, saver = NoorTopBarState.Saver) { NoorTopBarState(0f) }
    val settle = Noor.motion.standard<Float>()
    SideEffect { state.settleSpec = settle }
    return state
}

/**
 * A page's top bar, as on iOS: the back button and the page's actions in a row, the page's title
 * large under them. As the page scrolls (with [state] connected to it, as [NoorPage] does) the large
 * title slides up under the row and the row's own small title fades in, over a hairline.
 * With [largeTitle] false the bar is inline: only the row's small title, for a page whose content
 * opens with a heading of its own (a surah's frame); its hairline shows once the content scrolls.
 * Mirrors in RTL: back and the title at the right, actions at the left.
 */
@Composable
fun NoorTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backLabel: String = "",
    largeTitle: Boolean = true,
    state: NoorTopBarState = rememberNoorTopBarState(title),
    actions: @Composable RowScope.() -> Unit = {},
) {
    val divider = Noor.colors.divider
    // TalkBack reads one title: the large one, or the small one once the large one has gone.
    val folded by remember(state) { derivedStateOf { state.fraction >= 0.5f } }
    val smallTitleHeading = !largeTitle || folded
    val inlineLine by animateFloatAsState(
        targetValue = if (!largeTitle && state.scrolledUnder) 1f else 0f,
        animationSpec = Noor.motion.quick(),
        label = "hairline",
    )
    if (!largeTitle) {
        // Nothing to fold: the content keeps the whole scroll.
        SideEffect { state.range = 0f }
    }
    Column(
        modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val shown = if (largeTitle) state.fraction else inlineLine
                if (shown > 0f) {
                    val line = max(1f, HairlineWidth.toPx())
                    drawRect(divider, topLeft = Offset(0f, size.height - line), size = Size(size.width, line), alpha = shown)
                }
            },
    ) {
        BarRow(onBack, backLabel, actions) {
            Text(
                title,
                style = Noor.type.titleSmall,
                color = Noor.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = if (largeTitle) ((state.fraction - SMALL_TITLE_FROM) / (1f - SMALL_TITLE_FROM)).coerceIn(0f, 1f) else 1f
                    }
                    .then(if (smallTitleHeading) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics { }),
            )
        }
        if (largeTitle) {
            Text(
                title,
                style = Noor.type.largeTitle,
                color = Noor.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .foldUnder(state)
                    .padding(start = NoorSpacing.screen, end = NoorSpacing.screen, bottom = NoorSpacing.xs)
                    .then(if (folded) Modifier.clearAndSetSemantics { } else Modifier.semantics { heading() }),
            )
        }
    }
}

/**
 * A page: its [NoorTopBar] over [content], the large title folding into the bar as the content
 * scrolls ([largeTitle] false for an inline bar). The content's vertical scroll (a LazyColumn or
 * verticalScroll) reaches the bar through this page; nothing else needs connecting.
 */
@Composable
fun NoorPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backLabel: String = "",
    largeTitle: Boolean = true,
    state: NoorTopBarState = rememberNoorTopBarState(title),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.nestedScroll(state.nestedScrollConnection)) {
        NoorTopBar(title, onBack = onBack, backLabel = backLabel, largeTitle = largeTitle, state = state, actions = actions)
        CompositionLocalProvider(LocalNoorTopBar provides state) { content() }
    }
}

/** The bar of the page around a component, for one that scrolls on its own ([holdsTopBar]). */
internal val LocalNoorTopBar = staticCompositionLocalOf<NoorTopBarState?> { null }

/**
 * For a part of a page that scrolls on its own, such as a picker's drum: while the finger is on it
 * and while it still turns ([turning]), the page's large title stays as it is, so the first stretch
 * of a turn is not spent folding the title.
 */
@Composable
internal fun Modifier.holdsTopBar(turning: Boolean): Modifier {
    val bar = LocalNoorTopBar.current ?: return this
    DisposableEffect(bar, turning) {
        if (turning) bar.holds++
        onDispose { if (turning) bar.holds-- }
    }
    return pointerInput(bar) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            bar.holds++
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
            } finally {
                bar.holds--
            }
        }
    }
}

/** Lays the large title out shortened by what has folded, its top cut off under the bar's row. */
private fun Modifier.foldUnder(state: NoorTopBarState) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val range = placeable.height.toFloat()
    state.range = range
    val folded = state.folded.coerceIn(0f, range).roundToInt()
    layout(placeable.width, placeable.height - folded) { placeable.placeRelative(0, -folded) }
}

/** The bar's row: back at the start, the actions at the end, [title] centred between them. */
@Composable
private fun BarRow(
    onBack: (() -> Unit)?,
    backLabel: String,
    actions: @Composable RowScope.() -> Unit,
    title: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box { if (onBack != null) NoorIconButton(NoorIcons.Back, backLabel, onClick = onBack) }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            Box { title() }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = BarRowHeight).padding(horizontal = NoorSpacing.xs),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = measurables[0].measure(loose)
        val end = measurables[1].measure(loose)
        // The title stays centred on the screen, so it keeps clear of the wider side on both sides.
        val side = max(start.width, end.width)
        val middle = measurables[2].measure(loose.copy(maxWidth = (constraints.maxWidth - 2 * side).coerceAtLeast(0)))
        val height = maxOf(constraints.minHeight, start.height, end.height, middle.height)
        layout(constraints.maxWidth, height) {
            start.placeRelative(0, (height - start.height) / 2)
            end.placeRelative(constraints.maxWidth - end.width, (height - end.height) / 2)
            middle.placeRelative((constraints.maxWidth - middle.width) / 2, (height - middle.height) / 2)
        }
    }
}

private val BarRowHeight = 52.dp
private val HairlineWidth = 0.5.dp

/** The small title shows over the last part of the fold, once the large one is nearly gone. */
private const val SMALL_TITLE_FROM = 0.6f
