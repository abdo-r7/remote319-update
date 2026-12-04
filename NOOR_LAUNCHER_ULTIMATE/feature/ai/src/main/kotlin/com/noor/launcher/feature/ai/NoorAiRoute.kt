package com.noor.launcher.feature.ai

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.ai.answer.AnswerAction.Target
import com.noor.launcher.core.designsystem.component.OrbState
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorColors
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.currentLocale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Something to do as NOOR AI opens. */
sealed interface NoorAiRequest {
    /** Ask [text] in a new conversation: from search, or from the NOOR AI widget. */
    data class Ask(val text: String) : NoorAiRequest

    /** Show NOOR AI's settings. */
    data object Settings : NoorAiRequest
}

private enum class AiPage { CHAT, CONVERSATIONS, SETTINGS }

/**
 * NOOR AI: the conversation, its list and its settings. In the launcher it is the panel right of
 * the home screen (Swipe Left, as the brief has it); [closeByDrag] lets the finger take it back
 * the way it came. [onOpen] carries out what belongs to the host: the Islamic Center, NOOR's
 * settings, Smart Tools, the App Library and search.
 */
@Composable
fun NoorAiRoute(
    open: Boolean,
    onClose: () -> Unit,
    onOpen: (Target) -> Unit,
    modifier: Modifier = Modifier,
    request: NoorAiRequest? = null,
    onRequestHandled: () -> Unit = {},
    closeByDrag: Boolean = true,
    viewModel: NoorAiViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val motion = Noor.motion
    val keyboard = LocalSoftwareKeyboardController.current
    var page by rememberSaveable { mutableStateOf(AiPage.CHAT) }
    var input by rememberSaveable { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val voice = remember { VoiceInput(context.applicationContext) }
    val locale = currentLocale()
    val currentState by rememberUpdatedState(state)
    var closeOffset by remember { mutableFloatStateOf(0f) }

    fun say(text: String) {
        notice = text
    }

    fun handle(target: Target) {
        when (target) {
            is Target.LaunchApp -> viewModel.launchApp(target.key)
            is Target.AddTool -> viewModel.addTool(target.kind)
            is Target.Ask -> viewModel.send(target.text)
            Target.AiSettings -> page = AiPage.SETTINGS
            else -> onOpen(target)
        }
    }

    fun heard(text: String) {
        if (currentState.voiceAutoSend) {
            viewModel.send(text)
        } else {
            input = if (input.isBlank()) text else "$input $text"
            focus.requestFocus()
        }
    }

    val voiceProblem: (VoiceProblem) -> Unit = { problem -> say(context.getString(problem.messageRes())) }
    val systemVoice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(::heard)
        }
    }

    fun listen() {
        keyboard?.hide()
        val language = VoiceInput.language(locale)
        if (voice.available()) {
            voice.start(language, ::heard, voiceProblem)
        } else {
            // No speech service NOOR can drive: Android's own speech screen, if the phone has one.
            try {
                systemVoice.launch(VoiceInput.recognizeIntent(context, language))
            } catch (e: ActivityNotFoundException) {
                voiceProblem(VoiceProblem.NO_SERVICE)
            }
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else voiceProblem(VoiceProblem.NO_PERMISSION)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::attach) }

    // NOOR listens only while asked to: never once the panel is closed or gone.
    LaunchedEffect(open) {
        if (open) {
            closeOffset = 0f
            viewModel.onShown()
        } else {
            voice.cancel()
        }
    }
    DisposableEffect(voice) { onDispose { voice.cancel() } }
    LaunchedEffect(viewModel) {
        viewModel.notice.collect { n ->
            say(if (n == ChatNotice.TOO_MANY_FILES) context.getString(n.messageRes(), MAX_FILES) else context.getString(n.messageRes()))
        }
    }
    // What a reply does as it appears (the app or page asked for), only while it is on screen.
    LaunchedEffect(viewModel, open) {
        if (open) viewModel.performs.collect { handle(it) }
    }
    LaunchedEffect(request) {
        when (val r = request ?: return@LaunchedEffect) {
            is NoorAiRequest.Ask -> {
                page = AiPage.CHAT
                viewModel.ask(r.text)
            }
            NoorAiRequest.Settings -> page = AiPage.SETTINGS
        }
        onRequestHandled()
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(NOTICE_MS)
            notice = null
        }
    }
    // A new question or a new conversation: show its end.
    LaunchedEffect(state.conversationId, state.asked) {
        if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }

    BackHandler(enabled = open) {
        when {
            voice.listening -> voice.cancel()
            page != AiPage.CHAT -> page = AiPage.CHAT
            else -> onClose()
        }
    }

    var width by remember { mutableFloatStateOf(0f) }
    val closeVelocity = with(LocalDensity.current) { CLOSE_VELOCITY.dp.toPx() }
    val colors = Noor.colors
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { width = it.width.toFloat() }
            .absoluteOffset { IntOffset(closeOffset.roundToInt(), 0) }
            .noorAiSky(colors)
            .then(
                if (closeByDrag) {
                    // The finger moving right takes NOOR AI back where it came from, in both languages.
                    Modifier.draggable(
                        state = rememberDraggableState { delta -> closeOffset = (closeOffset + delta).coerceAtLeast(0f) },
                        orientation = Orientation.Horizontal,
                        onDragStopped = { velocity ->
                            // Closing goes on from where the finger left the panel.
                            if (closeOffset > width * CLOSE_FRACTION || velocity > closeVelocity) {
                                onClose()
                            } else {
                                animate(closeOffset, 0f, animationSpec = motion.settle()) { value, _ -> closeOffset = value }
                            }
                        },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(motion.standard()) togetherWith fadeOut(motion.quick()) },
            label = "aiPage",
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) { shown ->
            when (shown) {
                AiPage.CHAT -> ChatPage(
                    state = state,
                    input = input,
                    voice = voice,
                    listState = listState,
                    focus = focus,
                    composer = ComposerCallbacks(
                        onText = { input = it },
                        onSend = {
                            viewModel.send(input)
                            input = ""
                        },
                        onStop = viewModel::stop,
                        onAttach = {
                            picker.launch(arrayOf("application/pdf", "text/plain", "text/markdown", "text/csv", "image/*"))
                        },
                        onRemove = viewModel::removeAttachment,
                        onMic = {
                            when {
                                !voice.available() -> listen()
                                context.hasMicPermission() -> listen()
                                else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onDoneListening = voice::stop,
                        onCancelListening = voice::cancel,
                    ),
                    chat = ChatCallbacks(
                        onAction = ::handle,
                        onRetry = viewModel::retry,
                        onDismissFailure = viewModel::dismissFailure,
                        onCopy = { text ->
                            context.copy(text)
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(context.getString(R.string.ai_copied))
                        },
                        onShare = { text -> context.share(text) },
                        onOpenSettings = { page = AiPage.SETTINGS },
                        cards = CardActions(
                            open = ::handle,
                            launchApp = { viewModel.launchApp(it) },
                            setTaskDone = viewModel::setTaskDone,
                            addTool = viewModel::addTool,
                        ),
                    ),
                    onConversations = { page = AiPage.CONVERSATIONS },
                    onNew = {
                        viewModel.newConversation()
                        input = ""
                    },
                    onSettings = { page = AiPage.SETTINGS },
                )
                AiPage.CONVERSATIONS -> ConversationsPage(
                    conversations = conversations,
                    currentId = state.conversationId,
                    now = remember { viewModel.now() },
                    onBack = { page = AiPage.CHAT },
                    onOpen = { id ->
                        viewModel.open(id)
                        page = AiPage.CHAT
                    },
                    onDelete = viewModel::delete,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
                AiPage.SETTINGS -> AiSettingsHost(
                    onBack = { page = AiPage.CHAT },
                    onDeletedAll = viewModel::newConversation,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            }
        }
        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn(motion.standard()),
            exit = fadeOut(motion.quick()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(bottom = NOTICE_LIFT.dp),
        ) {
            Text(
                notice.orEmpty(),
                style = Noor.type.bodySmall,
                color = Noor.colors.textPrimary,
                modifier = Modifier
                    .padding(horizontal = NoorSpacing.xxl)
                    .glass(Noor.colors, NoorShapes.pill, strong = true)
                    .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * NOOR AI's settings on their own, for NOOR's settings to open: the night sky, the page, and Back
 * (or its arrow) to leave.
 */
@Composable
fun NoorAiSettingsRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: AiSettingsViewModel = hiltViewModel()) {
    BackHandler(onBack = onBack)
    Box(modifier.fillMaxSize().noorAiSky(Noor.colors).statusBarsPadding()) {
        AiSettingsHost(onBack = onBack, onDeletedAll = {}, modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars), settings = viewModel)
    }
}

@Composable
private fun AiSettingsHost(
    onBack: () -> Unit,
    onDeletedAll: () -> Unit,
    modifier: Modifier = Modifier,
    settings: AiSettingsViewModel = hiltViewModel(),
) {
    val state by settings.uiState.collectAsStateWithLifecycle()
    AiSettingsPage(
        state = state,
        callbacks = AiSettingsCallbacks(
            onCloud = settings::setCloudEnabled,
            onAccept = settings::acceptAndEnable,
            onSaveKey = settings::saveKey,
            onCheckKey = settings::checkKey,
            onRemoveKey = settings::removeKey,
            onModel = settings::setModel,
            onDepth = settings::setDepth,
            onVoiceAutoSend = settings::setVoiceAutoSend,
            onDeleteAll = {
                settings.deleteAllConversations()
                onDeletedAll()
            },
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

/** NOOR's night sky, opaque like Smart Tools, with the light of the orb above. */
private fun Modifier.noorAiSky(colors: NoorColors): Modifier = drawWithCache {
    val sky = Brush.verticalGradient(listOf(colors.backgroundTop, colors.backgroundBottom))
    val glow = Brush.radialGradient(
        listOf(colors.accentGlow.copy(alpha = GLOW_ALPHA), colors.accentGlow.copy(alpha = 0f)),
        center = Offset(size.width / 2, size.height * GLOW_HEIGHT),
        radius = size.maxDimension * GLOW_REACH,
    )
    onDrawBehind {
        drawRect(sky)
        drawRect(glow)
    }
}

@Composable
private fun ChatPage(
    state: ChatUiState,
    input: String,
    voice: VoiceInput,
    listState: LazyListState,
    focus: FocusRequester,
    composer: ComposerCallbacks,
    chat: ChatCallbacks,
    onConversations: () -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
        ChatTopBar(state.cloud, onConversations = onConversations, onNew = onNew, onSettings = onSettings)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val empty = state.messages.isEmpty() && state.working == null && state.asked == null && state.failure == null
            if (empty) {
                if (state.loaded) {
                    ChatWelcome(
                        cloud = state.cloud,
                        orb = if (voice.listening) OrbState.Listening else OrbState.Idle,
                        level = voice.level,
                        onAsk = { chat.onAction(Target.Ask(it)) },
                        onOpenSettings = chat.onOpenSettings,
                    )
                }
            } else {
                ChatMessages(state, chat, listState)
            }
        }
        Composer(
            text = input,
            state = ComposerState(
                pending = state.pending,
                canAttach = state.cloud == CloudReadiness.READY,
                working = state.working != null,
                listening = voice.listening,
                voiceLevel = voice.level,
                heard = voice.partial,
            ),
            callbacks = composer,
            focus = focus,
        )
    }
}

private fun Context.hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(getString(R.string.ai_title), text))
}

private fun Context.share(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, getString(R.string.ai_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private const val NOTICE_MS = 3_500L
private const val NOTICE_LIFT = 88
private const val CLOSE_VELOCITY = 900
private const val CLOSE_FRACTION = 0.3f
private const val GLOW_ALPHA = 0.16f
private const val GLOW_HEIGHT = 0.22f
private const val GLOW_REACH = 0.6f
