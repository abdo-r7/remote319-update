package com.noor.launcher

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.feature.settings.SettingsLicenses
import org.junit.Test
import java.io.File

/**
 * The licences of what NOOR ships are packaged in the APK (assets/licenses), as they require. The
 * copies there must be the ones documented in third_party/licenses, every one of them.
 */
class LicensesTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private val documented = File(root, "third_party/licenses")
    private val packaged = File(root, "app/src/main/assets/licenses")

    @Test
    fun `every documented licence is packaged unchanged`() {
        val names = documented.list()!!.toSet()
        assertThat(packaged.list()!!.toSet()).isEqualTo(names)
        names.forEach { name ->
            assertWithMessage(name).that(File(packaged, name).readBytes()).isEqualTo(File(documented, name).readBytes())
        }
    }

    @Test
    fun `settings show every packaged licence`() {
        assertThat(SettingsLicenses.entries.map { it.file }).containsExactlyElementsIn(packaged.list()!!.toList())
    }

    @Test
    fun `the readme lists every licence file`() {
        val readme = File(root, "third_party/README.md").readText()
        documented.list()!!.forEach { name -> assertWithMessage(name).that(readme).contains("licenses/$name") }
    }

    @Test
    fun `the Quran notice keeps Tanzil's copyright block`() {
        val notice = File(documented, "Tanzil-Quran-Text-CC-BY-3.0.txt").readText()
        assertThat(notice).contains("PLEASE DO NOT REMOVE OR CHANGE THIS COPYRIGHT BLOCK")
        assertThat(notice).contains("Tanzil Quran Text (Uthmani, Version 1.1)")
        assertThat(notice).contains("Tanzil Quran Text (Simple Clean, Version 1.1)")
    }
}
