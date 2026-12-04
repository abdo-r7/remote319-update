package com.noor.launcher.core.ai.local

import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.islamic.quran.QuranMetadata

/**
 * Finds a surah by the name people use for it: its Arabic name with or without the article, its
 * transliteration however it is spelled ("Al-Baqara", "baqarah", "yasin") or its English name,
 * and the well-known other names of a few surahs ("ياسين", "تبارك", "عمّ").
 */
class SurahIndex(private val metadata: QuranMetadata) {

    private val byName: Map<String, Int> = buildMap {
        fun add(key: String, surah: Int) {
            if (key.isNotEmpty()) putIfAbsent(key, surah)
        }
        for (surah in metadata.surahs) {
            val arabic = arabicKey(surah.arabicName)
            add(arabic, surah.number)
            add(withoutArticle(arabic), surah.number)
            add(latinKey(surah.transliteratedName), surah.number)
            add(latinKey(surah.englishName), surah.number)
        }
        OTHER_NAMES.forEach { (name, surah) ->
            add(arabicKey(name), surah)
            add(withoutArticle(arabicKey(name)), surah)
        }
        LATIN_OTHER_NAMES.forEach { (name, surah) -> add(latinKey(name), surah) }
    }

    val count: Int get() = metadata.surahs.size

    fun ayahCount(surah: Int): Int = metadata.surah(surah).ayahCount

    fun arabicName(surah: Int): String = metadata.surah(surah).arabicName

    fun latinName(surah: Int): String = metadata.surah(surah).transliteratedName

    fun isValid(surah: Int, ayah: Int): Boolean = surah in 1..count && ayah in 1..ayahCount(surah)

    /** The surah [name] names, or null. A number names the surah with that number. */
    fun find(name: String): Int? {
        val clean = ArabicText.normalize(name).trim()
        if (clean.isEmpty()) return null
        clean.toIntOrNull()?.let { return it.takeIf { n -> n in 1..count } }
        val arabic = arabicKey(clean)
        val latin = latinKey(clean)
        return byName[arabic] ?: byName[withoutArticle(arabic)] ?: byName[latin]
            // "albaqara", written without a space after the article.
            ?: latin.takeIf { it.length > 4 && it.startsWith("al") }?.let { byName[it.substring(2)] }
    }

    companion object {
        /** Surahs better known by another name than Tanzil's. */
        private val OTHER_NAMES = listOf(
            "ياسين" to 36,
            "تبارك" to 67,
            "عم" to 78,
            "عم يتساءلون" to 78,
            "براءة" to 9,
            "بني إسرائيل" to 17,
            "المؤمن" to 40,
            "حم السجدة" to 41,
            "الدهر" to 76,
            "أم الكتاب" to 1,
            "الحمد" to 1,
        )

        /** Latin spellings Tanzil's transliteration doesn't reach ("Al Imran" for "Aal-i-Imraan"). */
        private val LATIN_OTHER_NAMES = listOf(
            "Al Imran" to 3,
            "Ali Imran" to 3,
            "Tabarak" to 67,
            "Amma" to 78,
        )

        /** Normalised Arabic without spaces: "آل عمران" and "ال عمران" are one name. */
        private fun arabicKey(name: String): String = ArabicText.normalize(name).replace(" ", "")

        private fun withoutArticle(key: String): String =
            if (key.length > 3 && key.startsWith("ال")) key.substring(2) else key

        /**
         * Latin spellings in one form: lower case letters only, without "al-"/"the", the long
         * vowels shortened and a final "h" dropped ("Al-Faatiha", "fatihah" and "al fatiha" all
         * read "fatiha"; "Yaseen" and "yasin" both "yasin").
         */
        internal fun latinKey(name: String): String {
            var s = name.lowercase().trim()
            if (s.none { it in 'a'..'z' }) return ""
            s = s.replace(Regex("""^(the\s+|a[lnrstdz]h?[\s\-'’]+)"""), "")
            s = s.filter { it in 'a'..'z' }
            s = s.replace("ee", "i").replace("oo", "u").replace("ou", "u")
            s = s.replace(Regex("""(.)\1+"""), "$1")
            if (s.length > 3 && s.endsWith("h")) s = s.dropLast(1)
            return s
        }
    }
}
