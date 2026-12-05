package com.noor.launcher.feature.settings

import android.Manifest
import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.data.location.City
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.ToggleRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AsrMadhab
import com.noor.launcher.core.model.HighLatitudeMode
import com.noor.launcher.core.model.IconShape
import com.noor.launcher.core.model.IslamicAccent
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.RefreshRateMode
import com.noor.launcher.core.model.SearchSettings
import com.noor.launcher.core.model.ThemeMode
import com.noor.launcher.core.model.WallpaperMode
import com.noor.launcher.core.search.files.SearchFolder
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.core.ui.GestureServiceSheet
import com.noor.launcher.core.ui.R as UiR
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.displayName
import com.noor.launcher.core.ui.isArabicUi
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/** Pages of the settings flow. Names are stable: they are saved across process death. */
enum class SettingsPage {
    Main, Appearance, Home, Gestures, GestureAction, GestureApp, Search, Prayer, Method, Location, CityPicker, ManualLocation,
    Privacy, Performance, About, PrayerAlerts, Licenses, LicenseText, ControlCenter, ControlCenterApps,
}

/** Stable ids of the pages that can be opened directly: from the home screen and from search. */
object SettingsDestinations {
    const val MAIN = "main"
    const val APPEARANCE = "appearance"
    const val HOME = "home"
    const val GESTURES = "gestures"
    const val SEARCH = "search"
    const val PRAYER = "prayer"
    const val METHOD = "prayer_method"
    const val LOCATION = "prayer_location"
    const val PRIVACY = "privacy"
    const val PERFORMANCE = "performance"
    const val ABOUT = "about"
    const val PRAYER_ALERTS = "prayer_alerts"
    const val LICENSES = "licenses"
    const val CONTROL_CENTER = "control_center"

    private val pages = mapOf(
        MAIN to SettingsPage.Main,
        APPEARANCE to SettingsPage.Appearance,
        HOME to SettingsPage.Home,
        GESTURES to SettingsPage.Gestures,
        SEARCH to SettingsPage.Search,
        PRAYER to SettingsPage.Prayer,
        METHOD to SettingsPage.Method,
        LOCATION to SettingsPage.Location,
        PRIVACY to SettingsPage.Privacy,
        PERFORMANCE to SettingsPage.Performance,
        ABOUT to SettingsPage.About,
        PRAYER_ALERTS to SettingsPage.PrayerAlerts,
        LICENSES to SettingsPage.Licenses,
        CONTROL_CENTER to SettingsPage.ControlCenter,
    )

    fun fromId(id: String?): SettingsPage = pages[id] ?: SettingsPage.Main
}

@Composable
fun SettingsRoute(
    startPage: SettingsPage,
    appVersion: String,
    onFinish: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = currentLocale()
    var stack by rememberSaveable { mutableStateOf(listOf(startPage.name)) }
    val page = SettingsPage.valueOf(stack.last())
    val push: (SettingsPage) -> Unit = { stack = stack + it.name }
    // The gesture whose action is being chosen (GestureAction and GestureApp pages).
    var gestureName by rememberSaveable { mutableStateOf(HomeGesture.SWIPE_UP.name) }
    val gesture = HomeGesture.valueOf(gestureName)
    var showServiceSheet by rememberSaveable { mutableStateOf(false) }
    // The licence shown on the LicenseText page.
    var licenseFile by rememberSaveable { mutableStateOf(SettingsLicenses.entries.first().file) }
    val pop: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) else onFinish() }
    BackHandler(onBack = pop)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshSystemState() }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.useCurrentLocation(locale) else Toast.makeText(context, R.string.location_permission_denied, Toast.LENGTH_LONG).show()
    }
    // Asked only when the user turns contacts on in search, never before.
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setContactsSearch(granted)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        tree?.let(viewModel::addSearchFolder)
    }
    LaunchedEffect(viewModel) {
        viewModel.settingsEvents.collect { event ->
            val text = when (event) {
                is SettingsEvent.LocationSaved -> context.getString(R.string.location_saved, event.name.ifEmpty { context.getString(R.string.location_here) })
                SettingsEvent.PermissionMissing -> context.getString(R.string.location_permission_denied)
                SettingsEvent.LocationDisabled -> context.getString(R.string.location_disabled)
                SettingsEvent.LocationUnavailable -> context.getString(R.string.location_unavailable)
                SettingsEvent.Cleared -> context.getString(R.string.privacy_cleared)
                SettingsEvent.InvalidInput -> context.getString(R.string.location_invalid)
                SettingsEvent.ContactsPermissionDenied -> context.getString(R.string.search_contacts_denied)
                SettingsEvent.FolderNotKept -> context.getString(R.string.search_folder_not_kept)
                SettingsEvent.GestureServiceOff -> context.getString(UiR.string.gesture_service_turned_off)
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            val top = SettingsPage.valueOf(stack.last())
            if (event is SettingsEvent.LocationSaved && (top == SettingsPage.CityPicker || top == SettingsPage.ManualLocation)) {
                stack = stack.dropLast(1)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Noor.colors.background)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val title = when (page) {
                SettingsPage.GestureAction -> stringResource(gesture.nameRes())
                SettingsPage.LicenseText -> stringResource(SettingsLicenses.byFile(licenseFile).title)
                else -> stringResource(page.titleRes())
            }
            NoorTopBar(title, onBack = pop, backLabel = stringResource(R.string.settings_back))
            val update = viewModel::update
            when (page) {
                SettingsPage.Main -> MainPage(state, push, onDefaultHome = { context.startSafely(viewModel.defaultHomeIntent()) })
                SettingsPage.Appearance -> AppearancePage(state.settings, update)
                SettingsPage.Home -> HomePage(state.settings, update)
                SettingsPage.Gestures -> GesturesPage(
                    state = state,
                    onGesture = {
                        gestureName = it.name
                        push(SettingsPage.GestureAction)
                    },
                    onTurnOnService = { showServiceSheet = true },
                    onTurnOffService = viewModel::turnOffGestureService,
                    update = update,
                )
                SettingsPage.GestureAction -> GestureActionPage(
                    state = state,
                    gesture = gesture,
                    onChoose = { action ->
                        viewModel.setGestureAction(gesture, action)
                        pop()
                    },
                    onChooseApp = { push(SettingsPage.GestureApp) },
                )
                SettingsPage.GestureApp -> GestureAppPage(state) { app ->
                    viewModel.setGestureAction(gesture, GestureAction.LaunchApp(app.key))
                    // Back to the list of gestures, past the action picker.
                    stack = stack.dropLast(2)
                }
                SettingsPage.Search -> SearchPage(
                    state = state,
                    update = update,
                    onContacts = { on ->
                        if (on && !state.contactsAllowed) contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                        else viewModel.setContactsSearch(on)
                    },
                    onAddFolder = {
                        try {
                            folderPicker.launch(null)
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.search_no_folder_picker, Toast.LENGTH_LONG).show()
                        }
                    },
                    onRemoveFolder = viewModel::removeSearchFolder,
                    onSearchHistory = { push(SettingsPage.Privacy) },
                )
                SettingsPage.Prayer -> PrayerPage(state, update, push)
                SettingsPage.Method -> MethodPage(state, update)
                SettingsPage.Location -> LocationPage(
                    state = state,
                    onUseGps = {
                        if (hasLocationPermission(context)) viewModel.useCurrentLocation(locale)
                        else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                    onOpenLocationSettings = { context.startSafely(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    push = push,
                )
                SettingsPage.CityPicker -> {
                    LaunchedEffect(locale) { viewModel.loadCities(locale) }
                    CityPickerPage(state, viewModel::onCityQuery, viewModel::chooseCity)
                }
                SettingsPage.ManualLocation -> ManualLocationPage(state, viewModel::saveManual)
                SettingsPage.Privacy -> PrivacyPage(state, update, viewModel::clearUsage, viewModel::clearSearchHistory, viewModel::unhide)
                SettingsPage.Performance -> PerformancePage(state.settings, update)
                SettingsPage.About -> AboutPage(appVersion, push)
                SettingsPage.PrayerAlerts -> PrayerAlertsPage(onOpenLocation = { push(SettingsPage.Location) })
                SettingsPage.Licenses -> LicensesPage { file ->
                    licenseFile = file
                    push(SettingsPage.LicenseText)
                }
                SettingsPage.LicenseText -> LicenseTextPage(licenseFile)
                SettingsPage.ControlCenter -> ControlCenterSettingsPage(
                    onChooseApps = { push(SettingsPage.ControlCenterApps) },
                    onGestures = { push(SettingsPage.Gestures) },
                )
                SettingsPage.ControlCenterApps -> ControlCenterAppsPage()
            }
        }
    }
    if (showServiceSheet) {
        GestureServiceSheet(
            reason = null,
            onOpenAccessibilitySettings = {
                showServiceSheet = false
                context.startSafely(viewModel.gestureServiceSettingsIntent())
            },
            onOpenAppInfo = { context.startSafely(viewModel.gestureServiceAppInfoIntent()) },
            onDismiss = { showServiceSheet = false },
        )
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

private fun SettingsPage.titleRes(): Int = when (this) {
    SettingsPage.Main -> R.string.settings_title
    SettingsPage.Appearance -> R.string.settings_appearance
    SettingsPage.Home -> R.string.settings_home
    SettingsPage.Gestures -> R.string.settings_gestures
    // Titled with the gesture's own name.
    SettingsPage.GestureAction -> R.string.settings_gestures
    SettingsPage.GestureApp -> R.string.gestures_choose_app
    SettingsPage.Search -> R.string.settings_search
    SettingsPage.Prayer -> R.string.settings_prayer
    SettingsPage.Method -> R.string.prayer_method
    SettingsPage.Location -> R.string.location_title
    SettingsPage.CityPicker -> R.string.location_choose_city
    SettingsPage.ManualLocation -> R.string.location_manual
    SettingsPage.Privacy -> R.string.settings_privacy
    SettingsPage.Performance -> R.string.settings_performance
    SettingsPage.About -> R.string.settings_about
    SettingsPage.PrayerAlerts -> R.string.settings_prayer_alerts
    SettingsPage.Licenses -> R.string.settings_licenses
    // Titled with the licence's own name.
    SettingsPage.LicenseText -> R.string.settings_licenses
    SettingsPage.ControlCenter -> R.string.settings_control_center
    SettingsPage.ControlCenterApps -> R.string.cc_settings_quick_apps
}

@Composable
internal fun SettingsList(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NoorSpacing.xxxl), content = content)
}

@Composable
private fun MainPage(state: SettingsUiState, push: (SettingsPage) -> Unit, onDefaultHome: () -> Unit) = SettingsList {
    item {
        GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
            NavigationRow(
                title = stringResource(R.string.settings_default_home_title),
                subtitle = stringResource(if (state.isDefaultHome) R.string.settings_default_home_on else R.string.settings_default_home_off),
                icon = NoorIcons.Home,
                iconTint = if (state.isDefaultHome) Noor.colors.accentGlow else Noor.colors.islamic,
                onClick = onDefaultHome,
            )
        }
    }
    item { SectionHeader(stringResource(R.string.section_general)) }
    item {
        GlassGroup {
            NavigationRow(stringResource(R.string.settings_appearance), icon = NoorIcons.Palette, onClick = { push(SettingsPage.Appearance) })
            GroupDivider()
            NavigationRow(stringResource(R.string.settings_home), icon = NoorIcons.Pages, onClick = { push(SettingsPage.Home) })
            GroupDivider()
            NavigationRow(stringResource(R.string.settings_gestures), icon = NoorIcons.Gesture, onClick = { push(SettingsPage.Gestures) })
            GroupDivider()
            NavigationRow(
                stringResource(R.string.settings_control_center),
                subtitle = stringResource(R.string.settings_control_center_sub),
                icon = NoorIcons.Toggles,
                onClick = { push(SettingsPage.ControlCenter) },
            )
            GroupDivider()
            NavigationRow(stringResource(R.string.settings_search), icon = NoorIcons.Search, onClick = { push(SettingsPage.Search) })
            GroupDivider()
            val context = LocalContext.current
            NavigationRow(
                stringResource(R.string.settings_noor_ai),
                subtitle = stringResource(R.string.settings_noor_ai_sub),
                icon = NoorIcons.Sparkle,
                onClick = { context.startSafely(NoorScreens.noorAiSettings(context)) },
            )
            GroupDivider()
            NavigationRow(
                stringResource(R.string.settings_alarms),
                subtitle = stringResource(R.string.settings_alarms_sub),
                icon = NoorIcons.Alarm,
                onClick = { context.startSafely(NoorScreens.alarms(context)) },
            )
            GroupDivider()
            NavigationRow(
                stringResource(R.string.settings_prayer), icon = NoorIcons.Mosque, iconTint = Noor.colors.islamic,
                value = state.settings.prayer.location?.displayName()?.ifEmpty { null },
                onClick = { push(SettingsPage.Prayer) },
            )
        }
    }
    item { SectionHeader(stringResource(R.string.section_system)) }
    item {
        GlassGroup {
            NavigationRow(stringResource(R.string.settings_privacy), icon = NoorIcons.Shield, onClick = { push(SettingsPage.Privacy) })
            GroupDivider()
            NavigationRow(stringResource(R.string.settings_performance), icon = NoorIcons.Gauge, onClick = { push(SettingsPage.Performance) })
            GroupDivider()
            NavigationRow(stringResource(R.string.settings_about), icon = NoorIcons.Info, onClick = { push(SettingsPage.About) })
        }
    }
}

@Composable
private fun AppearancePage(settings: NoorSettings, update: ((NoorSettings) -> NoorSettings) -> Unit) = SettingsList {
    val a = settings.appearance
    fun set(block: (com.noor.launcher.core.model.AppearanceSettings) -> com.noor.launcher.core.model.AppearanceSettings) =
        update { it.copy(appearance = block(it.appearance)) }
    item { SectionHeader(stringResource(R.string.appearance_theme)) }
    item {
        GlassGroup {
            ThemeMode.entries.forEachIndexed { i, mode ->
                if (i > 0) GroupDivider()
                ChoiceRow(stringResource(mode.labelRes()), a.themeMode == mode, { set { it.copy(themeMode = mode) } })
            }
        }
    }
    item { SectionHeader(stringResource(R.string.appearance_wallpaper)) }
    item {
        GlassGroup {
            ChoiceRow(stringResource(R.string.wallpaper_noor), a.wallpaperMode == WallpaperMode.NOOR_DYNAMIC, { set { it.copy(wallpaperMode = WallpaperMode.NOOR_DYNAMIC) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.wallpaper_system), a.wallpaperMode == WallpaperMode.SYSTEM, { set { it.copy(wallpaperMode = WallpaperMode.SYSTEM) } })
            GroupDivider()
            ToggleRow(
                stringResource(R.string.appearance_animated_wallpaper), a.animatedWallpaper, { v -> set { it.copy(animatedWallpaper = v) } },
                subtitle = stringResource(R.string.appearance_animated_wallpaper_sub), enabled = a.wallpaperMode == WallpaperMode.NOOR_DYNAMIC,
            )
        }
    }
    item { SectionHeader(stringResource(R.string.appearance_icons)) }
    item {
        GlassGroup {
            IconShape.entries.forEachIndexed { i, shape ->
                if (i > 0) GroupDivider()
                ChoiceRow(stringResource(shape.labelRes()), a.iconShape == shape, { set { it.copy(iconShape = shape) } })
            }
            GroupDivider()
            Stepper(stringResource(R.string.appearance_icon_size), "${NoorFormat.number(a.iconScalePercent.toLong(), a.numerals)}%", {
                set { it.copy(iconScalePercent = (it.iconScalePercent - 5).coerceAtLeast(80)) }
            }, { set { it.copy(iconScalePercent = (it.iconScalePercent + 5).coerceAtMost(120)) } })
            GroupDivider()
            ToggleRow(stringResource(R.string.appearance_labels), a.showLabels, { v -> set { it.copy(showLabels = v) } })
        }
    }
    item { SectionHeader(stringResource(R.string.appearance_numbers_time)) }
    item {
        GlassGroup {
            ChoiceRow(stringResource(R.string.numerals_western), a.numerals == NumeralStyle.WESTERN, { set { it.copy(numerals = NumeralStyle.WESTERN) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.numerals_eastern), a.numerals == NumeralStyle.EASTERN_ARABIC, { set { it.copy(numerals = NumeralStyle.EASTERN_ARABIC) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.clock_system), a.use24HourClock == null, { set { it.copy(use24HourClock = null) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.clock_24), a.use24HourClock == true, { set { it.copy(use24HourClock = true) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.clock_12), a.use24HourClock == false, { set { it.copy(use24HourClock = false) } })
        }
    }
    item { SectionHeader(stringResource(R.string.appearance_accent)) }
    item {
        GlassGroup {
            ChoiceRow(stringResource(R.string.accent_gold), a.islamicAccent == IslamicAccent.SACRED_GOLD, { set { it.copy(islamicAccent = IslamicAccent.SACRED_GOLD) } })
            GroupDivider()
            ChoiceRow(stringResource(R.string.accent_cyan), a.islamicAccent == IslamicAccent.NEON_CYAN, { set { it.copy(islamicAccent = IslamicAccent.NEON_CYAN) } })
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item { SectionHeader(stringResource(R.string.appearance_language)) }
        item { LanguageGroup() }
    }
}

@Composable
private fun LanguageGroup() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val manager = remember { context.getSystemService(LocaleManager::class.java) }
    var current by remember { mutableStateOf(manager?.applicationLocales?.toLanguageTags().orEmpty()) }
    fun choose(tags: String) {
        manager?.applicationLocales = if (tags.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tags)
        current = tags
    }
    GlassGroup {
        ChoiceRow(stringResource(R.string.language_system), current.isEmpty(), { choose("") })
        GroupDivider()
        ChoiceRow("العربية", current.startsWith("ar"), { choose("ar") })
        GroupDivider()
        ChoiceRow("English", current.startsWith("en"), { choose("en") })
    }
}

@Composable
private fun HomePage(settings: NoorSettings, update: ((NoorSettings) -> NoorSettings) -> Unit) = SettingsList {
    val h = settings.home
    fun set(block: (com.noor.launcher.core.model.HomeSettings) -> com.noor.launcher.core.model.HomeSettings) = update { it.copy(home = block(it.home)) }
    item { SectionHeader(stringResource(R.string.home_layout)) }
    item {
        GlassGroup {
            Stepper(stringResource(R.string.home_columns), NoorFormat.number(h.gridColumns.toLong(), settings.appearance.numerals), {
                set { it.copy(gridColumns = (it.gridColumns - 1).coerceAtLeast(3)) }
            }, { set { it.copy(gridColumns = (it.gridColumns + 1).coerceAtMost(6)) } })
            GroupDivider()
            ToggleRow(stringResource(R.string.home_search_bar), h.showSearchBar, { v -> set { it.copy(showSearchBar = v) } })
            GroupDivider()
            ToggleRow(stringResource(R.string.home_prayer_card), h.showPrayerCard, { v -> set { it.copy(showPrayerCard = v) } })
        }
    }
    item { SectionHeader(stringResource(R.string.home_adaptive)) }
    item {
        GlassGroup {
            ToggleRow(
                stringResource(R.string.home_suggestions), h.smartSuggestions, { v -> set { it.copy(smartSuggestions = v) } },
                subtitle = stringResource(R.string.home_suggestions_sub),
                enabled = settings.privacy.recordUsageForSuggestions,
            )
        }
    }
}

@Composable
private fun PrayerPage(state: SettingsUiState, update: ((NoorSettings) -> NoorSettings) -> Unit, push: (SettingsPage) -> Unit) {
    val arabic = isArabicUi()
    PrayerList(state, arabic, update, push)
}

@Composable
private fun PrayerList(
    state: SettingsUiState,
    arabic: Boolean,
    update: ((NoorSettings) -> NoorSettings) -> Unit,
    push: (SettingsPage) -> Unit,
) = SettingsList {
    val p = state.settings.prayer
    val numerals = state.settings.appearance.numerals
    fun set(block: (com.noor.launcher.core.model.PrayerSettings) -> com.noor.launcher.core.model.PrayerSettings) = update { it.copy(prayer = block(it.prayer)) }
    item {
        GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
            NavigationRow(
                stringResource(R.string.prayer_location), icon = NoorIcons.Location, iconTint = Noor.colors.islamic,
                value = p.location?.let { it.displayName().ifEmpty { stringResource(R.string.location_here) } } ?: stringResource(R.string.prayer_location_none),
                onClick = { push(SettingsPage.Location) },
            )
            GroupDivider()
            val method = p.method
            NavigationRow(
                stringResource(R.string.prayer_method), icon = NoorIcons.Compass, iconTint = Noor.colors.islamic,
                value = if (method == null) {
                    stringResource(R.string.prayer_method_auto, if (arabic) state.recommendedMethod.arabicLabel else state.recommendedMethod.englishLabel)
                } else if (arabic) method.arabicLabel else method.englishLabel,
                onClick = { push(SettingsPage.Method) },
            )
            GroupDivider()
            NavigationRow(
                stringResource(R.string.settings_prayer_alerts), icon = NoorIcons.Bell, iconTint = Noor.colors.islamic,
                value = stringResource(if (p.alerts.masterEnabled) R.string.prayer_alerts_on else R.string.prayer_alerts_off),
                onClick = { push(SettingsPage.PrayerAlerts) },
            )
        }
    }
    item { SectionHeader(stringResource(R.string.prayer_madhab)) }
    item {
        GlassGroup {
            AsrMadhab.entries.forEachIndexed { i, m ->
                if (i > 0) GroupDivider()
                ChoiceRow(if (arabic) m.arabicLabel else m.englishLabel, p.madhab == m, { set { it.copy(madhab = m) } })
            }
        }
    }
    item { SectionHeader(stringResource(R.string.prayer_high_latitude)) }
    item {
        GlassGroup {
            HighLatitudeMode.entries.forEachIndexed { i, m ->
                if (i > 0) GroupDivider()
                ChoiceRow(if (arabic) m.arabicLabel else m.englishLabel, p.highLatitudeMode == m, { set { it.copy(highLatitudeMode = m) } })
            }
        }
    }
    item { SectionHeader(stringResource(R.string.prayer_hijri_adjust)) }
    item {
        GlassGroup {
            Stepper(
                stringResource(R.string.prayer_hijri_adjust_sub),
                signed(p.hijriAdjustmentDays, numerals),
                { set { it.copy(hijriAdjustmentDays = (it.hijriAdjustmentDays - 1).coerceAtLeast(-2)) } },
                { set { it.copy(hijriAdjustmentDays = (it.hijriAdjustmentDays + 1).coerceAtMost(2)) } },
            )
        }
    }
    item { SectionHeader(stringResource(R.string.prayer_offsets)) }
    item {
        GlassGroup {
            Prayer.entries.forEachIndexed { i, prayer ->
                if (i > 0) GroupDivider()
                val minutes = p.offsets.of(prayer)
                Stepper(
                    if (arabic) prayer.arabicName else prayer.englishName,
                    // The section title already says "minutes"; TalkBack hears the full phrase.
                    signed(minutes, numerals),
                    spokenValue = pluralStringResource(R.plurals.offset_minutes_spoken, abs(minutes), signed(minutes, numerals)),
                    onMinus = { set { it.copy(offsets = it.offsets.with(prayer, (minutes - 1).coerceAtLeast(-30))) } },
                    onPlus = { set { it.copy(offsets = it.offsets.with(prayer, (minutes + 1).coerceAtMost(30))) } },
                )
            }
        }
    }
    item {
        Text(
            stringResource(R.string.prayer_engine_note),
            style = Noor.type.caption,
            color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        )
    }
}

private fun signed(value: Int, numerals: NumeralStyle): String =
    (if (value > 0) "+" else "") + NoorFormat.number(value.toLong(), numerals)

@Composable
private fun MethodPage(state: SettingsUiState, update: ((NoorSettings) -> NoorSettings) -> Unit) {
    val arabic = isArabicUi()
    MethodList(state, arabic, update)
}

@Composable
private fun MethodList(state: SettingsUiState, arabic: Boolean, update: ((NoorSettings) -> NoorSettings) -> Unit) = SettingsList {
    val current = state.settings.prayer.method
    item {
        GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
            ChoiceRow(
                stringResource(R.string.prayer_method_auto, if (arabic) state.recommendedMethod.arabicLabel else state.recommendedMethod.englishLabel),
                current == null,
                { update { it.copy(prayer = it.prayer.copy(method = null)) } },
                subtitle = stringResource(R.string.prayer_method_auto_sub),
            )
            PrayerMethod.entries.filter { it != PrayerMethod.CUSTOM }.forEach { m ->
                GroupDivider()
                ChoiceRow(if (arabic) m.arabicLabel else m.englishLabel, current == m, { update { it.copy(prayer = it.prayer.copy(method = m)) } })
            }
        }
    }
}

@Composable
private fun LocationPage(state: SettingsUiState, onUseGps: () -> Unit, onOpenLocationSettings: () -> Unit, push: (SettingsPage) -> Unit) = SettingsList {
    val loc = state.settings.prayer.location
    val numerals = state.settings.appearance.numerals
    item {
        Column(
            Modifier.padding(NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large, islamicTint = true).padding(NoorSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
        ) {
            Text(stringResource(R.string.location_current), style = Noor.type.label, color = Noor.colors.textSecondary)
            if (loc == null) {
                Text(stringResource(R.string.prayer_location_none), style = Noor.type.title, color = Noor.colors.textPrimary)
            } else {
                Text(loc.displayName().ifEmpty { stringResource(R.string.location_here) }, style = Noor.type.title, color = Noor.colors.islamic)
                Text(
                    Numerals.format("%.4f°, %.4f°".format(Locale.ROOT, loc.latitude, loc.longitude), numerals),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                )
                Text(loc.zoneId, style = Noor.type.caption, color = Noor.colors.textTertiary)
            }
        }
    }
    item {
        GlassGroup {
            NavigationRow(
                stringResource(R.string.location_use_gps), subtitle = stringResource(R.string.location_use_gps_sub),
                icon = NoorIcons.Location, onClick = onUseGps,
                value = if (state.locating) stringResource(R.string.location_locating) else null,
            )
            GroupDivider()
            NavigationRow(stringResource(R.string.location_choose_city), icon = NoorIcons.Globe, onClick = { push(SettingsPage.CityPicker) })
            GroupDivider()
            NavigationRow(stringResource(R.string.location_manual), icon = NoorIcons.Edit, onClick = { push(SettingsPage.ManualLocation) })
        }
    }
    item {
        NoorSecondaryButton(
            stringResource(R.string.location_open_settings), onOpenLocationSettings, icon = NoorIcons.Settings,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        )
    }
}

@Composable
private fun CityPickerPage(state: SettingsUiState, onQuery: (String) -> Unit, onPick: (City) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        SearchBox(state.cityQuery, onQuery, stringResource(R.string.location_search_city))
        Text(
            stringResource(R.string.location_source_note),
            style = Noor.type.caption, color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.xs),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = NoorSpacing.xxxl)) {
            items(state.cities, key = { it.zoneId + it.countryCode }) { city ->
                Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(city) }
                        .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
                ) {
                    Text(city.name, style = Noor.type.body, color = Noor.colors.textPrimary)
                    Text("${city.country} · ${city.zoneId}", style = Noor.type.caption, color = Noor.colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ManualLocationPage(state: SettingsUiState, onSave: (String, String, String, String) -> Unit) {
    val loc = state.settings.prayer.location
    var name by rememberSaveable { mutableStateOf(loc?.name.orEmpty()) }
    var lat by rememberSaveable { mutableStateOf(loc?.latitude?.toString().orEmpty()) }
    var lon by rememberSaveable { mutableStateOf(loc?.longitude?.toString().orEmpty()) }
    var zone by rememberSaveable { mutableStateOf(loc?.zoneId ?: ZoneId.systemDefault().id) }
    SettingsList {
        item { LabeledField(stringResource(R.string.location_name), name, { name = it }, KeyboardType.Text) }
        item { LabeledField(stringResource(R.string.location_latitude), lat, { lat = it }, KeyboardType.Decimal) }
        item { LabeledField(stringResource(R.string.location_longitude), lon, { lon = it }, KeyboardType.Decimal) }
        item { LabeledField(stringResource(R.string.location_zone), zone, { zone = it }, KeyboardType.Ascii) }
        item {
            NoorPrimaryButton(
                stringResource(R.string.location_save), { onSave(name, lat, lon, zone) }, icon = NoorIcons.Check,
                modifier = Modifier.padding(NoorSpacing.xl).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LabeledField(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType) {
    Column(Modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.xs)) {
        Text(label, style = Noor.type.label, color = Noor.colors.textSecondary, modifier = Modifier.padding(horizontal = NoorSpacing.sm, vertical = NoorSpacing.xs))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = Noor.type.body.copy(color = Noor.colors.textPrimary),
            cursorBrush = SolidColor(Noor.colors.accentGlow),
            keyboardOptions = KeyboardOptions(keyboardType = type),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).glass(Noor.colors, NoorShapes.medium)
                .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md).semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun SearchBox(value: String, onChange: (String) -> Unit, hint: String) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = Noor.type.body.copy(color = Noor.colors.textPrimary),
        cursorBrush = SolidColor(Noor.colors.accentGlow),
        modifier = Modifier.padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm).fillMaxWidth().semantics { contentDescription = hint },
        decorationBox = { inner ->
            Row(
                Modifier.heightIn(min = 52.dp).glass(Noor.colors, NoorShapes.pill).padding(horizontal = NoorSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(NoorIcons.Search, null, tint = Noor.colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(NoorSpacing.md))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, style = Noor.type.body, color = Noor.colors.textSecondary)
                    inner()
                }
            }
        },
    )
}

@Composable
private fun SearchPage(
    state: SettingsUiState,
    update: ((NoorSettings) -> NoorSettings) -> Unit,
    onContacts: (Boolean) -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (SearchFolder) -> Unit,
    onSearchHistory: () -> Unit,
) = SettingsList {
    val se = state.settings.search
    fun set(block: (SearchSettings) -> SearchSettings) = update { it.copy(search = block(it.search)) }
    item {
        Text(
            stringResource(R.string.search_apps_always), style = Noor.type.caption, color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl).padding(top = NoorSpacing.sm),
        )
    }
    item { SectionHeader(stringResource(R.string.search_sources)) }
    item {
        GlassGroup {
            ToggleRow(
                stringResource(R.string.search_source_settings), se.settings, { v -> set { it.copy(settings = v) } },
                subtitle = stringResource(R.string.search_source_settings_sub), icon = NoorIcons.Settings,
            )
            GroupDivider()
            ToggleRow(
                stringResource(R.string.search_source_calculator), se.calculator, { v -> set { it.copy(calculator = v) } },
                subtitle = stringResource(R.string.search_source_calculator_sub), icon = NoorIcons.Calculator,
            )
            GroupDivider()
            ToggleRow(
                stringResource(R.string.search_source_islamic), se.islamic, { v -> set { it.copy(islamic = v) } },
                subtitle = stringResource(R.string.search_source_islamic_sub), icon = NoorIcons.Quran, iconTint = Noor.colors.islamic,
            )
            GroupDivider()
            ToggleRow(
                stringResource(R.string.search_source_assistant), se.assistant, { v -> set { it.copy(assistant = v) } },
                subtitle = stringResource(R.string.search_source_assistant_sub), icon = NoorIcons.Sparkle,
            )
            GroupDivider()
            ToggleRow(
                stringResource(R.string.search_source_shortcuts), se.shortcuts, { v -> set { it.copy(shortcuts = v) } },
                subtitle = stringResource(if (state.isDefaultHome) R.string.search_source_shortcuts_sub else R.string.search_source_shortcuts_needs_home),
                icon = NoorIcons.Bolt,
            )
            GroupDivider()
            ToggleRow(
                stringResource(R.string.search_source_contacts), se.contacts && state.contactsAllowed, onContacts,
                subtitle = stringResource(if (se.contacts && !state.contactsAllowed) R.string.search_source_contacts_missing else R.string.search_source_contacts_sub),
                icon = NoorIcons.Person,
            )
        }
    }
    item { SectionHeader(stringResource(R.string.search_files_title)) }
    item {
        GlassGroup {
            ToggleRow(
                stringResource(R.string.search_source_files), se.files && se.fileFolders.isNotEmpty(),
                { v -> if (v && se.fileFolders.isEmpty()) onAddFolder() else set { it.copy(files = v) } },
                subtitle = stringResource(R.string.search_source_files_sub), icon = NoorIcons.Document,
            )
            state.searchFolders.forEach { folder ->
                GroupDivider()
                FolderRow(folder, onRemove = { onRemoveFolder(folder) })
            }
            GroupDivider()
            NavigationRow(stringResource(R.string.search_add_folder), icon = NoorIcons.Plus, onClick = onAddFolder)
        }
    }
    item { SectionHeader(stringResource(R.string.search_history_title)) }
    item {
        GlassGroup {
            NavigationRow(
                stringResource(R.string.privacy_search_history),
                value = stringResource(if (state.settings.privacy.keepSearchHistory) R.string.search_history_on else R.string.search_history_off),
                icon = NoorIcons.Clock, onClick = onSearchHistory,
            )
        }
    }
    item {
        Text(
            stringResource(R.string.search_privacy_note), style = Noor.type.caption, color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        )
    }
}

@Composable
private fun FolderRow(folder: SearchFolder, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Folder, null, tint = if (folder.readable) Noor.colors.accentGlow else Noor.colors.danger, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(folder.name, style = Noor.type.body, color = Noor.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!folder.readable) Text(stringResource(R.string.search_folder_unreadable), style = Noor.type.caption, color = Noor.colors.danger)
        }
        NoorIconButton(NoorIcons.Close, stringResource(R.string.search_remove_folder, folder.name), onClick = onRemove)
    }
}

@Composable
private fun PrivacyPage(
    state: SettingsUiState,
    update: ((NoorSettings) -> NoorSettings) -> Unit,
    onClearUsage: () -> Unit,
    onClearSearch: () -> Unit,
    onUnhide: (com.noor.launcher.core.model.LauncherApp) -> Unit,
) = SettingsList {
    val pr = state.settings.privacy
    fun set(block: (com.noor.launcher.core.model.PrivacySettings) -> com.noor.launcher.core.model.PrivacySettings) = update { it.copy(privacy = block(it.privacy)) }
    item { SectionHeader(stringResource(R.string.privacy_on_device)) }
    item {
        GlassGroup {
            ToggleRow(stringResource(R.string.privacy_usage), pr.recordUsageForSuggestions, { v -> set { it.copy(recordUsageForSuggestions = v) } }, subtitle = stringResource(R.string.privacy_usage_sub))
            GroupDivider()
            NavigationRow(stringResource(R.string.privacy_clear_usage), icon = NoorIcons.Trash, iconTint = Noor.colors.danger, onClick = onClearUsage)
            GroupDivider()
            ToggleRow(stringResource(R.string.privacy_search_history), pr.keepSearchHistory, { v -> set { it.copy(keepSearchHistory = v) } })
            GroupDivider()
            NavigationRow(stringResource(R.string.privacy_clear_search), icon = NoorIcons.Trash, iconTint = Noor.colors.danger, onClick = onClearSearch)
        }
    }
    item { SectionHeader(stringResource(R.string.privacy_hidden_apps)) }
    item {
        Text(
            stringResource(R.string.privacy_hidden_note), style = Noor.type.caption, color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl).padding(bottom = NoorSpacing.sm),
        )
    }
    if (state.hiddenApps.isEmpty()) {
        item { EmptyState(stringResource(R.string.privacy_no_hidden), stringResource(R.string.privacy_no_hidden_body), icon = NoorIcons.EyeOff) }
    } else {
        item {
            GlassGroup {
                state.hiddenApps.forEachIndexed { i, app ->
                    if (i > 0) GroupDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = NoorSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.key, 40.dp)
                        Spacer(Modifier.width(NoorSpacing.md))
                        Text(app.label, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
                        NoorSecondaryButton(stringResource(R.string.privacy_unhide), { onUnhide(app) }, icon = NoorIcons.Eye)
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformancePage(settings: NoorSettings, update: ((NoorSettings) -> NoorSettings) -> Unit) = SettingsList {
    val pf = settings.performance
    fun set(block: (com.noor.launcher.core.model.PerformanceSettings) -> com.noor.launcher.core.model.PerformanceSettings) = update { it.copy(performance = block(it.performance)) }
    item { SectionHeader(stringResource(R.string.performance_refresh)) }
    item {
        GlassGroup {
            RefreshRateMode.entries.forEachIndexed { i, mode ->
                if (i > 0) GroupDivider()
                ChoiceRow(stringResource(mode.labelRes()), pf.refreshRateMode == mode, { set { it.copy(refreshRateMode = mode) } }, subtitle = stringResource(mode.subtitleRes()))
            }
        }
    }
    item { SectionHeader(stringResource(R.string.performance_motion)) }
    item {
        GlassGroup {
            ToggleRow(stringResource(R.string.performance_reduce_motion), pf.reduceMotion, { v -> set { it.copy(reduceMotion = v) } }, subtitle = stringResource(R.string.performance_reduce_motion_sub))
        }
    }
    item {
        Text(
            stringResource(R.string.performance_note), style = Noor.type.caption, color = Noor.colors.textTertiary,
            modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.lg),
        )
    }
}

@Composable
private fun AboutPage(version: String, push: (SettingsPage) -> Unit) = SettingsList {
    item {
        Column(
            Modifier.fillMaxWidth().padding(NoorSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
        ) {
            Box(
                Modifier.size(84.dp).clip(NoorShapes.extraLarge).glass(Noor.colors, NoorShapes.extraLarge, islamicTint = true),
                contentAlignment = Alignment.Center,
            ) { Icon(NoorIcons.Mosque, null, tint = Noor.colors.islamic, modifier = Modifier.size(44.dp)) }
            Text(stringResource(R.string.about_name), style = Noor.type.headline, color = Noor.colors.textPrimary)
            Text(stringResource(R.string.about_version, version), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            Text(stringResource(R.string.about_device), style = Noor.type.caption, color = Noor.colors.textTertiary)
        }
    }
    item { SectionHeader(stringResource(R.string.about_privacy_title)) }
    item { Paragraph(stringResource(R.string.about_privacy)) }
    item { SectionHeader(stringResource(R.string.about_sources)) }
    item { Paragraph(stringResource(R.string.about_sources_text)) }
    item {
        val context = LocalContext.current
        GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
            NavigationRow(stringResource(R.string.about_licenses), icon = NoorIcons.Document, onClick = { push(SettingsPage.Licenses) })
            GroupDivider()
            // Tanzil's terms ask for a link, so readers can follow updates to the text.
            NavigationRow(
                stringResource(R.string.about_tanzil),
                subtitle = stringResource(R.string.about_tanzil_sub),
                icon = NoorIcons.Globe,
                onClick = { context.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(TANZIL_URL))) },
            )
        }
    }
}

private const val TANZIL_URL = "https://tanzil.net"

@Composable
private fun Paragraph(text: String) {
    Text(
        text, style = Noor.type.bodySmall, color = Noor.colors.textSecondary,
        modifier = Modifier.padding(horizontal = NoorSpacing.lg).fillMaxWidth().glass(Noor.colors, NoorShapes.large).padding(NoorSpacing.lg),
    )
}

@Composable
private fun Stepper(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, spokenValue: String = value) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        NoorIconButton(NoorIcons.Minus, stringResource(R.string.stepper_decrease, title), onClick = onMinus)
        Text(
            value,
            style = Noor.type.titleSmall,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 56.dp).padding(horizontal = NoorSpacing.xs)
                .semantics { contentDescription = spokenValue },
        )
        NoorIconButton(NoorIcons.Plus, stringResource(R.string.stepper_increase, title), onClick = onPlus)
    }
}

private fun ThemeMode.labelRes() = when (this) {
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.SYSTEM -> R.string.theme_system
}

private fun IconShape.labelRes() = when (this) {
    IconShape.SQUIRCLE -> R.string.shape_squircle
    IconShape.CIRCLE -> R.string.shape_circle
    IconShape.ROUNDED_SQUARE -> R.string.shape_rounded_square
    IconShape.TEARDROP -> R.string.shape_teardrop
    IconShape.SYSTEM_DEFAULT -> R.string.shape_system
}

private fun RefreshRateMode.labelRes() = when (this) {
    RefreshRateMode.SYSTEM -> R.string.refresh_system
    RefreshRateMode.SMOOTH -> R.string.refresh_smooth
    RefreshRateMode.BATTERY -> R.string.refresh_battery
}

private fun RefreshRateMode.subtitleRes() = when (this) {
    RefreshRateMode.SYSTEM -> R.string.refresh_system_sub
    RefreshRateMode.SMOOTH -> R.string.refresh_smooth_sub
    RefreshRateMode.BATTERY -> R.string.refresh_battery_sub
}

/** Opens the first of [intents] this phone has; false when it has none of them. */
internal fun Context.startFirst(intents: List<Intent>): Boolean = intents.any { startSafely(it) }

internal fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
