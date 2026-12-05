package com.noor.launcher.feature.islamic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.islamic.AdhkarRepository
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.islamic.TasbihRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.adhkar.AdhkarChapter
import com.noor.launcher.core.islamic.adhkar.AdhkarParser
import com.noor.launcher.core.islamic.adhkar.Dhikr
import com.noor.launcher.core.islamic.calendar.HijriMonth
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.QuranMetadata
import com.noor.launcher.core.islamic.quran.Surah
import com.noor.launcher.core.islamic.tasbih.TasbihCounter
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.islamic.tasbih.TasbihTick
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.Prayer
import com.noor.launcher.core.model.PrayerDay
import com.noor.launcher.core.model.PrayerSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

/** Where the reader stopped, with its surah for the names. */
data class ReadingPosition(val ref: AyahRef, val surah: Surah)

/**
 * The hub, prayer times, the Hijri calendar, the Qibla and the night screen: everything that
 * follows the clock and the prayer settings.
 */
@HiltViewModel
class IslamicViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val prayerRepository: PrayerRepository,
    quran: QuranRepository,
    private val hijri: HijriConverter,
    private val time: TimeSource,
) : ViewModel() {

    val settings: StateFlow<NoorSettings?> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val prayer: StateFlow<PrayerState?> =
        prayerRepository.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The current minute, for the night clock: it needs no location. */
    val clock: StateFlow<ZonedDateTime> =
        time.minuteTicks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), time.now())

    val reading: StateFlow<ReadingPosition?> = quran.progress
        .map { ref -> ref?.let { ReadingPosition(it, quran.metadata().surah(it.surah)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun update(transform: (NoorSettings) -> NoorSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    /** Turns the alert for one prayer on or off (the master switch is in the prayer settings). */
    fun setPrayerAlert(prayer: Prayer, on: Boolean) = update { s ->
        val enabled = s.prayer.alerts.enabled.let { if (on) it + prayer else it - prayer }
        s.copy(prayer = s.prayer.copy(alerts = s.prayer.alerts.copy(enabled = enabled)))
    }

    /** The prayer times of any day, for the location's own calendar day. */
    fun day(date: LocalDate, settings: PrayerSettings): PrayerDay? = prayerRepository.dayFor(date, settings)

    /** Today where the prayer location is, or where the phone is without one. */
    fun today(settings: PrayerSettings): LocalDate {
        val zone = settings.location?.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        return time.now().withZoneSameInstant(zone).toLocalDate()
    }

    fun hijriToday(settings: PrayerSettings): HijriDate = hijri.toHijri(today(settings), settings.hijriAdjustmentDays)

    fun hijriOf(date: LocalDate, settings: PrayerSettings): HijriDate = hijri.toHijri(date, settings.hijriAdjustmentDays)

    fun month(year: Int, month: Int, settings: PrayerSettings, firstDayOfWeek: DayOfWeek): HijriMonth =
        HijriMonth.build(year, month, hijri, settings.hijriAdjustmentDays, firstDayOfWeek, today(settings))

    companion object {
        /** The calendar moves within these Hijri years: well inside what Umm al-Qura tables cover. */
        val calendarYears = 1400..1500
    }
}

data class JuzStart(val number: Int, val ref: AyahRef, val surah: Surah)

data class QuranIndexState(
    val loaded: Boolean = false,
    val surahs: List<Surah> = emptyList(),
    val juz: List<JuzStart> = emptyList(),
    val bookmarks: List<ReadingPosition> = emptyList(),
    val reading: ReadingPosition? = null,
)

data class QuranHit(val ref: AyahRef, val surah: Surah, val text: String)

sealed interface QuranSearchState {
    data object Idle : QuranSearchState
    data object TooShort : QuranSearchState
    data class Results(val hits: List<QuranHit>, val capped: Boolean) : QuranSearchState
}

data class ReaderState(
    val surah: Surah,
    val ayahs: List<Ayah>,
    /** Shown above the first ayah; null for Al-Fatiha (where it is ayah 1) and At-Tawbah. */
    val bismillah: String?,
    /** Ayahs after the first that open a juz: ayah → juz number. */
    val juzMarks: Map<Int, Int>,
    val juz: Int,
    val page: Int,
    val previous: Surah?,
    val next: Surah?,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class QuranViewModel @Inject constructor(
    private val quran: QuranRepository,
) : ViewModel() {

    private val metadata: Flow<QuranMetadata> = flow { emit(quran.metadata()) }

    val index: StateFlow<QuranIndexState> = combine(metadata, quran.bookmarks, quran.progress) { meta, marks, progress ->
        QuranIndexState(
            loaded = true,
            surahs = meta.surahs,
            juz = meta.juzStarts.mapIndexed { i, ref -> JuzStart(i + 1, ref, meta.surah(ref.surah)) },
            bookmarks = marks.filter(meta::isValid).map { ReadingPosition(it, meta.surah(it.surah)) },
            reading = progress?.takeIf(meta::isValid)?.let { ReadingPosition(it, meta.surah(it.surah)) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), QuranIndexState())

    val bookmarks: StateFlow<Set<AyahRef>> = quran.bookmarks.map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    private val query = MutableStateFlow("")
    val queryText: StateFlow<String> = query.asStateFlow()

    val search: StateFlow<QuranSearchState> = query
        .debounce(SEARCH_DEBOUNCE_MS)
        .map { it.trim() }
        .distinctUntilChanged()
        .mapLatest { text ->
            when {
                text.isEmpty() -> QuranSearchState.Idle
                text.count(Char::isLetter) < MIN_LETTERS -> QuranSearchState.TooShort
                else -> {
                    val meta = quran.metadata()
                    val hits = quran.search(text, SEARCH_LIMIT).map { QuranHit(it.ref, meta.surah(it.ref.surah), it.text) }
                    QuranSearchState.Results(hits, capped = hits.size >= SEARCH_LIMIT)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), QuranSearchState.Idle)

    fun onQuery(text: String) {
        query.value = text
    }

    private val readerSurah = MutableStateFlow<Int?>(null)

    val reader: StateFlow<ReaderState?> = readerSurah.filterNotNull().distinctUntilChanged().mapLatest { number ->
        val meta = quran.metadata()
        val surah = meta.surah(number)
        val first = AyahRef(number, 1)
        val juzMarks = meta.juzStarts.withIndex()
            .filter { (_, ref) -> ref.surah == number && ref.ayah > 1 }
            .associate { (i, ref) -> ref.ayah to i + 1 }
        ReaderState(
            surah = surah,
            ayahs = quran.surah(number),
            bismillah = if (surah.opensWithBismillahHeading) quran.bismillah() else null,
            juzMarks = juzMarks,
            juz = meta.juzOf(first),
            page = meta.pageOf(first),
            previous = if (number > 1) meta.surah(number - 1) else null,
            next = if (number < QuranMetadata.SURAH_COUNT) meta.surah(number + 1) else null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun open(surah: Int) {
        if (surah in 1..QuranMetadata.SURAH_COUNT) readerSurah.value = surah
    }

    fun saveProgress(ref: AyahRef) {
        viewModelScope.launch { quran.saveProgress(ref) }
    }

    fun setBookmarked(ref: AyahRef, bookmarked: Boolean) {
        viewModelScope.launch { quran.setBookmarked(ref, bookmarked) }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
        const val SEARCH_LIMIT = 100
        const val MIN_LETTERS = 3
    }
}

data class AdhkarIndexState(
    val loaded: Boolean = false,
    val daily: List<AdhkarChapter> = emptyList(),
    val all: List<AdhkarChapter> = emptyList(),
)

/** The chapter numbered [id], once read: [chapter] is null when the book has none by that number. */
data class OpenedChapter(val id: Int, val chapter: AdhkarChapter?)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdhkarViewModel @Inject constructor(
    private val adhkar: AdhkarRepository,
) : ViewModel() {

    val index: StateFlow<AdhkarIndexState> = flow {
        val all = adhkar.chapters()
        val byId = all.associateBy { it.id }
        emit(AdhkarIndexState(loaded = true, daily = AdhkarParser.dailyChapterIds.mapNotNull(byId::get), all = all))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AdhkarIndexState())

    private val query = MutableStateFlow("")
    val queryText: StateFlow<String> = query.asStateFlow()

    /** Chapters matching the search, or null while nothing is typed. */
    val results: StateFlow<List<AdhkarChapter>?> = query
        .debounce(SEARCH_DEBOUNCE_MS)
        .map { it.trim() }
        .distinctUntilChanged()
        .mapLatest { text -> if (text.isEmpty()) null else adhkar.searchChapters(text) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun onQuery(text: String) {
        query.value = text
    }

    private val chapterId = MutableStateFlow<Int?>(null)

    /** The chapter [open] asked for; null until it is read. */
    val chapter: StateFlow<OpenedChapter?> = chapterId.filterNotNull().distinctUntilChanged()
        .mapLatest { id -> OpenedChapter(id, adhkar.chapter(id)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun open(id: Int) {
        chapterId.value = id
    }

    /** How many times each dhikr (by its number in the book) was counted while NOOR was open. */
    private val counted = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val counts: StateFlow<Map<Int, Int>> = counted.asStateFlow()

    /** Counts one more; true when that completes the dhikr. Nothing happens once it is complete. */
    fun count(dhikr: Dhikr): Boolean {
        val target = dhikr.repeat.coerceAtLeast(1)
        val done = counted.value[dhikr.number] ?: 0
        if (done >= target) return false
        counted.value = counted.value + (dhikr.number to done + 1)
        return done + 1 == target
    }

    fun reset(chapter: AdhkarChapter) {
        val numbers = chapter.adhkar.map { it.number }.toSet()
        counted.value = counted.value.filterKeys { it !in numbers }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 200L
    }
}

data class TasbihUiState(
    val phrase: TasbihPhrase = TasbihPhrase.SUBHAN_ALLAH,
    val state: TasbihState = TasbihState(),
    val haptics: Boolean = true,
    val loaded: Boolean = false,
)

/**
 * The count lives here while the page is open, so taps faster than the database never get lost;
 * every change is written in order, on the application's scope, so leaving the page loses nothing.
 */
@HiltViewModel
class TasbihViewModel @Inject constructor(
    private val repository: TasbihRepository,
    private val settingsRepository: SettingsRepository,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val current = MutableStateFlow(TasbihUiState())
    val uiState: StateFlow<TasbihUiState> = current.asStateFlow()
    private val writes = Mutex()

    init {
        viewModelScope.launch {
            settingsRepository.settings.map { it.islamic }.distinctUntilChanged().collect { islamic ->
                val phrase = TasbihPhrase.fromId(islamic.tasbihPhrase)
                val now = current.value
                current.value = if (phrase == now.phrase && now.loaded) {
                    now.copy(haptics = islamic.tasbihHaptics)
                } else {
                    TasbihUiState(phrase, repository.observe(phrase).first(), islamic.tasbihHaptics, loaded = true)
                }
            }
        }
    }

    /** One count. Returns what the tap did, or null before the count has loaded. */
    fun tap(): TasbihTick? {
        val now = current.value
        if (!now.loaded) return null
        val (next, tick) = TasbihCounter.tap(now.state)
        set(now.copy(state = next))
        return tick
    }

    fun reset() = current.value.let { if (it.loaded) set(it.copy(state = TasbihCounter.reset(it.state))) }

    fun setTarget(target: Int) = current.value.let { if (it.loaded) set(it.copy(state = TasbihCounter.withTarget(it.state, target))) }

    fun choose(phrase: TasbihPhrase) {
        viewModelScope.launch { settingsRepository.update { it.copy(islamic = it.islamic.copy(tasbihPhrase = phrase.id)) } }
    }

    fun setHaptics(on: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(islamic = it.islamic.copy(tasbihHaptics = on)) } }
    }

    private fun set(next: TasbihUiState) {
        current.value = next
        // Started at once, so the writes queue on the mutex in the order of the taps.
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writes.withLock { repository.save(next.phrase, next.state) }
        }
    }
}
