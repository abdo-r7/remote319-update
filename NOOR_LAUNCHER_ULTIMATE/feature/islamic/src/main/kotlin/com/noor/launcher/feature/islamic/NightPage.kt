package com.noor.launcher.feature.islamic

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.use24HourClock
import kotlinx.coroutines.delay

/**
 * A bedside clock: true black (OLED pixels off), dim amber text, the screen kept on and, if the
 * user wants, the window's brightness turned down to almost nothing. The content moves a few
 * pixels every minute so nothing burns in.
 */
@Composable
fun NightPage(onBack: () -> Unit, viewModel: IslamicViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    val prayer by viewModel.prayer.collectAsStateWithLifecycle()
    val dim = settings?.islamic?.nightDimScreen ?: true
    var controls by remember { mutableStateOf(true) }
    KeepAwakeAndImmersive(dim)
    // The options fade after a few seconds; a touch brings them back.
    LaunchedEffect(controls) {
        if (controls) {
            delay(CONTROLS_MS)
            controls = false
        }
    }
    val shift = burnInShift(clock.hour * 60 + clock.minute)
    val x by animateDpAsState(shift.first, Noor.motion.emphasized(), label = "night-x")
    val y by animateDpAsState(shift.second, Noor.motion.emphasized(), label = "night-y")
    val colors = Noor.colors
    val numerals = LocalAppearance.current.numerals
    val locale = currentLocale()
    val arabic = isArabicUi()
    val use24 = use24HourClock()
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.night)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.night_hint)) {
                controls = !controls
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.offset { IntOffset(x.roundToPx(), y.roundToPx()) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(NoorFormat.clock(clock, use24, numerals), style = Noor.type.nightClock, color = colors.nightText)
                if (!use24) {
                    Text(
                        NoorFormat.dayPeriod(clock, locale),
                        style = Noor.type.titleSmall,
                        color = colors.nightTextDim,
                        modifier = Modifier.padding(start = NoorSpacing.xs, bottom = NoorSpacing.lg),
                    )
                }
            }
            val s = settings
            if (s != null) {
                val hijri = viewModel.hijriToday(s.prayer)
                Text(
                    "${NoorFormat.weekday(clock.toLocalDate(), locale)} · ${NoorFormat.hijri(hijri, arabic, numerals)} ${stringResource(UiR.string.noor_hijri_suffix)}",
                    style = Noor.type.body,
                    color = colors.nightTextDim,
                    textAlign = TextAlign.Center,
                )
            }
            (prayer as? PrayerState.Ready)?.next?.let { next ->
                Spacer(Modifier.height(NoorSpacing.sm))
                val name = if (arabic) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
                Text(
                    "$name · ${NoorFormat.time(next.time, use24, numerals, locale)}",
                    style = Noor.type.bodySmall,
                    color = colors.nightTextDim,
                )
            }
        }
        AnimatedVisibility(
            visible = controls,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(Noor.motion.standard()),
            exit = fadeOut(Noor.motion.emphasized()),
        ) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(NoorSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                NoorIconButton(NoorIcons.Close, stringResource(R.string.night_leave), tint = colors.nightTextDim, onClick = onBack)
                Box(
                    Modifier
                        .heightIn(min = NoorSizes.touchTarget)
                        .clip(NoorShapes.pill)
                        .background(colors.nightTextDim.copy(alpha = if (dim) 0.22f else 0.08f))
                        .toggleable(value = dim, role = Role.Switch, onValueChange = { on ->
                            viewModel.update { it.copy(islamic = it.islamic.copy(nightDimScreen = on)) }
                        })
                        .padding(horizontal = NoorSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.night_dim), style = Noor.type.label, color = colors.nightText)
                }
            }
        }
    }
}

private const val CONTROLS_MS = 4_000L

/** A small, slow wander, the same for the same minute: about 12 dp either way. */
private fun burnInShift(minuteOfDay: Int): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
    val steps = listOf(0, 7, 12, 7, 0, -7, -12, -7)
    val x = steps[minuteOfDay % steps.size]
    val y = steps[(minuteOfDay / 2 + 2) % steps.size]
    return x.dp to y.dp
}

/** While shown: the screen stays on, the system bars hide and, if asked, the window dims. */
@Composable
private fun KeepAwakeAndImmersive(dim: Boolean) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        view.keepScreenOn = true
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }
    DisposableEffect(view, dim) {
        val window = view.context.findActivity()?.window
        window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = if (dim) NIGHT_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        onDispose { }
    }
}

/** Low enough for a dark bedroom, high enough to read the time at a glance. */
private const val NIGHT_BRIGHTNESS = 0.02f
