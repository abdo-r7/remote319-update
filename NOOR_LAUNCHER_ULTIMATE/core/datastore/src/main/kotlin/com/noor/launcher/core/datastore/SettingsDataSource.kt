package com.noor.launcher.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.AlarmKind
import com.noor.launcher.core.model.AlarmSettings
import com.noor.launcher.core.model.AlarmSound
import com.noor.launcher.core.model.FajrAlarm
import com.noor.launcher.core.model.JumuahAlarm
import com.noor.launcher.core.model.WorkAlarm
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.ControlCenterSettings
import com.noor.launcher.core.model.DrivingSettings
import com.noor.launcher.core.model.CustomAngles
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.GestureSettings
import com.noor.launcher.core.model.HomeSettings
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PerformanceSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.IslamicSettings
import com.noor.launcher.core.model.PrayerAlerts
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerOffsets
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.model.PrivacySettings
import com.noor.launcher.core.model.SearchSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists [NoorSettings] in Preferences DataStore. Every value has a typed key; unknown enum
 * names (e.g. after a rename) fall back to the default instead of crashing.
 */
@Singleton
class SettingsDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<NoorSettings> = dataStore.data.map(::read).distinctUntilChanged()

    suspend fun update(transform: (NoorSettings) -> NoorSettings) {
        dataStore.edit { prefs ->
            val updated = transform(read(prefs))
            write(prefs, updated)
        }
    }

    /**
     * The settings a NOOR backup file carries: every choice the user made, under its key, as this
     * version stores it (values a newer version would not read are first read as their defaults).
     */
    suspend fun backupSettings(): List<StoredSetting> {
        val stored = mutablePreferencesOf().also { write(it, read(dataStore.data.first())) }.asMap()
        return K.carried.mapNotNull { typed -> stored[typed.key]?.let { StoredSetting(typed.key.name, typed.type, it) } }
    }

    /**
     * Puts [values] from a backup file in place of the carried settings, in one write. A value under a
     * key this version does not carry, of another type, or out of bounds is left out, and a value this
     * version cannot read reads as its default, as after an update. A carried setting the file does not
     * have returns to its default; what a backup does not carry stays as it is. Returns how many values
     * were used.
     */
    suspend fun restoreSettings(values: List<StoredSetting>): Int {
        val byName = K.carried.associateBy { it.key.name }
        var used = 0
        dataStore.edit { p ->
            K.carried.forEach { p.remove(it.key) }
            for (value in values) {
                val typed = byName[value.key] ?: continue
                if (typed.type != value.type || !value.isAcceptable()) continue
                @Suppress("UNCHECKED_CAST")
                p[typed.key as Preferences.Key<Any>] = value.value
                used++
            }
            // A backup holds settings as this version writes them, so its gestures already mean
            // what they say: "nothing" on the left edge is a choice, not a value from before alpha08.
            p[K.gEdgeLeftSince8] = true
            p[K.gTwoFingerSince9] = true
            write(p, read(p))
        }
        return used
    }

    internal fun read(p: Preferences): NoorSettings {
        val d = NoorSettings()
        return NoorSettings(
            appearance = AppearanceSettings(
                themeMode = p.enum(K.themeMode, d.appearance.themeMode),
                wallpaperMode = p.enum(K.wallpaperMode, d.appearance.wallpaperMode),
                animatedWallpaper = p[K.animatedWallpaper] ?: d.appearance.animatedWallpaper,
                iconShape = p.enum(K.iconShape, d.appearance.iconShape),
                iconScalePercent = (p[K.iconScale] ?: d.appearance.iconScalePercent).coerceIn(70, 130),
                showLabels = p[K.showLabels] ?: d.appearance.showLabels,
                numerals = p.enum(K.numerals, d.appearance.numerals),
                use24HourClock = p[K.clock24].let { if (it == null || it == CLOCK_SYSTEM) null else it == CLOCK_24 },
                islamicAccent = p.enum(K.islamicAccent, d.appearance.islamicAccent),
                language = p.enum(K.language, d.appearance.language),
            ),
            home = HomeSettings(
                gridColumns = (p[K.gridColumns] ?: d.home.gridColumns).coerceIn(3, 6),
                showSearchBar = p[K.showSearchBar] ?: d.home.showSearchBar,
                showPrayerCard = p[K.showPrayerCard] ?: d.home.showPrayerCard,
                showIslamicShortcuts = p[K.showIslamicShortcuts] ?: d.home.showIslamicShortcuts,
                smartSuggestions = p[K.smartSuggestions] ?: d.home.smartSuggestions,
            ),
            gestures = GestureSettings(
                swipeUp = p.action(K.gSwipeUp, d.gestures.swipeUp),
                swipeDown = p.action(K.gSwipeDown, d.gestures.swipeDown),
                twoFingerSwipeDown = p.twoFingerSwipeDown(d.gestures.twoFingerSwipeDown),
                doubleTap = p.action(K.gDoubleTap, d.gestures.doubleTap),
                longPress = p.action(K.gLongPress, d.gestures.longPress),
                pinchIn = p.action(K.gPinch, d.gestures.pinchIn),
                edgeSwipeRight = p.action(K.gEdgeRight, d.gestures.edgeSwipeRight),
                edgeSwipeLeft = p.edgeSwipeLeft(d.gestures.edgeSwipeLeft),
                haptics = p[K.haptics] ?: d.gestures.haptics,
            ),
            prayer = PrayerSettings(
                location = readLocation(p),
                method = p[K.method]?.let { name -> PrayerMethod.entries.firstOrNull { it.name == name } },
                madhab = p.enum(K.madhab, d.prayer.madhab),
                highLatitudeMode = p.enum(K.highLatitude, d.prayer.highLatitudeMode),
                offsets = PrayerOffsets(
                    fajr = p.offset(K.offFajr), sunrise = p.offset(K.offSunrise), dhuhr = p.offset(K.offDhuhr),
                    asr = p.offset(K.offAsr), maghrib = p.offset(K.offMaghrib), isha = p.offset(K.offIsha),
                ),
                customAngles = CustomAngles(
                    fajrAngle = p.angle(K.customFajr, d.prayer.customAngles.fajrAngle),
                    ishaAngle = p.angle(K.customIsha, d.prayer.customAngles.ishaAngle),
                    ishaIntervalMinutes = (p[K.customIshaInterval] ?: d.prayer.customAngles.ishaIntervalMinutes).coerceIn(0, MAX_ISHA_INTERVAL),
                ),
                hijriAdjustmentDays = (p[K.hijriAdjust] ?: 0).coerceIn(-2, 2),
                alerts = PrayerAlerts(
                    enabled = p[K.alertPrayers]?.mapNotNull { n -> Prayer.entries.firstOrNull { it.name == n } }?.toSet()
                        ?: d.prayer.alerts.enabled,
                    reminderMinutesBefore = (p[K.alertReminder] ?: 0).coerceIn(0, 60),
                    masterEnabled = p[K.alertsMaster] ?: d.prayer.alerts.masterEnabled,
                ),
            ),
            privacy = PrivacySettings(
                recordUsageForSuggestions = p[K.recordUsage] ?: d.privacy.recordUsageForSuggestions,
                keepSearchHistory = p[K.keepSearchHistory] ?: d.privacy.keepSearchHistory,
            ),
            performance = PerformanceSettings(
                refreshRateMode = p.enum(K.refreshRate, d.performance.refreshRateMode),
                reduceMotion = p[K.reduceMotion] ?: d.performance.reduceMotion,
            ),
            search = SearchSettings(
                settings = p[K.searchSettings] ?: d.search.settings,
                calculator = p[K.searchCalculator] ?: d.search.calculator,
                shortcuts = p[K.searchShortcuts] ?: d.search.shortcuts,
                contacts = p[K.searchContacts] ?: d.search.contacts,
                files = p[K.searchFiles] ?: d.search.files,
                fileFolders = p[K.searchFolders]?.sorted() ?: d.search.fileFolders,
                islamic = p[K.searchIslamic] ?: d.search.islamic,
                assistant = p[K.searchAssistant] ?: d.search.assistant,
            ),
            islamic = IslamicSettings(
                quranTextScale = (p[K.quranScale] ?: d.islamic.quranTextScale).coerceIn(IslamicSettings.textScales.first(), IslamicSettings.textScales.last()),
                tasbihPhrase = p[K.tasbihPhrase] ?: d.islamic.tasbihPhrase,
                tasbihHaptics = p[K.tasbihHaptics] ?: d.islamic.tasbihHaptics,
                nightDimScreen = p[K.nightDim] ?: d.islamic.nightDimScreen,
            ),
            ai = AiSettings(
                cloudEnabled = p[K.aiCloud] ?: d.ai.cloudEnabled,
                consentVersion = (p[K.aiConsent] ?: d.ai.consentVersion).coerceAtLeast(0),
                model = p.enum(K.aiModel, d.ai.model),
                depth = p.enum(K.aiDepth, d.ai.depth),
                voiceAutoSend = p[K.aiVoiceAutoSend] ?: d.ai.voiceAutoSend,
            ),
            alarms = readAlarms(p, d.alarms),
            controlCenter = ControlCenterSettings(
                // Absent: NOOR's choice. Present, even empty: the user's own.
                quickApps = p[K.ccQuickApps]?.split(LIST_SEPARATOR)
                    ?.mapNotNull(AppKey::unflatten)?.distinct()?.take(ControlCenterSettings.MAX_QUICK_APPS),
            ),
            driving = DrivingSettings(
                navigationApp = p[K.driveNavigation]?.let(AppKey::unflatten),
                mediaApp = p[K.driveMedia]?.let(AppKey::unflatten),
                carApp = p[K.driveCar]?.let(AppKey::unflatten),
                keepScreenOn = p[K.driveKeepOn] ?: d.driving.keepScreenOn,
            ),
            onboardingCompleted = p[K.onboarding] ?: false,
        )
    }

    private fun readAlarms(p: Preferences, d: AlarmSettings): AlarmSettings {
        val c = AlarmSettings
        return AlarmSettings(
            fajr = FajrAlarm(
                enabled = p[K.fajrOn] ?: d.fajr.enabled,
                offsetMinutes = p.choice(K.fajrOffset, c.fajrOffsetChoices, d.fajr.offsetMinutes),
                days = p.days(K.fajrDays) ?: d.fajr.days,
                sound = p.sound(K.fajrSound, d.fajr.sound),
                snoozeMinutes = p.choice(K.fajrSnooze, c.snoozeChoices, d.fajr.snoozeMinutes),
                maxSnoozes = p.choice(K.fajrMaxSnoozes, c.maxSnoozeChoices, d.fajr.maxSnoozes),
                challenge = p.enum(K.fajrChallenge, d.fajr.challenge),
                wakeCheckMinutes = p.choice(K.fajrWakeCheck, c.wakeCheckChoices, d.fajr.wakeCheckMinutes),
            ),
            jumuah = JumuahAlarm(
                enabled = p[K.jumuahOn] ?: d.jumuah.enabled,
                minutesBefore = p.choice(K.jumuahBefore, c.jumuahBeforeChoices, d.jumuah.minutesBefore),
                sound = p.sound(K.jumuahSound, d.jumuah.sound),
                snoozeMinutes = p.choice(K.jumuahSnooze, c.snoozeChoices, d.jumuah.snoozeMinutes),
                maxSnoozes = p.choice(K.jumuahMaxSnoozes, c.maxSnoozeChoices, d.jumuah.maxSnoozes),
                challenge = p.enum(K.jumuahChallenge, d.jumuah.challenge),
                kahfReminderAt = p[K.jumuahKahf]?.takeIf { it in 0 until AlarmSettings.MINUTES_PER_DAY },
            ),
            work = WorkAlarm(
                enabled = p[K.workOn] ?: d.work.enabled,
                timeOfDay = (p[K.workTime] ?: d.work.timeOfDay).takeIf { it in 0 until AlarmSettings.MINUTES_PER_DAY } ?: d.work.timeOfDay,
                days = p.days(K.workDays),
                sound = p.sound(K.workSound, d.work.sound),
                snoozeMinutes = p.choice(K.workSnooze, c.snoozeChoices, d.work.snoozeMinutes),
                maxSnoozes = p.choice(K.workMaxSnoozes, c.maxSnoozeChoices, d.work.maxSnoozes),
                challenge = p.enum(K.workChallenge, d.work.challenge),
            ),
            skippedDays = buildMap {
                p[K.skipFajr]?.let { put(AlarmKind.FAJR, it) }
                p[K.skipJumuah]?.let { put(AlarmKind.JUMUAH, it) }
                p[K.skipWork]?.let { put(AlarmKind.WORK, it) }
            },
            bedtimeHours = p.choice(K.bedtime, c.bedtimeChoices, d.bedtimeHours),
        )
    }

    /** A stored number that is not one of the [choices] offered (an old or damaged value) reads as [default]. */
    /** A prayer's offset, within what the settings screen offers. */
    private fun Preferences.offset(key: Preferences.Key<Int>): Int = (this[key] ?: 0).coerceIn(-MAX_OFFSET, MAX_OFFSET)

    private fun Preferences.angle(key: Preferences.Key<Double>, default: Double): Double =
        this[key]?.takeIf { it.isFinite() && it in 0.0..MAX_ANGLE } ?: default

    private fun Preferences.choice(key: Preferences.Key<Int>, choices: List<Int>, default: Int): Int =
        this[key]?.takeIf { it in choices } ?: default

    /** Null when nothing is stored; an empty set never comes back, as an alarm needs a day to ring. */
    private fun Preferences.days(key: Preferences.Key<Set<String>>): Set<DayOfWeek>? =
        this[key]?.mapNotNull { n -> DayOfWeek.entries.firstOrNull { it.name == n } }?.toSet()?.takeIf { it.isNotEmpty() }

    private fun Preferences.sound(keys: SoundKeys, default: AlarmSound): AlarmSound = AlarmSound(
        uri = this[keys.uri]?.takeIf { it.isNotBlank() },
        title = this[keys.title]?.takeIf { it.isNotBlank() && this[keys.uri] != null },
        vibrate = this[keys.vibrate] ?: default.vibrate,
        riseSeconds = choice(keys.rise, AlarmSettings.riseChoices, default.riseSeconds),
    )

    private fun MutablePreferences.writeSound(keys: SoundKeys, sound: AlarmSound) {
        val uri = sound.uri
        if (uri == null) {
            remove(keys.uri)
            remove(keys.title)
        } else {
            this[keys.uri] = uri
            val title = sound.title
            if (title == null) remove(keys.title) else this[keys.title] = title
        }
        this[keys.vibrate] = sound.vibrate
        this[keys.rise] = sound.riseSeconds
    }

    private fun MutablePreferences.writeDays(key: Preferences.Key<Set<String>>, days: Set<DayOfWeek>?) {
        if (days.isNullOrEmpty()) remove(key) else this[key] = days.map { it.name }.toSet()
    }

    private fun MutablePreferences.writeLong(key: Preferences.Key<Long>, value: Long?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun writeAlarms(p: MutablePreferences, a: AlarmSettings) {
        with(a.fajr) {
            p[K.fajrOn] = enabled
            p[K.fajrOffset] = offsetMinutes
            p.writeDays(K.fajrDays, days)
            p.writeSound(K.fajrSound, sound)
            p[K.fajrSnooze] = snoozeMinutes
            p[K.fajrMaxSnoozes] = maxSnoozes
            p[K.fajrChallenge] = challenge.name
            p[K.fajrWakeCheck] = wakeCheckMinutes
        }
        with(a.jumuah) {
            p[K.jumuahOn] = enabled
            p[K.jumuahBefore] = minutesBefore
            p.writeSound(K.jumuahSound, sound)
            p[K.jumuahSnooze] = snoozeMinutes
            p[K.jumuahMaxSnoozes] = maxSnoozes
            p[K.jumuahChallenge] = challenge.name
            val kahf = kahfReminderAt
            if (kahf == null) p.remove(K.jumuahKahf) else p[K.jumuahKahf] = kahf
        }
        with(a.work) {
            p[K.workOn] = enabled
            p[K.workTime] = timeOfDay
            p.writeDays(K.workDays, days)
            p.writeSound(K.workSound, sound)
            p[K.workSnooze] = snoozeMinutes
            p[K.workMaxSnoozes] = maxSnoozes
            p[K.workChallenge] = challenge.name
        }
        p.writeLong(K.skipFajr, a.skippedDays[AlarmKind.FAJR])
        p.writeLong(K.skipJumuah, a.skippedDays[AlarmKind.JUMUAH])
        p.writeLong(K.skipWork, a.skippedDays[AlarmKind.WORK])
        p[K.bedtime] = a.bedtimeHours
    }

    private fun readLocation(p: Preferences): PrayerLocation? {
        val lat = p[K.locLat] ?: return null
        val lon = p[K.locLon] ?: return null
        val zone = p[K.locZone] ?: return null
        return runCatching {
            PrayerLocation(
                name = p[K.locName].orEmpty(),
                latitude = lat,
                longitude = lon,
                zoneId = zone,
                source = p.enum(K.locSource, LocationSource.MANUAL),
            )
        }.getOrNull()
    }

    internal fun write(p: MutablePreferences, s: NoorSettings) {
        with(s.appearance) {
            p[K.themeMode] = themeMode.name
            p[K.wallpaperMode] = wallpaperMode.name
            p[K.animatedWallpaper] = animatedWallpaper
            p[K.iconShape] = iconShape.name
            p[K.iconScale] = iconScalePercent
            p[K.showLabels] = showLabels
            p[K.numerals] = numerals.name
            p[K.clock24] = when (use24HourClock) { null -> CLOCK_SYSTEM; true -> CLOCK_24; false -> CLOCK_12 }
            p[K.islamicAccent] = islamicAccent.name
            p[K.language] = language.name
        }
        // Keys of alpha01–06 that are no longer used. (`remove` returns the old value, null when
        // there is none, so it is never the last line of a block whose result could be unboxed.)
        // The two panel switches: the edge gestures now say what opens. "Dock filled": a cloud
        // backup brought it to a new phone without the layout, so that phone never got its dock;
        // the database keeps it now.
        p.remove(K.legacySmartToolsPanel)
        p.remove(K.legacyAiPanel)
        p.remove(K.legacyLayoutSeeded)
        with(s.home) {
            p[K.gridColumns] = gridColumns
            p[K.showSearchBar] = showSearchBar
            p[K.showPrayerCard] = showPrayerCard
            p[K.showIslamicShortcuts] = showIslamicShortcuts
            p[K.smartSuggestions] = smartSuggestions
        }
        with(s.gestures) {
            p[K.gSwipeUp] = swipeUp.id
            p[K.gSwipeDown] = swipeDown.id
            p[K.gTwoFinger] = twoFingerSwipeDown.id
            p[K.gDoubleTap] = doubleTap.id
            p[K.gLongPress] = longPress.id
            p[K.gPinch] = pinchIn.id
            p[K.gEdgeRight] = edgeSwipeRight.id
            p[K.gEdgeLeft] = edgeSwipeLeft.id
            p[K.gEdgeLeftSince8] = true
            p[K.gTwoFingerSince9] = true
            // alpha05–06 named the edges by page (first, last), which meant opposite fingers in
            // Arabic and English. They were never set by default; a value set there is not carried over.
            p.remove(K.legacyPastFirst)
            p.remove(K.legacyPastLast)
            p[K.haptics] = haptics
        }
        with(s.prayer) {
            val loc = location
            if (loc == null) {
                listOf(K.locName, K.locZone, K.locSource).forEach { p.remove(it) }
                p.remove(K.locLat); p.remove(K.locLon)
            } else {
                p[K.locName] = loc.name
                p[K.locLat] = loc.latitude
                p[K.locLon] = loc.longitude
                p[K.locZone] = loc.zoneId
                p[K.locSource] = loc.source.name
            }
            if (method == null) p.remove(K.method) else p[K.method] = method!!.name
            p[K.madhab] = madhab.name
            p[K.highLatitude] = highLatitudeMode.name
            p[K.offFajr] = offsets.fajr; p[K.offSunrise] = offsets.sunrise; p[K.offDhuhr] = offsets.dhuhr
            p[K.offAsr] = offsets.asr; p[K.offMaghrib] = offsets.maghrib; p[K.offIsha] = offsets.isha
            p[K.customFajr] = customAngles.fajrAngle
            p[K.customIsha] = customAngles.ishaAngle
            p[K.customIshaInterval] = customAngles.ishaIntervalMinutes
            p[K.hijriAdjust] = hijriAdjustmentDays
            p[K.alertPrayers] = alerts.enabled.map { it.name }.toSet()
            p[K.alertReminder] = alerts.reminderMinutesBefore
            p[K.alertsMaster] = alerts.masterEnabled
        }
        with(s.privacy) {
            p[K.recordUsage] = recordUsageForSuggestions
            p[K.keepSearchHistory] = keepSearchHistory
        }
        with(s.performance) {
            p[K.refreshRate] = refreshRateMode.name
            p[K.reduceMotion] = reduceMotion
        }
        with(s.search) {
            p[K.searchSettings] = settings
            p[K.searchCalculator] = calculator
            p[K.searchShortcuts] = shortcuts
            p[K.searchContacts] = contacts
            p[K.searchFiles] = files
            p[K.searchFolders] = fileFolders.toSet()
            p[K.searchIslamic] = islamic
            p[K.searchAssistant] = assistant
        }
        with(s.islamic) {
            p[K.quranScale] = quranTextScale
            p[K.tasbihPhrase] = tasbihPhrase
            p[K.tasbihHaptics] = tasbihHaptics
            p[K.nightDim] = nightDimScreen
        }
        with(s.ai) {
            p[K.aiCloud] = cloudEnabled
            p[K.aiConsent] = consentVersion
            p[K.aiModel] = model.name
            p[K.aiDepth] = depth.name
            p[K.aiVoiceAutoSend] = voiceAutoSend
        }
        writeAlarms(p, s.alarms)
        val quickApps = s.controlCenter.quickApps?.distinct()?.take(ControlCenterSettings.MAX_QUICK_APPS)
        if (quickApps == null) p.remove(K.ccQuickApps) else p[K.ccQuickApps] = quickApps.joinToString(LIST_SEPARATOR) { it.flatten() }
        with(s.driving) {
            p.putOrRemove(K.driveNavigation, navigationApp?.flatten())
            p.putOrRemove(K.driveMedia, mediaApp?.flatten())
            p.putOrRemove(K.driveCar, carApp?.flatten())
            p[K.driveKeepOn] = keepScreenOn
        }
        p[K.onboarding] = s.onboardingCompleted
    }

    private fun MutablePreferences.putOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    /**
     * An action this version doesn't offer falls back to the default: it was stored by an earlier
     * version (alpha04 saved its unbuilt Control Center default), and a gesture must never lead
     * to a feature that isn't there.
     */
    private fun Preferences.action(key: Preferences.Key<String>, default: GestureAction): GestureAction =
        GestureAction.fromId(this[key])?.takeIf(GestureAction::isOffered) ?: default

    /**
     * Until alpha08 two fingers down opened Android's Quick Settings by default, and every save
     * stored it. Settings saved before alpha09 that still say so get NOOR's Control Center, the
     * brief's choice and the default now; from alpha09 on, a stored Quick Settings is the user's.
     */
    private fun Preferences.twoFingerSwipeDown(default: GestureAction): GestureAction {
        val stored = action(K.gTwoFinger, default)
        return if (stored == GestureAction.OpenQuickSettings && this[K.gTwoFingerSince9] != true) default else stored
    }

    /**
     * Until alpha07 the left edge had nothing to open, so "none" was its default and every save
     * stored it. Settings saved before alpha08 that still say "none" get NOOR AI, its default now;
     * from alpha08 on, a stored "none" is the user's choice and stays.
     */
    private fun Preferences.edgeSwipeLeft(default: GestureAction): GestureAction {
        val stored = action(K.gEdgeLeft, default)
        return if (stored == GestureAction.None && this[K.gEdgeLeftSince8] != true) default else stored
    }

    private object K {
        /** Every key, with its type, in the order declared below. */
        val all = mutableListOf<TypedKey>()

        private fun <T> typed(key: Preferences.Key<T>, type: StoredType): Preferences.Key<T> = key.also { all += TypedKey(it, type) }
        fun str(name: String) = typed(stringPreferencesKey(name), StoredType.STRING)
        fun bool(name: String) = typed(booleanPreferencesKey(name), StoredType.BOOLEAN)
        fun int(name: String) = typed(intPreferencesKey(name), StoredType.INT)
        fun long(name: String) = typed(longPreferencesKey(name), StoredType.LONG)
        fun double(name: String) = typed(doublePreferencesKey(name), StoredType.DOUBLE)
        fun strings(name: String) = typed(stringSetPreferencesKey(name), StoredType.STRING_SET)
        fun sound(prefix: String) = SoundKeys(
            uri = str("$prefix.sound_uri"),
            title = str("$prefix.sound_title"),
            vibrate = bool("$prefix.vibrate"),
            rise = int("$prefix.rise_seconds"),
        )

        val themeMode = str("appearance.theme")
        val wallpaperMode = str("appearance.wallpaper")
        val animatedWallpaper = bool("appearance.wallpaper_animated")
        val iconShape = str("appearance.icon_shape")
        val iconScale = int("appearance.icon_scale")
        val showLabels = bool("appearance.labels")
        val numerals = str("appearance.numerals")
        val clock24 = str("appearance.clock_24h")
        val islamicAccent = str("appearance.islamic_accent")
        val language = str("appearance.language")

        val gridColumns = int("home.grid_columns")
        val showSearchBar = bool("home.search_bar")
        val showPrayerCard = bool("home.prayer_card")
        val showIslamicShortcuts = bool("home.islamic_shortcuts")
        val smartSuggestions = bool("home.smart_suggestions")
        val legacySmartToolsPanel = bool("home.smart_tools")
        val legacyAiPanel = bool("home.ai_panel")
        val legacyLayoutSeeded = bool("home.layout_seeded")

        val gSwipeUp = str("gesture.swipe_up")
        val gSwipeDown = str("gesture.swipe_down")
        val gTwoFinger = str("gesture.two_finger_down")
        val gDoubleTap = str("gesture.double_tap")
        val gLongPress = str("gesture.long_press")
        val gPinch = str("gesture.pinch")
        val gEdgeRight = str("gesture.edge_right")
        val gEdgeLeft = str("gesture.edge_left")
        val gEdgeLeftSince8 = bool("gesture.edge_left_saved_since_alpha08")
        val gTwoFingerSince9 = bool("gesture.two_finger_saved_since_alpha09")
        val legacyPastFirst = str("gesture.past_first_page")
        val legacyPastLast = str("gesture.past_last_page")
        val haptics = bool("gesture.haptics")

        val locName = str("prayer.location.name")
        val locLat = double("prayer.location.lat")
        val locLon = double("prayer.location.lon")
        val locZone = str("prayer.location.zone")
        val locSource = str("prayer.location.source")
        val method = str("prayer.method")
        val madhab = str("prayer.madhab")
        val highLatitude = str("prayer.high_latitude")
        val offFajr = int("prayer.offset.fajr")
        val offSunrise = int("prayer.offset.sunrise")
        val offDhuhr = int("prayer.offset.dhuhr")
        val offAsr = int("prayer.offset.asr")
        val offMaghrib = int("prayer.offset.maghrib")
        val offIsha = int("prayer.offset.isha")
        val customFajr = double("prayer.custom.fajr_angle")
        val customIsha = double("prayer.custom.isha_angle")
        val customIshaInterval = int("prayer.custom.isha_interval")
        val hijriAdjust = int("prayer.hijri_adjustment")
        val alertPrayers = strings("prayer.alerts.prayers")
        val alertReminder = int("prayer.alerts.reminder_minutes")
        val alertsMaster = bool("prayer.alerts.enabled")

        val recordUsage = bool("privacy.record_usage")
        val keepSearchHistory = bool("privacy.search_history")

        val refreshRate = str("performance.refresh_rate")
        val reduceMotion = bool("performance.reduce_motion")

        val searchSettings = bool("search.settings")
        val searchCalculator = bool("search.calculator")
        val searchShortcuts = bool("search.shortcuts")
        val searchContacts = bool("search.contacts")
        val searchFiles = bool("search.files")
        val searchFolders = strings("search.file_folders")
        val searchIslamic = bool("search.islamic")
        val searchAssistant = bool("search.assistant")

        val quranScale = int("islamic.quran_text_scale")
        val tasbihPhrase = str("islamic.tasbih_phrase")
        val tasbihHaptics = bool("islamic.tasbih_haptics")
        val nightDim = bool("islamic.night_dim")

        val aiCloud = bool("ai.cloud_enabled")
        val aiConsent = int("ai.consent_version")
        val aiModel = str("ai.model")
        val aiDepth = str("ai.depth")
        val aiVoiceAutoSend = bool("ai.voice_auto_send")

        val fajrOn = bool("alarm.fajr.enabled")
        val fajrOffset = int("alarm.fajr.offset_minutes")
        val fajrDays = strings("alarm.fajr.days")
        val fajrSound = sound("alarm.fajr")
        val fajrSnooze = int("alarm.fajr.snooze_minutes")
        val fajrMaxSnoozes = int("alarm.fajr.max_snoozes")
        val fajrChallenge = str("alarm.fajr.challenge")
        val fajrWakeCheck = int("alarm.fajr.wake_check_minutes")
        val jumuahOn = bool("alarm.jumuah.enabled")
        val jumuahBefore = int("alarm.jumuah.minutes_before")
        val jumuahSound = sound("alarm.jumuah")
        val jumuahSnooze = int("alarm.jumuah.snooze_minutes")
        val jumuahMaxSnoozes = int("alarm.jumuah.max_snoozes")
        val jumuahChallenge = str("alarm.jumuah.challenge")
        val jumuahKahf = int("alarm.jumuah.kahf_at")
        val workOn = bool("alarm.work.enabled")
        val workTime = int("alarm.work.time")
        val workDays = strings("alarm.work.days")
        val workSound = sound("alarm.work")
        val workSnooze = int("alarm.work.snooze_minutes")
        val workMaxSnoozes = int("alarm.work.max_snoozes")
        val workChallenge = str("alarm.work.challenge")
        val skipFajr = long("alarm.fajr.skipped_day")
        val skipJumuah = long("alarm.jumuah.skipped_day")
        val skipWork = long("alarm.work.skipped_day")
        val bedtime = int("alarm.bedtime_hours")

        val ccQuickApps = str("control_center.quick_apps")
        val driveNavigation = str("driving.navigation_app")
        val driveMedia = str("driving.media_app")
        val driveCar = str("driving.car_app")
        val driveKeepOn = bool("driving.keep_screen_on")

        val onboarding = bool("onboarding.completed")

        /**
         * What a backup file leaves out: the online assistant's switch and the consent given to it
         * (agreed to again on the phone that imports), the folders the files search reads (Android's
         * grant to read them stays on this phone), what describes this phone and not a choice (the
         * first run, an alarm skipped today, that a default changed after an update) and old keys.
         */
        private val notCarried: Set<Preferences.Key<*>> = setOf(
            aiCloud, aiConsent, searchFolders, skipFajr, skipJumuah, skipWork, onboarding,
            gEdgeLeftSince8, gTwoFingerSince9,
            legacySmartToolsPanel, legacyAiPanel, legacyLayoutSeeded, legacyPastFirst, legacyPastLast,
        )

        /** The keys a backup file carries. */
        val carried: List<TypedKey> by lazy { all.filter { it.key !in notCarried } }
    }

    private class TypedKey(val key: Preferences.Key<*>, val type: StoredType)

    /** The keys of one alarm's sound. */
    private class SoundKeys(
        val uri: Preferences.Key<String>,
        val title: Preferences.Key<String>,
        val vibrate: Preferences.Key<Boolean>,
        val rise: Preferences.Key<Int>,
    )

    private companion object {
        const val CLOCK_SYSTEM = "system"
        const val CLOCK_24 = "24"
        const val CLOCK_12 = "12"

        const val MAX_OFFSET = 30
        const val MAX_ANGLE = 30.0
        const val MAX_ISHA_INTERVAL = 180

        /** Between the apps of a stored list. An app key never holds a line break. */
        const val LIST_SEPARATOR = "\n"
    }
}
