package com.toytao.dice.ui.games

import androidx.annotation.StringRes
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GameRule

/** Display metadata of the built-in games. */
object GameInfo {
    @StringRes
    fun titleRes(rule: GameRule): Int = when (rule) {
        GameRule.HI_LO -> R.string.game_hi_lo_title
        GameRule.TWO_DICE -> R.string.game_two_dice_title
        GameRule.D20_CHECK -> R.string.game_d20_check_title
        GameRule.D20_ADVANTAGE -> R.string.game_d20_advantage_title
        GameRule.D20_DISADVANTAGE -> R.string.game_d20_disadvantage_title
        GameRule.POKER_DICE -> R.string.game_poker_dice_title
        GameRule.COIN_FLIP -> R.string.game_coin_flip_title
        GameRule.PERCENTILE -> R.string.game_percentile_title
        GameRule.FUDGE -> R.string.game_fudge_title
    }

    @StringRes
    fun descriptionRes(rule: GameRule): Int = when (rule) {
        GameRule.HI_LO -> R.string.game_hi_lo_desc
        GameRule.TWO_DICE -> R.string.game_two_dice_desc
        GameRule.D20_CHECK -> R.string.game_d20_check_desc
        GameRule.D20_ADVANTAGE -> R.string.game_d20_advantage_desc
        GameRule.D20_DISADVANTAGE -> R.string.game_d20_disadvantage_desc
        GameRule.POKER_DICE -> R.string.game_poker_dice_desc
        GameRule.COIN_FLIP -> R.string.game_coin_flip_desc
        GameRule.PERCENTILE -> R.string.game_percentile_desc
        GameRule.FUDGE -> R.string.game_fudge_desc
    }

    /** The die drawn on the game's card, with the face it shows. */
    fun icon(rule: GameRule): Pair<DieType, Int> = when (rule) {
        GameRule.HI_LO -> DieType.D6 to 5
        GameRule.TWO_DICE -> DieType.D6 to 6
        GameRule.D20_CHECK -> DieType.D20 to 20
        GameRule.D20_ADVANTAGE -> DieType.D20 to 20
        GameRule.D20_DISADVANTAGE -> DieType.D20 to 1
        GameRule.POKER_DICE -> DieType.D6 to 4
        GameRule.COIN_FLIP -> DieType.Coin to DieType.Coin.HEADS
        GameRule.PERCENTILE -> DieType.D100 to 100
        GameRule.FUDGE -> DieType.Fudge to 1
    }
}
