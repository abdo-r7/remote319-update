package com.noor.launcher.feature.islamic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorMotion
import com.noor.launcher.core.islamic.quran.AyahRef

/** A screen of the Islamic Center. */
sealed interface IslamicScreen {
    data object Hub : IslamicScreen
    data object Prayers : IslamicScreen
    data object Quran : IslamicScreen
    data class Reader(val surah: Int, val ayah: Int) : IslamicScreen
    data object Adhkar : IslamicScreen
    data class AdhkarChapter(val id: Int) : IslamicScreen
    data object Tasbih : IslamicScreen
    data object Calendar : IslamicScreen
    data object Qibla : IslamicScreen
    data object Night : IslamicScreen
}

/**
 * Stable ids of the Islamic Center's screens: used by home gestures, shortcuts and search, and
 * saved across process death. `quran/2:255` opens the reader at an ayah, `adhkar/27` a chapter.
 */
object IslamicDestinations {
    const val HUB = "hub"
    const val PRAYERS = "prayers"
    const val QURAN = "quran"
    const val ADHKAR = "adhkar"
    const val TASBIH = "tasbih"
    const val CALENDAR = "calendar"
    const val QIBLA = "qibla"
    const val NIGHT = "night"

    fun reader(ref: AyahRef): String = "$QURAN/${ref.surah}:${ref.ayah}"
    fun adhkarChapter(id: Int): String = "$ADHKAR/$id"

    /** The screen an id names; anything unknown or malformed opens the hub. */
    fun parse(id: String?): IslamicScreen {
        val value = id?.trim().orEmpty()
        return when {
            value.startsWith("$QURAN/") -> {
                val parts = value.removePrefix("$QURAN/").split(':')
                val surah = parts.getOrNull(0)?.toIntOrNull()
                val ayah = parts.getOrNull(1)?.toIntOrNull() ?: 1
                if (surah != null && surah in 1..114 && ayah >= 1) IslamicScreen.Reader(surah, ayah) else IslamicScreen.Quran
            }
            value.startsWith("$ADHKAR/") -> value.removePrefix("$ADHKAR/").toIntOrNull()
                ?.let(IslamicScreen::AdhkarChapter) ?: IslamicScreen.Adhkar
            else -> when (value) {
                PRAYERS -> IslamicScreen.Prayers
                QURAN -> IslamicScreen.Quran
                ADHKAR -> IslamicScreen.Adhkar
                TASBIH -> IslamicScreen.Tasbih
                CALENDAR -> IslamicScreen.Calendar
                QIBLA -> IslamicScreen.Qibla
                NIGHT -> IslamicScreen.Night
                else -> IslamicScreen.Hub
            }
        }
    }

    fun idOf(screen: IslamicScreen): String = when (screen) {
        IslamicScreen.Hub -> HUB
        IslamicScreen.Prayers -> PRAYERS
        IslamicScreen.Quran -> QURAN
        is IslamicScreen.Reader -> reader(AyahRef(screen.surah, screen.ayah))
        IslamicScreen.Adhkar -> ADHKAR
        is IslamicScreen.AdhkarChapter -> adhkarChapter(screen.id)
        IslamicScreen.Tasbih -> TASBIH
        IslamicScreen.Calendar -> CALENDAR
        IslamicScreen.Qibla -> QIBLA
        IslamicScreen.Night -> NIGHT
    }
}

/** Ids of NOOR settings pages the Islamic Center links to (see SettingsDestinations). */
object IslamicSettingsLinks {
    const val PRAYER = "prayer"
    const val LOCATION = "prayer_location"
    const val ALERTS = "prayer_alerts"
}

/** The pages the user walked through; Back returns one page, from the first page it leaves. */
private class Navigator(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    val top: String get() = get().last()
    fun push(screen: IslamicScreen) = set(get() + IslamicDestinations.idOf(screen))
    fun replace(screen: IslamicScreen) = set(get().dropLast(1) + IslamicDestinations.idOf(screen))
    fun pop(): Boolean = if (get().size > 1) { set(get().dropLast(1)); true } else false
}

/**
 * The Islamic Center. [start] is the first page: the hub from the launcher icon, or a page opened
 * straight from a gesture, a shortcut or search (then Back leaves the Islamic Center from it).
 */
@Composable
fun IslamicRoute(
    start: String?,
    onFinish: () -> Unit,
    onOpenSettings: (destination: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var stack by rememberSaveable { mutableStateOf(listOf(IslamicDestinations.idOf(IslamicDestinations.parse(start)))) }
    // Whether the last move went forward, for the direction pages slide in.
    var forward by rememberSaveable { mutableStateOf(true) }
    val navigator = remember { Navigator({ stack }, { next -> forward = next.size >= stack.size; stack = next }) }
    val back: () -> Unit = { if (!navigator.pop()) onFinish() }
    BackHandler(onBack = back)

    val holder = rememberSaveableStateHolder()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = Noor.motion
    // Each entry is keyed by its depth too, so the same page twice in the stack keeps two states.
    val entry = "${stack.size}|${stack.last()}"
    AnimatedContent(
        targetState = entry,
        modifier = modifier.fillMaxSize().background(Noor.colors.background),
        transitionSpec = { pageTransition(motion, forward, rtl) },
        label = "islamic-page",
    ) { key ->
        val id = key.substringAfter('|')
        holder.SaveableStateProvider(key) {
            Box(Modifier.fillMaxSize()) {
                IslamicPage(
                    screen = IslamicDestinations.parse(id),
                    navigate = navigator::push,
                    replace = navigator::replace,
                    onBack = back,
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

/** iOS-style push: the new page comes in from the end side, the old one drifts back a little. */
private fun pageTransition(motion: NoorMotion, forward: Boolean, rtl: Boolean): ContentTransform {
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val enter = slideInHorizontally(motion.emphasized()) { width -> sign * width / 3 } + fadeIn(motion.standard())
    val exit = slideOutHorizontally(motion.emphasized()) { width -> -sign * width / 8 } + fadeOut(motion.quick())
    return enter togetherWith exit
}

@Composable
private fun IslamicPage(
    screen: IslamicScreen,
    navigate: (IslamicScreen) -> Unit,
    replace: (IslamicScreen) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
) {
    when (screen) {
        IslamicScreen.Hub -> HubPage(navigate, onBack, onOpenSettings)
        IslamicScreen.Prayers -> PrayersPage(onBack, onOpenSettings)
        IslamicScreen.Quran -> QuranIndexPage(navigate, onBack)
        is IslamicScreen.Reader -> ReaderPage(screen.surah, screen.ayah, onBack, onOpenSurah = { replace(IslamicScreen.Reader(it, 1)) })
        IslamicScreen.Adhkar -> AdhkarIndexPage(navigate, onBack)
        is IslamicScreen.AdhkarChapter -> AdhkarChapterPage(screen.id, onBack, onShowAll = { replace(IslamicScreen.Adhkar) })
        IslamicScreen.Tasbih -> TasbihPage(onBack)
        IslamicScreen.Calendar -> CalendarPage(onBack, onOpenSettings)
        IslamicScreen.Qibla -> QiblaPage(onBack, onOpenSettings)
        IslamicScreen.Night -> NightPage(onBack)
    }
}
