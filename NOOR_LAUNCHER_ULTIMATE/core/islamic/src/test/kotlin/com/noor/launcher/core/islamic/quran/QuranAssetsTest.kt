package com.noor.launcher.core.islamic.quran

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.noor.launcher.core.islamic.adhkar.AdhkarParser
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The religious texts NOOR ships, checked byte for byte.
 *
 * Tanzil's terms allow the Quran text only verbatim, so each file must keep the SHA-256 it had when
 * downloaded from tanzil.net (recorded in docs/ISLAMIC_SOURCES.md). The adhkar file is generated
 * from the official Hisn al-Muslim API by tools/islamic/build_adhkar.py; a hand edit changes its
 * hash and fails here.
 */
class QuranAssetsTest {

    private val dir: File by lazy {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        File(root, "core/data/src/main/assets/islamic")
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    private val expected = mapOf(
        "quran-uthmani.txt" to "bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8",
        "quran-simple-clean.txt" to "228df2a717671aeb9d2ff573002bd28d6b3f973f4bc7153554e3a81663d67610",
        "quran-data.xml" to "8867c1d88191472adec9db694b3cd9f135b1a2ef580574d32cf888dcb22c5c7a",
        "adhkar-hisn-al-muslim.tsv" to "8ea05f1b0f07c01d9c76f3fc7571efe6bba5c6af88be466b6439f3639fc3dbbc",
    )

    @Test
    fun `every bundled religious text is byte for byte the verified file`() {
        expected.forEach { (name, hash) ->
            assertWithMessage(name).that(sha256(File(dir, name))).isEqualTo(hash)
        }
    }

    @Test
    fun `nothing else is bundled beside them`() {
        assertThat(dir.list()!!.toSet()).isEqualTo(expected.keys)
    }

    @Test
    fun `the tanzil notice is kept in both text files`() {
        listOf("quran-uthmani.txt", "quran-simple-clean.txt").forEach { name ->
            val text = File(dir, name).readText()
            assertWithMessage(name).that(text).contains("PLEASE DO NOT REMOVE OR CHANGE THIS COPYRIGHT BLOCK")
            assertWithMessage(name).that(text).contains("Tanzil Project")
        }
    }

    private val metadata by lazy { QuranMetadata.parse(File(dir, "quran-data.xml").readText()) }
    private val uthmani by lazy { QuranText.parse(File(dir, "quran-uthmani.txt").readText()) }
    private val simple by lazy { QuranText.parse(File(dir, "quran-simple-clean.txt").readText()) }

    @Test
    fun `metadata has every surah, juz, hizb quarter and page`() {
        assertThat(metadata.surahs).hasSize(114)
        assertThat(metadata.ayahCount).isEqualTo(6236)
        assertThat(metadata.juzStarts).hasSize(30)
        assertThat(metadata.quarterStarts).hasSize(240)
        assertThat(metadata.pageStarts).hasSize(604)
        assertThat(metadata.surah(1).arabicName).isEqualTo("الفاتحة")
        assertThat(metadata.surah(2).ayahCount).isEqualTo(286)
        assertThat(metadata.surah(114).englishName).isEqualTo("Mankind")
        assertThat(metadata.surah(9).revelation).isEqualTo(Revelation.MEDINAN)
        assertThat(metadata.surah(96).revelation).isEqualTo(Revelation.MECCAN)
        // Each surah starts where the previous one ends.
        metadata.surahs.zipWithNext().forEach { (a, b) -> assertThat(b.start).isEqualTo(a.start + a.ayahCount) }
    }

    @Test
    fun `juz, hizb and page of well known ayahs`() {
        assertThat(metadata.juzOf(AyahRef(1, 1))).isEqualTo(1)
        assertThat(metadata.juzOf(AyahRef(2, 141))).isEqualTo(1)
        assertThat(metadata.juzOf(AyahRef(2, 142))).isEqualTo(2)
        assertThat(metadata.juzOf(AyahRef(18, 1))).isEqualTo(15)
        assertThat(metadata.juzOf(AyahRef(78, 1))).isEqualTo(30)
        assertThat(metadata.juzOf(AyahRef(114, 6))).isEqualTo(30)
        assertThat(metadata.pageOf(AyahRef(1, 7))).isEqualTo(1)
        assertThat(metadata.pageOf(AyahRef(2, 1))).isEqualTo(2)
        assertThat(metadata.pageOf(AyahRef(114, 6))).isEqualTo(604)
        assertThat(metadata.hizbOf(AyahRef(1, 1))).isEqualTo(1)
        assertThat(metadata.hizbOf(AyahRef(114, 6))).isEqualTo(60)
    }

    @Test
    fun `both texts have 6236 ayahs in the metadata's order`() {
        assertThat(uthmani.size).isEqualTo(6236)
        assertThat(simple.size).isEqualTo(6236)
        assertThat(simple.raw(metadata.globalIndex(AyahRef(2, 255)))).startsWith("الله لا إله إلا هو الحي القيوم")
        assertThat(uthmani.raw(metadata.globalIndex(AyahRef(2, 255)))).isNotEqualTo(simple.raw(metadata.globalIndex(AyahRef(2, 255))))
        assertThat(simple.raw(metadata.globalIndex(AyahRef(112, 1)))).isEqualTo("بسم الله الرحمن الرحيم قل هو الله أحد")
        assertThat(simple.raw(metadata.globalIndex(AyahRef(112, 2)))).isEqualTo("الله الصمد")
        assertThat(metadata.next(AyahRef(1, 7))).isEqualTo(AyahRef(2, 1))
        assertThat(metadata.next(AyahRef(114, 6))).isNull()
    }

    @Test
    fun `the bismillah becomes the heading of every surah but al-fatiha and at-tawbah`() {
        metadata.surahs.forEach { surah ->
            val first = uthmani.displayText(surah, 1)
            val raw = uthmani.raw(surah.start)
            when (surah.number) {
                // Al-Fatiha: the Bismillah is the first ayah itself. At-Tawbah: there is none.
                1, 9 -> assertWithMessage("surah ${surah.number}").that(first).isEqualTo(raw)
                else -> {
                    assertWithMessage("surah ${surah.number}").that(first).isNotEqualTo(raw)
                    assertWithMessage("surah ${surah.number}").that(raw).endsWith(first)
                    assertWithMessage("surah ${surah.number}").that(first).isNotEmpty()
                }
            }
        }
        assertThat(uthmani.displayText(metadata.surah(2), 1)).isEqualTo("الٓمٓ")
        assertThat(simple.displayText(metadata.surah(112), 1)).isEqualTo("قل هو الله أحد")
        // An-Naml 27:30 has the Bismillah inside the ayah; it is never touched.
        assertThat(simple.displayText(metadata.surah(27), 30)).endsWith("بسم الله الرحمن الرحيم")
    }

    @Test
    fun `the adhkar file holds the whole book with its numbering`() {
        val chapters = AdhkarParser.parse(File(dir, "adhkar-hisn-al-muslim.tsv").readText())
        assertThat(chapters).hasSize(132)
        val numbers = chapters.flatMap { c -> c.adhkar.map { it.number } }
        assertThat(numbers).containsNoDuplicates()
        assertThat(numbers.toSet()).isEqualTo((1..267).toSet())
        chapters.forEach { c ->
            assertWithMessage("chapter ${c.id}").that(c.arabicTitle).isNotEmpty()
            assertWithMessage("chapter ${c.id}").that(c.englishTitle).isNotEmpty()
            c.adhkar.forEach { assertWithMessage("dhikr ${it.number}").that(it.arabic).isNotEmpty() }
        }
        val morning = chapters.first { it.id == 27 }
        assertThat(morning.arabicTitle).isEqualTo("أذكار الصباح والمساء")
        assertThat(morning.adhkar.first().number).isEqualTo(75)
        assertThat(morning.adhkar.first { it.number == 76 }.repeat).isEqualTo(3)
        assertThat(AdhkarParser.dailyChapterIds.all { id -> chapters.any { it.id == id } }).isTrue()
    }
}
