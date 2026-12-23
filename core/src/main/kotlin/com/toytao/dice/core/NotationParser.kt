package com.toytao.dice.core

/** Machine-readable reasons a notation string was rejected. */
enum class ParseError {
    /** Blank input. */
    EMPTY,

    /** Longer than [NotationParser.MAX_LENGTH] characters. */
    TOO_LONG,

    /** Unexpected character / malformed term. */
    SYNTAX,

    /** Only a constant, no dice at all (e.g. "5"). */
    NO_DICE,

    /** A group's dice count is 0 or above [DicePool.MAX_DICE]. */
    COUNT_OUT_OF_RANGE,

    /** All groups together exceed [DicePool.MAX_DICE]. */
    TOO_MANY_DICE,

    /** Sides outside [DieType.MIN_CUSTOM_SIDES]..[DieType.MAX_CUSTOM_SIDES]. */
    SIDES_OUT_OF_RANGE,

    /** Keep count is 0 or larger than the group's dice count. */
    KEEP_OUT_OF_RANGE,

    /** The summed constant is outside +-[DicePool.MAX_MODIFIER]. */
    MODIFIER_OUT_OF_RANGE,

    /** Dice groups cannot be subtracted (e.g. "2d6-1d4"). */
    NEGATIVE_DICE,
}

sealed interface ParseResult {
    data class Ok(val pool: DicePool) : ParseResult

    /** @property position 0-based index into the original input where the problem was detected. */
    data class Error(val reason: ParseError, val position: Int) : ParseResult
}

/**
 * Parses dice notation. Case insensitive; whitespace is ignored (but may not split a number).
 *
 * ```
 * expr  := [sign] term (sign term)*
 * term  := [count] 'd' sides [keep] | number
 * sides := number | '%' (=100) | 'f' (fudge) | 'c' (coin)
 * keep  := ('kh' | 'kl' | 'k') number        // 'k' alone = keep highest
 * ```
 * Examples: "3d6", "2d6+1d20-3", "d%", "4dF", "2d20kh1", "2d20kl1", "1d20+5", "3dC".
 * Repeated groups of the same die without a keep rule are merged ("1d6+2d6" -> 3d6).
 */
object NotationParser {
    const val MAX_LENGTH = 100

    fun parse(input: String): ParseResult {
        if (input.isBlank()) return ParseResult.Error(ParseError.EMPTY, 0)
        if (input.length > MAX_LENGTH) return ParseResult.Error(ParseError.TOO_LONG, MAX_LENGTH)
        // Whitespace is ignored everywhere, except that it may not split a number ("2d6 3", "1 0d6").
        val compact = StringBuilder(input.length)
        val origin = IntArray(input.length + 1) // compact index -> index in the original input
        var lastWasSpace = false
        for ((index, ch) in input.withIndex()) {
            if (ch.isWhitespace()) {
                lastWasSpace = true
                continue
            }
            if (lastWasSpace && ch in '0'..'9' && compact.isNotEmpty() && compact.last() in '0'..'9') {
                return ParseResult.Error(ParseError.SYNTAX, index)
            }
            lastWasSpace = false
            origin[compact.length] = index
            compact.append(ch)
        }
        origin[compact.length] = input.length
        return try {
            Parser(compact.toString()).run()
        } catch (e: Failure) {
            ParseResult.Error(e.reason, origin[e.position])
        }
    }

    /** Shortcut: the pool, or null when [input] is invalid. */
    fun parseOrNull(input: String): DicePool? = (parse(input) as? ParseResult.Ok)?.pool

    private class Failure(val reason: ParseError, val position: Int) : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class Parser(private val s: String) {
        private var i = 0

        private fun fail(reason: ParseError, at: Int = i): Nothing = throw Failure(reason, at.coerceAtMost(s.length))

        private fun atDigit() = i < s.length && s[i] in '0'..'9'

        /** Reads an unsigned number; values beyond the cap saturate so range checks can reject them. */
        private fun number(): Int {
            var v = 0L
            while (atDigit()) {
                v = minOf(v * 10 + (s[i] - '0'), 1_000_000L)
                i++
            }
            return v.toInt()
        }

        private fun peekLower(): Char = if (i < s.length) s[i].lowercaseChar() else '\u0000'

        fun run(): ParseResult {
            val groups = ArrayList<DiceGroup>()
            var modifier = 0L
            var first = true
            while (true) {
                var negative = false
                val signAt = i
                if (i < s.length && (s[i] == '+' || s[i] == '-')) {
                    negative = s[i] == '-'
                    i++
                } else if (!first) {
                    if (i >= s.length) break
                    fail(ParseError.SYNTAX)
                }
                first = false

                val termAt = i
                val hasNumber = atDigit()
                val n = if (hasNumber) number() else 1
                if (peekLower() == 'd') {
                    i++
                    if (negative) fail(ParseError.NEGATIVE_DICE, signAt)
                    if (n !in 1..DicePool.MAX_DICE) fail(ParseError.COUNT_OUT_OF_RANGE, termAt)
                    val sidesAt = i
                    val type: DieType = when {
                        peekLower() == '%' -> { i++; DieType.D100 }
                        peekLower() == 'f' -> { i++; DieType.Fudge }
                        peekLower() == 'c' -> { i++; DieType.Coin }
                        atDigit() -> DieType.ofSides(number()) ?: fail(ParseError.SIDES_OUT_OF_RANGE, sidesAt)
                        else -> fail(ParseError.SYNTAX)
                    }
                    var keep: Keep? = null
                    if (peekLower() == 'k') {
                        i++
                        val mode = when (peekLower()) {
                            'h' -> { i++; KeepMode.HIGHEST }
                            'l' -> { i++; KeepMode.LOWEST }
                            else -> KeepMode.HIGHEST
                        }
                        val keepAt = i
                        if (!atDigit()) fail(ParseError.SYNTAX)
                        val k = number()
                        if (k !in 1..n) fail(ParseError.KEEP_OUT_OF_RANGE, keepAt)
                        keep = Keep(mode, k)
                    }
                    if (groups.sumOf { it.count } + n > DicePool.MAX_DICE) fail(ParseError.TOO_MANY_DICE, termAt)
                    val mergeAt = if (keep == null) groups.indexOfFirst { it.type == type && it.keep == null } else -1
                    if (mergeAt >= 0) {
                        groups[mergeAt] = groups[mergeAt].copy(count = groups[mergeAt].count + n)
                    } else {
                        groups.add(DiceGroup(type, n, keep))
                    }
                } else {
                    if (!hasNumber) fail(ParseError.SYNTAX)
                    modifier += if (negative) -n.toLong() else n.toLong()
                    if (modifier > Int.MAX_VALUE / 2 || modifier < Int.MIN_VALUE / 2) {
                        fail(ParseError.MODIFIER_OUT_OF_RANGE, termAt)
                    }
                }
                // A term must be followed by a sign or the end.
                if (i < s.length && s[i] != '+' && s[i] != '-') fail(ParseError.SYNTAX)
            }
            if (groups.isEmpty()) fail(ParseError.NO_DICE, 0)
            if (modifier !in -DicePool.MAX_MODIFIER..DicePool.MAX_MODIFIER) fail(ParseError.MODIFIER_OUT_OF_RANGE, 0)
            return ParseResult.Ok(DicePool(groups, modifier.toInt()))
        }
    }
}
