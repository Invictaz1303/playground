package com.toytao.dice.core

import kotlin.math.sqrt

/**
 * Exact probability distribution of a pool's total (modifier included).
 * Totals outside [min]..[max] have probability 0.
 */
class Distribution internal constructor(val min: Int, private val p: DoubleArray) {
    val max: Int get() = min + p.size - 1

    /** Expected value of the total. */
    val mean: Double = p.indices.sumOf { (min + it) * p[it] }

    val variance: Double = p.indices.sumOf { (min + it - mean) * (min + it - mean) * p[it] }

    val standardDeviation: Double get() = sqrt(variance)

    /** The most likely total (the smallest one on ties). */
    val mode: Int get() = min + p.indices.maxByOrNull { p[it] }!!

    /** P(total == [total]). */
    fun probabilityOf(total: Int): Double = if (total in min..max) p[total - min] else 0.0

    /** P(total <= [total]). */
    fun probabilityAtMost(total: Int): Double = when {
        total < min -> 0.0
        total >= max -> 1.0
        else -> (0..total - min).sumOf { p[it] }.coerceIn(0.0, 1.0)
    }

    /** P(total >= [total]). */
    fun probabilityAtLeast(total: Int): Double = when {
        total <= min -> 1.0
        total > max -> 0.0
        else -> (total - min until p.size).sumOf { p[it] }.coerceIn(0.0, 1.0)
    }

    /**
     * "Luck" of [total] as a mid-rank percentile in 0.0..1.0:
     * P(X < total) + P(X == total) / 2. 0.5 is perfectly average, near 1.0 is very lucky (high).
     */
    fun luck(total: Int): Double =
        (probabilityAtMost(total - 1) + probabilityOf(total) / 2).coerceIn(0.0, 1.0)

    /** (total, probability) for every total in [min]..[max], ascending. */
    fun entries(): List<Pair<Int, Double>> = p.indices.map { (min + it) to p[it] }

    /** Probabilities for [min]..[max] as a fresh array (index 0 = [min]). */
    fun toArray(): DoubleArray = p.copyOf()
}

/** Exact statistics for dice pools. */
object Probability {
    /** Upper bound on elementary operations before [distribution] gives up and returns null. */
    private const val WORK_LIMIT = 30_000_000L

    /** Smallest possible total (modifier included). */
    fun min(pool: DicePool): Int = pool.minTotal

    /** Largest possible total (modifier included). */
    fun max(pool: DicePool): Int = pool.maxTotal

    /**
     * Exact distribution of the total of [pool], honouring keep-highest / lowest and the modifier.
     * Returns null when the pool is too large to compute quickly. An empty pool yields a
     * single-point distribution at the modifier.
     */
    fun distribution(pool: DicePool): Distribution? {
        var acc = doubleArrayOf(1.0)
        var min = pool.modifier
        for (group in pool.groups) {
            val (gMin, gp) = groupDistribution(group) ?: return null
            if (acc.size.toLong() * gp.size > WORK_LIMIT) return null
            acc = convolve(acc, gp)
            min += gMin
        }
        return Distribution(min, acc)
    }

    /**
     * Expected total of [pool]. Closed form without keep rules; otherwise derived from
     * [distribution] (null if that is too large).
     */
    fun expectedValue(pool: DicePool): Double? {
        if (pool.groups.none { it.keep != null && it.keep.count < it.count }) {
            return pool.groups.sumOf { it.count * (it.type.minValue + it.type.maxValue) / 2.0 } + pool.modifier
        }
        return distribution(pool)?.mean
    }

    /** Mid-rank percentile (0.0..1.0) of [total] for [pool], see [Distribution.luck]. Null if too large. */
    fun luck(pool: DicePool, total: Int): Double? = distribution(pool)?.luck(total)

    /** Convenience: luck of an actual roll. */
    fun luck(result: RollResult): Double? = luck(result.pool, result.total)

    // ---- internals ----

    private fun convolve(a: DoubleArray, b: DoubleArray): DoubleArray {
        val out = DoubleArray(a.size + b.size - 1)
        for (i in a.indices) {
            val ai = a[i]
            if (ai == 0.0) continue
            for (j in b.indices) out[i + j] += ai * b[j]
        }
        return out
    }

    /** (minimum total, probabilities) for one group. */
    private fun groupDistribution(group: DiceGroup): Pair<Int, DoubleArray>? {
        val keep = group.keep
        return if (keep == null || keep.count >= group.count) {
            group.count * group.type.minValue to sumOfUniform(group.count, group.type.sides)
        } else {
            keepDistribution(group.count, group.type.sides, keep, group.type.minValue)
        }
    }

    /** Distribution of the sum of [n] dice with faces 0..sides-1, via sliding-window convolution. */
    private fun sumOfUniform(n: Int, sides: Int): DoubleArray {
        var cur = doubleArrayOf(1.0)
        val inv = 1.0 / sides
        repeat(n) {
            val next = DoubleArray(cur.size + sides - 1)
            var window = 0.0
            for (t in next.indices) {
                if (t < cur.size) window += cur[t]
                if (t - sides >= 0) window -= cur[t - sides]
                next[t] = (if (window < 0.0) 0.0 else window) * inv
            }
            // The sum is symmetric; the lower half is free of cancellation error, so mirror it.
            for (t in 0 until next.size / 2) next[next.size - 1 - t] = next[t]
            cur = next
        }
        return cur
    }

    /**
     * Sum of the [keep].count highest (or lowest) of [n] dice with [sides] faces.
     * DP over faces from the highest down: state = (dice already placed, sum of kept face indices).
     */
    private fun keepDistribution(n: Int, sides: Int, keep: Keep, minValue: Int): Pair<Int, DoubleArray>? {
        val k = keep.count
        val maxSum = k * sides // kept face indices are 1..sides
        val work = sides.toLong() * (n + 1) * (maxSum + 1) * (n + 1) / 2
        if (work > WORK_LIMIT) return null

        val binom = Array(n + 1) { DoubleArray(n + 1) }
        for (i in 0..n) {
            binom[i][0] = 1.0
            for (j in 1..i) binom[i][j] = binom[i - 1][j - 1] + (if (j <= i - 1) binom[i - 1][j] else 0.0)
        }
        val inv = 1.0 / sides
        val pow = DoubleArray(n + 1).also { it[0] = 1.0; for (i in 1..n) it[i] = it[i - 1] * inv }

        var dp = Array(n + 1) { DoubleArray(maxSum + 1) }
        dp[0][0] = 1.0
        for (face in sides downTo 1) {
            val next = Array(n + 1) { DoubleArray(maxSum + 1) }
            for (j in 0..n) {
                val row = dp[j]
                val free = n - j
                val keepSlots = (k - j).coerceAtLeast(0)
                for (sum in 0..maxSum) {
                    val v = row[sum]
                    if (v == 0.0) continue
                    // The lowest face must absorb every remaining die.
                    val cRange = if (face == 1) free..free else 0..free
                    for (c in cRange) {
                        val ns = sum + face * minOf(c, keepSlots)
                        next[j + c][ns] += v * binom[free][c] * pow[c]
                    }
                }
            }
            dp = next
        }
        // dp[n][s] = P(sum of the k highest face indices == s), s in k..k*sides
        val high = dp[n]
        val size = maxSum - k + 1
        val out = DoubleArray(size)
        if (keep.mode == KeepMode.HIGHEST) {
            for (s in k..maxSum) out[s - k] = high[s]
        } else {
            // By symmetry of a fair die: lowest-k sum = k*(sides+1) - (highest-k sum of mirrored faces).
            for (s in k..maxSum) out[k * (sides + 1) - s - k] = high[s]
        }
        return k * minValue to out
    }
}
