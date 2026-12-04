package com.noor.launcher.core.common

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.model.NumeralStyle
import org.junit.Test

class ArabicTextTest {

    @Test
    fun `diacritics and tatweel are removed`() {
        assertThat(ArabicText.normalize("القُرْآن الكـــريم")).isEqualTo("القران الكريم")
    }

    @Test
    fun `letter forms are unified`() {
        assertThat(ArabicText.normalize("إسلام")).isEqualTo(ArabicText.normalize("اسلام"))
        assertThat(ArabicText.normalize("مكتبة")).isEqualTo("مكتبه")
        assertThat(ArabicText.normalize("مصطفى")).isEqualTo("مصطفي")
        assertThat(ArabicText.normalize("ٱلرَّحْمَٰنِ")).isEqualTo("الرحمن")
    }

    @Test
    fun `latin is lower-cased and de-accented and separators collapse`() {
        assertThat(ArabicText.normalize("  Café_Maps -  Pro ")).isEqualTo("cafe maps pro")
    }

    @Test
    fun `eastern digits become ascii`() {
        assertThat(ArabicText.normalize("سورة ١٨")).isEqualTo("سوره 18")
    }

    @Test
    fun `numerals follow the user's style`() {
        assertThat(Numerals.format("05:08", NumeralStyle.EASTERN_ARABIC)).isEqualTo("٠٥:٠٨")
        assertThat(Numerals.format("05:08", NumeralStyle.WESTERN)).isEqualTo("05:08")
    }
}
