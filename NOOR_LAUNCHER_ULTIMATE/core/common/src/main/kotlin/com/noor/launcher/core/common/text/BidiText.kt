package com.noor.launcher.core.common.text

/** Keeps left-to-right runs, such as phone numbers, whole inside right-to-left text. */
object BidiText {
    private const val LEFT_TO_RIGHT_ISOLATE = '⁦'
    private const val POP_DIRECTIONAL_ISOLATE = '⁩'

    /**
     * [text] as one left-to-right run that does not affect the text around it. Without it, an
     * Arabic layout shows "+20 100 123 4567" as "4567 123 100 20+".
     */
    fun ltr(text: String): String = if (text.isEmpty()) text else "$LEFT_TO_RIGHT_ISOLATE$text$POP_DIRECTIONAL_ISOLATE"
}
