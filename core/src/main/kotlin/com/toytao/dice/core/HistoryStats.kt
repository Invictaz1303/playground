package com.toytao.dice.core

/**
 * Aggregate statistics over past rolls.
 *
 * @property count          number of rolls
 * @property totalDice      number of individual dice rolled (dropped dice included)
 * @property averageTotal   mean of [RollResult.total]; 0.0 when empty
 * @property minTotal       smallest total, null when empty
 * @property maxTotal       largest total, null when empty
 * @property faceFrequency  per die type: face value -> times shown (dropped dice included).
 *                          Every face of a seen type is present (0 when never shown), ascending.
 * @property averageLuck    mean of [Probability.luck] over rolls where it is computable, null if none
 */
data class HistoryStats(
    val count: Int,
    val totalDice: Int,
    val averageTotal: Double,
    val minTotal: Int?,
    val maxTotal: Int?,
    val faceFrequency: Map<DieType, Map<Int, Int>>,
    val averageLuck: Double?,
) {
    /** How many dice of [type] were rolled. */
    fun diceCount(type: DieType): Int = faceFrequency[type]?.values?.sum() ?: 0

    /** Mean face value of [type], null when never rolled. */
    fun averageFace(type: DieType): Double? {
        val freq = faceFrequency[type] ?: return null
        val n = freq.values.sum()
        if (n == 0) return null
        return freq.entries.sumOf { it.key.toDouble() * it.value } / n
    }

    /** The face of [type] shown most often (smallest on ties), null when never rolled. */
    fun mostFrequentFace(type: DieType): Int? {
        val freq = faceFrequency[type] ?: return null
        if (freq.values.all { it == 0 }) return null
        return freq.entries.maxByOrNull { it.value }?.key
    }

    companion object {
        val EMPTY = HistoryStats(0, 0, 0.0, null, null, emptyMap(), null)

        /**
         * Computes statistics for [results].
         * @param includeLuck set false to skip the (cached per pool) probability computation.
         */
        fun from(results: List<RollResult>, includeLuck: Boolean = true): HistoryStats {
            if (results.isEmpty()) return EMPTY
            val freq = LinkedHashMap<DieType, MutableMap<Int, Int>>()
            var dice = 0
            for (r in results) {
                for (d in r.dice) {
                    val m = freq.getOrPut(d.type) {
                        LinkedHashMap<Int, Int>().also { map -> for (f in d.type.faces) map[f] = 0 }
                    }
                    m[d.value] = (m[d.value] ?: 0) + 1
                    dice++
                }
            }
            var luck: Double? = null
            if (includeLuck) {
                val cache = HashMap<DicePool, Distribution?>()
                val lucks = results.mapNotNull { r ->
                    if (r.pool.isEmpty) null
                    else cache.getOrPut(r.pool) { Probability.distribution(r.pool) }?.luck(r.total)
                }
                if (lucks.isNotEmpty()) luck = lucks.average()
            }
            return HistoryStats(
                count = results.size,
                totalDice = dice,
                averageTotal = results.sumOf { it.total.toDouble() } / results.size,
                minTotal = results.minOf { it.total },
                maxTotal = results.maxOf { it.total },
                faceFrequency = freq,
                averageLuck = luck,
            )
        }
    }
}
