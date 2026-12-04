package com.noor.launcher.core.common.text

import com.noor.launcher.core.model.NumeralStyle

/** Converts ASCII digits for display according to the user's numeral preference. */
object Numerals {
    private const val EASTERN_ZERO = '٠'

    fun format(text: String, style: NumeralStyle): String = when (style) {
        NumeralStyle.WESTERN -> text
        NumeralStyle.EASTERN_ARABIC -> buildString(text.length) {
            for (c in text) append(if (c in '0'..'9') EASTERN_ZERO + (c - '0') else c)
        }
    }

    fun format(number: Number, style: NumeralStyle): String = format(number.toString(), style)
}
