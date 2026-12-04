package com.noor.launcher.feature.alarms

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.alarm.AlarmRing
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.ChipsRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorSwitch
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorMotion
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSizes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.wallpaper.NoorDynamicWallpaper
import com.noor.launcher.core.designsystem.wallpaper.SkyPhase
import com.noor.launcher.core.designsystem.wallpaper.SkyPhases
import com.noor.launcher.core.islamic.MoonPhase
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.ui.remainingText
import java.time.Duration
import java.time.LocalDate

/** Settings pages the alarms open in NOOR's settings, by their destination ids. */
object AlarmsDestinations {
    const val SETTINGS_LOCATION = "prayer_location"
    const val SETTINGS_PRAYER = "prayer"
}

/**
 * NOOR's three alarms: the list, and each alarm's page. [start] opens one alarm's page first
 * (from a notification, search or the Islamic Center); Back from it then leaves.
 */
@Composable
fun AlarmsRoute(
    start: AlarmKind?,
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlarmsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshChecks() }
    var page by rememberSaveable { mutableStateOf(start) }
    val context = LocalContext.current
    val leave = { if (page != null && start == null) page = null else onBack() }
    BackHandler(onBack = leave)
    // An alarm cannot show its screen without notifications: asked for when one is turned on.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refreshChecks() }
    val askNotifications = {
        context.markNotificationsAsked()
        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val setEnabled = { kind: AlarmKind, on: Boolean ->
        viewModel.setEnabled(kind, on)
        if (on && context.needsNotificationPermission() && !context.notificationsBlockedForGood()) askNotifications()
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = Noor.motion
    Box(modifier.fillMaxSize().alarmsSky(Noor.colors).statusBarsPadding()) {
        val current = state ?: return@Box
        AnimatedContent(
            targetState = page,
            transitionSpec = { pageTransition(motion, forward = targetState != null, rtl = rtl) },
            label = "alarm-page",
        ) { shown ->
            if (shown == null) {
                AlarmsList(
                    state = current,
                    onBack = onBack,
                    onOpen = { page = it },
                    onEnable = setEnabled,
                    onUndoSkip = viewModel::undoSkip,
                    onBedtime = viewModel::setBedtime,
                    onOpenSettings = onOpenSettings,
                    onAllowNotifications = {
                        if (context.needsNotificationPermission() && !context.notificationsBlockedForGood()) {
                            askNotifications()
                        } else {
                            context.startSafely(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }
                    },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            } else {
                AlarmPage(
                    kind = shown,
                    state = current,
                    viewModel = viewModel,
                    onBack = leave,
                    onEnable = setEnabled,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            }
        }
    }
}

@Composable
internal fun AlarmsList(
    state: AlarmsUiState,
    onBack: () -> Unit,
    onOpen: (AlarmKind) -> Unit,
    onEnable: (AlarmKind, Boolean) -> Unit,
    onUndoSkip: (AlarmKind) -> Unit,
    onBedtime: (Int) -> Unit,
    onOpenSettings: (String) -> Unit,
    onAllowNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize()) {
        NoorTopBar(stringResource(R.string.alarms_title), onBack = onBack, backLabel = stringResource(R.string.alarms_back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NoorSpacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
        ) {
            NextAlarmHeader(state)
            state.ringing?.let { ringing ->
                Banner(
                    icon = NoorIcons.Alarm,
                    title = stringResource(R.string.alarms_ringing_now, stringResource(ringing.kind.nameRes())),
                    body = null,
                    action = stringResource(R.string.ring_stop),
                    tint = Noor.colors.accentGlow,
                    onAction = { context.startSafely(NoorScreens.alarmRing(context)) },
                )
            }
            Warnings(state, onAllowNotifications)
            AlarmKind.entries.forEach { kind ->
                AlarmCard(
                    card = state.card(kind),
                    state = state,
                    onOpen = { onOpen(kind) },
                    onEnable = { onEnable(kind, it) },
                    onUndoSkip = { onUndoSkip(kind) },
                    onSetLocation = { onOpenSettings(AlarmsDestinations.SETTINGS_LOCATION) },
                )
            }
            Column {
                SectionHeader(stringResource(R.string.alarms_bedtime))
                GlassGroup {
                    val choices = AlarmSettings.bedtimeChoices
                    ChipsRow(
                        title = stringResource(R.string.alarms_bedtime),
                        subtitle = stringResource(R.string.alarms_bedtime_body),
                        options = choices.map { if (it == 0) stringResource(R.string.alarms_bedtime_off) else stringResource(R.string.alarms_hours_short, number(it)) },
                        selected = choices.indexOf(state.alarms.bedtimeHours).coerceAtLeast(0),
                        onSelect = { onBedtime(choices[it]) },
                        icon = NoorIcons.Crescent,
                    )
                }
            }
            GlassGroup {
                NavigationRow(
                    stringResource(R.string.alarms_prayer_settings),
                    subtitle = stringResource(R.string.alarms_prayer_note),
                    icon = NoorIcons.Mosque,
                    iconTint = Noor.colors.islamic,
                    onClick = { onOpenSettings(AlarmsDestinations.SETTINGS_PRAYER) },
                )
                GroupDivider()
                NavigationRow(
                    stringResource(R.string.alarms_app_settings),
                    subtitle = stringResource(R.string.alarms_background_hint),
                    icon = NoorIcons.Battery,
                    onClick = { context.startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) },
                )
            }
        }
    }
}

/** The soonest alarm: its time, its day and how long until it rings. */
@Composable
private fun NextAlarmHeader(state: AlarmsUiState) {
    val next = state.nextOverall
    Column(Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.screen, vertical = NoorSpacing.sm)) {
        Text(stringResource(R.string.alarms_next_label), style = Noor.type.label, color = Noor.colors.textSecondary)
        if (next == null) {
            Text(stringResource(R.string.alarms_next_none), style = Noor.type.title, color = Noor.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.alarms_next_none_hint), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            return@Column
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(clockText(next.at, state.now.zone), style = Noor.type.display, color = Noor.colors.textPrimary)
            periodText(next.at, state.now.zone)?.let {
                Text(it, style = Noor.type.titleSmall, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.xs, vertical = NoorSpacing.xs))
            }
        }
        val minutes = Duration.between(state.now, next.at).toMinutes().coerceAtLeast(0)
        Text(
            "${stringResource(next.kind.nameRes())} · ${dayText(next.at.withZoneSameInstant(state.now.zone).toLocalDate(), state.now.toLocalDate())} · ${remainingText(minutes)}",
            style = Noor.type.bodySmall,
            color = Noor.colors.textSecondary,
        )
    }
}

/** What would keep an alarm from ringing as it should, each with the way to fix it. */
@Composable
private fun Warnings(state: AlarmsUiState, onAllowNotifications: () -> Unit) {
    val anyOn = state.cards.values.any { it.enabled }
    if (!anyOn) return
    val context = LocalContext.current
    val checks = state.checks
    if (!checks.notifications) {
        Banner(
            NoorIcons.BellOff, stringResource(R.string.alarms_warn_notifications), stringResource(R.string.alarms_warn_notifications_body),
            stringResource(R.string.alarms_warn_notifications_action), Noor.colors.danger, onAllowNotifications,
        )
    }
    if (!checks.fullScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Banner(
            NoorIcons.Lock, stringResource(R.string.alarms_warn_full_screen), stringResource(R.string.alarms_warn_full_screen_body),
            stringResource(R.string.alarms_open_settings), Noor.colors.danger,
        ) { context.startSafely(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))) }
    }
    if (!checks.exact) {
        Banner(
            NoorIcons.Clock, stringResource(R.string.alarms_warn_exact), stringResource(R.string.alarms_warn_exact_body),
            stringResource(R.string.alarms_open_settings), Noor.colors.accentGlow,
        ) {
            if (!context.startSafely(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))) {
                context.startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
        }
    }
    if (checks.volumeMuted) {
        Banner(
            NoorIcons.BellOff, stringResource(R.string.alarms_warn_volume), stringResource(R.string.alarms_warn_volume_body),
            stringResource(R.string.alarms_warn_volume_action), Noor.colors.accentGlow,
        ) { context.startSafely(Intent(Settings.Panel.ACTION_VOLUME)) }
    }
}

@Composable
private fun Banner(icon: ImageVector, title: String, body: String?, action: String, tint: Color, onAction: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .padding(NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(NoorSizes.icon))
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
            if (body != null) Text(body, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        Spacer(Modifier.width(NoorSpacing.sm))
        NoorSecondaryButton(action, onClick = onAction, contentColor = tint)
    }
}

/**
 * One alarm on the list: its next time large, its day, and the switch. Fajr's card is a little
 * dawn sky; the others are glass. Tapping it opens the alarm's page.
 */
@Composable
private fun AlarmCard(
    card: AlarmCardState,
    state: AlarmsUiState,
    onOpen: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onUndoSkip: () -> Unit,
    onSetLocation: () -> Unit,
) {
    val kind = card.kind
    val needsLocation = kind != AlarmKind.WORK && !state.hasLocation
    Box(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .clip(NoorShapes.large)
            .then(if (kind == AlarmKind.FAJR) Modifier else Modifier.glass(Noor.colors, NoorShapes.large))
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        if (kind == AlarmKind.FAJR) {
            val instant = state.now.toInstant()
            NoorDynamicWallpaper(
                SkyPhase.DAWN,
                moonIllumination = MoonPhase.illumination(instant).toFloat(),
                moonWaxing = MoonPhase.isWaxing(instant),
                animated = false,
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(Modifier.fillMaxWidth().padding(NoorSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val tint = if (kind == AlarmKind.WORK) Noor.colors.accentGlow else Noor.colors.islamic
                Box(Modifier.size(34.dp).clip(NoorShapes.small).background(tint.copy(alpha = ICON_BACK_ALPHA)), contentAlignment = Alignment.Center) {
                    Icon(kind.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(NoorSizes.iconSmall + 2.dp))
                }
                Spacer(Modifier.width(NoorSpacing.md))
                Text(
                    stringResource(kind.nameRes()),
                    style = Noor.type.titleSmall,
                    color = Noor.colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NoorSwitch(checked = card.enabled, onCheckedChange = onEnable, enabled = !needsLocation || card.enabled)
            }
            if (needsLocation) {
                Spacer(Modifier.heightIn(min = NoorSpacing.sm))
                Text(stringResource(R.string.alarms_needs_location), style = Noor.type.body, color = Noor.colors.textSecondary)
                Spacer(Modifier.heightIn(min = NoorSpacing.sm))
                NoorSecondaryButton(stringResource(R.string.alarms_set_location), onClick = onSetLocation, icon = NoorIcons.Location)
                return@Column
            }
            val next = card.next
            val dim = if (card.enabled) Noor.colors.textPrimary else Noor.colors.textTertiary
            if (next != null) {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = NoorSpacing.sm)) {
                    Text(clockText(next.at, state.now.zone), style = Noor.type.display, color = dim)
                    periodText(next.at, state.now.zone)?.let {
                        Text(it, style = Noor.type.titleSmall, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.xs, vertical = NoorSpacing.xs))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (card.enabled) dayText(next.localDay(state), state.now.toLocalDate()) else stringResource(R.string.alarms_off),
                        style = Noor.type.bodySmall,
                        color = Noor.colors.textSecondary,
                        modifier = Modifier.padding(bottom = NoorSpacing.xs),
                    )
                }
            }
            Text(cardDetail(card, state), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            card.skippedDay?.takeIf { card.enabled }?.let { day ->
                Row(
                    Modifier
                        .padding(top = NoorSpacing.sm)
                        .clip(NoorShapes.pill)
                        .background(Noor.colors.glassStrong)
                        .clickable(role = Role.Button, onClick = onUndoSkip)
                        .heightIn(min = NoorSizes.touchTarget)
                        .padding(horizontal = NoorSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.alarms_skipped, dayText(day, state.now.toLocalDate())), style = Noor.type.label, color = Noor.colors.textSecondary)
                    Spacer(Modifier.width(NoorSpacing.sm))
                    Text(stringResource(R.string.alarms_undo), style = Noor.type.label, color = Noor.colors.accentGlow)
                }
            }
        }
    }
}

/** The line under an alarm's time: when it rings relative to its prayer, or on which days. */
@Composable
internal fun cardDetail(card: AlarmCardState, state: AlarmsUiState): String {
    val zone = state.now.zone
    return when (card.kind) {
        AlarmKind.FAJR -> {
            val offset = fajrOffsetText(state.alarms.fajr.offsetMinutes)
            val ring = card.next ?: return offset
            val fajr = ring.prayerTime?.let { timeText(it, zone) } ?: return offset
            val times = ring.sunrise?.let { stringResource(R.string.alarms_fajr_times, fajr, timeText(it, zone)) }
                ?: stringResource(R.string.alarms_fajr_time_only, fajr)
            "$offset · $times"
        }
        AlarmKind.JUMUAH -> {
            val before = jumuahBeforeText(state.alarms.jumuah.minutesBefore)
            val adhan = card.next?.prayerTime ?: return before
            "$before · ${stringResource(R.string.alarms_jumuah_time, timeText(adhan, zone))}"
        }
        AlarmKind.WORK -> state.alarms.work.days?.let { daysSummary(it) }
            ?: "${stringResource(R.string.alarms_region_week)} · ${daysSummary(state.regionWeek)}"
    }
}

/** The day a ring falls on, where the phone is. */
internal fun AlarmRing.localDay(state: AlarmsUiState): LocalDate = at.withZoneSameInstant(state.now.zone).toLocalDate()

/** iOS-style push: the page comes in from the end side, the list drifts back a little. */
private fun pageTransition(motion: NoorMotion, forward: Boolean, rtl: Boolean): ContentTransform {
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val enter = slideInHorizontally(motion.emphasized()) { width -> sign * width / 3 } + fadeIn(motion.standard())
    val exit = slideOutHorizontally(motion.emphasized()) { width -> -sign * width / 8 } + fadeOut(motion.quick())
    return enter togetherWith exit
}

/** The night sky of NOOR's pages. */
internal fun Modifier.alarmsSky(colors: NoorColors): Modifier = drawWithCache {
    val sky = Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom))
    onDrawBehind { drawRect(sky) }
}

/** The sky of an alarm's moment, for its hero and its ring screen. */
internal fun AlarmKind.sky(hour: Int): SkyPhase = when (this) {
    AlarmKind.FAJR -> SkyPhase.DAWN
    AlarmKind.JUMUAH -> SkyPhase.DAY
    AlarmKind.WORK -> SkyPhases.fromHour(hour)
}

internal fun Context.needsNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/**
 * Android stops asking after two refusals, and then only its settings can turn notifications on:
 * asked before, and no longer worth explaining, means the dialog would not show.
 */
private fun Context.notificationsBlockedForGood(): Boolean {
    val activity = findActivity() ?: return false
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ASKED, false) &&
        !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
}

private fun Context.markNotificationsAsked() {
    getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(ASKED, true) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

private const val ICON_BACK_ALPHA = 0.16f
private const val PREFS = "alarms_ui"
private const val ASKED = "notification_asked"
