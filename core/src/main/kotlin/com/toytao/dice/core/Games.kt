package com.toytao.dice.core

import kotlinx.serialization.Serializable

/** Built-in game rule sets. Names are generic on purpose; the UI supplies localized titles. */
@Serializable
enum class GameRule {
    /** 3d6 high / low / eleven with triple detection. */
    HI_LO,

    /** 2d6 board-game roll with doubles detection. */
    TWO_DICE,

    /** 1d20 check: natural 20 critical, natural 1 fumble. */
    D20_CHECK,

    /** 2d20 keep highest. */
    D20_ADVANTAGE,

    /** 2d20 keep lowest. */
    D20_DISADVANTAGE,

    /** 5d6 with hold & reroll, up to [PokerDice.MAX_ROLLS] rolls. */
    POKER_DICE,

    /** Coin flip(s). */
    COIN_FLIP,

    /** d100. */
    PERCENTILE,

    /** 4dF. */
    FUDGE,
}

/**
 * A ready-made game setup.
 * @property id       stable identifier (also usable as a resource-name suffix), e.g. "hi_lo"
 * @property maxRolls how many rolls a turn allows (first roll + rerolls); 1 = no rerolls
 * @property allowsHold whether dice may be locked between rolls
 */
@Serializable
data class GamePreset(
    val id: String,
    val pool: DicePool,
    val rule: GameRule,
    val maxRolls: Int = 1,
    val allowsHold: Boolean = false,
)

object GamePresets {
    val HI_LO = GamePreset("hi_lo", DicePool.of(DieType.D6, 3), GameRule.HI_LO)
    val TWO_DICE = GamePreset("two_dice", DicePool.of(DieType.D6, 2), GameRule.TWO_DICE)
    val D20_CHECK = GamePreset("d20_check", DicePool.of(DieType.D20, 1), GameRule.D20_CHECK)
    val D20_ADVANTAGE = GamePreset(
        "d20_advantage",
        DicePool.of(DieType.D20, 2, keep = Keep(KeepMode.HIGHEST, 1)),
        GameRule.D20_ADVANTAGE,
    )
    val D20_DISADVANTAGE = GamePreset(
        "d20_disadvantage",
        DicePool.of(DieType.D20, 2, keep = Keep(KeepMode.LOWEST, 1)),
        GameRule.D20_DISADVANTAGE,
    )
    val POKER_DICE = GamePreset(
        "poker_dice",
        DicePool.of(DieType.D6, PokerDice.DICE_COUNT),
        GameRule.POKER_DICE,
        maxRolls = PokerDice.MAX_ROLLS,
        allowsHold = true,
    )
    val COIN_FLIP = GamePreset("coin_flip", DicePool.of(DieType.Coin, 1), GameRule.COIN_FLIP)
    val PERCENTILE = GamePreset("percentile", DicePool.of(DieType.D100, 1), GameRule.PERCENTILE)
    val FUDGE = GamePreset("fudge", DicePool.of(DieType.Fudge, 4), GameRule.FUDGE)

    /** All presets in display order. */
    val all: List<GamePreset> = listOf(
        HI_LO, TWO_DICE, D20_CHECK, D20_ADVANTAGE, D20_DISADVANTAGE, POKER_DICE, COIN_FLIP, PERCENTILE, FUDGE,
    )

    fun byId(id: String): GamePreset? = all.firstOrNull { it.id == id }

    fun byRule(rule: GameRule): GamePreset = all.first { it.rule == rule }
}

enum class HiLoBand {
    /** Sum 3..10 (ต่ำ). */
    LOW,

    /** Sum exactly 11 (ไฮโล). */
    HILO,

    /** Sum 12..18 (สูง). */
    HIGH,
}

enum class D20Kind { CRITICAL, FUMBLE, NORMAL }

enum class D20Mode { NORMAL, ADVANTAGE, DISADVANTAGE }

/** Poker-dice hands, weakest first (so `ordinal` / `compareTo` rank them). */
enum class PokerHand {
    NOTHING,
    PAIR,
    TWO_PAIR,
    THREE_OF_A_KIND,
    SMALL_STRAIGHT,
    LARGE_STRAIGHT,
    FULL_HOUSE,
    FOUR_OF_A_KIND,
    FIVE_OF_A_KIND,
}

/** Machine-readable evaluation of a roll under a [GameRule]. Contains no user-facing text. */
sealed interface GameOutcome {
    /**
     * @property faces       the three dice in roll order
     * @property isTriple    all three dice equal (sums 3 and 18 are always triples)
     * @property tripleValue the repeated face when [isTriple]
     * @property pairValue   a face shown by at least two dice (equals [tripleValue] for triples), else null
     */
    data class HiLo(
        val sum: Int,
        val band: HiLoBand,
        val isTriple: Boolean,
        val tripleValue: Int?,
        val pairValue: Int?,
        val faces: List<Int>,
    ) : GameOutcome

    data class TwoDice(val first: Int, val second: Int, val sum: Int, val isDouble: Boolean) : GameOutcome

    /**
     * @property natural the d20 face that counts (after advantage / disadvantage)
     * @property total   [natural] plus the pool modifier
     * @property discarded the d20 dropped by advantage / disadvantage, null for a plain check
     */
    data class D20Check(
        val natural: Int,
        val total: Int,
        val kind: D20Kind,
        val mode: D20Mode,
        val discarded: Int?,
    ) : GameOutcome

    /**
     * @property sortedValues the five faces ascending
     * @property rollNumber   1..[PokerDice.MAX_ROLLS]
     * @property rollsLeft    rerolls still allowed this turn
     */
    data class Poker(
        val hand: PokerHand,
        val sortedValues: List<Int>,
        val rollNumber: Int,
        val rollsLeft: Int,
    ) : GameOutcome

    /** @property isHeads result of the first coin; [heads] / [tails] count all coins. */
    data class CoinFlip(val isHeads: Boolean, val heads: Int, val tails: Int) : GameOutcome

    /** @property value 1..100 */
    data class Percentile(val value: Int) : GameOutcome

    /** @property total sum of the fudge dice plus the modifier. */
    data class Fudge(val total: Int, val plus: Int, val blank: Int, val minus: Int) : GameOutcome
}

/** Poker-dice rules helper. */
object PokerDice {
    const val DICE_COUNT = 5
    const val MAX_ROLLS = 3

    /** Classifies exactly five d6 [values] (any order). */
    fun classify(values: List<Int>): PokerHand {
        require(values.size == DICE_COUNT) { "Poker dice needs exactly $DICE_COUNT values" }
        val counts = values.groupingBy { it }.eachCount().values.sortedDescending()
        val distinct = values.distinct().sorted()
        return when {
            counts[0] == 5 -> PokerHand.FIVE_OF_A_KIND
            counts[0] == 4 -> PokerHand.FOUR_OF_A_KIND
            counts[0] == 3 && counts[1] == 2 -> PokerHand.FULL_HOUSE
            longestRun(distinct) >= 5 -> PokerHand.LARGE_STRAIGHT
            longestRun(distinct) >= 4 -> PokerHand.SMALL_STRAIGHT
            counts[0] == 3 -> PokerHand.THREE_OF_A_KIND
            counts[0] == 2 && counts[1] == 2 -> PokerHand.TWO_PAIR
            counts[0] == 2 -> PokerHand.PAIR
            else -> PokerHand.NOTHING
        }
    }

    /** Rerolls still allowed after [result]. */
    fun rollsLeft(result: RollResult): Int = (MAX_ROLLS - result.rollNumber).coerceAtLeast(0)

    fun canReroll(result: RollResult): Boolean = rollsLeft(result) > 0

    private fun longestRun(sortedDistinct: List<Int>): Int {
        var best = 0
        var run = 0
        var prev = Int.MIN_VALUE
        for (v in sortedDistinct) {
            run = if (v == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = v
        }
        return best
    }
}

object GameEvaluator {
    /**
     * Evaluates [result] under [rule]. Returns null when the roll does not have the shape the rule
     * needs (e.g. HI_LO without exactly three d6).
     */
    fun evaluate(rule: GameRule, result: RollResult): GameOutcome? = when (rule) {
        GameRule.HI_LO -> hiLo(result)
        GameRule.TWO_DICE -> twoDice(result)
        GameRule.D20_CHECK -> d20(result, D20Mode.NORMAL)
        GameRule.D20_ADVANTAGE -> d20(result, D20Mode.ADVANTAGE)
        GameRule.D20_DISADVANTAGE -> d20(result, D20Mode.DISADVANTAGE)
        GameRule.POKER_DICE -> poker(result)
        GameRule.COIN_FLIP -> coin(result)
        GameRule.PERCENTILE -> percentile(result)
        GameRule.FUDGE -> fudge(result)
    }

    /** Evaluates [result] under the rule of [preset]. */
    fun evaluate(preset: GamePreset, result: RollResult): GameOutcome? = evaluate(preset.rule, result)

    private fun kept(result: RollResult, type: DieType): List<Int> =
        result.dice.filter { it.type == type && !it.dropped }.map { it.value }

    private fun hiLo(result: RollResult): GameOutcome.HiLo? {
        val faces = kept(result, DieType.D6)
        if (faces.size != 3) return null
        val sum = faces.sum()
        val band = when {
            sum <= 10 -> HiLoBand.LOW
            sum == 11 -> HiLoBand.HILO
            else -> HiLoBand.HIGH
        }
        val triple = faces.distinct().size == 1
        val pair = faces.groupingBy { it }.eachCount().entries.firstOrNull { it.value >= 2 }?.key
        return GameOutcome.HiLo(sum, band, triple, if (triple) faces[0] else null, pair, faces)
    }

    private fun twoDice(result: RollResult): GameOutcome.TwoDice? {
        val faces = kept(result, DieType.D6)
        if (faces.size != 2) return null
        return GameOutcome.TwoDice(faces[0], faces[1], faces[0] + faces[1], faces[0] == faces[1])
    }

    private fun d20(result: RollResult, mode: D20Mode): GameOutcome.D20Check? {
        val d20s = result.dice.filter { it.type == DieType.D20 }
        val keptValues = d20s.filter { !it.dropped }.map { it.value }
        val droppedValues = d20s.filter { it.dropped }.map { it.value }
        val natural: Int
        val discarded: Int?
        when (mode) {
            D20Mode.NORMAL -> {
                if (keptValues.size != 1) return null
                natural = keptValues[0]
                discarded = null
            }
            else -> {
                if (keptValues.size != 1 || droppedValues.size != 1) return null
                natural = keptValues[0]
                discarded = droppedValues[0]
            }
        }
        val kind = when (natural) {
            20 -> D20Kind.CRITICAL
            1 -> D20Kind.FUMBLE
            else -> D20Kind.NORMAL
        }
        return GameOutcome.D20Check(natural, natural + result.modifier, kind, mode, discarded)
    }

    private fun poker(result: RollResult): GameOutcome.Poker? {
        val faces = kept(result, DieType.D6)
        if (faces.size != PokerDice.DICE_COUNT) return null
        return GameOutcome.Poker(
            PokerDice.classify(faces),
            faces.sorted(),
            result.rollNumber,
            PokerDice.rollsLeft(result),
        )
    }

    private fun coin(result: RollResult): GameOutcome.CoinFlip? {
        val faces = kept(result, DieType.Coin)
        if (faces.isEmpty()) return null
        val heads = faces.count { it == DieType.Coin.HEADS }
        return GameOutcome.CoinFlip(faces[0] == DieType.Coin.HEADS, heads, faces.size - heads)
    }

    private fun percentile(result: RollResult): GameOutcome.Percentile? {
        val faces = kept(result, DieType.D100)
        if (faces.size != 1) return null
        return GameOutcome.Percentile(faces[0])
    }

    private fun fudge(result: RollResult): GameOutcome.Fudge? {
        val faces = kept(result, DieType.Fudge)
        if (faces.isEmpty()) return null
        return GameOutcome.Fudge(
            total = faces.sum() + result.modifier,
            plus = faces.count { it > 0 },
            blank = faces.count { it == 0 },
            minus = faces.count { it < 0 },
        )
    }
}
