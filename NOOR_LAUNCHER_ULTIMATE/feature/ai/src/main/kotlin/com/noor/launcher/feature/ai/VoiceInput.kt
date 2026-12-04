package com.noor.launcher.feature.ai

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Why listening ended without words. */
enum class VoiceProblem { NOTHING_HEARD, NO_CONNECTION, LANGUAGE_UNAVAILABLE, BUSY, NO_PERMISSION, NO_SERVICE, FAILED }

/**
 * Speech to text through the phone's own speech recognition service (on most phones Google's),
 * as Android offers it to every app. NOOR listens only from a tap on the microphone until the
 * speech ends, a second tap, or the panel closing: never in the background, never on a hot word.
 * The audio goes to that service, not to NOOR or to the online assistant.
 */
@Stable
internal class VoiceInput(private val context: Context) {
    var listening by mutableStateOf(false)
        private set

    /** The voice's loudness, 0 to 1, while listening. */
    var level by mutableFloatStateOf(0f)
        private set

    /** What was heard so far. */
    var partial by mutableStateOf("")
        private set

    private var recognizer: SpeechRecognizer? = null

    /** Whether the phone has a speech service NOOR can drive itself (with its own wave). */
    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(language: String, onText: (String) -> Unit, onProblem: (VoiceProblem) -> Unit) {
        cancel()
        val engine = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (engine == null) {
            onProblem(VoiceProblem.NO_SERVICE)
            return
        }
        recognizer = engine
        partial = ""
        level = 0f
        listening = true
        engine.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    level = ((rmsdB - RMS_FLOOR) / RMS_RANGE).coerceIn(0f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    level = 0f
                }
                override fun onError(error: Int) {
                    finish()
                    onProblem(problemOf(error))
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().ifBlank { partial }
                    finish()
                    if (text.isBlank()) onProblem(VoiceProblem.NOTHING_HEARD) else onText(text.trim())
                }
                override fun onPartialResults(results: Bundle?) {
                    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { partial = it }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )
        runCatching { engine.startListening(recognizeIntent(context, language)) }.onFailure {
            finish()
            onProblem(VoiceProblem.FAILED)
        }
    }

    /** Stops listening and keeps what was said: the results still arrive. */
    fun stop() {
        recognizer?.stopListening()
    }

    /** Stops listening and drops what was said. */
    fun cancel() {
        recognizer?.let {
            it.cancel()
            it.destroy()
        }
        recognizer = null
        listening = false
        level = 0f
        partial = ""
    }

    private fun finish() {
        recognizer?.destroy()
        recognizer = null
        listening = false
        level = 0f
    }

    companion object {
        // SpeechRecognizer reports loudness roughly from -2 dB (silence) to 10 dB (a raised voice).
        private const val RMS_FLOOR = -2f
        private const val RMS_RANGE = 12f

        fun recognizeIntent(context: Context, language: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

        fun problemOf(error: Int): VoiceProblem = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceProblem.NOTHING_HEARD
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            -> VoiceProblem.NO_CONNECTION
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceProblem.LANGUAGE_UNAVAILABLE
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> VoiceProblem.BUSY
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceProblem.NO_PERMISSION
            else -> VoiceProblem.FAILED
        }

        /**
         * The language to listen for. English as the app speaks it; Arabic in the phone's own
         * variety when its language is Arabic with a region (ar-EG, ar-SA...), else Egyptian
         * Arabic, which the speech services also match to Modern Standard Arabic (an assumption
         * for the HOT 60 Pro's market, written down in docs/ASSUMPTIONS).
         */
        fun language(appLocale: Locale, system: Locale = Resources.getSystem().configuration.locales[0]): String = when {
            appLocale.language == "en" && appLocale.country.isEmpty() -> "en-US"
            appLocale.language != "ar" -> appLocale.toLanguageTag()
            system.language == "ar" && system.country.isNotEmpty() -> "ar-${system.country}"
            else -> DEFAULT_ARABIC
        }

        const val DEFAULT_ARABIC = "ar-EG"
    }
}
