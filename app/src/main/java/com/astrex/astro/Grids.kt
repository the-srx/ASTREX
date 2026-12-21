package com.astrex.astro

import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** Several polylines of unit vectors (E, N, U) stored in one array. starts has size + 1 entries (point indices). */
class PolyLines(val pts: FloatArray, val starts: IntArray) {
    val count: Int get() = starts.size - 1
}

/** Builds the grid and reference lines. Equatorial lines depend on the time (sidereal time), the others do not. */
object Grids {
    private class Builder {
        val lines = ArrayList<FloatArray>()
        fun add(points: List<FloatArray>) {
            val a = FloatArray(points.size * 3)
            for ((i, p) in points.withIndex()) { a[i * 3] = p[0]; a[i * 3 + 1] = p[1]; a[i * 3 + 2] = p[2] }
            lines.add(a)
        }
        fun build(): PolyLines {
            var total = 0
            for (l in lines) total += l.size / 3
            val pts = FloatArray(total * 3)
            val starts = IntArray(lines.size + 1)
            var o = 0
            for ((i, l) in lines.withIndex()) {
                starts[i] = o / 3
                System.arraycopy(l, 0, pts, o, l.size)
                o += l.size
            }
            starts[lines.size] = o / 3
            return PolyLines(pts, starts)
        }
    }

    private fun eqToHorizon(raDeg: Double, decDeg: Double, lst: Double, lat: Double): FloatArray {
        val v = FloatArray(3)
        AstroMath.toHorizonVector(raDeg, decDeg, lst, lat, v, 0)
        return v
    }

    /** RA/Dec grid: declination circles every 15 degrees and hour circles every 15 degrees (1 hour). */
    fun equatorial(lst: Double, lat: Double): PolyLines {
        val b = Builder()
        var dec = -75
        while (dec <= 75) {
            if (dec != 0) {
                b.add((0..120).map { eqToHorizon(it * 3.0, dec.toDouble(), lst, lat) })
            }
            dec += 15
        }
        for (h in 0 until 24) {
            b.add((0..60).map { eqToHorizon(h * 15.0, -90.0 + it * 3.0, lst, lat) })
        }
        return b.build()
    }

    fun celestialEquator(lst: Double, lat: Double): PolyLines {
        val b = Builder()
        b.add((0..120).map { eqToHorizon(it * 3.0, 0.0, lst, lat) })
        return b.build()
    }

    fun ecliptic(lst: Double, lat: Double, jd: Double): PolyLines {
        val eps = (23.439 - 0.0000004 * (jd - AstroMath.J2000)) * AstroMath.DEG
        val b = Builder()
        b.add((0..120).map {
            val lam = it * 3.0 * AstroMath.DEG
            val ra = AstroMath.norm360(atan2(cos(eps) * sin(lam), cos(lam)) / AstroMath.DEG)
            val dec = asin(sin(eps) * sin(lam)) / AstroMath.DEG
            eqToHorizon(ra, dec, lst, lat)
        })
        return b.build()
    }

    /** Altitude circles every 15 degrees and azimuth lines every 30 degrees. Fixed to the horizon. */
    fun azimuthal(): PolyLines {
        val b = Builder()
        fun v(az: Double, alt: Double): FloatArray {
            val a = Math.toRadians(az)
            val h = Math.toRadians(alt)
            return floatArrayOf((sin(a) * cos(h)).toFloat(), (cos(a) * cos(h)).toFloat(), sin(h).toFloat())
        }
        var alt = -75
        while (alt <= 75) {
            b.add((0..120).map { v(it * 3.0, alt.toDouble()) })
            alt += 15
        }
        for (az in 0 until 360 step 30) {
            b.add((0..60).map { v(az.toDouble(), -90.0 + it * 3.0) })
        }
        return b.build()
    }
}
