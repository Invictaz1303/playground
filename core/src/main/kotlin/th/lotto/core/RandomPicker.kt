package th.lotto.core

import java.security.SecureRandom
import java.util.Random

/** What kind of number to generate. */
enum class PickKind(val digits: Int, val labelTh: String) {
    SIX(6, "เลข 6 ตัว"),
    THREE(3, "เลข 3 ตัว"),
    TWO(2, "เลข 2 ตัว"),
}

/** One generated number (zero-padded to kind.digits). [index] is its 1-based position in the session history. */
data class RandomPick(
    val kind: PickKind,
    val number: String,
    val index: Int = 0,
)

/**
 * Uniform random lottery numbers. Uses [SecureRandom] by default; tests inject a seeded [Random].
 * HONESTY: a random number has exactly the same chance as any other number.
 */
class RandomPicker(private val random: Random = SecureRandom()) {

    /** One uniformly random number with kind.digits digits, zero-padded (e.g. "004217", "07"). */
    fun pick(kind: PickKind): String = format(kind, random.nextInt(space(kind)))

    /**
     * [count] numbers of [kind]. With [distinct] = true no number repeats
     * (count is capped at 10^digits). count <= 0 -> empty list.
     */
    fun pickMany(kind: PickKind, count: Int, distinct: Boolean = true): List<String> {
        if (count <= 0) return emptyList()
        if (!distinct) return List(count) { pick(kind) }
        val space = space(kind)
        val n = minOf(count, space)
        if (n.toLong() * 2 > space) {
            // Dense request: partial Fisher-Yates over the whole space (rejection sampling would crawl).
            val all = IntArray(space) { it }
            for (i in 0 until n) {
                val j = i + random.nextInt(space - i)
                val t = all[i]; all[i] = all[j]; all[j] = t
            }
            return List(n) { format(kind, all[it]) }
        }
        val seen = LinkedHashSet<Int>()
        while (seen.size < n) seen.add(random.nextInt(space))
        return seen.map { format(kind, it) }
    }

    private fun space(kind: PickKind): Int {
        var s = 1
        repeat(kind.digits) { s *= 10 }
        return s
    }

    private fun format(kind: PickKind, value: Int): String = value.toString().padStart(kind.digits, '0')
}
