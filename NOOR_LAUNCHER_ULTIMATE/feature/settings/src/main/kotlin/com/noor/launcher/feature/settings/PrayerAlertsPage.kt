package com.noor.launcher.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.data.prayer.AlertPrecision
import com.noor.launcher.core.data.prayer.PrayerAlertChannels
import com.noor.launcher.core.data.prayer.PrayerAlertScheduler
import com.noor.launcher.core.data.prayer.PrayerNotifier
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.alerts.AlertKind
import com.noor.launcher.core.islamic.alerts.PrayerAlert
import com.noor.launcher.core.islamic.alerts.PrayerAlertPlanner
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.isArabicUi
import com.noor.launcher.core.ui.use24HourClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class PrayerAlertsUiState(
    val alerts: PrayerAlerts = PrayerAlerts(),
    val hasLocation: Boolean = false,
    val numerals: NumeralStyle = NumeralStyle.WESTERN,
    /** The permission (Android 13+) and the app's notification switch both allow it. */
    val notificationsAllowed: Boolean = true,
    val precision: AlertPrecision = AlertPrecision.EXACT,
    /** The alert the alarm is set for now; null when none is. */
    val next: PrayerAlert? = null,
)

/** What only Android knows and can change while NOOR is in the background. */
private data class SystemAlertState(val notificationsAllowed: Boolean, val precision: AlertPrecision)

@HiltViewModel
class PrayerAlertsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val scheduler: PrayerAlertScheduler,
    private val notifier: PrayerNotifier,
) : ViewModel() {

    private val system = MutableStateFlow(readSystem())
    private val next = MutableStateFlow<PrayerAlert?>(null)

    val uiState: StateFlow<PrayerAlertsUiState> = combine(settingsRepository.settings, system, next) { settings, sys, planned ->
        PrayerAlertsUiState(
            alerts = settings.prayer.alerts,
            hasLocation = settings.prayer.location != null,
            numerals = settings.appearance.numerals,
            notificationsAllowed = sys.notificationsAllowed,
            precision = sys.precision,
            next = planned,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerAlertsUiState())

    init {
        // Shows the alert the alarm is really set for: it is set again on every change here.
        viewModelScope.launch {
            settingsRepository.settings.map { it.prayer }.distinctUntilChanged().collectLatest { next.value = scheduler.reschedule() }
        }
    }

    private fun readSystem() = SystemAlertState(notifier.canNotify(), scheduler.precision())

    /** After returning from Android's settings: the permission or the exact-alarm switch may have changed. */
    fun refresh() {
        system.value = readSystem()
        viewModelScope.launch { next.value = scheduler.reschedule() }
    }

    fun setEnabled(on: Boolean) = updateAlerts { it.copy(masterEnabled = on) }

    fun setPrayer(prayer: Prayer, on: Boolean) = updateAlerts { it.copy(enabled = if (on) it.enabled + prayer else it.enabled - prayer) }

    fun setReminder(minutes: Int) = updateAlerts { it.copy(reminderMinutesBefore = minutes) }

    /** Posts a sample alert now; [onResult] gets false when notifications are not allowed. */
    fun sendTest(onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(notifier.showTest()) }
    }

    /** The system page of the prayer channel (its sound, vibration and the like). */
    fun soundSettingsIntent(packageName: String): Intent {
        notifier.ensureChannels()
        return Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, PrayerAlertChannels.PRAYER_TIME)
    }

    private fun updateAlerts(transform: (PrayerAlerts) -> PrayerAlerts) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(prayer = it.prayer.copy(alerts = transform(it.prayer.alerts))) }
        }
    }
}

private fun Context.needsNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/**
 * Prayer alerts: off until the user turns them on, which is when Android asks for the notification
 * permission. Everything they depend on outside NOOR is shown here with a way to fix it.
 */
@Composable
fun PrayerAlertsPage(onOpenLocation: () -> Unit, viewModel: PrayerAlertsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refresh()
        if (granted) viewModel.setEnabled(true) else Toast.makeText(context, R.string.alerts_permission_denied, Toast.LENGTH_LONG).show()
    }
    val arabic = isArabicUi()
    val alerts = state.alerts
    SettingsList {
        item {
            GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
                ToggleRow(
                    stringResource(R.string.alerts_master),
                    alerts.masterEnabled,
                    { on -> if (on && context.needsNotificationPermission()) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.setEnabled(on) },
                    subtitle = stringResource(R.string.alerts_master_sub),
                    icon = NoorIcons.Bell,
                    iconTint = Noor.colors.islamic,
                )
            }
        }
        if (alerts.masterEnabled) {
            if (!state.notificationsAllowed) {
                item {
                    GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                        NavigationRow(
                            stringResource(R.string.alerts_blocked_title),
                            subtitle = stringResource(R.string.alerts_blocked_message),
                            icon = NoorIcons.BellOff,
                            iconTint = Noor.colors.danger,
                            onClick = {
                                context.startSafely(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            },
                        )
                    }
                }
            }
            if (!state.hasLocation) {
                item {
                    GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                        NavigationRow(
                            stringResource(R.string.alerts_needs_location),
                            subtitle = stringResource(R.string.alerts_needs_location_sub),
                            icon = NoorIcons.Location,
                            iconTint = Noor.colors.islamic,
                            onClick = onOpenLocation,
                        )
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.alerts_prayers)) }
            item {
                GlassGroup {
                    Prayer.entries.filter { it.isObligatoryPrayer }.forEachIndexed { index, prayer ->
                        if (index > 0) GroupDivider()
                        ToggleRow(
                            if (arabic) prayer.arabicName else prayer.englishName,
                            prayer in alerts.enabled,
                            { on -> viewModel.setPrayer(prayer, on) },
                        )
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.alerts_reminder)) }
            item {
                GlassGroup {
                    PrayerAlertPlanner.reminderChoices.forEachIndexed { index, minutes ->
                        if (index > 0) GroupDivider()
                        ChoiceRow(
                            if (minutes == 0) {
                                stringResource(R.string.alerts_reminder_none)
                            } else {
                                pluralStringResource(R.plurals.alerts_reminder_minutes, minutes, Numerals.format(minutes, state.numerals))
                            },
                            alerts.reminderMinutesBefore == minutes,
                            { viewModel.setReminder(minutes) },
                        )
                    }
                }
            }
            item { SectionHeader(stringResource(R.string.alerts_delivery)) }
            item {
                GlassGroup {
                    // Android 12+ has a switch for exact alarms; before it every app may set them.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val exact = state.precision == AlertPrecision.EXACT
                        NavigationRow(
                            stringResource(if (exact) R.string.alerts_exact else R.string.alerts_approximate),
                            subtitle = stringResource(if (exact) R.string.alerts_exact_sub else R.string.alerts_approximate_sub),
                            icon = if (exact) NoorIcons.Check else NoorIcons.Clock,
                            iconTint = if (exact) Noor.colors.islamic else Noor.colors.accentGlow,
                            onClick = { context.openExactAlarmSettings() },
                        )
                        GroupDivider()
                    }
                    NavigationRow(
                        stringResource(R.string.alerts_sound),
                        subtitle = stringResource(R.string.alerts_sound_sub),
                        icon = NoorIcons.Tune,
                        onClick = { context.startSafely(viewModel.soundSettingsIntent(context.packageName)) },
                    )
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
                ) {
                    NextAlertLine(state.next, state.numerals, arabic)
                    NoorSecondaryButton(
                        stringResource(R.string.alerts_test),
                        onClick = {
                            viewModel.sendTest { shown ->
                                if (!shown) Toast.makeText(context, R.string.alerts_blocked_title, Toast.LENGTH_LONG).show()
                            }
                        },
                        icon = NoorIcons.Bell,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            Text(
                stringResource(R.string.alerts_note),
                style = Noor.type.caption,
                color = Noor.colors.textTertiary,
                modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
            )
        }
    }
}

@Composable
private fun NextAlertLine(next: PrayerAlert?, numerals: NumeralStyle, arabic: Boolean) {
    val text = if (next == null) {
        stringResource(R.string.alerts_next_none)
    } else {
        val name = if (arabic) next.prayer.arabicNameOn(next.isFriday) else next.prayer.englishNameOn(next.isFriday)
        val at = NoorFormat.time(next.at, use24HourClock(), numerals, currentLocale())
        val what = if (next.kind == AlertKind.REMINDER) stringResource(R.string.alerts_next_reminder, name) else name
        stringResource(R.string.alerts_next, what, at)
    }
    Text(text, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

/** Android 12+: its own "Alarms & reminders" page for NOOR, or NOOR's app info where it has none. */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private fun Context.openExactAlarmSettings() {
    if (!startSafely(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))) {
        startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
}
