package com.wasimaster.wmkeyboard.ime

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.wasimaster.wmkeyboard.core.settings.ShakeSensitivity

/**
 * A shake of the phone, for the keyboard's shake action (#1429). What counts as
 * one is [ShakeReading]'s, which the settings app's shake-to-send-feedback
 * reads with too.
 *
 * The accelerometer is only listened to between [setListening] true and false,
 * which the service ties to the keyboard being on screen with an action set:
 * a sensor kept running behind a hidden keyboard costs battery for a shake
 * nobody can see the answer to.
 */
internal class ShakeDetector(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val reading = ShakeReading(SHAKE_COOLDOWN_MS)
    private var registered = false

    /** Starts or stops listening; repeating the current state does nothing. */
    fun setListening(on: Boolean, sensitivity: ShakeSensitivity = reading.sensitivity) {
        reading.sensitivity = sensitivity
        if (on == registered) return
        if (on) {
            val sensor = accel ?: return
            // Fast enough to see the phone turn around: at the slower rate for
            // the user interface a quick shake has a reading or two each way.
            registered = sensors?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME) == true
        } else {
            sensors?.unregisterListener(this)
            registered = false
            reading.reset()
        }
        KeyboardControls.setShakeClaimed(registered)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val at = event.timestamp / NANOS_PER_MS
        if (reading.add(event.values[0], event.values[1], event.values[2], at)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        /** After a shake, the next is ignored for this long. */
        const val SHAKE_COOLDOWN_MS = 1_500L

        const val NANOS_PER_MS = 1_000_000L
    }
}
