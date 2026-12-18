package com.example.detection

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class ShockReading(
    val peakAccelerationMs2: Float = 0f,
    val impactDetected: Boolean = false,
    val timestampMs: Long = 0L
)

class RoadShockSensorMonitor(context: Context) {
    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun observeShockReadings(thresholdMs2: Float = 7.5f): Flow<ShockReading> = callbackFlow {
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || sensor == null) {
            trySend(ShockReading())
            awaitClose { }
            return@callbackFlow
        }

        val usesGravity = sensor.type == Sensor.TYPE_ACCELEROMETER
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values.getOrNull(0) ?: 0f
                val y = event.values.getOrNull(1) ?: 0f
                val z = event.values.getOrNull(2) ?: 0f
                val magnitude = sqrt(x * x + y * y + z * z)
                val netImpulse = if (usesGravity) abs(magnitude - SensorManager.GRAVITY_EARTH) else magnitude

                trySend(
                    ShockReading(
                        peakAccelerationMs2 = netImpulse,
                        impactDetected = netImpulse >= thresholdMs2,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
