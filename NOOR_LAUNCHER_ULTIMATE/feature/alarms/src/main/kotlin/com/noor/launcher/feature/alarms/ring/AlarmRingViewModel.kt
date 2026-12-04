package com.noor.launcher.feature.alarms.ring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.data.alarm.AlarmRinging
import com.noor.launcher.core.data.islamic.AdhkarRepository
import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.islamic.adhkar.Dhikr
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.model.AlarmKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * The words around an alarm, from NOOR's bundled texts (readable before the first unlock): the
 * Jumu'ah verse, and the dhikr of the moment after the alarm is stopped.
 */
data class RingContent(
    val kind: AlarmKind? = null,
    /** Al-Jumu'ah 62:9, for the Jumu'ah alarm. */
    val verse: Ayah? = null,
    /** The first dhikr of the chapter for the moment: waking, going to the mosque, leaving home. */
    val dhikr: Dhikr? = null,
    val chapter: Int? = null,
)

/** The Hisn al-Muslim chapter said at each alarm's moment, by its number in the book. */
fun AlarmKind.adhkarChapter(): Int = when (this) {
    AlarmKind.FAJR -> 1 // On waking up.
    AlarmKind.JUMUAH -> 12 // On going to the mosque.
    AlarmKind.WORK -> 10 // On leaving the home.
}

/** Surah al-Jumu'ah and its ninth verse: the call to the Friday prayer. */
const val JUMUAH_SURAH = 62
const val JUMUAH_AYAH = 9

/** Surah al-Kahf, read on Friday. */
const val KAHF_SURAH = 18

@HiltViewModel
class AlarmRingViewModel @Inject constructor(
    private val ringing: AlarmRinging,
    private val quran: QuranRepository,
    private val adhkar: AdhkarRepository,
    time: TimeSource,
) : ViewModel() {

    val state: StateFlow<AlarmRinging.State> = ringing.state

    val now: StateFlow<ZonedDateTime> = time.minuteTicks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), time.now())

    private val _content = MutableStateFlow(RingContent())
    val content: StateFlow<RingContent> = _content.asStateFlow()

    /** Reads the texts for [kind], once. */
    fun load(kind: AlarmKind) {
        if (_content.value.kind == kind) return
        _content.value = RingContent(kind)
        viewModelScope.launch {
            val verse = if (kind == AlarmKind.JUMUAH) {
                runCatching { quran.surah(JUMUAH_SURAH).firstOrNull { it.ref.ayah == JUMUAH_AYAH } }.getOrNull()
            } else {
                null
            }
            val chapter = runCatching { adhkar.chapter(kind.adhkarChapter()) }.getOrNull()
            _content.value = RingContent(kind, verse, chapter?.adhkar?.firstOrNull(), chapter?.id)
        }
    }

    /** False when nothing is ringing any more (the alarm ended on its own meanwhile). */
    fun snooze(): Boolean = ringing.snooze()

    fun dismiss(): Boolean = ringing.dismiss()

    /** Forgets the ring that ended, once its screen is closed. */
    fun clear() = ringing.clear()

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
