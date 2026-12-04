package com.noor.launcher.core.islamic.quran

/**
 * The Quran as Tanzil publishes it (https://tanzil.net): the text files and `quran-data.xml`.
 *
 * NOOR ships the Tanzil files byte for byte (their terms forbid changes; `QuranAssetsTest` checks
 * the SHA-256 of each). Everything here only *reads* them. The one presentation choice is the
 * Bismillah: Tanzil writes it at the start of the first ayah of every surah except Al-Fatiha
 * (where it is ayah 1) and At-Tawbah (which has none); the reader shows it as a heading above the
 * surah, as printed mushafs do, and [QuranText.displayText] leaves it out of that ayah.
 */
enum class Revelation { MECCAN, MEDINAN }

data class Surah(
    /** 1..114. */
    val number: Int,
    val ayahCount: Int,
    /** Index of the surah's first ayah among all 6236 (0-based), from Tanzil's metadata. */
    val start: Int,
    val arabicName: String,
    val transliteratedName: String,
    val englishName: String,
    val revelation: Revelation,
    /** Order of revelation, as Tanzil's metadata gives it. */
    val revelationOrder: Int,
) {
    /** Every surah but At-Tawbah opens with the Bismillah; in Al-Fatiha it is ayah 1 itself. */
    val opensWithBismillahHeading: Boolean get() = number != 1 && number != 9
}

/** A position in the Quran: surah 1..114 and ayah 1..n. */
data class AyahRef(val surah: Int, val ayah: Int) : Comparable<AyahRef> {
    override fun compareTo(other: AyahRef): Int =
        if (surah != other.surah) surah.compareTo(other.surah) else ayah.compareTo(other.ayah)
}

data class Ayah(val ref: AyahRef, val text: String)

class QuranMetadata(
    val surahs: List<Surah>,
    /** Start of each juz (30). */
    val juzStarts: List<AyahRef>,
    /** Start of each quarter of a hizb (240; four quarters to a hizb, two hizbs to a juz). */
    val quarterStarts: List<AyahRef>,
    /** Start of each page of the Madani mushaf (604). */
    val pageStarts: List<AyahRef>,
) {
    init {
        require(surahs.size == SURAH_COUNT) { "expected $SURAH_COUNT surahs, got ${surahs.size}" }
        require(juzStarts.size == JUZ_COUNT) { "expected $JUZ_COUNT juz, got ${juzStarts.size}" }
    }

    val ayahCount: Int get() = surahs.sumOf { it.ayahCount }

    fun surah(number: Int): Surah = surahs[number - 1]

    fun isValid(ref: AyahRef): Boolean = ref.surah in 1..SURAH_COUNT && ref.ayah in 1..surah(ref.surah).ayahCount

    /** 1..30. */
    fun juzOf(ref: AyahRef): Int = indexOfLastStartAtOrBefore(juzStarts, ref) + 1

    /** 1..604. */
    fun pageOf(ref: AyahRef): Int = indexOfLastStartAtOrBefore(pageStarts, ref) + 1

    /** 1..60. */
    fun hizbOf(ref: AyahRef): Int = indexOfLastStartAtOrBefore(quarterStarts, ref) / 4 + 1

    /** The ayah after [ref], continuing into the next surah; null after the last ayah. */
    fun next(ref: AyahRef): AyahRef? = when {
        ref.ayah < surah(ref.surah).ayahCount -> AyahRef(ref.surah, ref.ayah + 1)
        ref.surah < SURAH_COUNT -> AyahRef(ref.surah + 1, 1)
        else -> null
    }

    /** 0..6235: the ayah's place in the whole Quran. */
    fun globalIndex(ref: AyahRef): Int = surah(ref.surah).start + ref.ayah - 1

    private fun indexOfLastStartAtOrBefore(starts: List<AyahRef>, ref: AyahRef): Int {
        var low = 0
        var high = starts.lastIndex
        var found = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (starts[mid] <= ref) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    companion object {
        const val SURAH_COUNT = 114
        const val JUZ_COUNT = 30
        const val AYAH_COUNT = 6236

        private val element = Regex("""<(sura|juz|quarter|page)\s([^>]*)/>""")
        private val attribute = Regex("""(\w+)="([^"]*)"""")

        /** Reads Tanzil's `quran-data.xml`. */
        fun parse(xml: String): QuranMetadata {
            val surahs = mutableListOf<Surah>()
            val juzs = mutableListOf<AyahRef>()
            val quarters = mutableListOf<AyahRef>()
            val pages = mutableListOf<AyahRef>()
            element.findAll(xml).forEach { match ->
                val attrs = attribute.findAll(match.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] }
                fun int(name: String) = attrs.getValue(name).toInt()
                when (match.groupValues[1]) {
                    "sura" -> surahs += Surah(
                        number = int("index"),
                        ayahCount = int("ayas"),
                        start = int("start"),
                        arabicName = attrs.getValue("name"),
                        transliteratedName = attrs.getValue("tname"),
                        englishName = attrs.getValue("ename"),
                        revelation = if (attrs["type"] == "Medinan") Revelation.MEDINAN else Revelation.MECCAN,
                        revelationOrder = int("order"),
                    )
                    "juz" -> juzs += AyahRef(int("sura"), int("aya"))
                    "quarter" -> quarters += AyahRef(int("sura"), int("aya"))
                    "page" -> pages += AyahRef(int("sura"), int("aya"))
                }
            }
            return QuranMetadata(surahs.sortedBy { it.number }, juzs, quarters, pages)
        }
    }
}

/**
 * The 6236 ayahs of one Tanzil text file (`sura|aya|text` per line; `#` lines are Tanzil's notice).
 */
class QuranText private constructor(private val lines: Array<String>) {

    val size: Int get() = lines.size

    /** The Bismillah as this file writes it: Al-Fatiha 1:1. */
    val bismillah: String get() = lines[0]

    private val bismillahLetters: List<String> = lines[0].split(' ').map(::letters)

    /** The ayah exactly as Tanzil writes it. */
    fun raw(globalIndex: Int): String = lines[globalIndex]

    /**
     * The ayah as the reader shows it: the first ayah of a surah without the Bismillah its heading
     * shows. The match is by letters, so the two surahs whose Bismillah carries an extra shadda in
     * the Uthmani file (95 and 97) are matched too.
     */
    fun displayText(surah: Surah, ayah: Int): String {
        val text = lines[surah.start + ayah - 1]
        if (ayah != 1 || !surah.opensWithBismillahHeading) return text
        var end = 0
        for (word in bismillahLetters) {
            val space = text.indexOf(' ', end)
            if (space < 0 || letters(text.substring(end, space)) != word) return text
            end = space + 1
        }
        return text.substring(end)
    }

    fun ayahs(surah: Surah): List<Ayah> =
        (1..surah.ayahCount).map { Ayah(AyahRef(surah.number, it), displayText(surah, it)) }

    companion object {
        /** A word's letters without its marks (harakat, shadda, small alef...). */
        private fun letters(word: String): String = word.filter(Char::isLetter)

        fun parse(text: String, expectedAyahs: Int = QuranMetadata.AYAH_COUNT): QuranText {
            val out = ArrayList<String>(expectedAyahs)
            text.lineSequence().forEach { line ->
                if (line.isBlank() || line.startsWith("#")) return@forEach
                val first = line.indexOf('|')
                val second = line.indexOf('|', first + 1)
                require(first > 0 && second > first) { "not a Tanzil line: ${line.take(40)}" }
                out += line.substring(second + 1)
            }
            require(out.size == expectedAyahs) { "expected $expectedAyahs ayahs, got ${out.size}" }
            return QuranText(out.toTypedArray())
        }
    }
}
