package th.lotto.core

/** Which published numbers a frequency table counts. */
enum class StatKind(val digits: Int, val labelTh: String) {
    /** The LAST2 prize number of each draw (1 sample per draw, 100 possible values). */
    LAST2(2, "เลขท้าย 2 ตัว"),

    /** The two BACK3 prize numbers of each draw (2 samples per draw, 1000 possible values). */
    BACK3(3, "เลขท้าย 3 ตัว"),

    /** The two FRONT3 prize numbers of each draw (2 samples per draw, 1000 possible values). */
    FRONT3(3, "เลขหน้า 3 ตัว"),
}

/** How often [number] was drawn; [lastSeen] is the most recent draw date it appeared in (null when count = 0). */
data class FrequencyEntry(
    val number: String,
    val count: Int,
    val lastSeen: DrawDate? = null,
)

/**
 * Frequency of drawn numbers of one [kind] over [drawCount] draws.
 * [entries] holds only numbers with count > 0, sorted by count descending, then number ascending.
 */
data class FrequencyTable(
    val kind: StatKind,
    val drawCount: Int,
    /** Total numbers counted (drawCount for LAST2, about 2 * drawCount for the 3-digit kinds). */
    val totalSamples: Int,
    val entries: List<FrequencyEntry>,
) {
    /** Count for [number], 0 when it never appeared. */
    fun countOf(number: String): Int = entries.firstOrNull { it.number == number }?.count ?: 0
}

/** Historical appearances of one ticket's endings. Entertainment only - see [HistoryStats.DISCLAIMER_TH]. */
data class TicketHistory(
    val number: String,
    val drawCount: Int,
    /** Times the ticket's last 2 digits were the LAST2 prize. */
    val last2Count: Int,
    /** Times the ticket's last 3 digits were a BACK3 prize. */
    val back3Count: Int,
    /** Times the ticket's first 3 digits were a FRONT3 prize. */
    val front3Count: Int,
)

/**
 * Descriptive statistics over past draws. HONESTY: past frequency says nothing about future draws;
 * every UI surface showing these numbers must show [DISCLAIMER_TH] next to them.
 */
object HistoryStats {
    /** Mandatory label for every historical statistic. */
    const val DISCLAIMER_TH: String = "สถิติย้อนหลัง เพื่อความบันเทิง ไม่ได้เพิ่มโอกาสถูก"

    /** Frequency table of [kind] over [draws] (duplicate draw dates are counted once). */
    fun frequency(draws: List<DrawResult>, kind: StatKind): FrequencyTable {
        val unique = distinctByDate(draws)
        val counts = HashMap<String, Int>()
        val lastSeen = HashMap<String, DrawDate>()
        var total = 0
        for (draw in unique) {
            for (number in samples(draw, kind)) {
                total++
                counts[number] = (counts[number] ?: 0) + 1
                val prev = lastSeen[number]
                if (prev == null || draw.date > prev) lastSeen[number] = draw.date
            }
        }
        val entries = counts.map { (number, count) -> FrequencyEntry(number, count, lastSeen[number]) }
            .sortedWith(compareByDescending<FrequencyEntry> { it.count }.thenBy { it.number })
        return FrequencyTable(kind, unique.size, total, entries)
    }

    /** The [n] most frequent entries of [frequency]. */
    fun top(draws: List<DrawResult>, kind: StatKind, n: Int = 10): List<FrequencyEntry> = frequency(draws, kind).entries.take(n.coerceAtLeast(0))

    /**
     * How often each digit 0-9 appeared at each position of the drawn numbers of [kind]:
     * result[position][digit], position 0 = leftmost; size = kind.digits x 10.
     */
    fun digitFrequency(draws: List<DrawResult>, kind: StatKind): List<List<Int>> {
        val table = List(kind.digits) { IntArray(10) }
        for (draw in distinctByDate(draws)) {
            for (number in samples(draw, kind)) {
                for ((position, c) in number.withIndex()) table[position][c - '0']++
            }
        }
        return table.map { it.toList() }
    }

    /**
     * Historical appearances of the endings of the 6-digit ticket [number].
     * @throws IllegalArgumentException when [number] is not exactly 6 ASCII digits.
     */
    fun ticketHistory(number: String, draws: List<DrawResult>): TicketHistory {
        require(PrizeChecker.isValidTicketNumber(number)) { "Ticket number must be exactly 6 ASCII digits" }
        val unique = distinctByDate(draws)
        val last2 = number.takeLast(2)
        val back3 = number.takeLast(3)
        val front3 = number.take(3)
        return TicketHistory(
            number = number,
            drawCount = unique.size,
            last2Count = unique.sumOf { d -> samples(d, StatKind.LAST2).count { it == last2 } },
            back3Count = unique.sumOf { d -> samples(d, StatKind.BACK3).count { it == back3 } },
            front3Count = unique.sumOf { d -> samples(d, StatKind.FRONT3).count { it == front3 } },
        )
    }

    /** First draw of each date wins; order is kept. */
    private fun distinctByDate(draws: List<DrawResult>): List<DrawResult> = draws.distinctBy { it.date }

    /** Well-formed published numbers of [kind] in [draw] (malformed entries of a partial draw are skipped). */
    private fun samples(draw: DrawResult, kind: StatKind): List<String> {
        val raw = when (kind) {
            StatKind.LAST2 -> listOf(draw.last2)
            StatKind.BACK3 -> draw.back3
            StatKind.FRONT3 -> draw.front3
        }
        return raw.filter { Digits.isDigits(it, kind.digits) }
    }
}
