package com.noor.launcher.core.common.text

import java.text.Normalizer
import java.util.Locale

/**
 * Text normalisation for search in Arabic and Latin scripts.
 *
 * Arabic: removes tashkeel, Quranic annotation marks and tatweel; unifies alef/hamza/ya/ta-marbuta
 * forms and Persian letter variants; converts Eastern-Arabic and Persian digits to ASCII.
 * Latin: lower-cases and strips accents. Whitespace is collapsed.
 */
object ArabicText {

    fun normalize(input: CharSequence): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        var lastWasSpace = true
        for (c in decomposed) {
            val mapped: Char? = when {
                isArabicDiacritic(c) || c == TATWEEL -> null
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> null
                c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> 'ا'
                c == 'ى' || c == 'ی' || c == 'ئ' -> 'ي'
                c == 'ؤ' -> 'و'
                c == 'ة' -> 'ه'
                c == 'ک' -> 'ك'
                c in '٠'..'٩' -> '0' + (c - '٠')
                c in '۰'..'۹' -> '0' + (c - '۰')
                c.isWhitespace() || c == '_' || c == '-' || c == '.' -> ' '
                else -> c.lowercaseChar()
            }
            if (mapped == null) continue
            if (mapped == ' ') {
                if (!lastWasSpace) out.append(' ')
                lastWasSpace = true
            } else {
                out.append(mapped)
                lastWasSpace = false
            }
        }
        return out.toString().trimEnd().lowercase(Locale.ROOT)
    }

    private const val TATWEEL = 'ـ'

    private fun isArabicDiacritic(c: Char): Boolean =
        c in 'ً'..'ٟ' || c == 'ٰ' || c in 'ۖ'..'ۭ' || c in 'ؐ'..'ؚ'
}
