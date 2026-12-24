package com.toytao.dice.core

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom
import kotlinx.serialization.Serializable

/**
 * One rolled die.
 * @property locked  held by the user: survives [DiceRoller.reroll].
 * @property dropped excluded from the total by a keep-highest / keep-lowest rule.
 */
@Serializable
data class DieResult(
    val type: DieType,
    val value: Int,
    val locked: Boolean = false,
    val dropped: Boolean = false,
)

/**
 * The outcome of rolling [pool].
 *
 * [dice] are ordered group by group, in the order of [DicePool.groups]
 * (so the dice of group `i` occupy a contiguous index range).
 *
 * @property total      sum of the non-dropped dice plus [modifier]
 * @property timestamp  caller supplied (epoch millis in the app)
 * @property rollNumber 1 for a fresh roll, +1 for every [DiceRoller.reroll]
 */
@Serializable
data class RollResult(
    val pool: DicePool,
    val dice: List<DieResult>,
    val modifier: Int,
    val total: Int,
    val timestamp: Long,
    val rollNumber: Int = 1,
) {
    /** Face values of all dice in roll order (including dropped ones). */
    val values: List<Int> get() = dice.map { it.value }

    /** Dice that count towards the total. */
    val keptDice: List<DieResult> get() = dice.filter { !it.dropped }

    /** Sum of the non-dropped dice, without the modifier. */
    val diceTotal: Int get() = total - modifier

    val lockedCount: Int get() = dice.count { it.locked }

    /** Standard notation of the pool that was rolled. */
    val notation: String get() = pool.toNotation()

    /** Index range in [dice] for the group at [groupIndex] of [pool]. */
    fun groupRange(groupIndex: Int): IntRange {
        val start = pool.groups.take(groupIndex).sumOf { it.count }
        return start until start + pool.groups[groupIndex].count
    }

    /** Dice belonging to the group at [groupIndex] of [pool]. */
    fun diceOfGroup(groupIndex: Int): List<DieResult> = dice.slice(groupRange(groupIndex))

    /** Returns a copy with the die at [index] locked / unlocked. Out-of-range indices are ignored. */
    fun withLock(index: Int, locked: Boolean): RollResult {
        if (index !in dice.indices || dice[index].locked == locked) return this
        return copy(dice = dice.mapIndexed { i, d -> if (i == index) d.copy(locked = locked) else d })
    }

    /** Flips the lock of the die at [index]. */
    fun toggleLock(index: Int): RollResult =
        if (index in dice.indices) withLock(index, !dice[index].locked) else this

    /** Unlocks every die. */
    fun unlockAll(): RollResult = copy(dice = dice.map { if (it.locked) it.copy(locked = false) else it })
}

/** Sources of randomness. */
object DiceRandom {
    /** Production RNG backed by [java.security.SecureRandom]. */
    fun secure(): Random = SecureRandom().asKotlinRandom()

    /** Deterministic RNG for tests / replays. */
    fun seeded(seed: Long): Random = Random(seed)
}

/**
 * Rolls [DicePool]s. Pass a seeded [Random] for deterministic behaviour;
 * the default is cryptographically strong.
 */
class DiceRoller(private val random: Random = DiceRandom.secure()) {

    /** Rolls a single die of [type]. */
    fun rollDie(type: DieType): Int = random.nextInt(type.minValue, type.maxValue + 1)

    /** Rolls every die of [pool]. An empty pool yields no dice and total = modifier. */
    fun roll(pool: DicePool, timestamp: Long): RollResult {
        val raw = ArrayList<DieResult>(pool.totalDice)
        for (group in pool.groups) {
            repeat(group.count) { raw.add(DieResult(group.type, rollDie(group.type))) }
        }
        return finish(pool, raw, timestamp, rollNumber = 1)
    }

    /**
     * Rolls again, keeping the pool of [result].
     * With [keepLocked] = true only unlocked dice get new values (locked dice keep value and lock);
     * with false every die is rerolled and all locks are cleared.
     * Keep-highest / lowest and the total are recomputed; [RollResult.rollNumber] is incremented.
     */
    fun reroll(result: RollResult, timestamp: Long, keepLocked: Boolean = true): RollResult {
        val raw = result.dice.map { die ->
            if (keepLocked && die.locked) die
            else DieResult(die.type, rollDie(die.type))
        }
        return finish(result.pool, raw, timestamp, result.rollNumber + 1)
    }

    private fun finish(pool: DicePool, raw: List<DieResult>, timestamp: Long, rollNumber: Int): RollResult {
        val dice = applyKeep(pool, raw)
        val total = dice.sumOf { if (it.dropped) 0 else it.value } + pool.modifier
        return RollResult(pool, dice, pool.modifier, total, timestamp, rollNumber)
    }

    companion object {
        /**
         * Recomputes the `dropped` flags of [dice] (ordered as in [RollResult.dice]) for [pool]'s
         * keep rules. Ties are resolved in favour of the earlier die.
         */
        fun applyKeep(pool: DicePool, dice: List<DieResult>): List<DieResult> {
            val out = dice.map { if (it.dropped) it.copy(dropped = false) else it }.toMutableList()
            var start = 0
            for (group in pool.groups) {
                val keep = group.keep
                if (keep != null && keep.count < group.count) {
                    val indices = (start until start + group.count).toList()
                    val sorted = if (keep.mode == KeepMode.HIGHEST) {
                        indices.sortedByDescending { out[it].value } // stable: earlier die wins ties
                    } else {
                        indices.sortedBy { out[it].value }
                    }
                    for (i in sorted.drop(keep.count)) out[i] = out[i].copy(dropped = true)
                }
                start += group.count
            }
            return out
        }
    }
}
