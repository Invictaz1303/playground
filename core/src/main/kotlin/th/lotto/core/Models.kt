package th.lotto.core

import kotlinx.serialization.Serializable

/**
 * A calendar date in the Gregorian calendar (year is CE, e.g. 2025; the Buddhist-era year is +543).
 * Plain value type so that :core does not need java.time (app minSdk is 24, no desugaring).
 */
@Serializable
data class DrawDate(val year: Int, val month: Int, val day: Int) : Comparable<DrawDate> {

    /** Buddhist-era year, e.g. 2568 for 2025. */
    val buddhistYear: Int get() = year + 543

    /** ISO form "2025-12-16". Also used as the cache key / file name stem. */
    val iso: String
        get() = year.toString().padStart(4, '0') + "-" +
            month.toString().padStart(2, '0') + "-" +
            day.toString().padStart(2, '0')

    /** Rayriffy API draw id: ddMMyyyy with the Buddhist-era year, e.g. "16122568". */
    val rayriffyId: String
        get() = day.toString().padStart(2, '0') +
            month.toString().padStart(2, '0') +
            buddhistYear.toString().padStart(4, '0')

    /** Days since 1970-01-01 (proleptic Gregorian). */
    fun toEpochDay(): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = Math.floorDiv(y, 400L)
        val yoe = y - era * 400
        val mp = (month + 9) % 12
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun plusDays(days: Int): DrawDate = fromEpochDay(toEpochDay() + days)

    override fun compareTo(other: DrawDate): Int =
        compareValuesBy(this, other, DrawDate::year, DrawDate::month, DrawDate::day)

    override fun toString(): String = iso

    companion object {
        fun fromEpochDay(epochDay: Long): DrawDate {
            val z = epochDay + 719468
            val era = Math.floorDiv(z, 146097L)
            val doe = z - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
            val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
            val y = (yoe + era * 400 + (if (m <= 2) 1 else 0)).toInt()
            return DrawDate(y, m, d)
        }

        fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (isLeapYear(year)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

        fun isValid(year: Int, month: Int, day: Int): Boolean =
            year in 1900..2600 && month in 1..12 && day in 1..daysInMonth(year, month)

        /**
         * Parses "2025-12-16" (anything after the first 10 chars, e.g. a time part, is ignored).
         * A Buddhist-era year (>= 2400) is converted to CE. Returns null when not a valid date.
         */
        fun parseIso(text: String): DrawDate? {
            val m = Regex("""^\s*(\d{4})-(\d{1,2})-(\d{1,2})""").find(text) ?: return null
            var y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val d = m.groupValues[3].toInt()
            if (y >= 2400) y -= 543
            return if (isValid(y, mo, d)) DrawDate(y, mo, d) else null
        }
    }
}

/**
 * Prize tiers of the Thai Government Lottery. One draw covers the 1,000,000 numbers 000000-999999.
 *
 * @property labelTh Thai display name.
 * @property amountBaht prize per winning ticket.
 * @property numbersDrawn how many winning numbers this tier has per draw.
 * @property digits length of a winning number: 6 = whole ticket, 3 or 2 = prefix/suffix match.
 */
enum class PrizeTier(
    val labelTh: String,
    val amountBaht: Long,
    val numbersDrawn: Int,
    val digits: Int,
) {
    FIRST("รางวัลที่ 1", 6_000_000, 1, 6),
    NEAR_FIRST("รางวัลข้างเคียงรางวัลที่ 1", 100_000, 2, 6),
    SECOND("รางวัลที่ 2", 200_000, 5, 6),
    THIRD("รางวัลที่ 3", 80_000, 10, 6),
    FOURTH("รางวัลที่ 4", 40_000, 50, 6),
    FIFTH("รางวัลที่ 5", 20_000, 100, 6),
    FRONT3("รางวัลเลขหน้า 3 ตัว", 4_000, 2, 3),
    BACK3("รางวัลเลขท้าย 3 ตัว", 4_000, 2, 3),
    LAST2("รางวัลเลขท้าย 2 ตัว", 2_000, 1, 2);

    /** Number of the 1,000,000 ticket numbers that win this tier in one draw (1, 2, 5, 10, 50, 100, 2000, 2000, 10000). */
    val winningTicketsPerDraw: Int
        get() {
            var n = numbersDrawn
            repeat(6 - digits) { n *= 10 }
            return n
        }
}

/**
 * Official results of one draw. All numbers are digit strings with leading zeros kept:
 * 6 digits for [first]..[fifth], 3 for [front3]/[back3], 2 for [last2].
 * [nearFirst] is first-1 and first+1 as published (wraps 000000 <-> 999999).
 * [source] is "glo" or "rayriffy" (informational).
 */
@Serializable
data class DrawResult(
    val date: DrawDate,
    val first: String,
    val nearFirst: List<String> = emptyList(),
    val second: List<String> = emptyList(),
    val third: List<String> = emptyList(),
    val fourth: List<String> = emptyList(),
    val fifth: List<String> = emptyList(),
    val front3: List<String> = emptyList(),
    val back3: List<String> = emptyList(),
    val last2: String,
    val source: String = "",
) {
    /** Winning numbers of [tier] in published order. */
    fun numbers(tier: PrizeTier): List<String> = when (tier) {
        PrizeTier.FIRST -> listOf(first)
        PrizeTier.NEAR_FIRST -> nearFirst
        PrizeTier.SECOND -> second
        PrizeTier.THIRD -> third
        PrizeTier.FOURTH -> fourth
        PrizeTier.FIFTH -> fifth
        PrizeTier.FRONT3 -> front3
        PrizeTier.BACK3 -> back3
        PrizeTier.LAST2 -> listOf(last2)
    }

    /** True when every tier has its full set of well-formed numbers (a draw still in progress is incomplete). */
    val isComplete: Boolean
        get() = PrizeTier.entries.all { tier ->
            val list = numbers(tier)
            list.size == tier.numbersDrawn && list.all { n -> n.length == tier.digits && n.all { it in '0'..'9' } }
        }
}

/** One prize won by a ticket: [matchedNumber] is the published winning number (6, 3 or 2 digits) that matched. */
@Serializable
data class PrizeHit(
    val tier: PrizeTier,
    val matchedNumber: String,
    val amountBaht: Long,
)

/** Result of checking one 6-digit ticket [number] against the draw of [drawDate]. A ticket can win several prizes. */
@Serializable
data class CheckResult(
    val number: String,
    val drawDate: DrawDate,
    val hits: List<PrizeHit>,
) {
    val isWinner: Boolean get() = hits.isNotEmpty()
    val totalBaht: Long get() = hits.sumOf { it.amountBaht }
}

/** Pixel rectangle of recognised text inside the scanned image. */
@Serializable
data class OcrBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

/** One recognised text line. [confidence] is 0..1 when the OCR engine reports it, else null. */
data class OcrLine(
    val text: String,
    val box: OcrBox? = null,
    val confidence: Float? = null,
)

/** One recognised text block (paragraph). [lines] may be empty, in which case [text] is split on newlines. */
data class OcrBlock(
    val text: String,
    val lines: List<OcrLine> = emptyList(),
    val box: OcrBox? = null,
)

/**
 * A 6-digit ticket number found on a scanned vendor panel.
 *
 * @property number exactly 6 ASCII digits.
 * @property confidence 0..1 heuristic confidence that this is a real ticket number and was read correctly.
 * @property occurrences how many times it was seen in the image (the number is printed more than once on a ticket).
 * @property box location of the best occurrence, if known.
 * @property edited true once the user has corrected it by hand (UI sets this; confidence then becomes 1).
 */
@Serializable
data class PanelTicket(
    val number: String,
    val confidence: Float,
    val occurrences: Int = 1,
    val box: OcrBox? = null,
    val edited: Boolean = false,
) {
    val isLowConfidence: Boolean get() = confidence < LOW_CONFIDENCE_THRESHOLD

    companion object {
        /** Tickets below this confidence should be highlighted for the user to verify. */
        const val LOW_CONFIDENCE_THRESHOLD: Float = 0.6f
    }
}

/** Thrown by the result parsers when a payload cannot be turned into a [DrawResult]. */
class LotteryParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
