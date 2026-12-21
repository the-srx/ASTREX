package com.astrex.astro

/** Position of the Sun, Moon or a planet at any Julian date, in the equinox of that date. */
object Ephemeris {
    val BODY_NAMES: List<String> = listOf("Sun", "Moon") + AstroMath.PLANET_NAMES

    fun equatorial(name: String, jd: Double): Equatorial = when (name) {
        "Sun" -> AstroMath.sun(jd).eq
        "Moon" -> AstroMath.moon(jd).eq
        else -> {
            val p = AstroMath.planets(jd).getValue(name)
            AstroMath.precess(p.eq, (jd - AstroMath.J2000) / 365.25)
        }
    }
}
