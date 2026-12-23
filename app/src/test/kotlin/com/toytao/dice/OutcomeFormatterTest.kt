package com.toytao.dice

import com.toytao.dice.core.D20Kind
import com.toytao.dice.core.D20Mode
import com.toytao.dice.core.GameOutcome
import com.toytao.dice.core.HiLoBand
import com.toytao.dice.core.ParseError
import com.toytao.dice.core.PokerHand
import com.toytao.dice.ui.games.OutcomeFormatter
import com.toytao.dice.ui.games.OutcomeTone
import com.toytao.dice.ui.roll.notationErrorRes
import org.junit.Assert.assertEquals
import org.junit.Test

class OutcomeFormatterTest {

    @Test
    fun hiLoBandsMapToTheirOwnStrings() {
        val low = OutcomeFormatter.format(GameOutcome.HiLo(7, HiLoBand.LOW, false, null, null, listOf(1, 2, 4)))
        assertEquals(R.string.outcome_hilo_low, low.headline.resId)
        assertEquals(listOf<Any>(7), low.headline.args)

        val eleven = OutcomeFormatter.format(GameOutcome.HiLo(11, HiLoBand.HILO, false, null, 5, listOf(1, 5, 5)))
        assertEquals(R.string.outcome_hilo_eleven, eleven.headline.resId)
        assertEquals(R.string.outcome_hilo_pair, eleven.details.single().resId)

        val triple = OutcomeFormatter.format(GameOutcome.HiLo(12, HiLoBand.HIGH, true, 4, null, listOf(4, 4, 4)))
        assertEquals(R.string.outcome_hilo_triple, triple.headline.resId)
        assertEquals(R.string.outcome_hilo_high, triple.details.single().resId)
        assertEquals(OutcomeTone.GOOD, triple.tone)
    }

    @Test
    fun d20CriticalAndFumbleSetTheTone() {
        val critical = OutcomeFormatter.format(GameOutcome.D20Check(20, 25, D20Kind.CRITICAL, D20Mode.ADVANTAGE, 3))
        assertEquals(R.string.outcome_d20_critical, critical.headline.resId)
        assertEquals(OutcomeTone.GOOD, critical.tone)
        assertEquals(
            listOf(R.string.outcome_d20_advantage, R.string.outcome_d20_discarded, R.string.outcome_d20_total),
            critical.details.map { it.resId },
        )

        val fumble = OutcomeFormatter.format(GameOutcome.D20Check(1, 1, D20Kind.FUMBLE, D20Mode.NORMAL, null))
        assertEquals(OutcomeTone.BAD, fumble.tone)

        val plain = OutcomeFormatter.format(GameOutcome.D20Check(12, 12, D20Kind.NORMAL, D20Mode.NORMAL, null))
        assertEquals(R.string.outcome_d20_natural, plain.headline.resId)
        assertEquals(emptyList<Int>(), plain.details.map { it.resId })
    }

    @Test
    fun everyPokerHandAndParseErrorHasADistinctString() {
        val hands = PokerHand.entries.map { OutcomeFormatter.pokerHandRes(it) }
        assertEquals(hands.size, hands.toSet().size)
        val errors = ParseError.entries.map { notationErrorRes(it) }
        assertEquals(errors.size, errors.toSet().size)
    }

    @Test
    fun doublesAndCoinsAreReported() {
        val double = OutcomeFormatter.format(GameOutcome.TwoDice(3, 3, 6, true))
        assertEquals(R.string.outcome_double, double.headline.resId)
        val coins = OutcomeFormatter.format(GameOutcome.CoinFlip(true, 2, 1))
        assertEquals(R.string.outcome_coin_count, coins.headline.resId)
        assertEquals(listOf<Any>(2, 1), coins.headline.args)
    }
}
