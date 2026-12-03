package com.rkdevstudios.geoproof.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs

/**
 * Streams headings in degrees clockwise from north, corrected for the current display
 * rotation and low-pass filtered so the reading does not jitter while the phone is still.
 */
class CompassManager(private val context: Context) {

    fun headings(): Flow<Float> = callbackFlow {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        if (sensorManager == null || rotationSensor == null) {
            close()
            return@callbackFlow
        }

        val screenOffset = context.screenRotationDegrees()
        var smoothed: Float? = null

        val listener = object : SensorEventListener {
            private val rotationMatrix = FloatArray(9)
            private val orientation = FloatArray(3)

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)

                val azimuth = Math.toDegrees(orientation[0].toDouble()).toFloat()
                val target = normalize(azimuth + screenOffset)

                val previous = smoothed
                smoothed = if (previous == null) target else lowPass(previous, target)
                trySend(smoothed ?: target)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}

private const val SMOOTHING = 0.15f

private fun normalize(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

/** Interpolates across the 0°/360° seam instead of the long way around. */
private fun lowPass(previous: Float, target: Float): Float {
    val delta = ((target - previous + 540f) % 360f) - 180f
    return normalize(previous + delta * SMOOTHING)
}

@Suppress("DEPRECATION")
private fun Context.screenRotationDegrees(): Float {
    val windowManager = getSystemService(WindowManager::class.java) ?: return 0f
    val rotation = runCatching { windowManager.defaultDisplay.rotation }
        .getOrDefault(Surface.ROTATION_0)

    return when (rotation) {
        Surface.ROTATION_90 -> 90f
        Surface.ROTATION_180 -> 180f
        Surface.ROTATION_270 -> -90f
        else -> 0f
    }
}

/** Circular distance between two headings, useful for tests and UI smoothing. */
internal fun headingDelta(from: Float, to: Float): Float = abs(((to - from + 540f) % 360f) - 180f)
