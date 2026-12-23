package th.lotto.core

/**
 * Candidate draw dates. Draws are nominally on the 1st and 16th of every month, but individual draws are
 * shifted for holidays (e.g. 1 Jan -> 30 Dec of the previous year or 2 Jan, 1 May -> 2 May, 16 Jan -> 17 Jan).
 * Nothing here is authoritative: the repository must treat "no result for this date" as a normal outcome.
 */
object DrawDates {

    /**
     * The [count] most recent NOMINAL draw dates (1st / 16th) that are on or before [today], newest first.
     * Example: today = 2025-12-23, count = 3 -> [2025-12-16, 2025-12-01, 2025-11-16].
     */
    fun candidates(today: DrawDate, count: Int): List<DrawDate> {
        if (count <= 0) return emptyList()
        val result = ArrayList<DrawDate>(count)
        var current = DrawDate(today.year, today.month, if (today.day >= 16) 16 else 1)
        repeat(count) {
            result.add(current)
            current = previousNominal(current)
        }
        return result
    }

    /**
     * Other dates to try, in order, when the nominal date [nominal] has no result:
     *  - 1 Jan  -> 30 Dec and 31 Dec of the previous year, then 2 Jan;
     *  - 16 Jan -> 17 Jan;
     *  - 1 May  -> 2 May;
     *  - any other 1st/16th -> the next day, then the previous day.
     * Never contains [nominal] itself.
     */
    fun alternates(nominal: DrawDate): List<DrawDate> = when {
        nominal.month == 1 && nominal.day == 1 -> listOf(
            DrawDate(nominal.year - 1, 12, 30),
            DrawDate(nominal.year - 1, 12, 31),
            DrawDate(nominal.year, 1, 2),
        )
        nominal.month == 1 && nominal.day == 16 -> listOf(DrawDate(nominal.year, 1, 17))
        nominal.month == 5 && nominal.day == 1 -> listOf(DrawDate(nominal.year, 5, 2))
        else -> listOf(nominal.plusDays(1), nominal.plusDays(-1))
    }

    /** The nominal draw date strictly before [date] (e.g. 2025-12-16 -> 2025-12-01, 2025-12-01 -> 2025-11-16). */
    fun previousNominal(date: DrawDate): DrawDate = when {
        date.day > 16 -> DrawDate(date.year, date.month, 16)
        date.day > 1 -> DrawDate(date.year, date.month, 1)
        date.month > 1 -> DrawDate(date.year, date.month - 1, 16)
        else -> DrawDate(date.year - 1, 12, 16)
    }

    /**
     * The nominal draw date strictly after [date] (e.g. 2025-12-15 -> 2025-12-16, 2025-12-16 -> 2026-01-01).
     * Needed because a draw can be moved EARLIER than its nominal date (the 1 Jan draw is usually held on
     * 30 Dec): on 30/31 Dec that draw is only reachable through alternates(nextNominal(today)).
     */
    fun nextNominal(date: DrawDate): DrawDate = when {
        date.day < 16 -> DrawDate(date.year, date.month, 16)
        date.month < 12 -> DrawDate(date.year, date.month + 1, 1)
        else -> DrawDate(date.year + 1, 1, 1)
    }

    /** True when [date] is a 1st or a 16th. */
    fun isNominal(date: DrawDate): Boolean = date.day == 1 || date.day == 16
}
