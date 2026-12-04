package com.noor.launcher.core.common

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import org.junit.Test

class TextMatchTest {
    private fun rank(query: String, text: String) = TextMatch.rank(ArabicText.normalize(query), ArabicText.normalize(text))

    @Test
    fun `each kind of match has its own rank, best last`() {
        assertThat(rank("cal", "Cal")).isEqualTo(MatchRank.EXACT)
        assertThat(rank("cal", "Calculator")).isEqualTo(MatchRank.PREFIX)
        assertThat(rank("cal", "My Calendar")).isEqualTo(MatchRank.WORD_PREFIX)
        assertThat(rank("day cal", "My Calendar Day")).isEqualTo(MatchRank.ALL_WORDS)
        assertThat(rank("cal", "Recall")).isEqualTo(MatchRank.CONTAINS)
        assertThat(rank("cal", "Notes")).isEqualTo(MatchRank.NONE)
        assertThat(MatchRank.entries).isInStrictOrder()
    }

    @Test
    fun `an Arabic word matches after its article`() {
        assertThat(rank("خلفية", "الخلفية")).isEqualTo(MatchRank.EXACT)
        assertThat(rank("قران", "القرآن الكريم")).isEqualTo(MatchRank.PREFIX)
        assertThat(rank("صلاة", "مواقيت الصلاة")).isEqualTo(MatchRank.WORD_PREFIX)
        assertThat(rank("صلاه مواقيت", "مواقيت الصلاة")).isEqualTo(MatchRank.ALL_WORDS)
        // "الله" is not the article and "له"; the article itself is a plain prefix.
        assertThat(rank("له", "الله")).isEqualTo(MatchRank.CONTAINS)
        assertThat(rank("ال", "الشاشة")).isEqualTo(MatchRank.PREFIX)
    }

    @Test
    fun `a query with the article finds the word without it, but only where a word starts`() {
        assertThat(rank("الصلاة", "صلاة")).isEqualTo(MatchRank.EXACT)
        assertThat(rank("القرآن", "قرآن كريم")).isEqualTo(MatchRank.PREFIX)
        assertThat(rank("الأذكار", "أذكار الصباح والمساء")).isEqualTo(MatchRank.PREFIX)
        assertThat(rank("الدين", "المدينة")).isEqualTo(MatchRank.NONE)
        assertThat(rank("الله", "مسألة")).isEqualTo(MatchRank.NONE)
    }

    @Test
    fun `the best of several names counts`() {
        val names = listOf("واي فاي", "wifi", "wlan").map(ArabicText::normalize)
        assertThat(TextMatch.best("wifi", names)).isEqualTo(MatchRank.EXACT)
        assertThat(TextMatch.best("wl", names)).isEqualTo(MatchRank.PREFIX)
        assertThat(TextMatch.best("bt", names)).isEqualTo(MatchRank.NONE)
        assertThat(TextMatch.best("x", emptyList())).isEqualTo(MatchRank.NONE)
    }

    @Test
    fun `an empty query or text matches nothing`() {
        assertThat(TextMatch.rank("", "Calendar")).isEqualTo(MatchRank.NONE)
        assertThat(TextMatch.rank("cal", "")).isEqualTo(MatchRank.NONE)
    }
}
