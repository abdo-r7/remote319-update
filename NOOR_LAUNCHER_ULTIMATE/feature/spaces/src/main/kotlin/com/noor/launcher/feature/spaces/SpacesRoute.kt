package com.noor.launcher.feature.spaces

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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.data.controls.MediaCommand
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorMotion
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.model.NoorSpace
import com.noor.launcher.core.model.NoorTask

/** A page of NOOR's spaces. */
sealed interface SpacesScreen {
    data object Hub : SpacesScreen
    data object Driving : SpacesScreen
    data object DrivingSetup : SpacesScreen
    data class Picker(val slot: DrivingSlot) : SpacesScreen
    data object Travel : SpacesScreen
    data object Entertainment : SpacesScreen

    /** The tasks; [adding] puts the cursor on the new-task line as it opens (the widget's "+"). */
    data class Tasks(val adding: Boolean = false) : SpacesScreen
}

/**
 * Stable ids of the spaces' pages, saved across process death and used by gestures and search.
 * A space opens by its [NoorSpace.id]; anything unknown opens the hub.
 */
object SpacesDestinations {
    const val HUB = "hub"
    const val DRIVING_SETUP = "driving_setup"

    /** The tasks, ready to write a new one. */
    const val TASKS_NEW = "tasks/new"
    private const val PICK = "pick/"

    fun parse(id: String?): SpacesScreen {
        val value = id?.trim().orEmpty()
        if (value.startsWith(PICK)) {
            val slot = DrivingSlot.entries.firstOrNull { it.name.lowercase() == value.removePrefix(PICK) }
            return if (slot != null) SpacesScreen.Picker(slot) else SpacesScreen.DrivingSetup
        }
        return when (value) {
            NoorSpace.DRIVING.id -> SpacesScreen.Driving
            DRIVING_SETUP -> SpacesScreen.DrivingSetup
            NoorSpace.TRAVEL.id -> SpacesScreen.Travel
            NoorSpace.ENTERTAINMENT.id -> SpacesScreen.Entertainment
            NoorSpace.TASKS.id -> SpacesScreen.Tasks()
            TASKS_NEW -> SpacesScreen.Tasks(adding = true)
            else -> SpacesScreen.Hub
        }
    }

    fun idOf(screen: SpacesScreen): String = when (screen) {
        SpacesScreen.Hub -> HUB
        SpacesScreen.Driving -> NoorSpace.DRIVING.id
        SpacesScreen.DrivingSetup -> DRIVING_SETUP
        is SpacesScreen.Picker -> PICK + screen.slot.name.lowercase()
        SpacesScreen.Travel -> NoorSpace.TRAVEL.id
        SpacesScreen.Entertainment -> NoorSpace.ENTERTAINMENT.id
        is SpacesScreen.Tasks -> if (screen.adding) TASKS_NEW else NoorSpace.TASKS.id
    }
}

/**
 * Pages of the Islamic Center and of NOOR's settings that the spaces open (the ids of
 * IslamicDestinations and SettingsDestinations: a test in the app checks they stay the same).
 */
object SpacesLinks {
    const val ISLAMIC_QIBLA = "qibla"
    const val ISLAMIC_PRAYERS = "prayers"
    const val ISLAMIC_NIGHT = "night"
    const val SETTINGS_LOCATION = "prayer_location"

    /** The Control Center's settings, where NOOR explains (and asks for) notification access. */
    const val SETTINGS_MEDIA_ACCESS = "control_center"
}

/** What the spaces' buttons do. The defaults do nothing: for previews and screenshots. */
data class SpacesActions(
    val onOpenApp: (LauncherApp) -> Unit = {},
    val onDial: () -> Unit = {},
    val onVoiceAssistant: () -> Unit = {},
    val onMedia: (MediaCommand) -> Unit = {},
    val onOpenPlayer: () -> Unit = {},
    val onChoose: (DrivingSlot, LauncherApp?) -> Unit = { _, _ -> },
    val onKeepScreenOn: (Boolean) -> Unit = {},
    val onOpenIslamic: (destination: String) -> Unit = {},
    val onOpenSettings: (destination: String) -> Unit = {},
    /** Adds a task; false when there is nothing to add (the line then keeps what was typed). */
    val onAddTask: (String) -> Boolean = { false },
    val onTaskDone: (id: Long, done: Boolean) -> Unit = { _, _ -> },
    val onDeleteTask: (NoorTask) -> Unit = {},
    val onUndoDelete: () -> Unit = {},
    val onForgetDeleted: () -> Unit = {},
    val onClearCompleted: () -> Unit = {},
)

/**
 * NOOR's spaces. [start] is the first page: the hub, or a space opened straight from a gesture or
 * search (then Back leaves the spaces from it).
 */
@Composable
fun SpacesRoute(
    start: String?,
    onFinish: () -> Unit,
    onOpenIslamic: (destination: String) -> Unit,
    onOpenSettings: (destination: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SpacesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenIslamic, onOpenSettings) {
        SpacesActions(
            onOpenApp = { viewModel.open(it) },
            onDial = { viewModel.openDialer() },
            onVoiceAssistant = { viewModel.openVoiceAssistant() },
            onMedia = { viewModel.sendMedia(it) },
            onOpenPlayer = { viewModel.openPlayer() },
            onChoose = viewModel::choose,
            onKeepScreenOn = viewModel::setKeepScreenOn,
            onOpenIslamic = onOpenIslamic,
            onOpenSettings = onOpenSettings,
            onAddTask = viewModel::addTask,
            onTaskDone = viewModel::setTaskDone,
            onDeleteTask = viewModel::deleteTask,
            onUndoDelete = viewModel::undoDelete,
            onForgetDeleted = viewModel::forgetDeleted,
            onClearCompleted = viewModel::clearCompleted,
        )
    }
    SpacesScreen(state, start, onFinish, actions, modifier)
}

/** The pages the user walked through; Back returns one page, from the first page it leaves. */
private class Navigator(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    fun push(screen: SpacesScreen) = set(get() + SpacesDestinations.idOf(screen))
    fun pop(): Boolean = if (get().size > 1) { set(get().dropLast(1)); true } else false
}

/** The spaces from a state: what the route shows, and what the screenshots render. */
@Composable
fun SpacesScreen(
    state: SpacesUiState,
    start: String?,
    onFinish: () -> Unit,
    actions: SpacesActions,
    modifier: Modifier = Modifier,
) {
    var stack by rememberSaveable { mutableStateOf(listOf(SpacesDestinations.idOf(SpacesDestinations.parse(start)))) }
    var forward by rememberSaveable { mutableStateOf(true) }
    val navigator = remember { Navigator({ stack }, { next -> forward = next.size >= stack.size; stack = next }) }
    val back: () -> Unit = { if (!navigator.pop()) onFinish() }
    BackHandler(onBack = back)

    val holder = rememberSaveableStateHolder()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = Noor.motion
    val entry = "${stack.size}|${stack.last()}"
    AnimatedContent(
        targetState = entry,
        modifier = modifier.fillMaxSize().background(Noor.colors.background),
        transitionSpec = { pageTransition(motion, forward, rtl) },
        label = "spaces-page",
    ) { key ->
        holder.SaveableStateProvider(key) {
            Box(Modifier.fillMaxSize()) {
                when (val screen = SpacesDestinations.parse(key.substringAfter('|'))) {
                    SpacesScreen.Hub -> HubPage(state, navigator::push, back, actions)
                    SpacesScreen.Driving -> DrivingPage(
                        state = state,
                        onClose = back,
                        onSetup = { navigator.push(SpacesScreen.DrivingSetup) },
                        onPick = { slot -> navigator.push(SpacesScreen.Picker(slot)) },
                        actions = actions,
                    )
                    SpacesScreen.DrivingSetup -> DrivingSetupPage(state, back, { slot -> navigator.push(SpacesScreen.Picker(slot)) }, actions)
                    is SpacesScreen.Picker -> AppPickerPage(
                        state = state,
                        slot = screen.slot,
                        onBack = back,
                        onChosen = { app ->
                            actions.onChoose(screen.slot, app)
                            back()
                        },
                    )
                    SpacesScreen.Travel -> TravelPage(state, back, actions)
                    SpacesScreen.Entertainment -> EntertainmentPage(state, back, actions)
                    is SpacesScreen.Tasks -> TasksPage(state, screen.adding, back, actions)
                }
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
