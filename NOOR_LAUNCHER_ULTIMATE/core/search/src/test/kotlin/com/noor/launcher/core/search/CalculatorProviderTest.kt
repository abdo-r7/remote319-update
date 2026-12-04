package com.noor.launcher.core.search

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.BidiText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.model.AppearanceSettings
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.search.calculator.CalculatorProvider
import com.noor.launcher.core.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CalculatorProviderTest {
    private fun provider(numerals: NumeralStyle) =
        CalculatorProvider(FakeSettingsRepository(NoorSettings(appearance = AppearanceSettings(numerals = numerals))))

    @Test
    fun `the answer shows in the user's digits, reads left to right, and copies as plain digits`() = runTest {
        val row = provider(NumeralStyle.EASTERN_ARABIC).search(SearchQuery("2-7×1000")).single()
        // An Arabic layout would otherwise show "-6998" as "6998-".
        assertThat(row.title).isEqualTo(BidiText.ltr("-٦٬٩٩٨"))
        assertThat(row.subtitle).isEqualTo(BidiText.ltr("2-7×1000"))
        assertThat(row.rank).isEqualTo(MatchRank.EXACT)
        assertThat(row.target).isEqualTo(SearchTarget.Copy("-6998"))

        assertThat(provider(NumeralStyle.WESTERN).search(SearchQuery("2-7×1000")).single().title).isEqualTo(BidiText.ltr("-6,998"))
        assertThat(provider(NumeralStyle.WESTERN).search(SearchQuery("قرآن"))).isEmpty()
    }
}
