package com.noor.launcher.feature.ai

import android.speech.SpeechRecognizer
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Locale

class VoiceInputTest {
    private fun language(app: String, system: String) = VoiceInput.language(Locale.forLanguageTag(app), Locale.forLanguageTag(system))

    @Test
    fun `English listens for English`() {
        assertThat(language("en", "ar-SA")).isEqualTo("en-US")
        assertThat(language("en-GB", "ar-SA")).isEqualTo("en-GB")
    }

    @Test
    fun `Arabic listens for the phone's own Arabic`() {
        assertThat(language("ar", "ar-SA")).isEqualTo("ar-SA")
        assertThat(language("ar", "ar-EG")).isEqualTo("ar-EG")
        assertThat(language("ar-EG", "ar-AE")).isEqualTo("ar-AE")
    }

    @Test
    fun `Arabic with no region to follow falls back to Egyptian Arabic`() {
        assertThat(language("ar", "en-US")).isEqualTo(VoiceInput.DEFAULT_ARABIC)
        assertThat(language("ar", "ar")).isEqualTo(VoiceInput.DEFAULT_ARABIC)
    }

    @Test
    fun `speech errors become what the user can act on`() {
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_NO_MATCH)).isEqualTo(VoiceProblem.NOTHING_HEARD)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)).isEqualTo(VoiceProblem.NOTHING_HEARD)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_NETWORK)).isEqualTo(VoiceProblem.NO_CONNECTION)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)).isEqualTo(VoiceProblem.NO_CONNECTION)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)).isEqualTo(VoiceProblem.LANGUAGE_UNAVAILABLE)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)).isEqualTo(VoiceProblem.BUSY)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)).isEqualTo(VoiceProblem.NO_PERMISSION)
        assertThat(VoiceInput.problemOf(SpeechRecognizer.ERROR_CLIENT)).isEqualTo(VoiceProblem.FAILED)
    }
}
