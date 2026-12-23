package th.lotto.core

/** Thai / Buddhist-era date text. */
object ThaiDate {
    /** Index 0 = January. */
    val MONTHS_FULL: List<String> = listOf(
        "มกราคม", "กุมภาพันธ์", "มีนาคม", "เมษายน", "พฤษภาคม", "มิถุนายน",
        "กรกฎาคม", "สิงหาคม", "กันยายน", "ตุลาคม", "พฤศจิกายน", "ธันวาคม",
    )

    /** Index 0 = January. */
    val MONTHS_SHORT: List<String> = listOf(
        "ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.",
        "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.",
    )

    /** DrawDate(2025, 12, 16) -> "16 ธันวาคม 2568" (no leading zero on the day, ASCII digits). */
    fun format(date: DrawDate): String = "${date.day} ${MONTHS_FULL[date.month - 1]} ${date.buddhistYear}"

    /** DrawDate(2025, 12, 16) -> "16 ธ.ค. 68" (2-digit Buddhist-era year). */
    fun formatShort(date: DrawDate): String = "${date.day} ${MONTHS_SHORT[date.month - 1]} " + (date.buddhistYear % 100).toString().padStart(2, '0')

    /** "งวดวันที่ 16 ธันวาคม 2568". */
    fun formatDrawTitle(date: DrawDate): String = "งวดวันที่ " + format(date)

    /**
     * Parses "16 ธันวาคม 2568", "16 ธ.ค. 2568", "1 มกราคม 2569" (also with Thai digits and extra whitespace or a
     * leading "งวดวันที่"). A year >= 2400 is Buddhist era, otherwise CE. Returns null when not parseable/valid.
     * A 2-digit year is read as Buddhist era 25xx, so [formatShort] output ("16 ธ.ค. 68") round-trips.
     */
    fun parse(text: String): DrawDate? {
        val ascii = Digits.toAscii(text)
        var from = 0
        while (from < ascii.length) {
            val m = DATE_PATTERN.find(ascii, from) ?: return null
            parseMatch(m)?.let { return it }
            // e.g. "รางวัลที่ 1 งวด 16 ธันวาคม 2568": the first number is not the day, try the next one.
            from = m.range.first + 1
        }
        return null
    }

    private fun parseMatch(m: MatchResult): DrawDate? {
        val day = m.groupValues[1].toInt()
        val month = monthOf(m.groupValues[2]) ?: return null
        val yearText = m.groupValues[3]
        var year = yearText.toInt()
        if (yearText.length == 2) year += 2500 - 543 else if (year >= 2400) year -= 543
        return if (DrawDate.isValid(year, month, day)) DrawDate(year, month, day) else null
    }

    private val DATE_PATTERN = Regex("""(?<!\d)(\d{1,2})\s*([^\d]+?)\s*(\d{4}|\d{2})(?!\d)""")

    /** 1-based month for a full or abbreviated Thai month name (dots/spaces optional, "พ.ศ." tolerated). */
    private fun monthOf(raw: String): Int? {
        val token = raw.replace("พ.ศ.", "").replace("พ.ศ", "").replace("ค.ศ.", "")
            .filter { !it.isWhitespace() && it != '.' && it != ',' }
        if (token.isEmpty()) return null
        val full = MONTHS_FULL.indexOf(token)
        if (full >= 0) return full + 1
        val short = MONTHS_SHORT.indexOfFirst { it.replace(".", "") == token }
        return if (short >= 0) short + 1 else null
    }
}
