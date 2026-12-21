package com.astrex.astro

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Equirectangular surface map (longitude across, latitude down) as packed ARGB pixels. */
class Texture(val w: Int, val h: Int, val px: IntArray) {
    /** Bilinear sample. u wraps around (0..1 = full longitude), v is clamped (0 = north pole). */
    fun sample(u: Float, v: Float): Int {
        val xf = u * w - 0.5f
        val x0 = floor(xf).toInt()
        val fx = xf - x0
        val xa = Math.floorMod(x0, w)
        val xb = (xa + 1) % w
        val yf = (v * h - 0.5f).coerceIn(0f, (h - 1).toFloat())
        val y0 = min(yf.toInt(), h - 2)
        val fy = yf - y0
        val c00 = px[y0 * w + xa]
        val c10 = px[y0 * w + xb]
        val c01 = px[(y0 + 1) * w + xa]
        val c11 = px[(y0 + 1) * w + xb]
        val r = bil(c00 shr 16 and 255, c10 shr 16 and 255, c01 shr 16 and 255, c11 shr 16 and 255, fx, fy)
        val g = bil(c00 shr 8 and 255, c10 shr 8 and 255, c01 shr 8 and 255, c11 shr 8 and 255, fx, fy)
        val b = bil(c00 and 255, c10 and 255, c01 and 255, c11 and 255, fx, fy)
        return (r shl 16) or (g shl 8) or b
    }

    private fun bil(a: Int, b: Int, c: Int, d: Int, fx: Float, fy: Float): Int {
        val top = a + (b - a) * fx
        val bot = c + (d - c) * fx
        return (top + (bot - top) * fy).toInt().coerceIn(0, 255)
    }
}

object SphereRenderer {
    const val LAMBERT = 0
    const val LOMMEL = 1      // Moon-like surfaces: flat brightness at full phase
    const val SUN = 2         // limb-darkened, self-luminous

    /**
     * Draws a textured sphere as a square ARGB image (north up, east to the left, as in a sky chart).
     * [light] is the unit vector towards the Sun in the image frame (x right, y up, z towards the viewer).
     * [tiltBDeg] tilts the north pole towards the viewer; [lon0Deg] shifts the central longitude.
     */
    fun render(
        tex: Texture, size: Int, radiusPx: Float, light: FloatArray, tiltBDeg: Float, lon0Deg: Float,
        model: Int, ambient: Float, ambientRgb: Int, tintRgb: Int
    ): IntArray {
        val out = IntArray(size * size)
        val c = (size - 1) / 2f
        val b = Math.toRadians(tiltBDeg.toDouble())
        val cb = cos(b).toFloat()
        val sb = sin(b).toFloat()
        val lon0 = Math.toRadians(lon0Deg.toDouble()).toFloat()
        val lx = light[0]; val ly = light[1]; val lz = light[2]
        val tr = tintRgb shr 16 and 255
        val tg = tintRgb shr 8 and 255
        val tb = tintRgb and 255
        val ar = ambientRgb shr 16 and 255
        val ag = ambientRgb shr 8 and 255
        val ab = ambientRgb and 255
        for (py in 0 until size) {
            for (pxl in 0 until size) {
                val x0 = (pxl - c) / radiusPx
                val y0 = (c - py) / radiusPx
                val d2 = x0 * x0 + y0 * y0
                val dist = sqrt(d2)
                val inside = (1f - dist) * radiusPx            // pixels inside the limb
                if (inside < -1f) continue
                val cover = (inside + 0.5f).coerceIn(0f, 1f)
                val x: Float
                val y: Float
                if (dist > 1f) { x = x0 / dist; y = y0 / dist } else { x = x0; y = y0 }
                val z = sqrt(max(0f, 1f - x * x - y * y))
                val lat = asin((y * cb + z * sb).coerceIn(-1f, 1f))
                val wAxis = -y * sb + z * cb
                val lon = atan2(x, wAxis) + lon0
                val u = lon / (2f * PI.toFloat()) + 0.5f
                val v = 0.5f - lat / PI.toFloat()
                val t = tex.sample(u, v)
                val tR = (t shr 16 and 255) * tr / 255
                val tG = (t shr 8 and 255) * tg / 255
                val tB = (t and 255) * tb / 255
                var rr: Float
                var gg: Float
                var bb: Float
                if (model == SUN) {
                    val mu = z
                    rr = tR * (1f - 0.45f * (1f - mu))
                    gg = tG * (1f - 0.65f * (1f - mu))
                    bb = tB * (1f - 0.85f * (1f - mu))
                } else {
                    val mu0 = x * lx + y * ly + z * lz
                    val mu = max(z, 0.02f)
                    val i = if (mu0 <= 0f) 0f else if (model == LOMMEL) min(1.15f, 2f * mu0 / (mu0 + mu)) else mu0
                    rr = tR * i + ar * ambient * (tR / 255f)
                    gg = tG * i + ag * ambient * (tG / 255f)
                    bb = tB * i + ab * ambient * (tB / 255f)
                }
                val ia = (cover * 255f).toInt()
                out[py * size + pxl] = (ia shl 24) or (rr.toInt().coerceIn(0, 255) shl 16) or
                    (gg.toInt().coerceIn(0, 255) shl 8) or bb.toInt().coerceIn(0, 255)
            }
        }
        return out
    }

    private const val RING_INNER = 1.236f      // 74,500 km / 60,268 km
    private const val RING_OUTER = 2.327f      // 140,220 km / 60,268 km

    /**
     * Saturn with its rings. Pole is up in the image; [tiltBDeg] is the ring tilt towards the viewer.
     * [ringProfile] is the radial ring colour/opacity strip (ARGB, inner edge first).
     */
    fun renderSaturn(tex: Texture, ringProfile: IntArray, size: Int, light: FloatArray, tiltBDeg: Float): IntArray {
        val out = IntArray(size * size)
        val c = (size - 1) / 2f
        val rPlanet = (size / 2f - 2f) / RING_OUTER
        val planet = render(tex, size, rPlanet, light, tiltBDeg, 0f, LAMBERT, 0.02f, 0xFFFFFF, 0xFFFFFF)
        val b = Math.toRadians(tiltBDeg.toDouble())
        val cb = cos(b).toFloat()
        val sb = sin(b).toFloat()
        val lit = max(0.45f, light[2] * 0.5f + 0.5f)       // rings look dimmer at crescent phases
        for (py in 0 until size) {
            for (px in 0 until size) {
                val i = py * size + px
                val x = (px - c) / rPlanet
                val y = (c - py) / rPlanet
                var color = planet[i]
                if (kotlin.math.abs(sb) > 0.01f) {
                    val zr = -y * cb / sb
                    val rr = sqrt(x * x + y * y + zr * zr)
                    if (rr in RING_INNER..RING_OUTER) {
                        val inDisc = x * x + y * y < 1f
                        val zs = if (inDisc) sqrt(1f - x * x - y * y) else -9f
                        val ringInFront = !inDisc || zr > zs
                        if (ringInFront) {
                            val k = ((rr - RING_INNER) / (RING_OUTER - RING_INNER) * (ringProfile.size - 1)).toInt()
                                .coerceIn(0, ringProfile.size - 1)
                            val rc = ringProfile[k]
                            val ra = (rc ushr 24) / 255f
                            val pa = (color ushr 24) / 255f
                            val outA = ra + pa * (1f - ra)
                            if (outA > 0.001f) {
                                val rcR = (rc shr 16 and 255) * lit
                                val rcG = (rc shr 8 and 255) * lit
                                val rcB = (rc and 255) * lit
                                val pr = (color shr 16 and 255).toFloat()
                                val pg = (color shr 8 and 255).toFloat()
                                val pb = (color and 255).toFloat()
                                val r2 = (rcR * ra + pr * pa * (1f - ra)) / outA
                                val g2 = (rcG * ra + pg * pa * (1f - ra)) / outA
                                val b2 = (rcB * ra + pb * pa * (1f - ra)) / outA
                                color = ((outA * 255f).toInt() shl 24) or (r2.toInt().coerceIn(0, 255) shl 16) or
                                    (g2.toInt().coerceIn(0, 255) shl 8) or b2.toInt().coerceIn(0, 255)
                            }
                        }
                    }
                }
                out[i] = color
            }
        }
        return out
    }
}

object GlowMaker {
    /** Soft round glow, ARGB. Alpha falls from [peakAlpha] at the centre to 0 at the edge. */
    fun radial(size: Int, r: Int, g: Int, b: Int, peakAlpha: Float, power: Float): IntArray {
        val out = IntArray(size * size)
        val c = (size - 1) / 2f
        for (y in 0 until size) {
            for (x in 0 until size) {
                val d = sqrt((x - c) * (x - c) + (y - c) * (y - c)) / c
                if (d >= 1f) continue
                val a = peakAlpha * Math.pow((1f - d).toDouble(), power.toDouble()).toFloat()
                out[y * size + x] = ((a * 255f).toInt().coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }
}
