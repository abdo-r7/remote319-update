package com.noor.launcher.core.ui

import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.PrayerLocation
import java.util.Locale

/**
 * The name of a prayer location in the current UI language. A city picked from the list is named
 * from its time zone (ICU's exemplar city), so switching between Arabic and English renames it;
 * GPS and manual places keep the name they were saved with. Empty when the place has no name.
 */
@Composable
fun PrayerLocation.displayName(): String {
    val locale = currentLocale()
    return remember(this, locale) { localizedName(locale) }
}

fun PrayerLocation.localizedName(locale: Locale): String {
    if (source != LocationSource.CITY_LIST) return name
    val icuName = runCatching {
        TimeZoneNames.getInstance(ULocale.forLocale(locale)).getExemplarLocationName(zoneId)
    }.getOrNull()
    return icuName?.takeIf { it.isNotBlank() } ?: name
}
