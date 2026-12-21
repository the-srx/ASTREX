package com.astrex.astro

import com.astrex.data.SkyCatalog
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * kind: 0 = Sun, 1 = Moon, 2 = planet.
 * extra = Moon illuminated fraction. phaseAngleDeg: 0 = full, 180 = new.
 * sunPaDeg: direction of the Sun as seen from the body, degrees from celestial north through east.
 * ringTiltDeg and polePaDeg are only used for Saturn.
 */
class Body(
    val name: String,
    val kind: Int,
    val vec: FloatArray,
    val extra: Float = 0f,
    val waxing: Boolean = true,
    val angRadiusDeg: Float = 0f,
    val phaseAngleDeg: Float = 0f,
    val sunPaDeg: Float = 0f,
    val ringTiltDeg: Float = 0f,
    val polePaDeg: Float = 0f
)

class SkySnapshot(
    val jd: Double,
    val epochMs: Long,
    val latDeg: Double,
    val lstDeg: Double,
    val starVec: FloatArray,        // 3 floats (E, N, U) per star
    val bodies: List<Body>,
    val milkyWayMesh: FloatArray,   // (MW_NX + 1) * (MW_NY + 1) vertices, 3 floats each
    val conVec: FloatArray,         // 3 floats per constellation: centre direction
    val sunVec: FloatArray,         // E, N, U of the Sun
    val sunAltDeg: Float,
    val northPole: FloatArray,      // direction of the north celestial pole
    val eqGrid: PolyLines,
    val celEquator: PolyLines,
    val ecliptic: PolyLines
)

object SkyCompute {
    const val MW_NX = 72            // Milky Way picture mesh: one column per 5 degrees of RA
    const val MW_NY = 36            // one row per 5 degrees of declination

    fun compute(cat: SkyCatalog, latDeg: Double, lonDeg: Double, epochMs: Long): SkySnapshot {
        val stars = cat.stars
        val jd = AstroMath.julianDate(epochMs)
        val lst = AstroMath.lstDeg(jd, lonDeg)
        val years = (jd - AstroMath.J2000) / 365.25

        val starVec = FloatArray(stars.n * 3)
        for (i in 0 until stars.n) {
            val e = AstroMath.precess(Equatorial(stars.raDeg[i], stars.decDeg[i]), years)
            AstroMath.toHorizonVector(e.raDeg, e.decDeg, lst, latDeg, starVec, i * 3)
        }

        val bodies = ArrayList<Body>()
        val sun = AstroMath.sun(jd)
        val sunVec = FloatArray(3)
        AstroMath.toHorizonVector(sun.eq.raDeg, sun.eq.decDeg, lst, latDeg, sunVec, 0)
        val sunAlt = Math.toDegrees(Math.asin(sunVec[2].toDouble().coerceIn(-1.0, 1.0))).toFloat()
        bodies.add(Body("Sun", 0, sunVec, angRadiusDeg = AstroMath.sunAngularRadiusDeg(sun.distAu).toFloat()))

        val moon = AstroMath.moon(jd)
        val moonVec = FloatArray(3)
        AstroMath.toHorizonVector(moon.eq.raDeg, moon.eq.decDeg, lst, latDeg, moonVec, 0)
        val illum = AstroMath.moonIllumination(moon.eclipticLonDeg, sun.eclipticLonDeg).toFloat()
        val waxing = AstroMath.moonIsWaxing(moon.eclipticLonDeg, sun.eclipticLonDeg)
        val elongation = AstroMath.angularSeparationDeg(sun.eq, moon.eq)
        bodies.add(
            Body(
                "Moon", 1, moonVec, illum, waxing,
                angRadiusDeg = AstroMath.moonAngularRadiusDeg(moon.distKm).toFloat(),
                phaseAngleDeg = (180.0 - elongation).toFloat(),
                sunPaDeg = AstroMath.positionAngleDeg(moon.eq, sun.eq).toFloat()
            )
        )

        for ((name, pos) in AstroMath.planets(jd)) {
            val p = AstroMath.precess(pos.eq, years)
            val v = FloatArray(3)
            AstroMath.toHorizonVector(p.raDeg, p.decDeg, lst, latDeg, v, 0)
            val ring = if (name == "Saturn") AstroMath.saturnRing(pos.eq) else null
            bodies.add(
                Body(
                    name, 2, v,
                    angRadiusDeg = AstroMath.planetAngularRadiusDeg(name, pos.distAu).toFloat(),
                    phaseAngleDeg = pos.phaseAngleDeg.toFloat(),
                    sunPaDeg = AstroMath.positionAngleDeg(p, sun.eq).toFloat(),
                    ringTiltDeg = (ring?.tiltBDeg ?: 0.0).toFloat(),
                    polePaDeg = (ring?.polePaDeg ?: 0.0).toFloat()
                )
            )
        }

        // Milky Way picture mesh. The picture is equatorial: column j <-> RA = (0.25 - j/NX) * 360, row i <-> Dec = 90 - i * 5.
        val mw = FloatArray((MW_NX + 1) * (MW_NY + 1) * 3)
        for (i in 0..MW_NY) {
            val dec = 90.0 - i * 180.0 / MW_NY
            for (j in 0..MW_NX) {
                val ra = AstroMath.norm360((0.25 - j.toDouble() / MW_NX) * 360.0)
                val e = AstroMath.precess(Equatorial(ra, dec), years)
                AstroMath.toHorizonVector(e.raDeg, e.decDeg, lst, latDeg, mw, (i * (MW_NX + 1) + j) * 3)
            }
        }

        // Centre direction of every constellation = normalised mean of its star directions.
        val conVec = FloatArray(cat.constellations.size * 3)
        for ((ci, con) in cat.constellations.withIndex()) {
            var sx = 0f; var sy = 0f; var sz = 0f
            for (idx in con.starIdx) {
                sx += starVec[idx * 3]; sy += starVec[idx * 3 + 1]; sz += starVec[idx * 3 + 2]
            }
            val len = sqrt(sx * sx + sy * sy + sz * sz)
            if (len > 1e-6f) {
                conVec[ci * 3] = sx / len; conVec[ci * 3 + 1] = sy / len; conVec[ci * 3 + 2] = sz / len
            }
        }

        val latR = Math.toRadians(latDeg)
        val north = floatArrayOf(0f, cos(latR).toFloat(), sin(latR).toFloat())
        return SkySnapshot(
            jd, epochMs, latDeg, lst, starVec, bodies, mw, conVec, sunVec, sunAlt, north,
            Grids.equatorial(lst, latDeg), Grids.celestialEquator(lst, latDeg), Grids.ecliptic(lst, latDeg, jd)
        )
    }
}
