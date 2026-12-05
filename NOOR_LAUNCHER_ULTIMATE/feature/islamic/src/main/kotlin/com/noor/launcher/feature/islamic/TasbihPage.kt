package com.noor.launcher.feature.islamic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.component.pressScale
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihTargets
import com.noor.launcher.core.islamic.tasbih.TasbihTick
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.isArabicUi
import kotlinx.coroutines.delay

@Composable
fun TasbihPage(onBack: () -> Unit, viewModel: TasbihViewModel = hiltViewModel()) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    // Bumped when a round completes: the ring answers with a short pulse and a word.
    var rounds by remember { mutableIntStateOf(0) }
    var showRound by remember { mutableStateOf(false) }
    val view = LocalView.current
    val arabic = isArabicUi()
    LaunchedEffect(rounds) {
        if (rounds > 0) {
            showRound = true
            delay(ROUND_MESSAGE_MS)
            showRound = false
        }
    }
    IslamicPageScaffold(
        title = stringResource(R.string.tasbih_title),
        onBack = onBack,
        actions = {
            NoorIconButton(NoorIcons.Refresh, stringResource(R.string.tasbih_reset)) { confirmReset = true }
        },
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhraseChips(ui.phrase, arabic, viewModel::choose)
            Spacer(Modifier.height(NoorSpacing.lg))
            Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(horizontal = NoorSpacing.xl), contentAlignment = Alignment.Center) {
                if (ui.phrase != TasbihPhrase.FREE) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ui.phrase.arabic, style = Noor.type.quranHeading, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
                        if (!arabic) Text(ui.phrase.transliteration, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
                    }
                } else {
                    Text(stringResource(R.string.tasbih_free), style = Noor.type.title, color = Noor.colors.textSecondary)
                }
            }
            CounterRing(
                count = ui.state.count,
                target = ui.state.target,
                progress = ui.state.progress,
                pulse = rounds,
                onTap = {
                    when (viewModel.tap()) {
                        TasbihTick.ROUND_COMPLETE -> {
                            view.confirm(ui.haptics)
                            rounds++
                        }
                        TasbihTick.COUNT -> view.tick(ui.haptics)
                        null -> Unit
                    }
                },
            )
            val roundAlpha by animateFloatAsState(if (showRound) 1f else 0f, Noor.motion.standard(), label = "round-message")
            Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
                if (showRound || roundAlpha > 0f) {
                    Text(
                        stringResource(R.string.tasbih_round_complete),
                        style = Noor.type.label,
                        color = Noor.colors.islamic,
                        modifier = Modifier.alpha(roundAlpha).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            Text(
                stringResource(R.string.tasbih_total, num(ui.state.total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())),
                style = Noor.type.bodySmall,
                color = Noor.colors.textSecondary,
            )
            Spacer(Modifier.height(NoorSpacing.lg))
            TargetChips(ui.state.target, viewModel::setTarget)
            Spacer(Modifier.height(NoorSpacing.lg))
            GlassGroup {
                ToggleRow(
                    stringResource(R.string.tasbih_haptics),
                    ui.haptics,
                    viewModel::setHaptics,
                    icon = NoorIcons.Hand,
                    iconTint = Noor.colors.islamic,
                )
            }
            Spacer(Modifier.height(NoorSpacing.xxxl))
        }
    }
    if (confirmReset) {
        NoorConfirmDialog(
            title = stringResource(R.string.tasbih_reset_title),
            message = stringResource(R.string.tasbih_reset_message),
            confirmLabel = stringResource(R.string.tasbih_reset),
            dismissLabel = stringResource(R.string.tasbih_cancel),
            onConfirm = {
                viewModel.reset()
                confirmReset = false
            },
            onDismiss = { confirmReset = false },
        )
    }
}

private const val ROUND_MESSAGE_MS = 1_600L

@Composable
private fun PhraseChips(selected: TasbihPhrase, arabic: Boolean, onChoose: (TasbihPhrase) -> Unit) {
    val ordered = remember { TasbihPhrase.entries.filter { it != TasbihPhrase.FREE } + TasbihPhrase.FREE }
    LazyRow(
        contentPadding = PaddingValues(horizontal = NoorSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
    ) {
        items(ordered, key = { it.id }) { phrase ->
            val isSelected = phrase == selected
            val label = when {
                phrase == TasbihPhrase.FREE -> stringResource(R.string.tasbih_free)
                arabic -> phrase.arabic
                else -> phrase.transliteration
            }
            Box(
                Modifier
                    .heightIn(min = 40.dp)
                    .glass(Noor.colors, NoorShapes.pill, islamicTint = isSelected)
                    .clip(NoorShapes.pill)
                    .then(if (isSelected) Modifier.background(Noor.colors.islamic.copy(alpha = 0.18f)) else Modifier)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onChoose(phrase) })
                    .padding(horizontal = NoorSpacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Noor.type.body, color = if (isSelected) Noor.colors.textPrimary else Noor.colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CounterRing(count: Int, target: Int, progress: Float, pulse: Int, onTap: () -> Unit) {
    val animated by animateFloatAsState(progress, Noor.motion.gentleSpring(), label = "tasbih-progress")
    // A short swell when a round completes, then back: keyed on the round count.
    var swell by remember { mutableStateOf(false) }
    LaunchedEffect(pulse) {
        if (pulse > 0) {
            swell = true
            delay(SWELL_MS)
            swell = false
        }
    }
    val scale by animateFloatAsState(if (swell) 1.04f else 1f, Noor.motion.bouncySpring(), label = "tasbih-swell")
    val track = Noor.colors.glassStrong
    val tint = Noor.colors.islamic
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(R.string.tasbih_count_description, num(count))
    val tapLabel = stringResource(R.string.tasbih_tap)
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = min(maxWidth * 0.74f, 300.dp)
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .pressScale(interaction)
                .clip(NoorShapes.pill)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = tapLabel, onClick = onTap)
                .semantics {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val arc = Size(this.size.width - stroke, this.size.height - stroke)
                drawCircle(tint.copy(alpha = 0.06f), radius = this.size.minDimension / 2 - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                if (target > 0) {
                    drawArc(tint, -90f, 360f * animated, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(num(count), style = Noor.type.clock, color = Noor.colors.textPrimary, maxLines = 1)
                Text(
                    if (target > 0) stringResource(R.string.tasbih_of_target, num(target)) else stringResource(R.string.tasbih_no_limit),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                )
            }
        }
    }
}

private const val SWELL_MS = 160L

@Composable
private fun TargetChips(target: Int, onTarget: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.tasbih_target), style = Noor.type.label, color = Noor.colors.textSecondary)
        Spacer(Modifier.height(NoorSpacing.sm))
        LazyRow(
            contentPadding = PaddingValues(horizontal = NoorSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        ) {
            items(TasbihTargets, key = { it }) { value ->
                val isSelected = value == target
                Box(
                    Modifier
                        .heightIn(min = NoorSizes.touchTarget - 8.dp)
                        .clip(NoorShapes.pill)
                        .background(if (isSelected) Noor.colors.accent else Noor.colors.glassStrong)
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onTarget(value) })
                        .padding(horizontal = NoorSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (value == 0) stringResource(R.string.tasbih_no_limit) else num(value),
                        style = Noor.type.label,
                        color = if (isSelected) Noor.colors.onAccent else Noor.colors.textPrimary,
                    )
                }
            }
        }
    }
}
