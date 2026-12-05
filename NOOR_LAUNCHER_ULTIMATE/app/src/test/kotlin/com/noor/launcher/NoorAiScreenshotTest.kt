@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.speech.RecognitionService
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.Shots.cairo
import com.noor.launcher.Shots.cairoTime
import com.noor.launcher.core.ai.NoorAssistant
import com.noor.launcher.core.ai.cloud.ClaudeClient
import com.noor.launcher.core.ai.cloud.NoorTools
import com.noor.launcher.core.ai.conversation.Attachments
import com.noor.launcher.core.ai.conversation.ConversationStore
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyCipher
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.data.islamic.AssetAdhkarRepository
import com.noor.launcher.core.data.islamic.AssetQuranRepository
import com.noor.launcher.core.data.prayer.PrayerRepository
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.islamic.JavaTimeHijriConverter
import com.noor.launcher.core.islamic.PrayerTimesCalculator
import com.noor.launcher.core.model.AiSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.PrayerSettings
import com.noor.launcher.core.testing.FakeAppActions
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeBatteryStatus
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeSmartToolsRepository
import com.noor.launcher.core.testing.FakeTasksRepository
import com.noor.launcher.core.testing.FakeTimeSource
import com.noor.launcher.feature.ai.AiSettingsViewModel
import com.noor.launcher.feature.ai.NoorAiRoute
import com.noor.launcher.feature.ai.NoorAiSettingsRoute
import com.noor.launcher.feature.ai.NoorAiViewModel
import com.noor.launcher.feature.ai.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.io.File

/**
 * NOOR AI from its real view models: every answer here is NOOR's own, made on the phone from the
 * bundled Quran and Hisn al-Muslim and the prayer times it computes for Cairo. Nothing goes online
 * (the online assistant's client points nowhere), so no reply in these shots is written by hand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class NoorAiScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    // Queries run on the calling thread, so a screen is complete when it is captured.
    private val db = Room.inMemoryDatabaseBuilder(context, NoorDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val hijri = JavaTimeHijriConverter()
    private val time = FakeTimeSource(cairoTime(10, 22))
    private val noorSettings = NoorSettings(prayer = PrayerSettings(location = cairo, method = PrayerMethod.EGYPTIAN))
    private val settings = FakeSettingsRepository(noorSettings)
    private val quran = AssetQuranRepository(DiskAssets, db.quranUserDao(), time, Dispatchers.Unconfined)
    private val tasks = FakeTasksRepository()
    private val tools = FakeSmartToolsRepository()
    private val local = LocalAssistant(
        context, quran, AssetAdhkarRepository(DiskAssets, Dispatchers.Unconfined),
        PrayerRepository(settings, time, PrayerTimesCalculator(hijri), hijri), hijri,
        FakeAppsRepository(Shots.sample), FakeHiddenAppsRepository(), tasks, tools, FakeBatteryStatus(), settings, time,
    )
    private val store = ConversationStore(db.aiDao(), time, context)
    private val attachments = Attachments(context, store)
    private val keys = ApiKeyStore(context, PlainCipher)
    private val client = ClaudeClient("http://127.0.0.1:9") { }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val assistant = NoorAssistant(context, local, store, attachments, keys, settings, client, NoorTools(local, quran), hijri, time, scope)

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
        File(context.filesDir, "ai").deleteRecursively()
        File(context.noBackupFilesDir, "ai").deleteRecursively()
    }

    private fun text(@StringRes id: Int): String = context.getString(id)

    /** Asks [questions] in one conversation, each answered by NOOR before the next. */
    private fun conversation(vararg questions: String): Long {
        var id: Long? = null
        questions.forEach { question ->
            id = runBlocking { assistant.send(id, question) }
            val deadline = System.currentTimeMillis() + ANSWER_MS
            while (assistant.state.value.working != null) {
                check(System.currentTimeMillis() < deadline) { "NOOR did not answer \"$question\"" }
                Thread.sleep(POLL_MS)
            }
        }
        return checkNotNull(id)
    }

    private fun chat(conversation: Long? = null) = NoorAiViewModel(
        assistant, store, attachments, keys, settings, tasks, tools, FakeAppActions(), time,
        SavedStateHandle(mapOf("conversation" to conversation)), scope,
    )

    private fun show(viewModel: NoorAiViewModel) {
        compose.setContent {
            Themed(noorSettings) { NoorAiRoute(open = true, onClose = {}, onOpen = {}, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun showSettings() {
        val viewModel = AiSettingsViewModel(settings, keys, client, store, assistant)
        compose.setContent {
            Themed(noorSettings) { NoorAiSettingsRoute(onBack = {}, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
        compose.assertAccessible(name)
    }

    /**
     * The brief: never listen without being asked. With the microphone allowed and a speech service
     * on the phone, nothing listens until the microphone is tapped, and closing the panel stops it.
     */
    @Test
    fun microphone_listens_only_after_a_tap_and_stops_with_the_panel() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val speechService = ComponentName("com.example.speech", "com.example.speech.RecognizerService")
        shadowOf(context.packageManager).apply {
            addServiceIfNotPresent(speechService)
            addIntentFilterForService(speechService, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
        ShadowSpeechRecognizer.reset()
        var open by mutableStateOf(true)
        val viewModel = chat()
        compose.setContent {
            Themed(noorSettings) { NoorAiRoute(open = open, onClose = {}, onOpen = {}, viewModel = viewModel) }
        }
        compose.waitForIdle()
        assertThat(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).isNull()

        compose.onNodeWithContentDescription(text(R.string.ai_speak)).performClick()
        compose.waitForIdle()
        val recognizer = checkNotNull(ShadowSpeechRecognizer.getLatestSpeechRecognizer()) { "Tapping the microphone did not listen" }
        assertThat(shadowOf(recognizer).lastRecognizerIntent).isNotNull()
        assertThat(shadowOf(recognizer).isDestroyed).isFalse()

        open = false
        compose.waitForIdle()
        assertThat(shadowOf(recognizer).isDestroyed).isTrue()
    }

    /** A new conversation: the light of NOOR, a greeting and things to ask. The online assistant is off. */
    @Test
    fun welcome() {
        show(chat())
        shot("ai_welcome_ar")
    }

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun welcome_english() {
        show(chat())
        shot("ai_welcome_en")
    }

    /** Ayat al-Kursi quoted from the bundled Quran, then the prayer times NOOR computes. */
    @Test
    fun quran_and_prayer() {
        show(chat(conversation("آية الكرسي", "مواقيت الصلاة")))
        shot("ai_chat_ar")
    }

    /** Tasks kept by NOOR, and the tools it suggests, each with its button. */
    @Test
    fun tasks_and_tools() {
        show(chat(conversation("أضف مهمة شراء الخبز", "أضف مهمة الاتصال بأمي", "مهامي", "اقترح أدوات")))
        shot("ai_chat_tasks_ar")
    }

    /** Morning adhkar from Hisn al-Muslim, each with its count. */
    @Test
    fun adhkar() {
        show(chat(conversation("أذكار الصباح")))
        shot("ai_chat_adhkar_ar")
    }

    /** Conversations kept on the phone, by when they were last used. */
    @Test
    fun conversations() {
        time.set(cairoTime(10, 22).minusDays(9))
        conversation("سورة الملك")
        time.set(cairoTime(21, 5).minusDays(1))
        conversation("أذكار المساء")
        time.set(cairoTime(10, 22))
        conversation("آية الكرسي")
        show(chat())
        compose.onNodeWithContentDescription(text(R.string.ai_conversations)).performClick()
        shot("ai_conversations_ar")
    }

    /**
     * Deleting a conversation asks first, as an iOS alert: the question in the middle, "Cancel" and
     * the red "Delete" side by side under a hairline. Cancel keeps the conversation.
     */
    @Test
    fun delete_conversation_alert() {
        time.set(cairoTime(10, 22))
        conversation("آية الكرسي")
        show(chat())
        compose.onNodeWithContentDescription(text(R.string.ai_conversations)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.ai_delete_named, "آية الكرسي")).performClick()
        shot("ai_delete_conversation_ar")

        compose.onNodeWithText(text(R.string.ai_cancel)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.ai_delete_conversation_title)).assertDoesNotExist()
        compose.onNodeWithText("آية الكرسي").assertExists()
    }

    /** NOOR AI's settings as they ship: answers on the phone, the online assistant off. */
    @Test
    fun settings_off() {
        showSettings()
        shot("ai_settings_ar")
    }

    /** Turning the online assistant on asks first, saying what would leave the phone. */
    @Test
    fun consent() {
        showSettings()
        compose.onNodeWithText(text(R.string.ai_settings_cloud_toggle)).performClick()
        shot("ai_consent_ar")
    }

    /** The online assistant on, with a key (shown masked), its model and depth. */
    @Test
    fun settings_on() {
        runBlocking {
            settings.update { it.copy(ai = AiSettings(cloudEnabled = true, consentVersion = AiSettings.CONSENT_VERSION)) }
            check(keys.save(KEY))
        }
        showSettings()
        shot("ai_settings_cloud_ar")
    }

    private object PlainCipher : KeyCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.copyOf()
        override fun decrypt(sealed: ByteArray): ByteArray = sealed.copyOf()
        override fun forget() = Unit
    }

    private companion object {
        const val ANSWER_MS = 15_000L
        const val POLL_MS = 10L
        // Not a real key: the format only, so the settings show it masked.
        const val KEY = "sk-ant-api03-sample-0000000000WXYZ"
    }
}
