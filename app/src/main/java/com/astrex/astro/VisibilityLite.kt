package com.astrex.astro

import kotlin.math.abs
import kotlin.math.roundToInt

class DetailRow(val label: String, val value: String)

class VisibilityInfo(
    val score: Float,                 // 0.0 to 1.0
    val headline: String,
    val factors: List<DetailRow>,
    val note: String
)

/**
 * "Visibility right now" from sky geometry only: object altitude, how dark the sky is
 * (Sun altitude), moonlight and the object's brightness.
 * Weather is NOT included yet; the full Visibility Engine (Module 2) will add it.
 */
object VisibilityLite {
    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t.coerceIn(0.0, 1.0)

    /** Faintest star (magnitude) a naked-eye observer could see for a given Sun altitude. */
    fun limitingMagnitude(sunAltDeg: Double): Double = when {
        sunAltDeg >= 0.0 -> -3.0
        sunAltDeg >= -6.0 -> lerp(-3.0, 1.5, -sunAltDeg / 6.0)
        sunAltDeg >= -12.0 -> lerp(1.5, 4.5, (-sunAltDeg - 6.0) / 6.0)
        sunAltDeg >= -18.0 -> lerp(4.5, 6.2, (-sunAltDeg - 12.0) / 6.0)
        else -> 6.2
    }

    fun twilightName(sunAltDeg: Double): String = when {
        sunAltDeg >= 0.0 -> "Daytime"
        sunAltDeg >= -6.0 -> "Civil twilight"
        sunAltDeg >= -12.0 -> "Nautical twilight"
        sunAltDeg >= -18.0 -> "Astronomical twilight"
        else -> "Full night"
    }

    /** How much the Moon brightens the sky for this object, in magnitudes. */
    fun moonPenalty(moonIllum: Double, moonAltDeg: Double, moonSepDeg: Double): Double {
        if (moonAltDeg <= 0.0) return 0.0
        val altFactor = (moonAltDeg / 30.0).coerceIn(0.0, 1.0)
        val sepFactor = (1.0 - moonSepDeg / 120.0).coerceIn(0.25, 1.0)
        return 2.0 * moonIllum * altFactor * sepFactor
    }

    fun compute(
        objectName: String,
        altDeg: Double,
        objMag: Double,
        isMoon: Boolean,
        isSun: Boolean,
        sunAltDeg: Double,
        moonAltDeg: Double,
        moonIllum: Double,
        moonSepDeg: Double
    ): VisibilityInfo {
        val note = "Based on sky geometry only. Weather (cloud, haze, humidity) is not included yet and will be added by the Visibility Engine."

        if (isSun) {
            val up = altDeg > 0
            return VisibilityInfo(
                score = if (up) 1f else 0f,
                headline = if (up) "Above the horizon. Never look at the Sun directly." else "Below the horizon (night)",
                factors = listOf(DetailRow("Altitude", fmtAlt(altDeg))),
                note = "Use certified solar filters for any solar observing."
            )
        }

        val penalty = if (isMoon) 0.0 else moonPenalty(moonIllum, moonAltDeg, moonSepDeg)
        val limMag = limitingMagnitude(sunAltDeg) - penalty
        val margin = limMag - objMag
        val altFactor = (altDeg / 25.0).coerceIn(0.0, 1.0)
        val marginScore = (margin / 3.0).coerceIn(0.0, 1.0)
        val score = (altFactor * marginScore).toFloat()
        val pct = (score * 100).roundToInt()

        val headline = when {
            altDeg <= 0.0 -> "Not visible now: it is below the horizon"
            margin <= 0.0 && sunAltDeg > -6.0 -> "Not visible now: the sky is too bright"
            margin <= 0.0 && penalty > 0.8 -> "Not visible now: washed out by moonlight"
            margin <= 0.0 -> "Not visible to the naked eye now: too faint"
            pct >= 80 -> "Excellent visibility ($pct%)"
            pct >= 55 -> "Good visibility ($pct%)"
            pct >= 30 -> "Fair visibility ($pct%)"
            else -> "Poor visibility ($pct%)"
        }

        val moonRow = when {
            isMoon -> DetailRow("Moonlight", "This is the Moon")
            moonAltDeg <= 0.0 -> DetailRow("Moonlight", "Moon is below the horizon: no interference")
            else -> DetailRow(
                "Moonlight",
                "Moon ${(moonIllum * 100).roundToInt()}% lit, ${moonAltDeg.roundToInt()}\u00B0 high, " +
                    "${moonSepDeg.roundToInt()}\u00B0 away (sky ${"%.1f".format(penalty)} mag brighter)"
            )
        }
        val factors = listOf(
            DetailRow("Altitude", fmtAlt(altDeg) + if (altDeg in 0.0..15.0) " (low, hazy air)" else ""),
            DetailRow("Sky darkness", "${twilightName(sunAltDeg)}; faintest visible star about mag ${"%.1f".format(limMag)}"),
            moonRow,
            DetailRow("Brightness", "mag ${"%.1f".format(objMag)} (smaller is brighter)")
        )
        return VisibilityInfo(score, headline, factors, note)
    }

    private fun fmtAlt(alt: Double): String =
        if (alt >= 0) "${"%.0f".format(alt)}\u00B0 above the horizon" else "${"%.0f".format(abs(alt))}\u00B0 below the horizon"
}
