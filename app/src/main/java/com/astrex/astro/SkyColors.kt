package com.astrex.astro

import com.astrex.ui.Projector
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Colour of the sky for a given Sun altitude: blue day, orange twilight, dark night. */
object SkyColors {
    private val ALTS = floatArrayOf(-18f, -12f, -6f, -2f, 0f, 3f, 8f, 20f, 90f)
    private val ZENITH = arrayOf(
        floatArrayOf(5f, 7f, 15f), floatArrayOf(8f, 12f, 32f), floatArrayOf(24f, 34f, 78f),
        floatArrayOf(40f, 60f, 120f), floatArrayOf(55f, 85f, 150f), floatArrayOf(60f, 100f, 170f),
        floatArrayOf(68f, 120f, 200f), floatArrayOf(72f, 130f, 215f), floatArrayOf(70f, 128f, 215f)
    )
    private val HORIZON = arrayOf(
        floatArrayOf(9f, 12f, 26f), floatArrayOf(30f, 30f, 62f), floatArrayOf(110f, 75f, 105f),
        floatArrayOf(235f, 130f, 85f), floatArrayOf(255f, 165f, 95f), floatArrayOf(255f, 190f, 130f),
        floatArrayOf(190f, 215f, 240f), floatArrayOf(165f, 205f, 242f), floatArrayOf(160f, 200f, 240f)
    )

    /** 0 = full night, 1 = full day. */
    fun dayFactor(sunAltDeg: Float): Float = ((sunAltDeg + 6f) / 12f).coerceIn(0f, 1f)

    private fun interp(table: Array<FloatArray>, alt: Float, out: FloatArray) {
        val a = alt.coerceIn(ALTS.first(), ALTS.last())
        var i = 0
        while (i < ALTS.size - 2 && a > ALTS[i + 1]) i++
        val t = (a - ALTS[i]) / (ALTS[i + 1] - ALTS[i])
        for (k in 0..2) out[k] = table[i][k] + (table[i + 1][k] - table[i][k]) * t
    }

    /**
     * Fills a small image ([w] x [h]) with the sky colour seen through the current view.
     * It is drawn stretched over the whole screen; the colours are smooth so this looks fine.
     */
    fun render(
        out: IntArray, w: Int, h: Int, screenW: Float, screenH: Float,
        proj: Projector, sunVec: FloatArray, sunAltDeg: Float
    ) {
        val zen = FloatArray(3)
        val hor = FloatArray(3)
        interp(ZENITH, sunAltDeg, zen)
        interp(HORIZON, sunAltDeg, hor)
        val sunGlowStrength = ((sunAltDeg + 8f) / 14f).coerceIn(0f, 1f)
        val twilight = (1f - abs(sunAltDeg + 3f) / 9f).coerceIn(0f, 1f)
        for (iy in 0 until h) {
            for (ix in 0 until w) {
                val sx = (ix + 0.5f) / w * screenW
                val sy = (iy + 0.5f) / h * screenH
                val bx = (sx - proj.cx) / proj.k
                val by = (proj.cy - sy) / proj.k
                val rho2 = bx * bx + by * by
                val zf = (4f - rho2) / (4f + rho2)
                val s = (4f + rho2) / 4f
                val xr = bx / s
                val yu = by / s
                val ex = xr * proj.rx + yu * proj.ux + zf * proj.fx
                val nx = xr * proj.ry + yu * proj.uy + zf * proj.fy
                val up = xr * proj.rz + yu * proj.uz + zf * proj.fz
                val alt = Math.toDegrees(asin(up.toDouble().coerceIn(-1.0, 1.0))).toFloat()
                val t = (1f - max(alt, 0f) / 55f).coerceIn(0f, 1f)
                val tt = t * t
                var r = zen[0] + (hor[0] - zen[0]) * tt
                var g = zen[1] + (hor[1] - zen[1]) * tt
                var b = zen[2] + (hor[2] - zen[2]) * tt
                if (alt < 0f) { r *= 0.75f; g *= 0.75f; b *= 0.75f }
                val cs = ex * sunVec[0] + nx * sunVec[1] + up * sunVec[2]
                if (cs > 0f) {
                    val glow = (0.55f * cs.pow(24f) + 0.18f * cs.pow(4f)) * sunGlowStrength
                    r += 255f * glow; g += 215f * glow; b += 150f * glow
                    val warm = twilight * cs * cs * (1f - t) * 0.6f
                    r += 255f * warm; g += 110f * warm; b += 50f * warm
                }
                out[iy * w + ix] = (255 shl 24) or
                    (min(255f, r).toInt() shl 16) or (min(255f, g).toInt() shl 8) or min(255f, b).toInt()
            }
        }
    }
}
