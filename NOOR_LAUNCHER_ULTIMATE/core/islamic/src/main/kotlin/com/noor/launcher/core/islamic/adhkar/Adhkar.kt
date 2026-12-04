package com.noor.launcher.core.islamic.adhkar

/**
 * Adhkar from *Hisn al-Muslim* (Sa'id ibn Ali ibn Wahf al-Qahtani), as its official site publishes
 * them (https://www.hisnmuslim.com/api). [Dhikr.number] is the dhikr's number in the book, so each
 * text can be checked against the printed edition. NOOR adds no text of its own.
 */
data class Dhikr(
    /** The dhikr's number in Hisn al-Muslim (1..267). */
    val number: Int,
    /** How many times the book says to repeat it (1 when it says nothing). */
    val repeat: Int,
    val arabic: String,
    val transliteration: String,
    val translation: String,
)

data class AdhkarChapter(
    val id: Int,
    val arabicTitle: String,
    val englishTitle: String,
    val adhkar: List<Dhikr>,
)

object AdhkarParser {

    /** Reads `adhkar-hisn-al-muslim.tsv` (built by tools/islamic/build_adhkar.py). */
    fun parse(text: String): List<AdhkarChapter> {
        val chapters = mutableListOf<AdhkarChapter>()
        var current: AdhkarChapter? = null
        val items = mutableListOf<Dhikr>()
        fun close() {
            current?.let { chapters += it.copy(adhkar = items.toList()) }
            items.clear()
        }
        text.lineSequence().forEach { line ->
            if (line.isBlank() || line.startsWith("#")) return@forEach
            val f = line.split('\t')
            when (f[0]) {
                "C" -> {
                    close()
                    current = AdhkarChapter(f[1].toInt(), f[2], f[3], emptyList())
                }
                "D" -> {
                    checkNotNull(current) { "dhikr before any chapter" }
                    items += Dhikr(f[1].toInt(), f[2].toInt().coerceAtLeast(1), f[3], f.getOrElse(4) { "" }, f.getOrElse(5) { "" })
                }
                else -> error("unknown record ${f[0]}")
            }
        }
        close()
        return chapters
    }

    /**
     * The chapters shown first: the daily ones. Ids are the book's chapters: morning and evening,
     * sleep, waking up, after prayer, leaving and entering the home, going to and entering the
     * mosque, the adhan, before and after eating, travel, and seeking forgiveness.
     */
    val dailyChapterIds: List<Int> = listOf(27, 28, 1, 25, 10, 11, 12, 13, 15, 69, 70, 96, 129)
}
