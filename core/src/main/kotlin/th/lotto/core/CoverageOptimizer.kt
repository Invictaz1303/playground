package th.lotto.core

/** How a set of tickets covers the independent sub-draws of one lottery draw. */
data class CoverageBreakdown(
    /** Distinct ticket numbers in the set (duplicates add no coverage). */
    val distinctNumbers: Int,
    val distinctLast2: Int,
    val distinctBack3: Int,
    val distinctFront3: Int,
    /** P(at least one ticket wins LAST2) = distinctLast2 / 100. */
    val pLast2: Double,
    /** P(at least one ticket wins BACK3) = 1 - C(1000 - distinctBack3, 2) / C(1000, 2). */
    val pBack3: Double,
    /** P(at least one ticket wins FRONT3), same formula with distinctFront3. */
    val pFront3: Double,
    /** P(at least one ticket wins FIRST, NEAR_FIRST, SECOND, THIRD, FOURTH or FIFTH). */
    val pSixDigit: Double,
    /** P(at least one prize of any tier) = 1 - (1-pLast2)(1-pBack3)(1-pFront3)(1-pSixDigit). */
    val pAny: Double,
)

/** Best and worst way to pick [k] tickets from a panel. Expected value is identical for both. */
data class SetRecommendation(
    val k: Int,
    /** Set (in panel order) maximising P(at least one prize); size = min(k, distinct panel tickets). */
    val best: List<String>,
    val bestProbability: Double,
    /** Set (in panel order) minimising P(at least one prize) (most overlapping endings); same size as [best]. */
    val worst: List<String>,
    val worstProbability: Double,
    /** 48 * best.size: the same for ANY set of that size. */
    val expectedValueBaht: Double,
    /** 80 * best.size. */
    val costBaht: Int,
    /**
     * True when every combination was checked, so [best] / [worst] are the PROVEN maximum / minimum.
     * False when the panel is too large for that: the sets then come from a heuristic search and the UI must not
     * call them "the most" / "the least".
     */
    val exhaustive: Boolean = false,
)

/**
 * REAL math behind "which tickets to buy together": every single ticket has the same chance,
 * but a SET with distinct last-2 / last-3 / first-3 digits covers more outcomes, so the chance of
 * winning AT LEAST ONE prize is higher (while the expected value stays 48 baht per ticket, because
 * overlapping sets win several prizes at once when they do win).
 *
 * PROBABILITY MODEL (exact under these standard assumptions; Odds.anyPrizeProbability must agree):
 *  - N = 1,000,000. The sub-draws are mutually independent and uniform.
 *  - LAST2: one 2-digit number uniform over 100.
 *  - BACK3 and FRONT3: each two DISTINCT 3-digit numbers uniform over 1000 -> P(miss) = C(1000-d,2)/C(1000,2).
 *  - FIRST: one number uniform over N; NEAR_FIRST = first-1 and first+1 (wrapping 000000 <-> 999999).
 *    P(miss first and near) = 1 - |S u (S+1) u (S-1)| / N for the set S of distinct ticket numbers.
 *  - SECOND, THIRD, FOURTH, FIFTH: each tier draws c DISTINCT numbers (c = 5, 10, 50, 100) uniform over N,
 *    independently of the other tiers -> P(miss tier) = C(N-n, c)/C(N, c) = prod_{i=0}^{c-1} (N-n-i)/(N-i), n = |S|.
 *  - pSixDigit = 1 - P(miss first and near) * prod over those four tiers of P(miss tier).
 *  - pAny = 1 - (1-pLast2)(1-pBack3)(1-pFront3)(1-pSixDigit).
 *  Single ticket: pAny = 1 - 0.99 * 0.998^2 * (1 - 3/N) * (1-5/N)(1-10/N)(1-50/N)(1-100/N) ~= 0.014121.
 *
 * All inputs are 6-digit strings; invalid strings are ignored, duplicates count once.
 *
 * APPROXIMATIONS / CAVEATS (the formulas above are exact for the model, the model simplifies reality):
 *  - The real draw does not let one number take two of the 6-digit prizes; treating FIRST+NEAR and the four
 *    lower tiers as independent draws changes pSixDigit by a relative error of about 1e-4 of an already tiny term.
 *  - The published BACK3 / FRONT3 pairs are assumed distinct (they are in practice).
 *  - [bestSet] / [worstSet] check every combination while C(n, k) <= EXHAUSTIVE_LIMIT (proven optimum,
 *    [SetRecommendation.exhaustive] = true). For larger panels they use a multi-start greedy (every panel ticket
 *    as the seed) followed by 1-swap local search: a very good set, not a proven optimum.
 *  - Adding a ticket never lowers the probability, so the best probability is non-decreasing in k.
 *  - None of this changes the expected value: it is 48 baht per ticket for every possible set.
 */
object CoverageOptimizer {
    /** The UI offers k = 1..MAX_K. */
    const val MAX_K: Int = 10

    /** P(at least one prize) for holding all of [tickets] in one draw. Empty set -> 0.0. */
    fun probabilityAtLeastOne(tickets: Collection<String>): Double = breakdown(tickets).pAny

    /** Per-sub-draw coverage for [tickets]. */
    fun breakdown(tickets: Collection<String>): CoverageBreakdown = compute(toNumbers(tickets))

    /** Largest number of combinations C(n, k) that is searched exhaustively. */
    const val EXHAUSTIVE_LIMIT: Long = 200_000L

    /** Seeds used by the multi-start greedy on very large panels (evenly spread over the panel). */
    private const val MAX_SEEDS: Int = 256

    /** Safety cap for local-search passes; it normally converges in two or three. */
    private const val MAX_PASSES: Int = 100

    /**
     * The set of min(k, distinct valid tickets) panel tickets with the highest [probabilityAtLeastOne] that the
     * search finds (proven optimum for small panels, see [SetRecommendation.exhaustive]). Returned in panel order;
     * ties are broken deterministically towards earlier panel tickets. k <= 0 -> empty list.
     */
    fun bestSet(panel: List<String>, k: Int): List<String> = recommend(panel, k).best

    /** Opposite of [bestSet]: the set with the LOWEST probability found (most overlapping endings). */
    fun worstSet(panel: List<String>, k: Int): List<String> = recommend(panel, k).worst

    /** Best and worst set with their probabilities for one k. Equal to the matching entry of [recommendAll]. */
    fun recommend(panel: List<String>, k: Int): SetRecommendation {
        val numbers = toNumbers(panel)
        val size = minOf(k, numbers.size)
        if (size <= 0) return SetRecommendation(k, emptyList(), 0.0, emptyList(), 0.0, 0.0, 0)
        return solve(numbers, maxOf(size, minOf(MAX_K, numbers.size)), EXHAUSTIVE_LIMIT)[size - 1].copy(k = k)
    }

    /** [recommend] for k = 1..min(maxK, distinct valid panel tickets). Empty panel -> empty list. */
    fun recommendAll(panel: List<String>, maxK: Int = MAX_K): List<SetRecommendation> =
        recommendAll(panel, maxK, EXHAUSTIVE_LIMIT)

    /** Test hook: [exhaustiveLimit] = 0 forces the heuristic search for every k. */
    internal fun recommendAll(panel: List<String>, maxK: Int, exhaustiveLimit: Long): List<SetRecommendation> {
        val numbers = toNumbers(panel)
        val wanted = minOf(maxK, numbers.size)
        if (wanted <= 0) return emptyList()
        // Always solve up to the same top so that an entry does not depend on the maxK that was asked for.
        return solve(numbers, maxOf(wanted, minOf(MAX_K, numbers.size)), exhaustiveLimit).take(wanted)
    }

    private const val N: Int = Odds.TOTAL_NUMBERS

    /** Numbers drawn by SECOND, THIRD, FOURTH, FIFTH. */
    private val LOWER_TIER_COUNTS: List<Int> =
        listOf(PrizeTier.SECOND, PrizeTier.THIRD, PrizeTier.FOURTH, PrizeTier.FIFTH).map { it.numbersDrawn }

    private fun format(n: Int): String = n.toString().padStart(6, '0')

    /** Valid, distinct ticket numbers in first-appearance order. */
    private fun toNumbers(tickets: Iterable<String>): List<Int> {
        val seen = LinkedHashSet<Int>()
        for (t in tickets) if (PrizeChecker.isValidTicketNumber(t)) seen.add(t.toInt())
        return seen.toList()
    }

    /** P(none of 2 distinct numbers drawn from 1000 is among d covered ones) = C(1000-d,2)/C(1000,2). */
    private fun missTwoOfThousand(d: Int): Double {
        val free = (1000 - d).coerceAtLeast(0)
        return (free.toDouble() * (free - 1).coerceAtLeast(0)) / (1000.0 * 999.0)
    }

    /** P(none of c distinct numbers drawn from N is among n held ones) = prod (N-n-i)/(N-i). */
    private fun missDistinct(n: Int, c: Int): Double {
        var p = 1.0
        for (i in 0 until c) {
            val free = N - n - i
            if (free <= 0) return 0.0
            p *= free.toDouble() / (N - i)
        }
        return p
    }

    /** P(no SECOND..FIFTH prize) for n held numbers; cached for the set sizes the search uses. */
    private val LOWER_MISS: DoubleArray = DoubleArray(MAX_K + 2) { n -> lowerMissUncached(n) }

    private fun lowerMissUncached(n: Int): Double {
        var p = 1.0
        for (c in LOWER_TIER_COUNTS) p *= missDistinct(n, c)
        return p
    }

    private fun lowerMiss(n: Int): Double = if (n < LOWER_MISS.size) LOWER_MISS[n] else lowerMissUncached(n)

    /**
     * pAny from the integer coverage counts. Every probability in this object goes through this one function,
     * so equal coverage always gives bit-identical doubles (the searches rely on that for tie-breaking).
     */
    private fun pAny(n: Int, last2: Int, back3: Int, front3: Int, firstOrNear: Int): Double =
        1.0 - (1.0 - last2 / 100.0) * missTwoOfThousand(back3) * missTwoOfThousand(front3) * missSix(n, firstOrNear)

    private fun missSix(n: Int, firstOrNear: Int): Double = (1.0 - firstOrNear.toDouble() / N) * lowerMiss(n)

    private fun compute(numbers: Collection<Int>): CoverageBreakdown {
        if (numbers.isEmpty()) return CoverageBreakdown(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0)
        val all = HashSet<Int>()
        val last2 = HashSet<Int>()
        val back3 = HashSet<Int>()
        val front3 = HashSet<Int>()
        val firstOrNear = HashSet<Int>()
        for (x in numbers) {
            all.add(x)
            last2.add(x % 100)
            back3.add(x % 1000)
            front3.add(x / 1000)
            // The set wins FIRST or NEAR_FIRST when the first prize is x, x-1 or x+1 (wrapping).
            firstOrNear.add(x)
            firstOrNear.add((x + 1) % N)
            firstOrNear.add((x + N - 1) % N)
        }
        val n = all.size
        return CoverageBreakdown(
            distinctNumbers = n,
            distinctLast2 = last2.size,
            distinctBack3 = back3.size,
            distinctFront3 = front3.size,
            pLast2 = last2.size / 100.0,
            pBack3 = 1.0 - missTwoOfThousand(back3.size),
            pFront3 = 1.0 - missTwoOfThousand(front3.size),
            pSixDigit = 1.0 - missSix(n, firstOrNear.size),
            pAny = pAny(n, last2.size, back3.size, front3.size, firstOrNear.size),
        )
    }

    /**
     * Incrementally maintained coverage of a set of DISTINCT numbers, so the searches can score
     * "this set plus one more ticket" without allocating. Gives the same value as [compute].
     */
    private class Coverage(capacity: Int) {
        private val last2Count = IntArray(100)
        private val back3Count = IntArray(1000)
        private val front3Count = IntArray(1000)
        private val items = IntArray(capacity)
        private var size = 0
        private var last2 = 0
        private var back3 = 0
        private var front3 = 0
        private var firstOrNear = 0

        /** How many of x-1, x, x+1 (wrapping) are not yet a first-prize outcome covered by the set. */
        private fun uncoveredNear(x: Int): Int {
            var count = 0
            for (delta in -1..1) {
                val v = (x + delta + N) % N
                var covered = false
                for (i in 0 until size) {
                    var d = v - items[i]
                    if (d < 0) d = -d
                    if (d <= 1 || d == N - 1) {
                        covered = true
                        break
                    }
                }
                if (!covered) count++
            }
            return count
        }

        fun probability(): Double = if (size == 0) 0.0 else pAny(size, last2, back3, front3, firstOrNear)

        /** [probability] of the set after adding [x] (which must not be in the set); the set is not changed. */
        fun probabilityWith(x: Int): Double = pAny(
            size + 1,
            last2 + (if (last2Count[x % 100] == 0) 1 else 0),
            back3 + (if (back3Count[x % 1000] == 0) 1 else 0),
            front3 + (if (front3Count[x / 1000] == 0) 1 else 0),
            firstOrNear + uncoveredNear(x),
        )

        fun add(x: Int) {
            firstOrNear += uncoveredNear(x)
            items[size++] = x
            if (last2Count[x % 100]++ == 0) last2++
            if (back3Count[x % 1000]++ == 0) back3++
            if (front3Count[x / 1000]++ == 0) front3++
        }

        fun remove(x: Int) {
            var at = -1
            for (i in 0 until size) if (items[i] == x) at = i
            if (at < 0) return
            items[at] = items[size - 1]
            size--
            firstOrNear -= uncoveredNear(x)
            if (--last2Count[x % 100] == 0) last2--
            if (--back3Count[x % 1000] == 0) back3--
            if (--front3Count[x / 1000] == 0) front3--
        }

        fun clear() {
            for (i in size - 1 downTo 0) remove(items[i])
        }
    }

    /** A set of panel indices with its probability. */
    private class Pick(val indices: IntArray, val p: Double)

    /** C(n, k), or Long.MAX_VALUE once it exceeds [cap]. */
    private fun binomialCapped(n: Int, k: Int, cap: Long): Long {
        if (k < 0 || k > n) return 0
        val kk = minOf(k, n - k)
        var result = 1L
        for (i in 1..kk) {
            result = result * (n - kk + i) / i
            if (result > cap) return Long.MAX_VALUE
        }
        return result
    }

    private fun better(candidate: Double, current: Double, maximize: Boolean): Boolean =
        if (maximize) candidate > current else candidate < current

    /**
     * Recommendations for k = 1..top (top <= numbers.size, numbers distinct).
     * Per k: exhaustive when C(n, k) <= [exhaustiveLimit], otherwise multi-start greedy + 1-swap local search.
     * The heuristic results are chained so that the best probability strictly grows with k and the worst one
     * never shrinks with k, exactly as the true optima do.
     */
    private fun solve(numbers: List<Int>, top: Int, exhaustiveLimit: Long): List<SetRecommendation> {
        val n = numbers.size
        val values = IntArray(n) { numbers[it] }
        val coverage = Coverage(top + 1)
        val exact = BooleanArray(top + 1) { k -> k >= 1 && binomialCapped(n, k, exhaustiveLimit) <= exhaustiveLimit }
        val best = arrayOfNulls<Pick>(top + 1)
        val worst = arrayOfNulls<Pick>(top + 1)

        for (k in 1..top) {
            if (exact[k]) {
                val found = exhaustive(values, k, coverage)
                best[k] = found.first
                worst[k] = found.second
            }
        }

        if ((1..top).any { !exact[it] }) {
            val greedyBest = multiStartGreedy(values, top, coverage, maximize = true)
            val greedyWorst = multiStartGreedy(values, top, coverage, maximize = false)
            for (k in 1..top) {
                if (exact[k]) continue
                var pick = localSearch(values, greedyBest[k], coverage, maximize = true)
                val previous = best[k - 1]
                if (previous != null) {
                    val grown = localSearch(values, grow(values, previous, coverage), coverage, maximize = true)
                    if (grown.p > pick.p) pick = grown
                }
                best[k] = pick
            }
            for (k in top downTo 1) {
                if (exact[k]) continue
                var pick = localSearch(values, greedyWorst[k], coverage, maximize = false)
                val larger = if (k < top) worst[k + 1] else null
                if (larger != null) {
                    val shrunk = localSearch(values, shrink(values, larger, coverage), coverage, maximize = false)
                    if (shrunk.p < pick.p) pick = shrunk
                }
                worst[k] = pick
            }
        }

        return (1..top).map { k ->
            var b = checkNotNull(best[k])
            var w = checkNotNull(worst[k])
            // Both are real sets of the panel, so whichever is higher is the better "best" (and vice versa).
            if (w.p > b.p) {
                val t = b
                b = w
                w = t
            }
            SetRecommendation(
                k = k,
                best = b.indices.sorted().map { format(values[it]) },
                bestProbability = b.p,
                worst = w.indices.sorted().map { format(values[it]) },
                worstProbability = w.p,
                expectedValueBaht = Odds.expectedValueBaht(k),
                costBaht = Odds.TICKET_PRICE_BAHT * k,
                exhaustive = exact[k],
            )
        }
    }

    /** Checks every k-combination; returns (max, min). Ties keep the lexicographically first combination. */
    private fun exhaustive(values: IntArray, k: Int, coverage: Coverage): Pair<Pick, Pick> {
        val n = values.size
        val current = IntArray(k)
        var bestP = Double.NEGATIVE_INFINITY
        var worstP = Double.POSITIVE_INFINITY
        var bestIdx = IntArray(0)
        var worstIdx = IntArray(0)
        coverage.clear()

        fun descend(depth: Int, from: Int) {
            val last = depth == k - 1
            // Leave enough tickets for the remaining positions.
            for (i in from..(n - (k - depth))) {
                current[depth] = i
                if (last) {
                    val p = coverage.probabilityWith(values[i])
                    if (p > bestP) {
                        bestP = p
                        bestIdx = current.copyOf()
                    }
                    if (p < worstP) {
                        worstP = p
                        worstIdx = current.copyOf()
                    }
                } else {
                    coverage.add(values[i])
                    descend(depth + 1, i + 1)
                    coverage.remove(values[i])
                }
            }
        }
        descend(0, 0)
        coverage.clear()
        return Pick(bestIdx, bestP) to Pick(worstIdx, worstP)
    }

    /**
     * Runs the greedy once per seed ticket (all single tickets tie, so the seed is the real first choice) and
     * returns, for every size 1..top, the best prefix over all seeds (index 0 is unused).
     */
    private fun multiStartGreedy(values: IntArray, top: Int, coverage: Coverage, maximize: Boolean): Array<Pick> {
        val n = values.size
        val seedCount = minOf(n, MAX_SEEDS)
        val result = arrayOfNulls<Pick>(top + 1)
        val inSet = BooleanArray(n)
        val order = IntArray(top)
        for (s in 0 until seedCount) {
            val seed = if (seedCount == n) s else (s.toLong() * n / seedCount).toInt()
            coverage.clear()
            java.util.Arrays.fill(inSet, false)
            for (size in 1..top) {
                var pickIndex = -1
                var pickP = 0.0
                if (size == 1) {
                    pickIndex = seed
                    pickP = coverage.probabilityWith(values[seed])
                } else {
                    for (i in 0 until n) {
                        if (inSet[i]) continue
                        val p = coverage.probabilityWith(values[i])
                        if (pickIndex < 0 || better(p, pickP, maximize)) {
                            pickIndex = i
                            pickP = p
                        }
                    }
                }
                inSet[pickIndex] = true
                order[size - 1] = pickIndex
                coverage.add(values[pickIndex])
                val known = result[size]
                if (known == null || better(pickP, known.p, maximize)) result[size] = Pick(order.copyOf(size), pickP)
            }
        }
        coverage.clear()
        return Array(top + 1) { result[it] ?: Pick(IntArray(0), 0.0) }
    }

    /** Repeatedly replaces one ticket of [start] by the outside ticket that improves the probability the most. */
    private fun localSearch(values: IntArray, start: Pick, coverage: Coverage, maximize: Boolean): Pick {
        val n = values.size
        val set = start.indices.copyOf()
        if (set.isEmpty() || set.size >= n) return start
        val inSet = BooleanArray(n)
        coverage.clear()
        for (i in set) {
            inSet[i] = true
            coverage.add(values[i])
        }
        var p = coverage.probability()
        var improved = true
        var passes = 0
        while (improved && passes++ < MAX_PASSES) {
            improved = false
            for (pos in set.indices) {
                val out = set[pos]
                coverage.remove(values[out])
                var swapIndex = -1
                var swapP = p
                for (i in 0 until n) {
                    if (inSet[i]) continue
                    val candidate = coverage.probabilityWith(values[i])
                    if (better(candidate, swapP, maximize)) {
                        swapIndex = i
                        swapP = candidate
                    }
                }
                if (swapIndex >= 0) {
                    inSet[out] = false
                    inSet[swapIndex] = true
                    set[pos] = swapIndex
                    coverage.add(values[swapIndex])
                    p = swapP
                    improved = true
                } else {
                    coverage.add(values[out])
                }
            }
        }
        coverage.clear()
        return Pick(set, p)
    }

    /** [base] plus the outside ticket that raises the probability the most (always a strict increase). */
    private fun grow(values: IntArray, base: Pick, coverage: Coverage): Pick {
        val n = values.size
        val inSet = BooleanArray(n)
        coverage.clear()
        for (i in base.indices) {
            inSet[i] = true
            coverage.add(values[i])
        }
        var pickIndex = -1
        var pickP = 0.0
        for (i in 0 until n) {
            if (inSet[i]) continue
            val p = coverage.probabilityWith(values[i])
            if (pickIndex < 0 || p > pickP) {
                pickIndex = i
                pickP = p
            }
        }
        coverage.clear()
        return if (pickIndex < 0) base else Pick(base.indices + pickIndex, pickP)
    }

    /** [base] minus the ticket whose removal leaves the lowest probability (never an increase). */
    private fun shrink(values: IntArray, base: Pick, coverage: Coverage): Pick {
        if (base.indices.size <= 1) return base
        coverage.clear()
        for (i in base.indices) coverage.add(values[i])
        var dropPos = -1
        var dropP = 0.0
        for (pos in base.indices.indices) {
            val x = values[base.indices[pos]]
            coverage.remove(x)
            val p = coverage.probability()
            coverage.add(x)
            if (dropPos < 0 || p < dropP) {
                dropPos = pos
                dropP = p
            }
        }
        coverage.clear()
        val kept = IntArray(base.indices.size - 1)
        var j = 0
        for (pos in base.indices.indices) if (pos != dropPos) kept[j++] = base.indices[pos]
        return Pick(kept, dropP)
    }
}
