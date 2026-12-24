package com.toytao.dice.core

import kotlinx.serialization.Serializable

/** Which end of a sorted group is kept. */
@Serializable
enum class KeepMode { HIGHEST, LOWEST }

/** "Keep the [count] highest / lowest dice of a group"; the rest are dropped from the total. */
@Serializable
data class Keep(val mode: KeepMode, val count: Int) {
    init {
        require(count >= 1) { "Keep count must be >= 1 but was $count" }
    }
}

/**
 * [count] dice of one [type], optionally keeping only the highest / lowest few.
 * Invariants: count in 1..[DicePool.MAX_DICE]; keep.count in 1..count.
 */
@Serializable
data class DiceGroup(
    val type: DieType,
    val count: Int,
    val keep: Keep? = null,
) {
    init {
        require(count in 1..DicePool.MAX_DICE) { "Group count must be in 1..${DicePool.MAX_DICE} but was $count" }
        require(keep == null || keep.count <= count) { "Keep count ${keep?.count} exceeds dice count $count" }
    }

    /** Number of dice that count towards the total. */
    val keptCount: Int get() = keep?.count ?: count

    /** Smallest / largest possible contribution of this group to the total. */
    val minTotal: Int get() = keptCount * type.minValue
    val maxTotal: Int get() = keptCount * type.maxValue

    /** e.g. "2d6", "4dF", "2d20kh1". */
    fun toNotation(): String = buildString {
        append(count).append(type.notation)
        if (keep != null) {
            append(if (keep.mode == KeepMode.HIGHEST) "kh" else "kl").append(keep.count)
        }
    }
}

/**
 * An immutable set of dice groups plus a flat [modifier].
 * Invariants: [totalDice] <= [MAX_DICE]; modifier in -[MAX_MODIFIER]..[MAX_MODIFIER].
 * All helpers return a new pool and silently clamp to the limits (they never throw).
 */
@Serializable
data class DicePool(
    val groups: List<DiceGroup> = emptyList(),
    val modifier: Int = 0,
) {
    init {
        require(groups.sumOf { it.count } <= MAX_DICE) { "A pool may hold at most $MAX_DICE dice" }
        require(modifier in -MAX_MODIFIER..MAX_MODIFIER) { "Modifier must be in -$MAX_MODIFIER..$MAX_MODIFIER" }
    }

    /** Total number of dice rolled (including ones a keep rule will drop). */
    val totalDice: Int get() = groups.sumOf { it.count }

    /** True when there are no dice (a modifier alone does not count). */
    val isEmpty: Boolean get() = groups.isEmpty()

    /** How many more dice can still be added. */
    val remainingCapacity: Int get() = MAX_DICE - totalDice

    /** Smallest / largest possible total including the modifier. */
    val minTotal: Int get() = groups.sumOf { it.minTotal } + modifier
    val maxTotal: Int get() = groups.sumOf { it.maxTotal } + modifier

    /** Number of dice of [type] across all groups. */
    fun countOf(type: DieType): Int = groups.filter { it.type == type }.sumOf { it.count }

    /** True when [amount] more dice fit. */
    fun canAdd(amount: Int = 1): Boolean = amount >= 0 && totalDice + amount <= MAX_DICE

    /**
     * Adds up to [amount] dice of [type] (clamped to the remaining capacity). Dice are merged into
     * the first existing group of that type, otherwise a new group is appended.
     */
    fun add(type: DieType, amount: Int = 1): DicePool {
        val n = amount.coerceAtMost(remainingCapacity)
        if (n <= 0) return this
        val index = groups.indexOfFirst { it.type == type }
        return if (index < 0) {
            copy(groups = groups + DiceGroup(type, n))
        } else {
            copy(groups = groups.mapIndexed { i, g -> if (i == index) g.copy(count = g.count + n) else g })
        }
    }

    /**
     * Removes up to [amount] dice of [type], taking from the last matching group first.
     * Groups that reach zero disappear; a keep rule is clamped to the new count.
     */
    fun remove(type: DieType, amount: Int = 1): DicePool {
        var left = amount
        if (left <= 0) return this
        val out = ArrayList<DiceGroup>(groups.size)
        for (g in groups.asReversed()) {
            if (g.type != type || left == 0) {
                out.add(g)
                continue
            }
            val take = minOf(left, g.count)
            left -= take
            val remaining = g.count - take
            if (remaining > 0) out.add(g.resized(remaining))
        }
        out.reverse()
        return copy(groups = out)
    }

    /**
     * Sets the number of dice of [type] to [count] (clamped to 0..capacity). 0 removes the type.
     * If several groups share the type they are collapsed into the first one.
     */
    fun setCount(type: DieType, count: Int): DicePool {
        val others = totalDice - countOf(type)
        val target = count.coerceIn(0, MAX_DICE - others)
        val index = groups.indexOfFirst { it.type == type }
        if (index < 0) {
            return if (target == 0) this else copy(groups = groups + DiceGroup(type, target))
        }
        val out = ArrayList<DiceGroup>(groups.size)
        groups.forEachIndexed { i, g ->
            when {
                g.type != type -> out.add(g)
                i == index && target > 0 -> out.add(g.resized(target))
            }
        }
        return copy(groups = out)
    }

    /** Removes every die of [type]. */
    fun removeAll(type: DieType): DicePool = copy(groups = groups.filter { it.type != type })

    /**
     * Sets or clears ([keep] = null) the keep rule on the first group of [type].
     * The keep count is clamped to the group's size. No-op when the type is absent.
     */
    fun setKeep(type: DieType, keep: Keep?): DicePool {
        val index = groups.indexOfFirst { it.type == type }
        if (index < 0) return this
        return copy(
            groups = groups.mapIndexed { i, g ->
                if (i == index) g.copy(keep = keep?.let { it.copy(count = it.count.coerceAtMost(g.count)) }) else g
            },
        )
    }

    /** Replaces the modifier (clamped to the allowed range). */
    fun withModifier(value: Int): DicePool = copy(modifier = value.coerceIn(-MAX_MODIFIER, MAX_MODIFIER))

    /** Removes all dice and the modifier. */
    fun clear(): DicePool = EMPTY

    /**
     * Standard dice notation, e.g. "2d6+1d20kh1-3". Round-trips through [NotationParser.parse]
     * for non-empty pools. An empty pool yields "" (or just the signed modifier, e.g. "+2").
     */
    fun toNotation(): String = buildString {
        append(groups.joinToString("+") { it.toNotation() })
        if (modifier > 0) append('+').append(modifier)
        if (modifier < 0) append(modifier)
    }

    companion object {
        /** Maximum number of dice in a single pool. */
        const val MAX_DICE = 40

        /** Maximum absolute value of the flat modifier. */
        const val MAX_MODIFIER = 9999

        val EMPTY = DicePool()

        /** Convenience: a pool with a single group. */
        fun of(type: DieType, count: Int = 1, modifier: Int = 0, keep: Keep? = null): DicePool =
            DicePool(listOf(DiceGroup(type, count, keep)), modifier)
    }
}

private fun DiceGroup.resized(newCount: Int): DiceGroup =
    copy(count = newCount, keep = keep?.let { it.copy(count = it.count.coerceAtMost(newCount)) })
