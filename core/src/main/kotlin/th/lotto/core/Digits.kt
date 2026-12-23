package th.lotto.core

/** Digit helpers shared inside :core (ASCII only output, locale independent). */
internal object Digits {
    private const val THAI_ZERO = '\u0E50'
    private const val THAI_NINE = '\u0E59'

    /** Replaces Thai digits (U+0E50..U+0E59) with ASCII digits; everything else is left untouched. */
    fun toAscii(text: String): String {
        if (text.none { it in THAI_ZERO..THAI_NINE }) return text
        val sb = StringBuilder(text.length)
        for (c in text) sb.append(if (c in THAI_ZERO..THAI_NINE) '0' + (c - THAI_ZERO) else c)
        return sb.toString()
    }

    fun isAsciiDigit(c: Char): Boolean = c in '0'..'9'

    /** True when [text] is exactly [length] ASCII digits. */
    fun isDigits(text: String, length: Int): Boolean = text.length == length && text.all { it in '0'..'9' }
}
