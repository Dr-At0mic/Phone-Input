package app.phoneinput.android.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import app.phoneinput.android.stream.GamepadChannel
import app.phoneinput.gamepad.PadMotion
import kotlin.math.atan2
import kotlin.math.hypot

/** Whether this phone can aim (gyroscope) and steer (gravity or accelerometer). */
class PadMotionSupport(context: Context) {
    private val manager = context.getSystemService(SensorManager::class.java)
    val gyroscope: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    val gravity: Sensor? = manager?.let { it.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }

    fun supports(motion: PadMotion): Boolean = when (motion) {
        PadMotion.Off -> true
        PadMotion.Steer -> gravity != null
        PadMotion.Aim, PadMotion.AimWhileHeld -> gyroscope != null && gravity != null
    }
}

/** Feeds turning (aim) or tilting (steer) the phone into the controller while [motion] is on. */
@Composable
fun PadMotionSensor(motion: PadMotion) {
    if (motion == PadMotion.Off) return
    val context = LocalContext.current
    val view = LocalView.current
    val support = remember { PadMotionSupport(context) }
    DisposableEffect(motion) {
        val manager = context.getSystemService(SensorManager::class.java)
        if (manager == null || !support.supports(motion)) return@DisposableEffect onDispose {}
        val thread = HandlerThread("pi-pad-motion").apply { start() }
        val listener = object : SensorEventListener {
            private var gx = 0f
            private var gy = 0f
            private var gz = 9.8f

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

            override fun onSensorChanged(e: SensorEvent) {
                // The sensor's axes are the phone's; turn them to the screen as it's held now.
                val (x, y) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> -e.values[1] to e.values[0]
                    Surface.ROTATION_180 -> -e.values[0] to -e.values[1]
                    Surface.ROTATION_270 -> e.values[1] to -e.values[0]
                    else -> e.values[0] to e.values[1]
                }
                val z = e.values[2]
                if (e.sensor.type != Sensor.TYPE_GYROSCOPE) {
                    gx = x
                    gy = y
                    gz = z
                    // Like a wheel: works the same whether the phone is held upright or leaned back.
                    if (motion == PadMotion.Steer) GamepadChannel.input { tilt(atan2(-x, hypot(y, z))) }
                    return
                }
                val g = hypot(hypot(gx, gy), gz)
                if (g < 1f) return
                // Turning left or right is measured around the vertical, so it works at any angle.
                val yaw = (x * gx + y * gy + z * gz) / g
                GamepadChannel.input { gyro(-yaw, -x) }
            }
        }
        val handler = Handler(thread.looper)
        support.gravity?.let { manager.registerListener(listener, it, PERIOD_US, handler) }
        if (motion != PadMotion.Steer) support.gyroscope?.let { manager.registerListener(listener, it, PERIOD_US, handler) }
        onDispose {
            manager.unregisterListener(listener)
            thread.quitSafely()
            GamepadChannel.input {
                gyro(0f, 0f)
                tilt(0f)
            }
        }
    }
}

/** 200 per second, the most Android allows without an extra permission. */
private const val PERIOD_US = 5_000
