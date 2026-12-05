package com.noor.launcher.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.location.City
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.location.LocationResult
import com.noor.launcher.core.data.performance.StartupHistory
import com.noor.launcher.core.data.performance.StartupSummary
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.DefaultHomeManager
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.data.system.GestureService
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.islamic.MethodRecommender
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.search.contacts.ContactsDirectory
import com.noor.launcher.core.search.files.SearchFolder
import com.noor.launcher.core.search.files.SearchFolders
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val settings: NoorSettings = NoorSettings(),
    val isDefaultHome: Boolean = false,
    val hiddenApps: List<LauncherApp> = emptyList(),
    val recommendedMethod: PrayerMethod = PrayerMethod.MUSLIM_WORLD_LEAGUE,
    val cities: List<City> = emptyList(),
    val cityQuery: String = "",
    val locating: Boolean = false,
    /** Whether the user has allowed reading contacts: search uses them only with this and the switch on. */
    val contactsAllowed: Boolean = false,
    val searchFolders: List<SearchFolder> = emptyList(),
    /** Whether NOOR's optional gesture service is on (Android's accessibility settings switch it). */
    val gestureServiceOn: Boolean = false,
    /** Every launchable app: the gestures' app picker, and the names of apps gestures open. */
    val apps: List<LauncherApp> = emptyList(),
    /** NOOR's latest starts as Android measured them on this phone; null until read. */
    val startups: StartupSummary? = null,
)

sealed interface SettingsEvent {
    data class LocationSaved(val name: String) : SettingsEvent
    data object PermissionMissing : SettingsEvent
    data object LocationDisabled : SettingsEvent
    data object LocationUnavailable : SettingsEvent
    data object InvalidInput : SettingsEvent
    data object ContactsPermissionDenied : SettingsEvent
    data object FolderNotKept : SettingsEvent
    data object GestureServiceOff : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
    apps: AppsRepository,
    private val hidden: HiddenAppsRepository,
    private val defaultHome: DefaultHomeManager,
    private val contactsDirectory: ContactsDirectory,
    private val searchFolders: SearchFolders,
    private val gestureService: GestureService,
    private val startupHistory: StartupHistory,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val isDefault = MutableStateFlow(defaultHome.isDefaultHome())
    private val allCities = MutableStateFlow<List<City>>(emptyList())
    private val cityQuery = MutableStateFlow("")
    private val locating = MutableStateFlow(false)
    private val contactsAllowed = MutableStateFlow(contactsDirectory.canRead())
    private val startups = MutableStateFlow<StartupSummary?>(null)
    private val events = Channel<SettingsEvent>(Channel.BUFFERED)
    val settingsEvents: Flow<SettingsEvent> = events.receiveAsFlow()

    private val hiddenApps: Flow<List<LauncherApp>> = combine(apps.catalog, hidden.hidden) { catalog, keys ->
        catalog.apps.filter { it.key in keys }
    }

    private val cityResults: Flow<Pair<List<City>, String>> = combine(allCities, cityQuery) { cities, q ->
        val n = ArabicText.normalize(q)
        (if (n.isBlank()) cities else cities.filter { it.searchKey.contains(n) }) to q
    }

    private val folders: Flow<List<SearchFolder>> = settingsRepository.settings
        .map { it.search.fileFolders }
        .distinctUntilChanged()
        .map { searchFolders.describe(it) }

    private val base: Flow<SettingsUiState> = combine(
        settingsRepository.settings, isDefault, hiddenApps, cityResults, locating,
    ) { settings, default, hiddenList, (cities, q), busy ->
        SettingsUiState(
            settings = settings,
            isDefaultHome = default,
            hiddenApps = hiddenList,
            recommendedMethod = MethodRecommender.recommend(settings.prayer.location?.zoneId ?: ZoneId.systemDefault().id),
            cities = cities,
            cityQuery = q,
            locating = busy,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        base, contactsAllowed, folders, gestureService.isOn, combine(apps.catalog, startups) { catalog, starts -> catalog to starts },
    ) { state, allowed, chosen, serviceOn, (catalog, starts) ->
        state.copy(contactsAllowed = allowed, searchFolders = chosen, gestureServiceOn = serviceOn, apps = catalog.apps, startups = starts)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    /** Re-reads what can change outside NOOR: the default home app, the contacts permission and NOOR's starts. */
    fun refreshSystemState() {
        isDefault.value = defaultHome.isDefaultHome()
        contactsAllowed.value = contactsDirectory.canRead()
        // Android adds a record each time NOOR opens; read afresh whenever settings come back.
        viewModelScope.launch(io) { startups.value = startupHistory.summary() }
    }

    fun defaultHomeIntent(): Intent = defaultHome.requestRoleIntent() ?: defaultHome.homeSettingsIntent()

    fun update(transform: (NoorSettings) -> NoorSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun loadCities(locale: Locale) {
        if (allCities.value.isNotEmpty()) return
        viewModelScope.launch { allCities.value = locationRepository.cities(locale) }
    }

    fun onCityQuery(value: String) {
        cityQuery.value = value
    }

    fun chooseCity(city: City) {
        saveLocation(city.toPrayerLocation())
    }

    fun useCurrentLocation(locale: Locale) {
        if (locating.value) return
        locating.value = true
        viewModelScope.launch {
            val result = try {
                locationRepository.currentLocation(locale)
            } finally {
                locating.value = false
            }
            when (result) {
                is LocationResult.Found -> saveLocation(result.location)
                LocationResult.PermissionMissing -> events.send(SettingsEvent.PermissionMissing)
                LocationResult.ProviderDisabled -> events.send(SettingsEvent.LocationDisabled)
                LocationResult.Unavailable -> events.send(SettingsEvent.LocationUnavailable)
            }
        }
    }

    /** Manual entry. Out-of-range or unparsable values are reported and nothing is saved. */
    fun saveManual(name: String, latitude: String, longitude: String, zoneId: String) {
        val lat = CoordinateInput.parse(latitude)
        val lon = CoordinateInput.parse(longitude)
        val zone = zoneId.trim()
        val zoneValid = zone.isNotEmpty() && runCatching { ZoneId.of(zone) }.isSuccess
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0 || !zoneValid) {
            events.trySend(SettingsEvent.InvalidInput)
            return
        }
        saveLocation(PrayerLocation(name.trim(), lat, lon, zone, LocationSource.MANUAL))
    }

    private fun saveLocation(location: PrayerLocation) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(prayer = it.prayer.copy(location = location)) }
            events.send(SettingsEvent.LocationSaved(location.name))
        }
    }

    /**
     * Turns contacts in search on or off. The screen asks for the permission first, and only when
     * turning it on; without the permission the switch stays off.
     */
    fun setContactsSearch(enabled: Boolean) {
        val allowed = contactsDirectory.canRead()
        contactsAllowed.value = allowed
        if (enabled && !allowed) {
            events.trySend(SettingsEvent.ContactsPermissionDenied)
            return
        }
        update { it.copy(search = it.search.copy(contacts = enabled)) }
    }

    /** Adds a folder the user picked in the system folder picker, and turns file search on. */
    fun addSearchFolder(tree: Uri) {
        if (!searchFolders.keep(tree)) {
            events.trySend(SettingsEvent.FolderNotKept)
            return
        }
        update { s -> s.copy(search = s.search.copy(files = true, fileFolders = (s.search.fileFolders + tree.toString()).distinct())) }
    }

    /** Removes a folder from search and gives back NOOR's access to it. */
    fun removeSearchFolder(folder: SearchFolder) {
        searchFolders.release(folder.uri)
        update { s -> s.copy(search = s.search.copy(fileFolders = s.search.fileFolders - folder.uri)) }
    }

    /** What [gesture] does from now on. */
    fun setGestureAction(gesture: HomeGesture, action: GestureAction) {
        update { it.copy(gestures = it.gestures.with(gesture, action)) }
    }

    fun gestureServiceSettingsIntent(): Intent = gestureService.settingsIntent()

    fun gestureServiceAppInfoIntent(): Intent = gestureService.appInfoIntent()

    /** Turns NOOR's gesture service off from inside NOOR; Android shows it off at once. */
    fun turnOffGestureService() {
        if (gestureService.turnOff()) events.trySend(SettingsEvent.GestureServiceOff)
    }
}

/** Parses a coordinate typed on an Arabic or Latin keyboard (digits ٠-٩/۰-۹, decimal ٫ , or .). */
internal object CoordinateInput {
    fun parse(raw: String): Double? {
        val text = buildString {
            for (c in raw.trim()) {
                append(
                    when (c) {
                        in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                        in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                        '\u066B', '\u060C', ',' -> '.'
                        '\u2212', '\u2013' -> '-'
                        '\u00B0', ' ' -> continue
                        else -> c
                    },
                )
            }
        }
        if (text.isEmpty() || text.count { it == '.' } > 1) return null
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
