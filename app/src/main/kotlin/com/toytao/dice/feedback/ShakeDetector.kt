package com.toytao.dice.feedback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.sqrt

/**
 * Pure shake logic: feed it the acceleration in g and a timestamp, and it reports a shake when
 * the force passes [thresholdG], at most once every [debounceNanos].
 */
class ShakeGate(
    private val thresholdG: Float = DEFAULT_THRESHOLD_G,
    private val debounceNanos: Long = DEFAULT_DEBOUNCE_NANOS,
) {
    private var lastShakeNanos: Long? = null

    fun onSample(gForce: Float, timestampNanos: Long): Boolean {
        if (gForce < thresholdG) return false
        val last = lastShakeNanos
        if (last != null && timestampNanos - last < debounceNanos) return false
        lastShakeNanos = timestampNanos
        return true
    }

    companion object {
        const val DEFAULT_THRESHOLD_G = 2.4f
        const val DEFAULT_DEBOUNCE_NANOS = 900_000_000L
    }
}

/** Adapts accelerometer events to a [ShakeGate]. */
class ShakeDetector(private val onShake: () -> Unit) : SensorEventListener {
    private val gate = ShakeGate()

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || event.values.size < 3) return
        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        val z = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(x * x + y * y + z * z)
        if (gate.onSample(gForce, event.timestamp)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/**
 * Calls [onShake] when the device is shaken while the screen is resumed and [enabled] is true.
 * The sensor listener is unregistered on pause, so nothing runs in the background.
 */
@Composable
fun ShakeToRollEffect(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    val detector = remember { ShakeDetector { currentOnShake() } }

    LifecycleResumeEffect(enabled) {
        val manager = if (enabled) {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        } else {
            null
        }
        val accelerometer = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager != null && accelerometer != null) {
            manager.registerListener(detector, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        onPauseOrDispose {
            manager?.unregisterListener(detector)
        }
    }
}
