package com.toytao.dice.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short vibrations for the start of a roll and for the result. */
class Haptics(context: Context) {
    private val vibrator: Vibrator? = findVibrator(context.applicationContext)

    /** A light tick as the dice leave the hand. */
    fun rollStart() = vibrate(ROLL_START_MS)

    /** A firmer bump when the dice settle. */
    fun result() = vibrate(RESULT_MS)

    private fun vibrate(millis: Long) {
        val target = vibrator ?: return
        try {
            if (!target.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                target.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                target.vibrate(millis)
            }
        } catch (e: SecurityException) {
            // Vibration is optional feedback.
        }
    }

    private fun findVibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private companion object {
        const val ROLL_START_MS = 18L
        const val RESULT_MS = 32L
    }
}
