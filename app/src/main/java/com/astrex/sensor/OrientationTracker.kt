package com.astrex.sensor

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class OrientationTracker(context: Context) : SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val isAvailable: Boolean get() = sensor != null

    var onBasis: ((Basis) -> Unit)? = null
    var onAccuracy: ((Int) -> Unit)? = null

    private var declRad = 0.0
    private val rot = FloatArray(9)
    private val nf = FloatArray(3)
    private val nu = FloatArray(3)
    private val f = FloatArray(3)
    private val u = FloatArray(3)
    private var initialised = false

    /** Magnetic north differs from true north; correct it for this location. */
    fun setLocation(latDeg: Double, lonDeg: Double) {
        val g = GeomagneticField(latDeg.toFloat(), lonDeg.toFloat(), 0f, System.currentTimeMillis())
        declRad = Math.toRadians(g.declination.toDouble())
    }

    fun start() {
        sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sm.unregisterListener(this)
        initialised = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, event.values)
        // Phone axes in the world (East, North, Up) frame.
        // forward = out of the BACK of the phone (-Z), up = the phone's top edge (+Y).
        nf[0] = -rot[2]; nf[1] = -rot[5]; nf[2] = -rot[8]
        nu[0] = rot[1]; nu[1] = rot[4]; nu[2] = rot[7]

        if (!initialised) {
            for (i in 0..2) { f[i] = nf[i]; u[i] = nu[i] }
            initialised = true
        } else {
            // Adaptive smoothing: heavy smoothing while the phone is nearly still (removes jitter),
            // almost none while it moves fast (removes the laggy, rubber-band feeling).
            val dx = nf[0] - f[0]; val dy = nf[1] - f[1]; val dz = nf[2] - f[2]
            val moved = sqrt(dx * dx + dy * dy + dz * dz)
            val alpha = (0.10f + moved * 7f).coerceAtMost(1f)
            for (i in 0..2) {
                f[i] += alpha * (nf[i] - f[i])
                u[i] += alpha * (nu[i] - u[i])
            }
        }
        normalise(f)
        val d = f[0] * u[0] + f[1] * u[1] + f[2] * u[2]       // keep u perpendicular to f
        for (i in 0..2) u[i] -= d * f[i]
        normalise(u)
        val r = floatArrayOf(
            f[1] * u[2] - f[2] * u[1],
            f[2] * u[0] - f[0] * u[2],
            f[0] * u[1] - f[1] * u[0]
        )
        onBasis?.invoke(Basis(trueNorth(r), trueNorth(u), trueNorth(f)))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        onAccuracy?.invoke(accuracy)
    }

    private fun trueNorth(v: FloatArray): FloatArray {
        val c = cos(declRad).toFloat()
        val s = sin(declRad).toFloat()
        return floatArrayOf(v[0] * c + v[1] * s, -v[0] * s + v[1] * c, v[2])
    }

    private fun normalise(v: FloatArray) {
        val n = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (n > 1e-6f) for (i in 0..2) v[i] /= n
    }
}
