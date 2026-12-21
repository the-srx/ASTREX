package com.astrex.sensor

import kotlin.math.cos
import kotlin.math.sin

class Basis(val right: FloatArray, val up: FloatArray, val fwd: FloatArray) {
    companion object {
        fun default() = fromAzAlt(180f, 45f)

        /** Camera looking at azimuth/altitude (degrees), horizon kept level. */
        fun fromAzAlt(azDeg: Float, altDeg: Float): Basis {
            val az = Math.toRadians(azDeg.toDouble())
            val alt = Math.toRadians(altDeg.toDouble())
            val sa = sin(az).toFloat(); val ca = cos(az).toFloat()
            val sl = sin(alt).toFloat(); val cl = cos(alt).toFloat()
            return Basis(
                right = floatArrayOf(ca, -sa, 0f),
                up = floatArrayOf(-sl * sa, -sl * ca, cl),
                fwd = floatArrayOf(cl * sa, cl * ca, sl)
            )
        }
    }
}
