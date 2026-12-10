package com.handshake.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.sqrt

data class RecordedShake(val samples: List<Float>, val energy: Double, val durationMs: Long)

/**
 * Records accelerometer magnitude (in g) for a short window.
 * The same window on both phones is what the server compares.
 */
suspend fun recordShake(
    context: Context,
    durationMs: Long = 2400,
    onSample: ((List<Float>) -> Unit)? = null,
): RecordedShake = suspendCancellableCoroutine { cont ->
    val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (manager == null || sensor == null) {
        cont.resume(RecordedShake(emptyList(), 0.0, 0))
        return@suspendCancellableCoroutine
    }

    val samples = ArrayList<Float>(320)
    val handler = Handler(Looper.getMainLooper())
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val gravity = 9.80665f
            val x = event.values[0] / gravity
            val y = event.values[1] / gravity
            val z = event.values[2] / gravity
            samples.add(sqrt(x * x + y * y + z * z))
            if (samples.size % 3 == 0) onSample?.invoke(samples.toList())
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME, handler)
    val start = SystemClock.elapsedRealtime()

    handler.postDelayed({
        manager.unregisterListener(listener)
        val elapsed = SystemClock.elapsedRealtime() - start
        cont.resume(RecordedShake(samples.toList(), varianceOf(samples), elapsed))
    }, durationMs)

    cont.invokeOnCancellation { manager.unregisterListener(listener) }
}

fun varianceOf(values: List<Float>): Double {
    if (values.isEmpty()) return 0.0
    val mean = values.sumOf { it.toDouble() } / values.size
    return values.sumOf { (it - mean) * (it - mean) } / values.size
}
