package com.noor.launcher.core.islamic

import com.noor.launcher.core.model.PrayerMethod

/**
 * Suggests the calculation method most commonly used in a region, from its IANA time zone.
 * This is only a starting point: the user can always choose another method.
 */
object MethodRecommender {

    private val byZone: Map<String, PrayerMethod> = buildMap {
        listOf("Africa/Cairo", "Africa/Khartoum", "Africa/Tripoli", "Asia/Damascus", "Asia/Beirut")
            .forEach { put(it, PrayerMethod.EGYPTIAN) }
        listOf("Asia/Riyadh", "Asia/Aden").forEach { put(it, PrayerMethod.UMM_AL_QURA) }
        put("Asia/Dubai", PrayerMethod.DUBAI)
        put("Asia/Kuwait", PrayerMethod.KUWAIT)
        listOf("Asia/Qatar", "Asia/Bahrain").forEach { put(it, PrayerMethod.QATAR) }
        listOf("Asia/Karachi", "Asia/Kolkata", "Asia/Calcutta", "Asia/Dhaka", "Asia/Kabul")
            .forEach { put(it, PrayerMethod.KARACHI) }
        listOf("Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Jakarta", "Asia/Brunei")
            .forEach { put(it, PrayerMethod.SINGAPORE) }
        put("Europe/Istanbul", PrayerMethod.TURKEY)
    }

    fun recommend(zoneId: String): PrayerMethod =
        byZone[zoneId] ?: when {
            zoneId.startsWith("America/") -> PrayerMethod.NORTH_AMERICA
            else -> PrayerMethod.MUSLIM_WORLD_LEAGUE
        }
}
