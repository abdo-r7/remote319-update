package com.noor.launcher.feature.appdrawer

import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.testing.testApp
import org.junit.Test

class AppSearchTest {
    private fun labels(query: String, vararg apps: com.noor.launcher.core.model.LauncherApp) =
        AppSearch.search(apps.toList(), query).map { it.label }

    @Test
    fun `exact, prefix, word prefix and contains are ranked in that order`() {
        val apps = arrayOf(
            testApp("p.recall", "Recall"),
            testApp("p.mycal", "My Calendar"),
            testApp("p.calc", "Calculator"),
            testApp("p.cal", "Cal"),
        )
        assertThat(labels("cal", *apps)).containsExactly("Cal", "Calculator", "My Calendar", "Recall").inOrder()
    }

    @Test
    fun `Arabic spelling variants match`() {
        val athkar = testApp("p.athkar", "أذكار المسلم")
        val whatsapp = testApp("com.whatsapp", "واتسآب")
        val prayer = testApp("p.salah", "مواقيت الصلاة")
        assertThat(labels("اذكار", athkar, whatsapp, prayer)).containsExactly("أذكار المسلم")
        assertThat(labels("واتساب", athkar, whatsapp, prayer)).containsExactly("واتسآب")
        assertThat(labels("الصلاه", athkar, whatsapp, prayer)).containsExactly("مواقيت الصلاة")
    }

    @Test
    fun `a Latin package name finds an app with an Arabic label`() {
        val whatsapp = testApp("com.whatsapp", "واتسآب")
        assertThat(labels("whatsapp", whatsapp)).containsExactly("واتسآب")
        // Two letters are too short to search package names (too many false hits).
        assertThat(labels("wh", whatsapp)).isEmpty()
    }

    @Test
    fun `a category name finds its apps`() {
        val social = testApp("p.social", "Friends", category = AppCategory.SOCIAL)
        val tool = testApp("p.tool", "Notes", category = AppCategory.PRODUCTIVITY)
        assertThat(labels("اجتماعية", social, tool)).containsExactly("Friends")
        assertThat(labels("social", social, tool)).containsExactly("Friends")
    }

    @Test
    fun `Eastern Arabic digits find Western digits`() {
        val game = testApp("p.game", "2048")
        assertThat(labels("٢٠٤٨", game)).containsExactly("2048")
    }

    @Test
    fun `a blank query returns nothing`() {
        assertThat(labels("   ", testApp("p.a", "A"))).isEmpty()
    }

    @Test
    fun `letter groups keep catalog order and put digits under #`() {
        val apps = listOf(testApp("p.1", "2048"), testApp("p.a", "alarm"), testApp("p.b", "Bank"), testApp("p.ar", "الهاتف"))
        val groups = AppSearch.letterGroups(apps)
        assertThat(groups.map { it.letter }).containsExactly("#", "A", "B", "ا").inOrder()
    }

    @Test
    fun `category groups follow the category order`() {
        val apps = listOf(
            testApp("p.t", "Tool", category = AppCategory.PRODUCTIVITY),
            testApp("p.s", "Social", category = AppCategory.SOCIAL),
        )
        assertThat(AppSearch.categoryGroups(apps).map { it.category })
            .containsExactly(AppCategory.SOCIAL, AppCategory.PRODUCTIVITY).inOrder()
    }
}
