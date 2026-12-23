package com.toytao.dice.data

import com.toytao.dice.core.DicePool
import com.toytao.dice.core.GameRule
import com.toytao.dice.core.RollResult
import kotlinx.serialization.Serializable

/** A dice pool the user saved under a name. */
@Serializable
data class SavedPreset(
    val id: String,
    val name: String,
    val pool: DicePool,
)

/** One line of the roll history. [rule] is the game that was active, [luck] is 0.0..1.0. */
@Serializable
data class HistoryEntry(
    val result: RollResult,
    val rule: GameRule? = null,
    val luck: Double? = null,
)

/** What was on the roll screen when the app was last used: the dice and the built-in game. */
@Serializable
data class LastSession(
    val pool: DicePool,
    val gameId: String? = null,
)
