package com.sleepapp.rhythm.monitor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.PowerManager
import com.sleepapp.rhythm.domain.Signals
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Collections
import kotlin.math.sqrt

/** Reads the phone's own state. No microphone, no network. */
class SignalSampler(private val context: Context) : SignalSource {
    override suspend fun sample(now: Instant): Signals {
        val power = context.getSystemService(PowerManager::class.java)
        val battery = context.getSystemService(BatteryManager::class.java)
        return Signals(
            at = now,
            screenOn = power.isInteractive,
            moving = isMoving(),
            dark = isDark(),
            charging = battery.isCharging,
        )
    }

    private suspend fun isMoving(): Boolean {
        val samples = readSensor(Sensor.TYPE_ACCELEROMETER, 3_000)
        if (samples.size < MIN_ACCEL_SAMPLES) return false
        val magnitudes = samples.map { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }
        val mean = magnitudes.average()
        val std = sqrt(magnitudes.sumOf { (it - mean) * (it - mean) } / magnitudes.size)
        return std > MOVING_STD
    }

    /** No light sensor counts as dark: the other signals still gate the decision. */
    private suspend fun isDark(): Boolean {
        val lux = readSensor(Sensor.TYPE_LIGHT, 1_500).lastOrNull()?.get(0) ?: return true
        return lux < DARK_LUX
    }

    private suspend fun readSensor(type: Int, millis: Long): List<FloatArray> {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager.getDefaultSensor(type) ?: return emptyList()
        val values = Collections.synchronizedList(mutableListOf<FloatArray>())
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { values += event.values.clone() }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        try { delay(millis) } finally { manager.unregisterListener(listener) }
        return synchronized(values) { values.toList() }
    }

    private companion object {
        const val MIN_ACCEL_SAMPLES = 5
        const val MOVING_STD = 0.15   // m/s^2; starting guess, tune with the signal log
        const val DARK_LUX = 10f      // starting guess, tune with the signal log
    }
}
