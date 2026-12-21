package com.astrex.astro

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A ground mesh around the observer: a ridge line (the silhouette) plus rings down to the nadir.
 * The mesh is static; only its colours change with the time of day.
 */
class Landscape(val style: Int) {
    companion object {
        val STYLE_NAMES = arrayOf("Plains", "Hills", "Mountains", "Forest", "City")
        const val COLS = 721                      // one column every 0.5 degrees of azimuth
        private val RING_ALT = floatArrayOf(Float.NaN, -8f, -25f, -50f, -90f)   // NaN = the ridge itself
        val RINGS = RING_ALT.size

        // day colour, night colour per style (r, g, b)
        private val DAY = arrayOf(
            intArrayOf(78, 104, 56), intArrayOf(64, 94, 52), intArrayOf(102, 108, 118),
            intArrayOf(30, 72, 42), intArrayOf(66, 72, 88)
        )
        private val NIGHT = arrayOf(
            intArrayOf(10, 17, 14), intArrayOf(9, 16, 13), intArrayOf(14, 18, 26),
            intArrayOf(6, 14, 11), intArrayOf(10, 12, 18)
        )
        private val RING_SHADE = floatArrayOf(1.15f, 0.9f, 0.72f, 0.58f, 0.5f)

        private fun hash(i: Int, seed: Int): Float {
            var h = i * 374761393 + seed * 668265263
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xFFFFFF) / 16777215f
        }

        /** Smooth value noise that repeats exactly every 360 degrees. cellDeg must divide 360. */
        private fun noise(azDeg: Float, cellDeg: Float, seed: Int): Float {
            val n = (360f / cellDeg).toInt()
            val x = azDeg / 360f * n
            val i0 = floor(x).toInt()
            val f = x - i0
            val u = f * f * (3f - 2f * f)
            val a = hash(Math.floorMod(i0, n), seed)
            val b = hash(Math.floorMod(i0 + 1, n), seed)
            return a + (b - a) * u
        }

        private fun fbm(az: Float, cell: Float, seed: Int): Float =
            0.6f * noise(az, cell, seed) + 0.3f * noise(az, cell / 2f, seed + 7) + 0.1f * noise(az, cell / 4f, seed + 13)

        /** Height of the skyline above the mathematical horizon, in degrees. */
        fun ridgeDeg(style: Int, az: Float): Float = when (style) {
            0 -> 0.2f * noise(az, 6f, 3)
            1 -> 0.6f + 3.0f * fbm(az, 30f, 5)
            2 -> {
                val r = 1f - abs(2f * fbm(az, 20f, 11) - 1f)          // ridged noise: sharp peaks
                1.5f + 9.5f * r * r + 1.2f * noise(az, 3f, 17)
            }
            3 -> {
                val tree = floor(az / 1.5f).toInt()
                val frac = az / 1.5f - tree
                val tip = 1f - abs(frac - 0.5f) * 2f                      // triangle: a conifer top
                val th = 1.0f + 2.4f * hash(tree, 21)
                val t = tip.coerceAtLeast(0f)
                0.9f + 1.2f * fbm(az, 40f, 23) + th * (0.6f * t + 0.4f * t * t)
            }
            else -> {
                var h = 0.6f
                var a = 0f
                var idx = 0
                while (a <= az && idx < 200) {                          // buildings of varying width and height
                    val w = 2.5f + 4.5f * hash(idx, 31)
                    val ht = 1.2f + 7f * hash(idx, 37) * hash(idx, 41)
                    if (az < a + w) { h = ht; break }
                    a += w
                    idx++
                }
                h
            }
        }
    }

    val vec = FloatArray(COLS * RINGS * 3)
    val indices: ShortArray
    val vertexCount = COLS * RINGS

    init {
        for (c in 0 until COLS) {
            val az = min(c * 0.5f, 360f)
            val azR = Math.toRadians(az.toDouble())
            for (r in 0 until RINGS) {
                val alt = if (r == 0) ridgeDeg(style, if (c == COLS - 1) 0f else az) else RING_ALT[r]
                val altR = Math.toRadians(alt.toDouble())
                val i = (r * COLS + c) * 3
                vec[i] = (sin(azR) * cos(altR)).toFloat()
                vec[i + 1] = (cos(azR) * cos(altR)).toFloat()
                vec[i + 2] = sin(altR).toFloat()
            }
        }
        val idx = ShortArray((COLS - 1) * (RINGS - 1) * 6)
        var n = 0
        for (r in 0 until RINGS - 1) {
            for (c in 0 until COLS - 1) {
                val a = (r * COLS + c).toShort()
                val b = (r * COLS + c + 1).toShort()
                val d = ((r + 1) * COLS + c).toShort()
                val e = ((r + 1) * COLS + c + 1).toShort()
                idx[n++] = a; idx[n++] = b; idx[n++] = d
                idx[n++] = b; idx[n++] = e; idx[n++] = d
            }
        }
        indices = idx
    }

    /** Fills per-vertex colours (ARGB). [day] is 0 at night, 1 in daylight. */
    fun colors(out: IntArray, day: Float, alpha: Int) {
        val dayC = DAY[style]
        val nightC = NIGHT[style]
        for (r in 0 until RINGS) {
            val shade = RING_SHADE[r]
            val rr = ((nightC[0] + (dayC[0] - nightC[0]) * day) * shade).toInt().coerceIn(0, 255)
            val gg = ((nightC[1] + (dayC[1] - nightC[1]) * day) * shade).toInt().coerceIn(0, 255)
            val bb = ((nightC[2] + (dayC[2] - nightC[2]) * day) * shade).toInt().coerceIn(0, 255)
            val color = (alpha shl 24) or (rr shl 16) or (gg shl 8) or bb
            for (c in 0 until COLS) out[r * COLS + c] = color
        }
    }

    /** Skyline height (degrees) at an azimuth, used for hiding labels behind the ground. */
    fun heightAt(azDeg: Float): Float = ridgeDeg(style, ((azDeg % 360f) + 360f) % 360f)

    fun maxHeight(): Float {
        var m = 0f
        for (c in 0 until COLS) m = max(m, ridgeDeg(style, c * 0.5f))
        return m
    }
}
