package com.example.game.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Hardware gyroscope reader feeding smooth angular look deltas when enabled in Settings.
 */
class GyroscopeController(
    context: Context,
    private val onDelta: (yawDelta: Float, pitchDelta: Float) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var active = false
    private var lastTimestampNs = 0L

    val isSupported: Boolean get() = gyroSensor != null

    fun setEnabled(enabled: Boolean) {
        if (enabled && !active && gyroSensor != null) {
            lastTimestampNs = 0L
            sensorManager?.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
            active = true
        } else if (!enabled && active) {
            sensorManager?.unregisterListener(this)
            active = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        if (lastTimestampNs != 0L) {
            val dt = ((e.timestamp - lastTimestampNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
            // In landscape orientation, device X/Y axes rotate yaw and pitch smoothly
            val yawRate = -e.values[0]
            val pitchRate = -e.values[1]
            if (kotlin.math.abs(yawRate) > 0.03f || kotlin.math.abs(pitchRate) > 0.03f) {
                onDelta(yawRate * dt, pitchRate * dt)
            }
        }
        lastTimestampNs = e.timestamp
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        setEnabled(false)
    }
}
