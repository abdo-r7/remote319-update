package com.noor.launcher.feature.widgets

import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.system.AppActions
import android.provider.AlarmClock
import android.content.Intent
import android.app.Activity
import android.content.ComponentName
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.di.ApplicationScope
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.data.controls.MediaControls
import com.noor.launcher.core.data.controls.NowPlaying
import com.noor.launcher.core.data.system.DefaultAppsResolver
import com.noor.launcher.core.data.tasks.TasksRepository
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.islamic.TasbihRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.data.prayer.PrayerState
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.widgets.BatteryState
import com.noor.launcher.core.data.widgets.BatteryStatus
import com.noor.launcher.core.data.widgets.NextAlarmSource
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetPreview
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.islamic.HijriConverter
import com.noor.launcher.core.islamic.IslamicEvent
import com.noor.launcher.core.islamic.calendar.CalendarDay
import com.noor.launcher.core.islamic.calendar.HijriMonth
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.tasbih.TasbihCounter
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import com.noor.launcher.core.islamic.tasbih.TasbihTick
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppWidgetSpec
import com.noor.launcher.core.model.HijriDate
import com.noor.launcher.core.model.NoorTask
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the user stopped in the Quran, as the Quran widget shows it. */
@Immutable
data class QuranPlace(
    val ref: AyahRef,
    val surahArabic: String,
    val surahLatin: String,
    val juz: Int,
    val page: Int,
    /** The ayah as the reader shows it (the first ayah without the Bismillah before it). */
    val text: String,
)

@Immutable
sealed interface QuranProgress {
    data object Loading : QuranProgress
    /** The user has not opened the reader yet. */
    data object NotStarted : QuranProgress
    data class Reading(val place: QuranPlace) : QuranProgress
}

@Immutable
data class TasbihCard(val phrase: TasbihPhrase, val state: TasbihState)

/** The next occasion of the Hijri calendar, counted in days from today (0 = today). */
@Immutable
data class UpcomingEvent(val event: IslamicEvent, val date: HijriDate, val inDays: Int)

/** Today in both calendars, its week and its Hijri month, as the user's calendar has them. */
@Immutable
data class CalendarCard(
    val today: CalendarDay,
    val week: List<CalendarDay>,
    val month: HijriMonth,
    val next: UpcomingEvent?,
)

/** What an app widget in the stack is, read from Android (null fields when its app is gone). */
@Immutable
data class AppWidgetInfo(
    val label: String?,
    val appLabel: String?,
    val spec: AppWidgetSpec?,
    val reconfigurable: Boolean,
    /** Its app is locked in NOOR: the widget shows NOOR's lock instead of what the app draws. */
    val locked: Boolean = false,
)

@Immutable
data class SmartToolsUiState(
    val loaded: Boolean = false,
    val widgets: List<SmartWidget> = emptyList(),
    val appWidgets: Map<Long, AppWidgetInfo> = emptyMap(),
    val now: ZonedDateTime? = null,
    val hijri: HijriDate? = null,
    val prayer: PrayerState = PrayerState.NeedsLocation,
    val quran: QuranProgress = QuranProgress.Loading,
    val tasbih: TasbihCard? = null,
    val tasbihHaptics: Boolean = true,
    val battery: BatteryState? = null,
    val nextAlarm: ZonedDateTime? = null,
    val calendar: CalendarCard? = null,
    /** The user's tasks, open ones first (null until read, or while no tasks widget shows). */
    val tasks: List<NoorTask>? = null,
    /** What plays (null while no music widget shows). */
    val media: NowPlaying? = null,
)

/** An app that offers widgets, as the gallery lists it. */
@Immutable
data class GalleryApp(
    val packageName: String,
    val userSerial: Long,
    val label: String,
    /** Its launcher icon, when it has one NOOR shows. */
    val icon: AppKey?,
    val providers: List<WidgetProvider>,
)

/**
 * Smart Tools: the widgets in their order, and everything NOOR's own widgets show, read from the
 * phone. A source is only listened to while a widget that shows it is in the stack (or the
 * gallery, which previews every widget, is open): no battery or alarm broadcasts otherwise.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class SmartToolsViewModel @Inject constructor(
    private val tools: SmartToolsRepository,
    val host: WidgetHost,
    private val settingsRepository: SettingsRepository,
    prayerRepository: PrayerRepository,
    private val quran: QuranRepository,
    private val tasbih: TasbihRepository,
    private val hijri: HijriConverter,
    private val time: TimeSource,
    private val battery: BatteryStatus,
    private val alarms: NextAlarmSource,
    private val apps: AppsRepository,
    private val appActions: AppActions,
    private val lock: AppLock,
    private val tasksRepository: TasksRepository,
    private val media: MediaControls,
    private val defaults: DefaultAppsResolver,
    @param:ApplicationScope private val appScope: CoroutineScope,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    /**
     * A locked app's widget was tapped: its app opens through NOOR's lock, and the widget shows
     * again while the app stays unlocked.
     */
    fun openLocked(widget: SmartWidget.App): Boolean {
        val pkg = packageOf(widget)
        val catalog = apps.catalog.value.apps
        val app = catalog.firstOrNull { it.packageName == pkg && it.key.userSerial == widget.userSerial }
            ?: catalog.firstOrNull { it.packageName == pkg }
            ?: return false
        return appActions.launch(app.key)
    }

    /** The clock widget's tap: the phone's alarms, behind NOOR's lock if the clock app is locked. */
    fun openClock(): Boolean = appActions.open(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    private val galleryOpen = MutableStateFlow(false)
    private val firstDayOfWeek = MutableStateFlow(WeekFields.of(Locale.getDefault()).firstDayOfWeek)

    /** NOOR widgets whose data is listened to: those in the stack, or all of them for the gallery. */
    private val shown: Flow<Set<NoorWidgetKind>> = combine(tools.widgets, galleryOpen) { widgets, gallery ->
        if (gallery) NoorWidgetKind.entries.toSet() else widgets.mapNotNullTo(mutableSetOf()) { (it as? SmartWidget.Noor)?.kind }
    }.distinctUntilChanged()

    private fun <T> whileShown(kind: NoorWidgetKind, empty: T, source: () -> Flow<T>): Flow<T> =
        shown.map { kind in it }.distinctUntilChanged().flatMapLatest { on -> if (on) source() else flowOf(empty) }

    private val quranProgress: Flow<QuranProgress> = whileShown(NoorWidgetKind.QURAN, QuranProgress.Loading) {
        quran.progress.mapLatest { ref -> ref?.let { place(it) }?.let(QuranProgress::Reading) ?: QuranProgress.NotStarted }
            .onStart { emit(QuranProgress.Loading) }
    }

    /** Taps not yet echoed by the database, so fast tapping never shows a step back. */
    private val tasbihTaps = MutableStateFlow<TasbihCard?>(null)
    private val tasbihWrites = Mutex()

    private val tasbihCard: Flow<TasbihCard?> = whileShown(NoorWidgetKind.TASBIH, null) {
        settingsRepository.settings.map { TasbihPhrase.fromId(it.islamic.tasbihPhrase) }.distinctUntilChanged()
            .flatMapLatest { phrase -> tasbih.observe(phrase).map { TasbihCard(phrase, it) } }
            // Once the database holds the last tap, it is the truth again (also for counts made in
            // the Islamic Center meanwhile).
            .onEach { stored -> tasbihTaps.compareAndSet(stored, null) }
            .combine(tasbihTaps) { stored, taps -> taps?.takeIf { it.phrase == stored.phrase } ?: stored }
    }

    private val batteryState: Flow<BatteryState?> = whileShown(NoorWidgetKind.BATTERY, null) { battery.state }

    private val nextAlarm: Flow<ZonedDateTime?> = whileShown(NoorWidgetKind.CLOCK, null) {
        alarms.nextAlarm.map { instant -> instant?.atZone(time.now().zone) }
    }

    private val tasks: Flow<List<NoorTask>?> = whileShown(NoorWidgetKind.TASKS, null) { tasksRepository.tasks }

    /** Android's media sessions are listened to only while a music widget shows. */
    private val nowPlaying: Flow<NowPlaying?> = whileShown(NoorWidgetKind.MUSIC, null) { media.nowPlaying }

    /** The sources that come and go with their widgets, read together. */
    private data class Live(val battery: BatteryState?, val alarm: ZonedDateTime?, val tasks: List<NoorTask>?, val media: NowPlaying?)

    private val live: Flow<Live> = combine(batteryState, nextAlarm, tasks, nowPlaying) { b, a, t, m -> Live(b, a, t, m) }

    private val calendar: Flow<CalendarCard?> = whileShown(NoorWidgetKind.CALENDAR, null) {
        combine(
            time.minuteTicks.map { it.toLocalDate() }.distinctUntilChanged(),
            settingsRepository.settings.map { it.prayer.hijriAdjustmentDays }.distinctUntilChanged(),
            firstDayOfWeek,
        ) { today, adjustment, firstDay -> calendarCard(today, adjustment, firstDay) }.flowOn(io)
    }

    /** Labels and sizes of the app widgets in the stack, read again when apps change. */
    private val appWidgets: Flow<Map<Long, AppWidgetInfo>> = combine(
        tools.widgets.map { list -> list.filterIsInstance<SmartWidget.App>() }.distinctUntilChanged(),
        host.providersChanged.onStart { emit(Unit) },
    ) { list, _ -> list }
        .mapLatest { list -> list.associate { it.id to infoOf(it) } }
        .flowOn(io)

    /**
     * The app widgets whose app is locked right now. Unread counts as locked, so a locked app's
     * content never shows for a frame.
     */
    private val lockedWidgets: Flow<Set<Long>> = tools.widgets
        .map { list -> list.filterIsInstance<SmartWidget.App>() }
        .distinctUntilChanged()
        .flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptySet())
            } else {
                combine(list.map { w -> lock.locked(LockTarget.App(packageOf(w))).map { locked -> w.id.takeIf { locked != false } } }) { ids ->
                    ids.filterNotNull().toSet()
                }
            }
        }

    private data class Base(
        val widgets: List<SmartWidget>,
        val appWidgets: Map<Long, AppWidgetInfo>,
        val now: ZonedDateTime,
        val prayer: PrayerState,
        val hijriAdjustment: Int,
        val tasbihHaptics: Boolean,
    )

    private val base: Flow<Base> = combine(
        tools.widgets,
        combine(appWidgets, lockedWidgets) { info, locked ->
            info.mapValues { (id, i) -> if (id in locked) i.copy(locked = true) else i }
        }.onStart { emit(emptyMap()) },
        time.minuteTicks,
        prayerRepository.state,
        settingsRepository.settings,
    ) { widgets, info, now, prayer, settings ->
        Base(widgets, info, now, prayer, settings.prayer.hijriAdjustmentDays, settings.islamic.tasbihHaptics)
    }

    val uiState: StateFlow<SmartToolsUiState> = combine(
        base,
        quranProgress,
        tasbihCard,
        live,
        calendar,
    ) { b, quranState, tasbihState, liveNow, calendarCard ->
        SmartToolsUiState(
            loaded = true,
            widgets = b.widgets,
            appWidgets = b.appWidgets,
            now = b.now,
            hijri = hijri.toHijri(b.now.toLocalDate(), b.hijriAdjustment),
            prayer = b.prayer,
            quran = quranState,
            tasbih = tasbihState,
            tasbihHaptics = b.tasbihHaptics,
            battery = liveNow.battery,
            nextAlarm = liveNow.alarm,
            calendar = calendarCard,
            tasks = liveNow.tasks,
            media = liveNow.media,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmartToolsUiState())

    init {
        viewModelScope.launch {
            tools.seedIfNeeded()
            tools.reconcile()
        }
        // An app was installed, updated or removed while Smart Tools was on screen.
        viewModelScope.launch { host.providersChanged.collect { tools.reconcile() } }
    }

    /** Smart Tools came on screen: catches up with apps removed while it was closed. */
    fun onShown() {
        viewModelScope.launch { tools.reconcile() }
    }

    fun setFirstDayOfWeek(day: DayOfWeek) {
        firstDayOfWeek.value = day
    }

    fun setGalleryOpen(open: Boolean) {
        galleryOpen.value = open
    }

    fun addNoor(kind: NoorWidgetKind, size: WidgetSize) {
        viewModelScope.launch { tools.addNoor(kind, size) }
    }

    fun remove(id: Long) {
        viewModelScope.launch { tools.remove(id) }
    }

    fun resize(id: Long, size: WidgetSize) {
        viewModelScope.launch { tools.resize(id, size) }
    }

    fun reorder(ids: List<Long>) {
        viewModelScope.launch { tools.reorder(ids) }
    }

    /** One count on the tasbih widget. Returns what the tap did, or null before the count has loaded. */
    fun tapTasbih(): TasbihTick? {
        val shownCard = uiState.value.tasbih ?: return null
        val current = tasbihTaps.value?.takeIf { it.phrase == shownCard.phrase } ?: shownCard
        val (next, tick) = TasbihCounter.tap(current.state)
        val card = current.copy(state = next)
        tasbihTaps.value = card
        // Started at once, so the writes queue on the mutex in the order of the taps.
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            tasbihWrites.withLock { tasbih.save(card.phrase, card.state) }
        }
        return tick
    }

    /**
     * A task's circle on the tasks widget: ticks it off. The widget fills the circle at once and
     * the task leaves the list a moment later, as on iOS; the write survives Smart Tools closing
     * meanwhile. The task stays under "Completed" on the tasks page.
     */
    fun completeTask(id: Long) {
        appScope.launch {
            delay(TICK_MILLIS)
            tasksRepository.setDone(id, true)
        }
    }

    fun sendMedia(command: MediaCommand): Boolean = media.send(command)

    /**
     * The music widget's tap: the app that plays, or else the phone's music app. Through NOOR's
     * lock, as from the home.
     */
    fun openPlayer() {
        viewModelScope.launch {
            val player = media.playerIntent()
            if (player != null && appActions.open(player)) return@launch
            val pkg = withContext(io) { defaults.musicPackage() } ?: return@launch
            val app = apps.catalog.value.apps.firstOrNull { it.packageName == pkg && !it.isWorkProfile } ?: return@launch
            appActions.launch(app.key)
        }
    }

    /** Every app's widgets, grouped by app and sorted by its name. */
    suspend fun galleryApps(locale: Locale): List<GalleryApp> = withContext(io) {
        val catalog = apps.catalog.value
        val collator = Collator.getInstance(locale)
        host.providers()
            .groupBy { it.packageName to it.userSerial }
            .map { (owner, providers) ->
                GalleryApp(
                    packageName = owner.first,
                    userSerial = owner.second,
                    label = providers.first().appLabel,
                    icon = catalog.firstOfPackage(owner.first, owner.second)?.key,
                    providers = providers.sortedWith(compareBy(collator) { it.label }),
                )
            }
            .sortedWith(compareBy(collator) { it.label })
    }

    /** The gallery's preview of [provider], its pictures decoded off the main thread at most [maxPx] across. */
    suspend fun galleryPreview(provider: WidgetProvider, density: Int, maxPx: Int): GalleryPreview = withContext(io) {
        when (val preview = runCatching { host.preview(provider, density) }.getOrNull()) {
            is WidgetPreview.Layout -> GalleryPreview.Live(preview)
            is WidgetPreview.Image -> GalleryPreview.Picture(preview.drawable.toPreviewBitmap(maxPx), icon = false)
            is WidgetPreview.Icon -> GalleryPreview.Picture(preview.drawable.toPreviewBitmap(maxPx), icon = true)
            null -> GalleryPreview.Nothing
        }
    }

    /** Opens the widget's own settings screen again (apps that allow it); the widget updates itself. */
    fun reconfigure(activity: Activity, appWidgetId: Int): Boolean = host.startConfiguration(activity, appWidgetId, REQUEST_RECONFIGURE)

    private fun infoOf(widget: SmartWidget.App): AppWidgetInfo {
        val provider = ComponentName.unflattenFromString(widget.provider)?.let { host.provider(it, widget.userSerial) }
        return AppWidgetInfo(
            label = provider?.label,
            appLabel = provider?.appLabel,
            spec = provider?.spec,
            reconfigurable = provider != null && host.canReconfigure(widget.appWidgetId),
        )
    }

    private suspend fun place(ref: AyahRef): QuranPlace? {
        val meta = quran.metadata()
        if (!meta.isValid(ref)) return null
        val surah = meta.surah(ref.surah)
        val ayah = quran.surah(ref.surah).firstOrNull { it.ref == ref } ?: return null
        return QuranPlace(ref, surah.arabicName, surah.transliteratedName, meta.juzOf(ref), meta.pageOf(ref), ayah.text)
    }

    private fun calendarCard(today: LocalDate, adjustment: Int, firstDay: DayOfWeek): CalendarCard {
        fun day(date: LocalDate): CalendarDay {
            val h = hijri.toHijri(date, adjustment)
            return CalendarDay(date, h, date == today, IslamicEvent.on(h))
        }
        val start = today.with(TemporalAdjusters.previousOrSame(firstDay))
        val todayHijri = hijri.toHijri(today, adjustment)
        val month = HijriMonth.build(todayHijri.year, todayHijri.month, hijri, adjustment, firstDay, today)
        val next = (0..EVENT_HORIZON_DAYS).asSequence()
            .map { offset -> offset to today.plusDays(offset.toLong()) }
            .firstNotNullOfOrNull { (offset, date) ->
                val h = hijri.toHijri(date, adjustment)
                IslamicEvent.on(h).firstOrNull()?.let { event ->
                    // A days-long occasion counts from its first day only.
                    if (offset > 0 && h.day != event.days.first) null else UpcomingEvent(event, h, offset)
                }
            }
        return CalendarCard(day(today), (0L until 7L).map { day(start.plusDays(it)) }, month, next)
    }

    companion object {
        const val REQUEST_RECONFIGURE = 0x4E01

        /** How far ahead the calendar widget looks for the next occasion (a little over a Hijri quarter). */
        const val EVENT_HORIZON_DAYS = 120

        /** How long a ticked task stays on the widget, its circle filled, before it goes. */
        const val TICK_MILLIS = 450L
    }
}

/** The package that draws [widget]: the first part of its provider's component name. */
internal fun packageOf(widget: SmartWidget.App): String = widget.provider.substringBefore('/')
