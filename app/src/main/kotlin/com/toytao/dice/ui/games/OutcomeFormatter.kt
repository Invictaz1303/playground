package com.toytao.dice.ui.games

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.toytao.dice.R
import com.toytao.dice.core.D20Kind
import com.toytao.dice.core.D20Mode
import com.toytao.dice.core.GameOutcome
import com.toytao.dice.core.HiLoBand
import com.toytao.dice.core.PokerDice
import com.toytao.dice.core.PokerHand

/** A string resource plus its format arguments, resolved later inside composition. */
data class OutcomePart(@param:StringRes val resId: Int, val args: List<Any> = emptyList())

/** How a rule outcome is presented: a short [headline], optional [details], and its mood. */
data class OutcomeText(
    val headline: OutcomePart,
    val details: List<OutcomePart> = emptyList(),
    val tone: OutcomeTone = OutcomeTone.NEUTRAL,
)

enum class OutcomeTone { NEUTRAL, GOOD, BAD }

/** Maps rule outcomes from `:core` to localized string resources. Pure, so it is unit tested. */
object OutcomeFormatter {

    fun format(outcome: GameOutcome): OutcomeText = when (outcome) {
        is GameOutcome.HiLo -> hiLo(outcome)
        is GameOutcome.TwoDice -> twoDice(outcome)
        is GameOutcome.D20Check -> d20(outcome)
        is GameOutcome.Poker -> poker(outcome)
        is GameOutcome.CoinFlip -> coin(outcome)
        is GameOutcome.Percentile -> OutcomeText(OutcomePart(R.string.outcome_percentile, listOf(outcome.value)))
        is GameOutcome.Fudge -> fudge(outcome)
    }

    private fun hiLo(outcome: GameOutcome.HiLo): OutcomeText {
        val band = OutcomePart(
            when (outcome.band) {
                HiLoBand.LOW -> R.string.outcome_hilo_low
                HiLoBand.HILO -> R.string.outcome_hilo_eleven
                HiLoBand.HIGH -> R.string.outcome_hilo_high
            },
            listOf(outcome.sum),
        )
        val triple = outcome.tripleValue
        if (outcome.isTriple && triple != null) {
            return OutcomeText(
                headline = OutcomePart(R.string.outcome_hilo_triple, listOf(triple)),
                details = listOf(band),
                tone = OutcomeTone.GOOD,
            )
        }
        val pair = outcome.pairValue
        val details = if (pair != null) listOf(OutcomePart(R.string.outcome_hilo_pair, listOf(pair))) else emptyList()
        return OutcomeText(headline = band, details = details)
    }

    private fun twoDice(outcome: GameOutcome.TwoDice): OutcomeText {
        val sum = OutcomePart(R.string.outcome_sum, listOf(outcome.sum))
        return if (outcome.isDouble) {
            OutcomeText(
                headline = OutcomePart(R.string.outcome_double, listOf(outcome.first)),
                details = listOf(sum),
                tone = OutcomeTone.GOOD,
            )
        } else {
            OutcomeText(headline = sum)
        }
    }

    private fun d20(outcome: GameOutcome.D20Check): OutcomeText {
        val details = buildList {
            when (outcome.mode) {
                D20Mode.ADVANTAGE -> add(OutcomePart(R.string.outcome_d20_advantage))
                D20Mode.DISADVANTAGE -> add(OutcomePart(R.string.outcome_d20_disadvantage))
                D20Mode.NORMAL -> Unit
            }
            outcome.discarded?.let { add(OutcomePart(R.string.outcome_d20_discarded, listOf(it))) }
            if (outcome.kind != D20Kind.NORMAL || outcome.total != outcome.natural) {
                add(OutcomePart(R.string.outcome_d20_total, listOf(outcome.total)))
            }
        }
        return when (outcome.kind) {
            D20Kind.CRITICAL -> OutcomeText(OutcomePart(R.string.outcome_d20_critical), details, OutcomeTone.GOOD)
            D20Kind.FUMBLE -> OutcomeText(OutcomePart(R.string.outcome_d20_fumble), details, OutcomeTone.BAD)
            D20Kind.NORMAL -> OutcomeText(OutcomePart(R.string.outcome_d20_natural, listOf(outcome.natural)), details)
        }
    }

    private fun poker(outcome: GameOutcome.Poker): OutcomeText = OutcomeText(
        headline = OutcomePart(pokerHandRes(outcome.hand)),
        details = listOf(
            OutcomePart(R.string.outcome_poker_roll, listOf(outcome.rollNumber, PokerDice.MAX_ROLLS)),
        ),
        tone = if (outcome.hand >= PokerHand.FULL_HOUSE) OutcomeTone.GOOD else OutcomeTone.NEUTRAL,
    )

    @StringRes
    fun pokerHandRes(hand: PokerHand): Int = when (hand) {
        PokerHand.NOTHING -> R.string.poker_nothing
        PokerHand.PAIR -> R.string.poker_pair
        PokerHand.TWO_PAIR -> R.string.poker_two_pair
        PokerHand.THREE_OF_A_KIND -> R.string.poker_three_of_a_kind
        PokerHand.SMALL_STRAIGHT -> R.string.poker_small_straight
        PokerHand.LARGE_STRAIGHT -> R.string.poker_large_straight
        PokerHand.FULL_HOUSE -> R.string.poker_full_house
        PokerHand.FOUR_OF_A_KIND -> R.string.poker_four_of_a_kind
        PokerHand.FIVE_OF_A_KIND -> R.string.poker_five_of_a_kind
    }

    private fun coin(outcome: GameOutcome.CoinFlip): OutcomeText {
        if (outcome.heads + outcome.tails > 1) {
            return OutcomeText(OutcomePart(R.string.outcome_coin_count, listOf(outcome.heads, outcome.tails)))
        }
        return OutcomeText(
            OutcomePart(if (outcome.isHeads) R.string.outcome_coin_heads else R.string.outcome_coin_tails),
        )
    }

    private fun fudge(outcome: GameOutcome.Fudge): OutcomeText {
        val headline = when {
            outcome.total > 0 -> OutcomePart(R.string.outcome_fudge_positive, listOf(outcome.total))
            outcome.total < 0 -> OutcomePart(R.string.outcome_fudge_negative, listOf(-outcome.total))
            else -> OutcomePart(R.string.outcome_fudge_zero)
        }
        return OutcomeText(
            headline = headline,
            details = listOf(
                OutcomePart(R.string.outcome_fudge_counts, listOf(outcome.plus, outcome.blank, outcome.minus)),
            ),
            tone = when {
                outcome.total > 0 -> OutcomeTone.GOOD
                outcome.total < 0 -> OutcomeTone.BAD
                else -> OutcomeTone.NEUTRAL
            },
        )
    }
}

/** Resolves the part against the current locale. */
@Composable
fun OutcomePart.resolve(): String = stringResource(resId, *args.toTypedArray())

/** Headline and details joined on one line, e.g. "ตอง 4 · สูง (12)". */
@Composable
fun OutcomeText.resolveLine(): String {
    val parts = ArrayList<String>(details.size + 1)
    parts.add(headline.resolve())
    for (detail in details) parts.add(detail.resolve())
    return parts.joinToString(" · ")
}
