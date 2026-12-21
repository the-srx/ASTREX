package com.astrex.astro

import kotlin.math.*

data class Equatorial(val raDeg: Double, val decDeg: Double)

object AstroMath {
    const val DEG = PI / 180.0
    const val J2000 = 2451545.0

    fun julianDate(epochMillis: Long): Double = epochMillis / 86_400_000.0 + 2_440_587.5

    fun norm360(x: Double): Double {
        val r = x % 360.0
        return if (r < 0) r + 360.0 else r
    }

    /** Greenwich mean sidereal time, degrees. */
    fun gmstDeg(jd: Double): Double = norm360(280.46061837 + 360.98564736629 * (jd - J2000))

    /** Local sidereal time, degrees. Longitude is east-positive. */
    fun lstDeg(jd: Double, lonDeg: Double): Double = norm360(gmstDeg(jd) + lonDeg)

    /**
     * RA/Dec -> unit vector in the local horizon frame (East, North, Up).
     * Writes 3 floats into [out] starting at [offset].
     * Hour angle H = LST - RA. Up component = sin(altitude).
     */
    fun toHorizonVector(
        raDeg: Double, decDeg: Double, lstDeg: Double, latDeg: Double,
        out: FloatArray, offset: Int
    ) {
        val h = (lstDeg - raDeg) * DEG
        val d = decDeg * DEG
        val p = latDeg * DEG
        val cosD = cos(d)
        out[offset] = (-cosD * sin(h)).toFloat()                                   // East
        out[offset + 1] = (sin(d) * cos(p) - cosD * cos(h) * sin(p)).toFloat()      // North
        out[offset + 2] = (sin(d) * sin(p) + cosD * cos(h) * cos(p)).toFloat()      // Up
    }

    /** Altitude and azimuth (from north, clockwise) in degrees, for display and tests. */
    fun altAzDeg(v: FloatArray, offset: Int = 0): Pair<Double, Double> {
        val alt = asin(v[offset + 2].toDouble().coerceIn(-1.0, 1.0)) / DEG
        val az = norm360(atan2(v[offset].toDouble(), v[offset + 1].toDouble()) / DEG)
        return alt to az
    }

    /** Altitude in degrees of an object, given local sidereal time and latitude. */
    fun altitudeDeg(raDeg: Double, decDeg: Double, lstDeg: Double, latDeg: Double): Double {
        val h = (lstDeg - raDeg) * DEG
        val d = decDeg * DEG
        val p = latDeg * DEG
        return asin((sin(d) * sin(p) + cos(d) * cos(p) * cos(h)).coerceIn(-1.0, 1.0)) / DEG
    }

    /** Angle between two sky positions, degrees. */
    fun angularSeparationDeg(a: Equatorial, b: Equatorial): Double {
        val d1 = a.decDeg * DEG
        val d2 = b.decDeg * DEG
        val c = sin(d1) * sin(d2) + cos(d1) * cos(d2) * cos((a.raDeg - b.raDeg) * DEG)
        return acos(c.coerceIn(-1.0, 1.0)) / DEG
    }

    /**
     * First-order precession from J2000 to the date, so catalogue stars (J2000)
     * line up with the Sun and Moon (equinox of date). Error is far below one pixel.
     */
    fun precess(e: Equatorial, years: Double): Equatorial {
        val ra = e.raDeg * DEG
        val dec = e.decDeg * DEG
        val dRa = (0.0128125 + 0.0055675 * sin(ra) * tan(dec)) * years
        val dDec = 0.0055675 * cos(ra) * years
        return Equatorial(norm360(e.raDeg + dRa), (e.decDeg + dDec).coerceIn(-90.0, 90.0))
    }

    // ---------- Sun (low precision, ~0.01 degree) ----------
    class SunResult(val eq: Equatorial, val eclipticLonDeg: Double, val distAu: Double)

    fun sun(jd: Double): SunResult {
        val n = jd - J2000
        val l = norm360(280.460 + 0.9856474 * n)
        val g = norm360(357.528 + 0.9856003 * n) * DEG
        val lambda = l + 1.915 * sin(g) + 0.020 * sin(2 * g)
        val eps = (23.439 - 0.0000004 * n) * DEG
        val lam = lambda * DEG
        val ra = atan2(cos(eps) * sin(lam), cos(lam))
        val dec = asin(sin(eps) * sin(lam))
        val distAu = 1.00014 - 0.01671 * cos(g) - 0.00014 * cos(2 * g)
        return SunResult(Equatorial(norm360(ra / DEG), dec / DEG), norm360(lambda), distAu)
    }

    // ---------- Moon (low precision, ~0.3 degree, geocentric) ----------
    class MoonResult(val eq: Equatorial, val eclipticLonDeg: Double, val distKm: Double)

    fun moon(jd: Double): MoonResult {
        val t = (jd - J2000) / 36525.0
        fun s(a: Double, b: Double) = sin((a + b * t) * DEG)
        val lam = 218.32 + 481267.881 * t + 6.29 * s(135.0, 477198.87) -
            1.27 * s(259.3, -413335.36) + 0.66 * s(235.7, 890534.22) +
            0.21 * s(269.9, 954397.74) - 0.19 * s(357.5, 35999.05) -
            0.11 * s(186.5, 966404.03)
        val bet = 5.13 * s(93.3, 483202.02) + 0.28 * s(228.2, 960400.89) -
            0.28 * s(318.3, 6003.15) - 0.17 * s(217.6, -407332.21)
        val lr = lam * DEG
        val br = bet * DEG
        val l = cos(br) * cos(lr)
        val m = 0.9175 * cos(br) * sin(lr) - 0.3978 * sin(br)
        val n = 0.3978 * cos(br) * sin(lr) + 0.9175 * sin(br)
        fun c(a: Double, b: Double) = cos((a + b * t) * DEG)
        val parallaxDeg = 0.9508 + 0.0518 * c(135.0, 477198.87) + 0.0095 * c(259.3, -413335.36) +
            0.0078 * c(235.7, 890534.22) + 0.0028 * c(269.9, 954397.74)
        val distKm = 6378.14 / sin(parallaxDeg * DEG)
        return MoonResult(Equatorial(norm360(atan2(m, l) / DEG), asin(n) / DEG), norm360(lam), distKm)
    }

    /** Illuminated fraction of the Moon, 0.0 to 1.0. */
    fun moonIllumination(moonLonDeg: Double, sunLonDeg: Double): Double =
        (1.0 - cos((moonLonDeg - sunLonDeg) * DEG)) / 2.0

    /** True while the Moon is waxing (growing) between new and full. */
    fun moonIsWaxing(moonLonDeg: Double, sunLonDeg: Double): Boolean =
        norm360(moonLonDeg - sunLonDeg) < 180.0

    fun moonPhaseName(moonLonDeg: Double, sunLonDeg: Double): String {
        val d = norm360(moonLonDeg - sunLonDeg)
        return when {
            d < 22.5 || d >= 337.5 -> "New Moon"
            d < 67.5 -> "Waxing Crescent"
            d < 112.5 -> "First Quarter"
            d < 157.5 -> "Waxing Gibbous"
            d < 202.5 -> "Full Moon"
            d < 247.5 -> "Waning Gibbous"
            d < 292.5 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    // ---------- Planets: JPL "Approximate Positions of the Planets", Table 1 (1800-2050) ----------
    // [a0, aRate, e0, eRate, I0, IRate, L0, LRate, longPeri0, longPeriRate, longNode0, longNodeRate]
    // Rates are per Julian century. Verify against the JPL page "Approximate Positions of the Planets".
    private val ELEMENTS = mapOf(
        "Mercury" to doubleArrayOf(0.38709843, 0.00000000, 0.20563661, 0.00002123, 7.00559432, -0.00590158, 252.25166724, 149472.67486623, 77.45771895, 0.15940013, 48.33961819, -0.12214182),
        "Venus" to doubleArrayOf(0.72332102, -0.00000026, 0.00676399, -0.00005107, 3.39777545, 0.00043494, 181.97970850, 58517.81560260, 131.76755713, 0.05679648, 76.67261496, -0.27274174),
        "Earth" to doubleArrayOf(1.00000018, -0.00000003, 0.01673163, -0.00003661, -0.00054346, -0.01337178, 100.46691572, 35999.37306329, 102.93005885, 0.31795260, -5.11260389, -0.24123856),
        "Mars" to doubleArrayOf(1.52371243, 0.00000097, 0.09336511, 0.00009149, 1.85181869, -0.00724757, -4.56813164, 19140.29934243, -23.91744784, 0.45223625, 49.71320984, -0.26852431),
        "Jupiter" to doubleArrayOf(5.20248019, -0.00002864, 0.04853590, 0.00018026, 1.29861416, -0.00322699, 34.33479152, 3034.90371757, 14.27495244, 0.18199196, 100.29282654, 0.13024619),
        "Saturn" to doubleArrayOf(9.54149883, -0.00003065, 0.05550825, -0.00032044, 2.49424102, 0.00451969, 50.07571329, 1222.11494724, 92.86136063, 0.54179478, 113.63998702, -0.25015002),
        "Uranus" to doubleArrayOf(19.18797948, -0.00020455, 0.04685740, -0.00001550, 0.77298127, -0.00180155, 314.20276625, 428.49512595, 172.43404441, 0.09266985, 73.96250215, 0.05739699),
        "Neptune" to doubleArrayOf(30.06952752, 0.00006447, 0.00895439, 0.00000818, 1.77005520, 0.00022400, 304.22289287, 218.46515314, 46.68158724, 0.01009938, 131.78635853, -0.00606302)
    )
    val PLANET_NAMES = listOf("Mercury", "Venus", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune")

    /** Heliocentric ecliptic (J2000) x, y, z in AU. */
    private fun helio(el: DoubleArray, t: Double): DoubleArray {
        val a = el[0] + el[1] * t
        val e = el[2] + el[3] * t
        val inc = (el[4] + el[5] * t) * DEG
        val meanLon = el[6] + el[7] * t
        val periLon = el[8] + el[9] * t
        val nodeLon = el[10] + el[11] * t
        val w = (periLon - nodeLon) * DEG            // argument of perihelion
        val om = nodeLon * DEG
        var mDeg = norm360(meanLon - periLon)
        if (mDeg > 180.0) mDeg -= 360.0
        val m = mDeg * DEG
        var ecc = m + e * sin(m)                      // solve Kepler's equation
        repeat(10) { ecc -= (ecc - e * sin(ecc) - m) / (1.0 - e * cos(ecc)) }
        val xp = a * (cos(ecc) - e)
        val yp = a * sqrt(1.0 - e * e) * sin(ecc)
        val cw = cos(w); val sw = sin(w)
        val co = cos(om); val so = sin(om)
        val ci = cos(inc); val si = sin(inc)
        val x = (cw * co - sw * so * ci) * xp + (-sw * co - cw * so * ci) * yp
        val y = (cw * so + sw * co * ci) * xp + (-sw * so + cw * co * ci) * yp
        val z = (sw * si) * xp + (cw * si) * yp
        return doubleArrayOf(x, y, z)
    }

    class PlanetPos(val eq: Equatorial, val distAu: Double, val phaseAngleDeg: Double)

    /** Geocentric J2000 equatorial coordinates and distance of the seven planets. */
    fun planets(jd: Double): Map<String, PlanetPos> {
        val t = (jd - J2000) / 36525.0
        val earth = helio(ELEMENTS.getValue("Earth"), t)
        val eps = 23.43928 * DEG
        return PLANET_NAMES.associateWith { name ->
            val p = helio(ELEMENTS.getValue(name), t)
            val x = p[0] - earth[0]
            val y = p[1] - earth[1]
            val z = p[2] - earth[2]
            val ye = y * cos(eps) - z * sin(eps)
            val ze = y * sin(eps) + z * cos(eps)
            val delta = sqrt(x * x + y * y + z * z)                       // planet - Earth
            val r = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])         // planet - Sun
            val rEarth = sqrt(earth[0] * earth[0] + earth[1] * earth[1] + earth[2] * earth[2])
            val cosPhase = ((r * r + delta * delta - rEarth * rEarth) / (2.0 * r * delta)).coerceIn(-1.0, 1.0)
            PlanetPos(
                Equatorial(norm360(atan2(ye, x) / DEG), atan2(ze, hypot(x, ye)) / DEG),
                delta,
                acos(cosPhase) / DEG
            )
        }
    }

    // ---------- sizes, position angles, Saturn's rings ----------

    /** Position angle of [to] as seen from [from]: degrees from north, through east. */
    fun positionAngleDeg(from: Equatorial, to: Equatorial): Double {
        val d1 = from.decDeg * DEG
        val d2 = to.decDeg * DEG
        val da = (to.raDeg - from.raDeg) * DEG
        val y = sin(da) * cos(d2)
        val x = cos(d1) * sin(d2) - sin(d1) * cos(d2) * cos(da)
        return norm360(atan2(y, x) / DEG)
    }

    fun sunAngularRadiusDeg(distAu: Double): Double = 0.26664 / distAu

    fun moonAngularRadiusDeg(distKm: Double): Double = asin((1737.4 / distKm).coerceIn(0.0, 1.0)) / DEG

    private val EQUATORIAL_RADIUS_KM = mapOf(
        "Mercury" to 2439.7, "Venus" to 6051.8, "Mars" to 3396.2, "Jupiter" to 71492.0,
        "Saturn" to 60268.0, "Uranus" to 25559.0, "Neptune" to 24764.0
    )

    fun planetAngularRadiusDeg(name: String, distAu: Double): Double =
        asin((EQUATORIAL_RADIUS_KM.getValue(name) / (distAu * 149_597_870.7)).coerceIn(0.0, 1.0)) / DEG

    class RingGeometry(val tiltBDeg: Double, val polePaDeg: Double)

    /**
     * Tilt of Saturn's rings towards Earth (B, positive = north face visible) and the position
     * angle of Saturn's north pole, from Saturn's J2000 position. Pole: RA 40.589, Dec 83.537 (J2000).
     */
    fun saturnRing(saturnJ2000: Equatorial): RingGeometry {
        val pole = Equatorial(40.589, 83.537)
        val ar = saturnJ2000.raDeg * DEG
        val dr = saturnJ2000.decDeg * DEG
        val ap = pole.raDeg * DEG
        val dp = pole.decDeg * DEG
        val dot = cos(dp) * cos(dr) * cos(ap - ar) + sin(dp) * sin(dr)    // pole . (Earth -> Saturn)
        val b = asin((-dot).coerceIn(-1.0, 1.0)) / DEG
        return RingGeometry(b, positionAngleDeg(saturnJ2000, pole))
    }

    // ---------- Milky Way: galactic plane (b = 0) -> J2000 equatorial ----------
    fun galacticToEquatorial(lDeg: Double, bDeg: Double): Equatorial {
        val aNgp = 192.85948 * DEG
        val dNgp = 27.12825 * DEG
        val lNcp = 122.93192 * DEG
        val l = lDeg * DEG
        val b = bDeg * DEG
        val dec = asin(sin(dNgp) * sin(b) + cos(dNgp) * cos(b) * cos(lNcp - l))
        val y = cos(b) * sin(lNcp - l)
        val x = cos(dNgp) * sin(b) - sin(dNgp) * cos(b) * cos(lNcp - l)
        return Equatorial(norm360((aNgp + atan2(y, x)) / DEG), dec / DEG)
    }
}
