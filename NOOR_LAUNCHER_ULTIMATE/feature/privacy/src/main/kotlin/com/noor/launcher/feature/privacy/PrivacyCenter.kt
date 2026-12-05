package com.noor.launcher.feature.privacy

import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.data.security.Biometrics
import com.noor.launcher.core.data.security.NoorPermission
import com.noor.launcher.core.data.security.PermissionStatus
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.component.ButtonRow
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorPage
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorSwitch
import com.noor.launcher.core.designsystem.component.RowIcon
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.designsystem.theme.pagePush
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LockMethod
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.model.RelockAfter
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.BoundsHolder
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.SecureWindow
import com.noor.launcher.core.ui.rememberSyncedTextFieldState
import com.noor.launcher.core.ui.toAndroidRect
import com.noor.launcher.feature.privacy.unlock.LockGate

/** The privacy center's pages. */
enum class PrivacyPage { Center, AppLock, Hidden, PinSetup }

/** The page a [NoorScreens.EXTRA_PRIVACY_PAGE] id names; the center for any other. */
fun privacyPage(id: String?): PrivacyPage = when (id) {
    NoorScreens.PRIVACY_APP_LOCK -> PrivacyPage.AppLock
    NoorScreens.PRIVACY_HIDDEN -> PrivacyPage.Hidden
    else -> PrivacyPage.Center
}

/**
 * Opens Android's page for a new screen lock, or its security settings where a phone has no such
 * page. NOOR's lock rests on it: without a screen lock (or a NOOR PIN) it has nothing to check.
 */
fun openScreenLockSettings(context: Context) {
    val pages = listOf(
        Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD),
        Intent(Settings.ACTION_SECURITY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    context.startFirst(pages)
}

/** Starts the first of [intents] the phone can open. */
internal fun Context.startFirst(intents: List<Intent>): Boolean = intents.any { intent ->
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

/**
 * NOOR's settings (and NOOR AI's) behind NOOR's lock, when the owner chose so. The lock screen
 * takes the whole window, on NOOR's background; Back leaves.
 */
@Composable
fun SettingsGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    LockGate(
        target = LockTarget.Settings,
        title = stringResource(R.string.gate_settings_title),
        promptTitle = stringResource(R.string.gate_prompt_settings),
        onSetScreenLock = { openScreenLockSettings(context) },
        modifier = Modifier.background(Noor.colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
    ) { content() }
}

/**
 * NOOR's privacy center: what NOOR may use and keeps, the lock, and the hidden apps. Part of
 * NOOR's settings, so it asks first when they do; the lock's page and the hidden apps ask on their
 * own as well.
 */
@Composable
fun PrivacyRoute(
    startPage: PrivacyPage,
    onFinish: () -> Unit,
    viewModel: PrivacyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var stack by rememberSaveable { mutableStateOf(listOf(startPage.name)) }
    val push: (PrivacyPage) -> Unit = { stack = stack + it.name }
    val pop: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) else onFinish() }
    BackHandler(onBack = pop)
    // A permission or the screen lock may have changed in Android's settings meanwhile.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel) {
        viewModel.privacyEvents.collect { event ->
            val text = when (event) {
                PrivacyEvent.CLEARED -> R.string.privacy_cleared
                PrivacyEvent.PIN_SAVED -> R.string.pin_saved
                PrivacyEvent.PIN_REMOVED -> R.string.pin_removed
                PrivacyEvent.NEEDS_SCREEN_LOCK -> R.string.applock_phone_needs_screen_lock
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            when (event) {
                PrivacyEvent.PIN_SAVED -> if (stack.last() == PrivacyPage.PinSetup.name) stack = stack.dropLast(1)
                PrivacyEvent.NEEDS_SCREEN_LOCK -> openScreenLockSettings(context)
                else -> Unit
            }
        }
    }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = Noor.motion
    val density = LocalDensity.current
    // A page keeps its scroll, and its title's fold, while a deeper one is open, as on iOS.
    val pages = rememberSaveableStateHolder()
    // Each entry is keyed by its depth too, so the same page twice in the stack keeps two states.
    val entry = "${stack.size}|${stack.last()}"
    Box(Modifier.fillMaxSize().background(Noor.colors.background)) {
        AnimatedContent(
            targetState = entry,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            transitionSpec = { motion.pagePush(forward = targetState.depth >= initialState.depth, rtl = rtl, density = density) },
            label = "privacy-page",
        ) { key ->
            val shown = PrivacyPage.valueOf(key.substringAfter('|'))
            pages.SaveableStateProvider(key) {
            NoorPage(stringResource(shown.titleRes()), onBack = pop, backLabel = stringResource(R.string.privacy_back), modifier = Modifier.fillMaxSize()) {
            Gate(LockTarget.Settings, R.string.gate_settings_title, R.string.gate_prompt_settings) { _ ->
                when (shown) {
                    PrivacyPage.Center -> CenterPage(
                        state = state,
                        viewModel = viewModel,
                        push = push,
                        onConfirm = { confirm = it },
                    )
                    // Nothing to check with shows as the page's own card, not as a banner too.
                    PrivacyPage.AppLock -> Gate(LockTarget.LockPage, R.string.gate_lock_title, R.string.gate_prompt_lock) { _ ->
                        AppLockPage(state, viewModel, push, onRemovePin = { confirm = CONFIRM_REMOVE_PIN })
                    }
                    PrivacyPage.Hidden -> Gate(LockTarget.HiddenApps, R.string.gate_hidden_title, R.string.gate_prompt_hidden) { unprotected ->
                        HiddenPage(state, unprotected, viewModel)
                    }
                    // Setting a new PIN is as protected as the page it comes from.
                    PrivacyPage.PinSetup -> Gate(LockTarget.LockPage, R.string.gate_lock_title, R.string.gate_prompt_lock) { _ ->
                        PinSetupPage(phoneLock = state.device.screenLock, onSave = viewModel::savePin)
                    }
                }
            }
            }
            }
        }
    }

    when (confirm) {
        CONFIRM_CLEAR_AI -> NoorConfirmDialog(
            title = stringResource(R.string.privacy_confirm_clear_ai_title),
            message = stringResource(R.string.privacy_confirm_clear_ai_body),
            confirmLabel = stringResource(R.string.privacy_confirm_delete),
            dismissLabel = stringResource(R.string.privacy_cancel),
            onConfirm = {
                confirm = null
                viewModel.deleteConversations()
            },
            onDismiss = { confirm = null },
        )
        CONFIRM_REMOVE_KEY -> NoorConfirmDialog(
            title = stringResource(R.string.privacy_confirm_remove_key_title),
            message = stringResource(R.string.privacy_confirm_remove_key_body),
            confirmLabel = stringResource(R.string.privacy_confirm_delete),
            dismissLabel = stringResource(R.string.privacy_cancel),
            onConfirm = {
                confirm = null
                viewModel.removeKey()
            },
            onDismiss = { confirm = null },
        )
        CONFIRM_REMOVE_PIN -> NoorConfirmDialog(
            title = stringResource(R.string.pin_remove_title),
            message = stringResource(if (state.device.screenLock) R.string.pin_remove_body_phone else R.string.pin_remove_body_none),
            confirmLabel = stringResource(R.string.privacy_confirm_delete),
            dismissLabel = stringResource(R.string.privacy_cancel),
            onConfirm = {
                confirm = null
                viewModel.removePin()
            },
            onDismiss = { confirm = null },
        )
    }
}

private const val CONFIRM_CLEAR_AI = "clear_ai"
private const val CONFIRM_REMOVE_KEY = "remove_key"
private const val CONFIRM_REMOVE_PIN = "remove_pin"

/** How deep in the stack an entry ("depth|page") is: deeper is a step forward. */
private val String.depth: Int get() = substringBefore('|').toInt()

private fun PrivacyPage.titleRes(): Int = when (this) {
    PrivacyPage.Center -> R.string.privacy_title
    PrivacyPage.AppLock -> R.string.privacy_app_lock
    PrivacyPage.Hidden -> R.string.privacy_hidden_apps
    PrivacyPage.PinSetup -> R.string.pin_title
}

@Composable
private fun Gate(target: LockTarget, title: Int, prompt: Int, content: @Composable (unprotected: Boolean) -> Unit) {
    val context = LocalContext.current
    LockGate(
        target = target,
        title = stringResource(title),
        promptTitle = stringResource(prompt),
        onSetScreenLock = { openScreenLockSettings(context) },
        content = content,
    )
}

@Composable
private fun PrivacyList(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NoorSpacing.xxxl), content = content)
}

@Composable
private fun Paragraph(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Noor.type.bodySmall,
        color = Noor.colors.textSecondary,
        modifier = modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
    )
}

/** The center: a promise, then what protects, what NOOR may use, what it keeps, what leaves. */
@Composable
private fun CenterPage(
    state: PrivacyUiState,
    viewModel: PrivacyViewModel,
    push: (PrivacyPage) -> Unit,
    onConfirm: (String) -> Unit,
) {
    val context = LocalContext.current
    val numerals = LocalAppearance.current.numerals
    fun count(n: Int) = Numerals.format(n.toString(), numerals)
    PrivacyList {
        item { Hero() }

        item { SectionHeader(stringResource(R.string.privacy_section_protection)) }
        item {
            GlassGroup {
                val locked = state.lockedCount
                NavigationRow(
                    title = stringResource(R.string.privacy_app_lock),
                    icon = NoorIcons.Lock,
                    value = if (locked > 0) pluralStringResource(R.plurals.privacy_locked_count, locked, count(locked)) else stringResource(R.string.privacy_off),
                    onClick = { push(PrivacyPage.AppLock) },
                )
                GroupDivider()
                NavigationRow(
                    title = stringResource(R.string.privacy_hidden_apps),
                    icon = NoorIcons.EyeOff,
                    value = count(state.hiddenApps.size),
                    onClick = { push(PrivacyPage.Hidden) },
                )
                GroupDivider()
                ToggleRow(
                    title = stringResource(R.string.privacy_lock_settings),
                    checked = state.lock.lockSettings,
                    onCheckedChange = viewModel::setLockSettings,
                    subtitle = stringResource(if (state.canCheck || state.lock.lockSettings) R.string.privacy_lock_settings_sub else R.string.privacy_lock_settings_needs),
                    icon = NoorIcons.Settings,
                    // Off can always be chosen; on needs something to check with.
                    enabled = state.canCheck || state.lock.lockSettings,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.privacy_section_permissions)) }
        item { Paragraph(stringResource(R.string.privacy_permissions_note)) }
        item {
            GlassGroup {
                state.permissions.forEachIndexed { i, status ->
                    if (i > 0) GroupDivider()
                    PermissionRow(status) { context.startFirst(viewModel.pages(status.permission)) }
                }
            }
        }

        item { SectionHeader(stringResource(R.string.privacy_section_data)) }
        item {
            GlassGroup {
                ToggleRow(
                    title = stringResource(R.string.privacy_usage),
                    checked = state.privacy.recordUsageForSuggestions,
                    onCheckedChange = viewModel::setUsage,
                    subtitle = stringResource(R.string.privacy_usage_sub),
                    icon = NoorIcons.Sparkle,
                )
                GroupDivider()
                ButtonRow(stringResource(R.string.privacy_clear_usage), onClick = viewModel::clearUsage)
            }
        }
        item {
            GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                ToggleRow(
                    title = stringResource(R.string.privacy_search_history),
                    checked = state.privacy.keepSearchHistory,
                    onCheckedChange = viewModel::setSearchHistory,
                    subtitle = pluralStringResource(R.plurals.privacy_search_count, state.searches, count(state.searches)),
                    icon = NoorIcons.Search,
                )
                GroupDivider()
                ButtonRow(stringResource(R.string.privacy_clear_search), enabled = state.searches > 0, onClick = viewModel::clearSearchHistory)
            }
        }
        item {
            GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                InfoRow(stringResource(R.string.privacy_ai_conversations), count(state.conversations), NoorIcons.Message)
                GroupDivider()
                ButtonRow(stringResource(R.string.privacy_clear_ai), enabled = state.conversations > 0, onClick = { onConfirm(CONFIRM_CLEAR_AI) })
                GroupDivider()
                InfoRow(
                    stringResource(R.string.privacy_ai_key),
                    stringResource(if (state.aiKey) R.string.privacy_ai_key_stored else R.string.privacy_ai_key_none),
                    NoorIcons.Key,
                )
                GroupDivider()
                ButtonRow(stringResource(R.string.privacy_remove_key), enabled = state.aiKey, onClick = { onConfirm(CONFIRM_REMOVE_KEY) })
            }
        }

        item { SectionHeader(stringResource(R.string.privacy_section_leaves)) }
        item { Paragraph(stringResource(R.string.privacy_leaves_body)) }
        item {
            GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
                NavigationRow(
                    title = stringResource(R.string.privacy_android_dashboard),
                    subtitle = stringResource(R.string.privacy_android_dashboard_sub),
                    icon = NoorIcons.Shield,
                    onClick = { context.startFirst(listOf(Intent(Settings.ACTION_PRIVACY_SETTINGS), Intent(Settings.ACTION_SETTINGS))) },
                )
            }
        }

        item { SectionHeader(stringResource(R.string.privacy_section_limits)) }
        item { Paragraph(stringResource(R.string.privacy_limits_body)) }
    }
}

/**
 * The promise at the top of the center. Its mark is the shield in NOOR's accent: the gold belongs
 * to the Islamic Center, so privacy keeps an identity of its own within the family.
 */
@Composable
private fun Hero() {
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .padding(top = NoorSpacing.sm)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.extraLarge, strong = true)
            .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(NoorShapes.pill).background(Noor.colors.glassStrong),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Shield, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(NoorSpacing.md))
        Text(stringResource(R.string.privacy_hero_title), style = Noor.type.title, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(stringResource(R.string.privacy_hero_body), style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

/** A fact, not an action: a title and its value. */
@Composable
private fun InfoRow(title: String, value: String, icon: ImageVector) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(icon, Noor.colors.accentGlow)
        Text(title, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = Noor.type.bodySmall, color = Noor.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = NoorSpacing.sm))
    }
}

/** The row's icon: NOOR's row icon, so the group's dividers start at the text. */
@Composable
private fun Badge(icon: ImageVector, tint: Color) = RowIcon(icon, tint)

/** One permission: what it is for, whether it is allowed now, and a tap to Android's page for it. */
@Composable
private fun PermissionRow(status: PermissionStatus, onClick: () -> Unit) {
    val permission = status.permission
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(permission.icon(), if (status.allowed) Noor.colors.accentGlow else Noor.colors.textTertiary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(permission.titleRes()), style = Noor.type.body, color = Noor.colors.textPrimary)
            Text(stringResource(permission.whyRes()), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
        Spacer(Modifier.width(NoorSpacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(NoorShapes.pill).background(if (status.allowed) Noor.colors.accentGlow else Noor.colors.textTertiary))
            Spacer(Modifier.width(NoorSpacing.xs))
            Text(
                stringResource(if (status.allowed) R.string.perm_allowed else R.string.perm_off),
                style = Noor.type.label,
                color = if (status.allowed) Noor.colors.textPrimary else Noor.colors.textSecondary,
            )
        }
    }
}

private fun NoorPermission.icon(): ImageVector = when (this) {
    NoorPermission.LOCATION -> NoorIcons.Location
    NoorPermission.CONTACTS -> NoorIcons.Person
    NoorPermission.NOTIFICATIONS -> NoorIcons.Bell
    NoorPermission.MICROPHONE -> NoorIcons.Mic
    NoorPermission.EXACT_ALARMS -> NoorIcons.Clock
    NoorPermission.FULL_SCREEN -> NoorIcons.Alarm
    NoorPermission.NOTIFICATION_ACCESS -> NoorIcons.Music
    NoorPermission.SYSTEM_SETTINGS -> NoorIcons.Tune
    NoorPermission.ACCESSIBILITY -> NoorIcons.Gesture
    NoorPermission.DEFAULT_HOME -> NoorIcons.Home
}

private fun NoorPermission.titleRes(): Int = when (this) {
    NoorPermission.LOCATION -> R.string.perm_location
    NoorPermission.CONTACTS -> R.string.perm_contacts
    NoorPermission.NOTIFICATIONS -> R.string.perm_notifications
    NoorPermission.MICROPHONE -> R.string.perm_microphone
    NoorPermission.EXACT_ALARMS -> R.string.perm_exact_alarms
    NoorPermission.FULL_SCREEN -> R.string.perm_full_screen
    NoorPermission.NOTIFICATION_ACCESS -> R.string.perm_notification_access
    NoorPermission.SYSTEM_SETTINGS -> R.string.perm_system_settings
    NoorPermission.ACCESSIBILITY -> R.string.perm_accessibility
    NoorPermission.DEFAULT_HOME -> R.string.perm_default_home
}

private fun NoorPermission.whyRes(): Int = when (this) {
    NoorPermission.LOCATION -> R.string.perm_location_why
    NoorPermission.CONTACTS -> R.string.perm_contacts_why
    NoorPermission.NOTIFICATIONS -> R.string.perm_notifications_why
    NoorPermission.MICROPHONE -> R.string.perm_microphone_why
    NoorPermission.EXACT_ALARMS -> R.string.perm_exact_alarms_why
    NoorPermission.FULL_SCREEN -> R.string.perm_full_screen_why
    NoorPermission.NOTIFICATION_ACCESS -> R.string.perm_notification_access_why
    NoorPermission.SYSTEM_SETTINGS -> R.string.perm_system_settings_why
    NoorPermission.ACCESSIBILITY -> R.string.perm_accessibility_why
    NoorPermission.DEFAULT_HOME -> R.string.perm_default_home_why
}

/** Said at the top of a page whose lock has nothing to check with. */
@Composable
private fun UnprotectedBanner() {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .clip(NoorShapes.large)
            .background(Noor.colors.danger.copy(alpha = 0.14f))
            .padding(NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Info, contentDescription = null, tint = Noor.colors.danger, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Text(stringResource(R.string.applock_unprotected), style = Noor.type.bodySmall, color = Noor.colors.textPrimary)
    }
}

/** No screen lock and no NOOR PIN: nothing can be locked until one of them exists. */
@Composable
private fun NeedsLockCard(onSetScreenLock: () -> Unit, onCreatePin: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .padding(NoorSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(NoorIcons.Lock, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(NoorSpacing.sm))
        Text(stringResource(R.string.applock_needs_title), style = Noor.type.titleSmall, color = Noor.colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(stringResource(R.string.applock_needs_body), style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NoorSpacing.lg))
        NoorPrimaryButton(stringResource(R.string.applock_set_screen_lock), onSetScreenLock, icon = NoorIcons.Lock)
        Spacer(Modifier.height(NoorSpacing.sm))
        NoorSecondaryButton(stringResource(R.string.applock_pin_set), onCreatePin, icon = NoorIcons.Key)
    }
}

/** How the lock opens, when it locks again, and which apps it locks. */
@Composable
private fun AppLockPage(
    state: PrivacyUiState,
    viewModel: PrivacyViewModel,
    push: (PrivacyPage) -> Unit,
    onRemovePin: () -> Unit,
) {
    val context = LocalContext.current
    val lock = state.lock
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(state.lockableApps, query) {
        val wanted = ArabicText.normalize(query)
        if (wanted.isBlank()) state.lockableApps else state.lockableApps.filter { ArabicText.normalize(it.label).contains(wanted) }
    }
    val numerals = LocalAppearance.current.numerals
    PrivacyList {
        item { Paragraph(stringResource(R.string.applock_intro), Modifier.padding(top = NoorSpacing.xs)) }
        if (!state.canCheck) {
            item { NeedsLockCard(onSetScreenLock = { openScreenLockSettings(context) }, onCreatePin = { push(PrivacyPage.PinSetup) }) }
        }

        item { SectionHeader(stringResource(R.string.applock_method)) }
        item {
            GlassGroup {
                ChoiceRow(
                    title = stringResource(R.string.applock_method_phone),
                    selected = lock.method == LockMethod.PHONE,
                    onSelect = { viewModel.setMethod(LockMethod.PHONE) },
                    subtitle = stringResource(if (state.device.screenLock) R.string.applock_method_phone_sub else R.string.applock_phone_needs_screen_lock),
                )
                GroupDivider()
                ChoiceRow(
                    title = stringResource(R.string.applock_method_pin),
                    selected = lock.method == LockMethod.NOOR_PIN,
                    // No PIN yet: create one first; the lock switches to it once it is saved.
                    onSelect = { if (lock.hasPin) viewModel.setMethod(LockMethod.NOOR_PIN) else push(PrivacyPage.PinSetup) },
                    subtitle = stringResource(R.string.applock_method_pin_sub),
                )
            }
        }
        // NOOR's PIN, once there is one: the fingerprint before it, a new PIN, or none. Without one,
        // the PIN choice above (or the card) creates it, so it is never offered twice.
        if (lock.hasPin) {
            item {
                GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                    val biometrics = state.device.biometrics
                    if (lock.method == LockMethod.NOOR_PIN && (biometrics == Biometrics.READY || biometrics == Biometrics.NOT_ENROLLED)) {
                        val ready = biometrics == Biometrics.READY
                        ToggleRow(
                            title = stringResource(R.string.applock_fingerprint_too),
                            checked = lock.fingerprintWithPin && ready,
                            onCheckedChange = viewModel::setFingerprintWithPin,
                            subtitle = stringResource(if (ready) R.string.applock_fingerprint_too_sub else R.string.applock_fingerprint_enroll),
                            icon = NoorIcons.Fingerprint,
                            enabled = ready,
                        )
                        GroupDivider()
                    }
                    ButtonRow(stringResource(R.string.applock_pin_change), icon = NoorIcons.Key, onClick = { push(PrivacyPage.PinSetup) })
                    GroupDivider()
                    ButtonRow(stringResource(R.string.applock_pin_remove), icon = NoorIcons.Trash, onClick = onRemovePin)
                }
            }
        }

        item { SectionHeader(stringResource(R.string.applock_relock)) }
        item {
            GlassGroup {
                RelockAfter.entries.forEachIndexed { i, relock ->
                    if (i > 0) GroupDivider()
                    ChoiceRow(stringResource(relock.labelRes()), lock.relock == relock, { viewModel.setRelock(relock) })
                }
            }
        }
        item { Paragraph(stringResource(R.string.applock_relock_note)) }

        item {
            val count = Numerals.format(state.lockedCount.toString(), numerals)
            SectionHeader(stringResource(R.string.applock_apps) + " · " + count)
        }
        item {
            GlassGroup {
                ToggleRow(
                    title = stringResource(R.string.applock_hidden),
                    checked = lock.lockHiddenApps,
                    onCheckedChange = viewModel::setLockHidden,
                    icon = NoorIcons.EyeOff,
                    enabled = state.canCheck || lock.lockHiddenApps,
                )
            }
        }
        item { SearchBox(query, { query = it }, stringResource(R.string.applock_search)) }
        if (shown.isEmpty()) {
            item { Paragraph(stringResource(R.string.applock_no_results), Modifier.padding(top = NoorSpacing.sm)) }
        }
        items(shown, key = { it.packageName }) { app ->
            val locked = app.packageName in lock.lockedApps
            AppLockRow(
                app = app,
                locked = locked,
                // An app can always be unlocked; locking one needs something to check with.
                enabled = state.canCheck || locked,
                onToggle = { viewModel.setLocked(app, it) },
            )
        }
    }
}

private fun RelockAfter.labelRes(): Int = when (this) {
    RelockAfter.EVERY_TIME -> R.string.relock_every_time
    RelockAfter.ONE_MINUTE -> R.string.relock_one_minute
    RelockAfter.FIVE_MINUTES -> R.string.relock_five_minutes
    RelockAfter.SCREEN_OFF -> R.string.relock_screen_off
}

@Composable
private fun AppLockRow(app: LauncherApp, locked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = locked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
            .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.key, 40.dp)
        Spacer(Modifier.width(NoorSpacing.md))
        Text(
            app.label,
            style = Noor.type.body,
            color = if (enabled) Noor.colors.textPrimary else Noor.colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (locked) {
            Icon(NoorIcons.Lock, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(NoorSpacing.sm))
        }
        NoorSwitch(checked = locked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, hint: String) {
    val field = rememberSyncedTextFieldState(value, onChange)
    BasicTextField(
        state = field,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = Noor.type.body.copy(color = Noor.colors.textPrimary),
        cursorBrush = SolidColor(Noor.colors.accentGlow),
        modifier = Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md)
            .fillMaxWidth()
            .semantics { contentDescription = hint },
        decorator = { inner ->
            Row(
                Modifier.heightIn(min = 48.dp).glass(Noor.colors, NoorShapes.pill).padding(horizontal = NoorSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NoorIcons.Search, null, tint = Noor.colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(NoorSpacing.md))
                Box(Modifier.weight(1f)) {
                    if (field.text.isEmpty()) Text(hint, style = Noor.type.body, color = Noor.colors.textSecondary)
                    inner()
                }
            }
        },
    )
}

/** The hidden apps: open one from here, or show it in NOOR again. Never in a screenshot. */
@Composable
private fun HiddenPage(state: PrivacyUiState, unprotected: Boolean, viewModel: PrivacyViewModel) {
    SecureWindow()
    PrivacyList {
        if (unprotected) item { UnprotectedBanner() }
        if (state.hiddenApps.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = NoorSpacing.xxxl), contentAlignment = Alignment.Center) {
                    EmptyState(stringResource(R.string.hidden_empty_title), stringResource(R.string.hidden_empty_body), icon = NoorIcons.EyeOff)
                }
            }
        } else {
            items(state.hiddenApps, key = { it.key.flatten() }) { app ->
                HiddenAppRow(app, onOpen = { bounds -> viewModel.open(app, bounds) }, onUnhide = { viewModel.unhide(app) })
            }
        }
        item { Paragraph(stringResource(R.string.hidden_note), Modifier.padding(top = NoorSpacing.lg)) }
    }
}

@Composable
private fun HiddenAppRow(app: LauncherApp, onOpen: (android.graphics.Rect?) -> Unit, onUnhide: () -> Unit) {
    val bounds = remember { BoundsHolder() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.hidden_open)) { onOpen(bounds.rect?.toAndroidRect()) }
            .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        AppIcon(app.key, 44.dp, Modifier.onGloballyPositioned { bounds.rect = it.boundsInWindow() })
        Spacer(Modifier.width(NoorSpacing.md))
        Text(
            app.label,
            style = Noor.type.body,
            color = Noor.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(NoorSpacing.sm))
        NoorSecondaryButton(stringResource(R.string.hidden_unhide), onUnhide, icon = NoorIcons.Eye)
    }
}
