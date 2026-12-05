package com.noor.launcher.core.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.islamic.ZoneTab
import com.noor.launcher.core.islamic.ZoneTabEntry
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.PrayerLocation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** A selectable city: the representative location of an IANA time zone (tzdata `zone.tab`). */
data class City(
    val zoneId: String,
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val name: String,
    val country: String,
    val searchKey: String,
) {
    fun toPrayerLocation() = PrayerLocation(name, latitude, longitude, zoneId, LocationSource.CITY_LIST)
}

sealed interface LocationResult {
    data class Found(val location: PrayerLocation) : LocationResult
    data object PermissionMissing : LocationResult
    data object ProviderDisabled : LocationResult
    data object Unavailable : LocationResult
}

/**
 * Where prayer times are calculated for. Two honest sources only: a one-shot coarse fix from the
 * platform LocationManager (after the user grants permission) or a city chosen from tzdata's
 * `zone.tab` (public domain), named with ICU's localized exemplar-city names.
 */
@Singleton
class LocationRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    @Volatile private var entries: List<ZoneTabEntry>? = null

    private suspend fun zoneTab(): List<ZoneTabEntry> = entries ?: withContext(io) {
        context.assets.open(ZONE_TAB_ASSET).bufferedReader().use { ZoneTab.parse(it.readText()) }
            .filter { runCatching { ZoneId.of(it.zoneId) }.isSuccess }
            .also { entries = it }
    }

    /** Cities localized for [locale], sorted by country then city. */
    suspend fun cities(locale: Locale): List<City> {
        val tab = zoneTab()
        return withContext(io) {
            val names = TimeZoneNames.getInstance(ULocale.forLocale(locale))
            tab.map { e ->
                val city = names.getExemplarLocationName(e.zoneId) ?: e.zoneId.substringAfterLast('/').replace('_', ' ')
                // A region-only locale names the country in the user's language; a code Java can't read stays as it is.
                val country = runCatching { Locale.Builder().setRegion(e.countryCode).build().getDisplayCountry(locale) }.getOrDefault(e.countryCode)
                City(
                    zoneId = e.zoneId, countryCode = e.countryCode,
                    latitude = e.latitude, longitude = e.longitude,
                    name = city, country = country,
                    searchKey = com.noor.launcher.core.common.text.ArabicText.normalize("$city $country ${e.zoneId}"),
                )
            }.sortedWith(compareBy({ it.country }, { it.name }))
        }
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** One coarse fix (network/fused/GPS), then nothing keeps running. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(locale: Locale): LocationResult {
        if (!hasPermission()) return LocationResult.PermissionMissing
        val manager = context.getSystemService(LocationManager::class.java) ?: return LocationResult.Unavailable
        if (!manager.isLocationEnabled) return LocationResult.ProviderDisabled
        val providers = manager.getProviders(true)
        val provider = PROVIDER_PREFERENCE.firstOrNull { it in providers } ?: return LocationResult.ProviderDisabled
        val fix: Location? = withTimeoutOrNull(FIX_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    val executor = Executors.newSingleThreadExecutor()
                    cont.invokeOnCancellation { signal.cancel(); executor.shutdown() }
                    manager.getCurrentLocation(provider, signal, executor) { location ->
                        executor.shutdown()
                        cont.resume(location)
                    }
                }
            } else {
                null
            }
        } ?: providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        fix ?: return LocationResult.Unavailable
        return LocationResult.Found(
            PrayerLocation(
                name = nearestCityName(fix.latitude, fix.longitude, locale),
                latitude = fix.latitude,
                longitude = fix.longitude,
                zoneId = ZoneId.systemDefault().id,
                source = LocationSource.GPS,
            ),
        )
    }

    /** "Near <city>" label only when a zone.tab city is within [NEAR_KM]; otherwise empty. */
    private suspend fun nearestCityName(lat: Double, lon: Double, locale: Locale): String {
        val nearest = cities(locale).minByOrNull { ZoneTab.distanceKm(lat, lon, it.latitude, it.longitude) } ?: return ""
        return if (ZoneTab.distanceKm(lat, lon, nearest.latitude, nearest.longitude) <= NEAR_KM) nearest.name else ""
    }

    private companion object {
        const val ZONE_TAB_ASSET = "tzdata/zone.tab"
        const val FIX_TIMEOUT_MS = 20_000L
        const val NEAR_KM = 60.0
        val PROVIDER_PREFERENCE = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    }
}
