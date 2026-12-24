package com.toytao.dice.ui.roll

import com.toytao.dice.data.AnimationSpeed

/** Timing of the tumble animation, shared by the tray and the view model. */
object RollTiming {
    /** How long one die tumbles. */
    fun dieMillis(speed: AnimationSpeed): Int = when (speed) {
        AnimationSpeed.NORMAL -> 750
        AnimationSpeed.FAST -> 380
        AnimationSpeed.OFF -> 0
    }

    /** Delay between the start of one die and the next; shrinks as the tray fills up. */
    fun staggerMillis(speed: AnimationSpeed, diceCount: Int): Int {
        if (diceCount <= 1) return 0
        val (perDie, spread) = when (speed) {
            AnimationSpeed.NORMAL -> 60 to 300
            AnimationSpeed.FAST -> 30 to 150
            AnimationSpeed.OFF -> return 0
        }
        return minOf(perDie, spread / (diceCount - 1))
    }

    /** Time until the last die has settled. */
    fun totalMillis(speed: AnimationSpeed, diceCount: Int): Int {
        if (speed == AnimationSpeed.OFF || diceCount <= 0) return 0
        return dieMillis(speed) + staggerMillis(speed, diceCount) * (diceCount - 1)
    }
}
