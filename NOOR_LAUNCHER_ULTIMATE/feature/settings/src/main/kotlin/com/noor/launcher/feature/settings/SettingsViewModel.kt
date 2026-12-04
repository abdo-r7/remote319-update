package com.noor.launcher.feature.settings

import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.HiddenAppsRepository
import com.noor.launcher.core.data.location.City
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.location.LocationResult
import com.noor.launcher.core.data.search.SearchHistoryRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.DefaultHomeManager
import com.noor.launcher.core.data.usage.UsageRepository
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.islamic.MethodRecommender
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
)

sealed interface SettingsEvent {
    data class LocationSaved(val name: String) : SettingsEvent
    data object PermissionMissing : SettingsEvent
    data object LocationDisabled : SettingsEvent
    data object LocationUnavailable : SettingsEvent
    data object Cleared : SettingsEvent
    data object InvalidInput : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
    apps: AppsRepository,
    private val hidden: HiddenAppsRepository,
    private val usage: UsageRepository,
    private val searchHistory: SearchHistoryRepository,
    private val defaultHome: DefaultHomeManager,
) : ViewModel() {

    private val isDefault = MutableStateFlow(defaultHome.isDefaultHome())
    private val allCities = MutableStateFlow<List<City>>(emptyList())
    private val cityQuery = MutableStateFlow("")
    private val locating = MutableStateFlow(false)
    private val events = Channel<SettingsEvent>(Channel.BUFFERED)
    val settingsEvents: Flow<SettingsEvent> = events.receiveAsFlow()

    private val hiddenApps: Flow<List<LauncherApp>> = combine(apps.catalog, hidden.hidden) { catalog, keys ->
        catalog.apps.filter { it.key in keys }
    }

    private val cityResults: Flow<Pair<List<City>, String>> = combine(allCities, cityQuery) { cities, q ->
        val n = ArabicText.normalize(q)
        (if (n.isBlank()) cities else cities.filter { it.searchKey.contains(n) }) to q
    }

    val uiState: StateFlow<SettingsUiState> = combine(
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun refreshDefaultHome() {
        isDefault.value = defaultHome.isDefaultHome()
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

    fun unhide(app: LauncherApp) {
        viewModelScope.launch { hidden.unhide(app.key) }
    }

    fun clearUsage() {
        viewModelScope.launch {
            usage.clear()
            events.send(SettingsEvent.Cleared)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            searchHistory.clear()
            events.send(SettingsEvent.Cleared)
        }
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
