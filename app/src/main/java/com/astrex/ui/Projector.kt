package com.astrex.ui

import com.astrex.sensor.Basis
import kotlin.math.tan

/**
 * Stereographic projection of local-horizon unit vectors (East, North, Up) onto the screen.
 * One instance is reused every frame, so nothing is allocated while drawing.
 */
class Projector {
    var rx = 1f; var ry = 0f; var rz = 0f        // screen "right" axis
    var ux = 0f; var uy = 0f; var uz = 1f        // screen "up" axis
    var fx = 0f; var fy = 1f; var fz = 0f        // view direction (forward)
    var cx = 0f; var cy = 0f; var k = 1f
    /** Pixels per radian at the last projected point (the stereographic scale grows towards the edges). */
    var lastScale = 1f

    fun set(b: Basis, w: Float, h: Float, fovDeg: Float) {
        rx = b.right[0]; ry = b.right[1]; rz = b.right[2]
        ux = b.up[0]; uy = b.up[1]; uz = b.up[2]
        fx = b.fwd[0]; fy = b.fwd[1]; fz = b.fwd[2]
        cx = w / 2f
        cy = h / 2f
        k = (w / 2f) / (2f * tan(Math.toRadians(fovDeg / 4.0)).toFloat())
    }

    /** Writes screen x, y to [out]. Returns false if the point is more than about 160 degrees from the view direction. */
    fun project(v: FloatArray, i: Int, out: FloatArray, minZf: Float = -0.95f): Boolean {
        val e = v[i]; val n = v[i + 1]; val u = v[i + 2]
        val zf = e * fx + n * fy + u * fz
        if (zf < minZf) return false
        val xr = e * rx + n * ry + u * rz
        val yu = e * ux + n * uy + u * uz
        val s = 2f / (1f + zf)
        lastScale = s * k
        out[0] = cx + xr * s * k
        out[1] = cy - yu * s * k
        return true
    }
}
