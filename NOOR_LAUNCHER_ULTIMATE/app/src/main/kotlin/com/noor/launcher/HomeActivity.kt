package com.noor.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.noor.launcher.core.ai.answer.AnswerAction
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.feature.ai.NoorAiRequest
import com.noor.launcher.feature.ai.NoorAiRoute
import com.noor.launcher.feature.appdrawer.AppLibraryRoute
import com.noor.launcher.feature.controlcenter.ControlCenterRoute
import com.noor.launcher.feature.home.HomeRoute
import com.noor.launcher.feature.widgets.SmartToolsRoute
import com.noor.launcher.islamic.IslamicActivity
import com.noor.launcher.settings.SettingsActivity
import com.noor.launcher.spaces.SpacesActivity
import com.noor.launcher.widgets.AddWidgetActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * NOOR's home activity (ROLE_HOME). One window hosts the home screen, Smart Tools, NOOR AI, the
 * App Library and the Control Center, so that opening any of them never starts a new activity.
 */
@AndroidEntryPoint
class HomeActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions

    /** Home pressed while NOOR was already in front: go back to the Today page. */
    private var homePresses by mutableIntStateOf(0)

    /** Any Home intent (also returning from an app): close overlays, sheets and menus. */
    private var homeResets by mutableIntStateOf(0)

    /** Whether the last reset should skip the exit animation (returning from another app). */
    private var instantReset by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        observeWindowSettings()
        setContent {
            val settings by remember { settingsRepository.settings }.collectAsStateWithLifecycle(initialValue = null)
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            // Render nothing until settings are read (a few ms): the navy window background shows.
            val current = settings ?: return@setContent
            val reduceMotion = current.performance.reduceMotion || powerSave || deviceConditions.systemAnimationsDisabled()
            NoorShell(
                settings = current,
                reduceMotion = reduceMotion,
                homePresses = homePresses,
                homeResets = homeResets,
                instantReset = instantReset,
                onLightSystemBars = ::setLightSystemBars,
                onOpenSettings = { destination -> startActivity(SettingsActivity.intent(this, destination)) },
                onOpenIslamic = { destination -> startActivity(IslamicActivity.intent(this, destination)) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Same rule as AOSP Launcher3: a Home press "on home" is one that arrives while our
            // window has focus and the activity was not just brought to front from elsewhere.
            val alreadyOnHome = hasWindowFocus() && (intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0
            instantReset = !alreadyOnHome
            homeResets++
            if (alreadyOnHome) homePresses++
        }
    }

    private fun observeWindowSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.settings
                    .map { it.performance.refreshRateMode to it.appearance.wallpaperMode }
                    .distinctUntilChanged()
                    .collect { (refresh, wallpaper) ->
                        WindowTuning.applyRefreshRate(this@HomeActivity, refresh)
                        WindowTuning.applyWallpaper(this@HomeActivity, wallpaper)
                    }
            }
        }
    }

    private fun setLightSystemBars(light: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            if (isAppearanceLightStatusBars != light) isAppearanceLightStatusBars = light
            if (isAppearanceLightNavigationBars != light) isAppearanceLightNavigationBars = light
        }
    }
}

@Composable
private fun HomeActivity.NoorShell(
    settings: NoorSettings,
    reduceMotion: Boolean,
    homePresses: Int,
    homeResets: Int,
    instantReset: Boolean,
    onLightSystemBars: (Boolean) -> Unit,
    onOpenSettings: (String?) -> Unit,
    onOpenIslamic: (String) -> Unit,
) {
    val dark = settings.isDarkTheme()
    var libraryOpen by rememberSaveable { mutableStateOf(false) }
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    var toolsEditing by rememberSaveable { mutableStateOf(false) }
    var searchRequest by rememberSaveable { mutableIntStateOf(0) }
    var initialQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var aiOpen by rememberSaveable { mutableStateOf(false) }
    var aiRequest by remember { mutableStateOf<NoorAiRequest?>(null) }
    var controlOpen by rememberSaveable { mutableStateOf(false) }
    var instantClose by remember { mutableStateOf(false) }

    LaunchedEffect(homeResets) {
        if (homeResets > 0) {
            instantClose = instantReset
            libraryOpen = false
            toolsOpen = false
            aiOpen = false
            aiRequest = null
            controlOpen = false
        }
    }
    // The home screen sits on NOOR's night-blue sky (or a scrimmed system wallpaper), so its bars
    // stay light-on-dark, as on Smart Tools and NOOR AI; the App Library follows the chosen theme.
    SideEffect { onLightSystemBars(libraryOpen && !aiOpen && !dark) }

    /** Opens NOOR AI over the home screen, alone: Smart Tools and the App Library give way to it. */
    fun openNoorAi(request: NoorAiRequest?) {
        libraryOpen = false
        toolsOpen = false
        controlOpen = false
        aiRequest = request
        instantClose = false
        aiOpen = true
    }

    /** What NOOR AI asks the launcher to open. Its own pages and actions it handles itself. */
    fun openFromNoorAi(target: AnswerAction.Target) {
        when (target) {
            is AnswerAction.Target.Islamic -> startActivity(IslamicActivity.intent(this@NoorShell, target.destination))
            is AnswerAction.Target.Settings -> onOpenSettings(target.page)
            is AnswerAction.Target.Space -> startActivity(SpacesActivity.intent(this@NoorShell, target.space))
            AnswerAction.Target.SmartTools -> {
                aiOpen = false
                toolsEditing = false
                toolsOpen = true
            }
            AnswerAction.Target.AppLibrary -> {
                aiOpen = false
                initialQuery = null
                libraryOpen = true
            }
            is AnswerAction.Target.Search -> {
                aiOpen = false
                initialQuery = target.query
                searchRequest++
                libraryOpen = true
            }
            AnswerAction.Target.AiSettings, is AnswerAction.Target.LaunchApp, is AnswerAction.Target.AddTool, is AnswerAction.Target.Ask -> Unit
        }
    }

    NoorAppTheme(settings, icons, reduceMotion, darkTheme = dark) {
        // NOOR is the home: Back on the home screen has nowhere to go.
        BackHandler { }
        Box(Modifier.fillMaxSize()) {
            NoorAppTheme(settings, icons, reduceMotion, darkTheme = true) {
                HomeRoute(
                    homePressSignal = homePresses,
                    homeResetSignal = homeResets,
                    onOpenLibrary = {
                        initialQuery = null
                        instantClose = false
                        libraryOpen = true
                    },
                    onOpenSearch = { query ->
                        initialQuery = query
                        searchRequest++
                        instantClose = false
                        libraryOpen = true
                    },
                    onOpenSettings = onOpenSettings,
                    onOpenIslamic = onOpenIslamic,
                    onOpenSpaces = { space -> startActivity(SpacesActivity.intent(this@NoorShell, space?.id)) },
                    onOpenSmartTools = { editing ->
                        toolsEditing = editing
                        instantClose = false
                        toolsOpen = true
                    },
                    onOpenNoorAi = { openNoorAi(null) },
                    onOpenControlCenter = {
                        instantClose = false
                        controlOpen = true
                    },
                    covered = libraryOpen || toolsOpen || aiOpen || controlOpen,
                )
            }
            val motion = Noor.motion
            // Smart Tools comes in from the left in both languages, as the swipe that opens it.
            AnimatedVisibility(
                visible = toolsOpen,
                enter = slideInHorizontally(motion.emphasized()) { -it },
                exit = if (instantClose) ExitTransition.None else slideOutHorizontally(motion.standard()) { -it },
            ) {
                NoorAppTheme(settings, icons, reduceMotion, darkTheme = true) {
                    SmartToolsRoute(
                        open = toolsOpen,
                        startEditing = toolsEditing,
                        onClose = {
                            instantClose = false
                            toolsOpen = false
                        },
                        onOpenSearch = {
                            toolsOpen = false
                            initialQuery = null
                            searchRequest++
                            instantClose = false
                            libraryOpen = true
                        },
                        onOpenIslamic = onOpenIslamic,
                        onOpenSettings = { destination -> onOpenSettings(destination) },
                        onOpenNoorAi = { question -> openNoorAi(question?.let(NoorAiRequest::Ask)) },
                        onOpenSpaces = { destination -> startActivity(SpacesActivity.intent(this@NoorShell, destination)) },
                        onAddAppWidget = { provider, size -> startActivity(AddWidgetActivity.intent(this@NoorShell, provider, size)) },
                    )
                }
            }
            // NOOR AI comes in from the right in both languages, as the swipe that opens it.
            AnimatedVisibility(
                visible = aiOpen,
                enter = slideInHorizontally(motion.emphasized()) { it },
                exit = if (instantClose) ExitTransition.None else slideOutHorizontally(motion.standard()) { it },
            ) {
                NoorAppTheme(settings, icons, reduceMotion, darkTheme = true) {
                    NoorAiRoute(
                        open = aiOpen,
                        onClose = {
                            instantClose = false
                            aiOpen = false
                        },
                        onOpen = ::openFromNoorAi,
                        request = aiRequest,
                        onRequestHandled = { aiRequest = null },
                    )
                }
            }
            // The Control Center comes down from the top, as the two-finger swipe that opens it.
            AnimatedVisibility(
                visible = controlOpen,
                enter = slideInVertically(motion.emphasized()) { -it / 10 } + fadeIn(motion.standard()),
                exit = if (instantClose) ExitTransition.None else slideOutVertically(motion.standard()) { -it / 10 } + fadeOut(motion.quick()),
            ) {
                NoorAppTheme(settings, icons, reduceMotion, darkTheme = true) {
                    ControlCenterRoute(
                        open = controlOpen,
                        onClose = {
                            instantClose = false
                            controlOpen = false
                        },
                        onOpenSettings = { destination -> onOpenSettings(destination) },
                        onOpenIslamic = onOpenIslamic,
                    )
                }
            }
            AnimatedVisibility(
                visible = libraryOpen,
                enter = slideInVertically(motion.emphasized()) { it / 8 } + fadeIn(motion.standard()),
                exit = if (instantClose) ExitTransition.None else slideOutVertically(motion.standard()) { it / 8 } + fadeOut(motion.quick()),
            ) {
                AppLibraryRoute(
                    searchRequest = searchRequest,
                    initialQuery = initialQuery,
                    onClose = {
                        instantClose = false
                        libraryOpen = false
                    },
                    onOpenSettings = { destination -> onOpenSettings(destination) },
                    onOpenIslamic = onOpenIslamic,
                    onOpenNoorAi = { query -> openNoorAi(NoorAiRequest.Ask(query)) },
                )
            }
        }
    }
}
