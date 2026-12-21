package com.astrex.astro

import com.astrex.data.SkyCatalog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

sealed interface Selection
data class BodySel(val name: String) : Selection
data class StarSel(val index: Int) : Selection
data class ConSel(val index: Int) : Selection

class ObjectDetails(
    val title: String,
    val subtitle: String,
    val summary: String,
    val visibility: VisibilityInfo?,
    val rows: List<DetailRow>,
    val facts: List<DetailRow>,
    val conIndex: Int = -1          // >= 0 for a constellation card (the screen then shows art and a chart)
)

object DetailsBuilder {
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    private class Ctx(val epochMs: Long, val lat: Double, val lon: Double, val zone: ZoneId) {
        val jd = AstroMath.julianDate(epochMs)
        val lst = AstroMath.lstDeg(jd, lon)
    }

    private class SkyState(val sunAlt: Double, val moonAlt: Double, val moonIllum: Double, val moonEq: Equatorial)

    fun build(
        sel: Selection, cat: SkyCatalog, latDeg: Double, lonDeg: Double, epochMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): ObjectDetails {
        val c = Ctx(epochMs, latDeg, lonDeg, zone)
        return when (sel) {
            is BodySel -> forBody(sel.name, c)
            is StarSel -> forStar(sel.index, cat, c)
            is ConSel -> ConstellationDetails.build(sel.index, cat, latDeg, lonDeg, epochMs)
        }
    }

    // ------------------------------------------------------------------ bodies

    private fun forBody(name: String, c: Ctx): ObjectDetails {
        val info = BodyInfoDb.get(name)
        val eq = Ephemeris.equatorial(name, c.jd)
        val st = skyState(c)
        val v = FloatArray(3)
        AstroMath.toHorizonVector(eq.raDeg, eq.decDeg, c.lst, c.lat, v, 0)
        val (alt, az) = AstroMath.altAzDeg(v)

        val rows = ArrayList<DetailRow>()
        if (name == "Moon") {
            val sun = AstroMath.sun(c.jd)
            val moon = AstroMath.moon(c.jd)
            rows.add(DetailRow("Phase", AstroMath.moonPhaseName(moon.eclipticLonDeg, sun.eclipticLonDeg)))
            rows.add(DetailRow("Illuminated", "${(st.moonIllum * 100).roundToInt()}%"))
        }
        rows.add(DetailRow("Altitude", fmtAltitude(alt)))
        rows.add(DetailRow("Direction", "${compass(az)}, azimuth ${az.roundToInt()}\u00B0"))
        rows.add(DetailRow("Right ascension / Declination", "${fmtRa(eq.raDeg)}  /  ${fmtDec(eq.decDeg)}"))
        rows.add(DetailRow("Distance from Earth", distanceText(name, c.jd)))
        val horizon = if (name == "Sun") -0.8333 else if (name == "Moon") -0.7 else -0.5667
        rows.addAll(riseSetRows(c, horizon) { jd -> Ephemeris.equatorial(name, jd) })

        val sep = if (name == "Moon") 0.0 else AstroMath.angularSeparationDeg(eq, st.moonEq)
        val vis = VisibilityLite.compute(
            name, alt, info.typicalMag, name == "Moon", name == "Sun",
            st.sunAlt, st.moonAlt, st.moonIllum, sep
        )
        return ObjectDetails(name, info.type, info.summary, vis, rows, info.facts)
    }

    private fun distanceText(name: String, jd: Double): String = when (name) {
        "Sun" -> {
            val au = AstroMath.sun(jd).distAu
            "%.3f AU (%.1f million km); light takes %s".format(au, au * 149.598, lightTime(au))
        }
        "Moon" -> "%,.0f km".format(AstroMath.moon(jd).distKm)
        else -> {
            val au = AstroMath.planets(jd).getValue(name).distAu
            "%.2f AU (%,.0f million km); light takes %s".format(au, au * 149.598, lightTime(au))
        }
    }

    private fun lightTime(au: Double): String {
        val minutes = au * 8.3167
        return if (minutes < 90) "%.1f minutes".format(minutes) else "%.1f hours".format(minutes / 60.0)
    }

    private fun skyState(c: Ctx): SkyState {
        val sun = AstroMath.sun(c.jd)
        val moon = AstroMath.moon(c.jd)
        return SkyState(
            sunAlt = AstroMath.altitudeDeg(sun.eq.raDeg, sun.eq.decDeg, c.lst, c.lat),
            moonAlt = AstroMath.altitudeDeg(moon.eq.raDeg, moon.eq.decDeg, c.lst, c.lat),
            moonIllum = AstroMath.moonIllumination(moon.eclipticLonDeg, sun.eclipticLonDeg),
            moonEq = moon.eq
        )
    }

    // ------------------------------------------------------------------ stars

    private val GREEK = mapOf(
        "Alp" to "\u03B1", "Bet" to "\u03B2", "Gam" to "\u03B3", "Del" to "\u03B4", "Eps" to "\u03B5",
        "Zet" to "\u03B6", "Eta" to "\u03B7", "The" to "\u03B8", "Iot" to "\u03B9", "Kap" to "\u03BA",
        "Lam" to "\u03BB", "Mu" to "\u03BC", "Nu" to "\u03BD", "Xi" to "\u03BE", "Omi" to "\u03BF",
        "Pi" to "\u03C0", "Rho" to "\u03C1", "Sig" to "\u03C3", "Tau" to "\u03C4", "Ups" to "\u03C5",
        "Phi" to "\u03C6", "Chi" to "\u03C7", "Psi" to "\u03C8", "Ome" to "\u03C9"
    )

    private val SPECTRAL = mapOf(
        'O' to Pair("blue", "above 30,000 K"),
        'B' to Pair("blue-white", "10,000 to 30,000 K"),
        'A' to Pair("white", "7,500 to 10,000 K"),
        'F' to Pair("yellow-white", "6,000 to 7,500 K"),
        'G' to Pair("yellow", "5,200 to 6,000 K"),
        'K' to Pair("orange", "3,700 to 5,200 K"),
        'M' to Pair("red", "below 3,700 K")
    )

    fun designation(cat: SkyCatalog, i: Int): String {
        val s = cat.stars
        val b = s.bayer[i]
        if (b.isNotEmpty()) {
            val letters = b.takeWhile { it.isLetter() }
            val rest = b.drop(letters.length)
            return "${GREEK[letters] ?: letters}$rest ${s.con[i]}".trim()
        }
        if (s.flam[i].isNotEmpty()) return "${s.flam[i]} ${s.con[i]}".trim()
        if (s.hip[i] != 0) return "HIP ${s.hip[i]}"
        return "Star"
    }

    private fun forStar(i: Int, cat: SkyCatalog, c: Ctx): ObjectDetails {
        val s = cat.stars
        val years = (c.jd - AstroMath.J2000) / 365.25
        val eq = AstroMath.precess(Equatorial(s.raDeg[i], s.decDeg[i]), years)
        val v = FloatArray(3)
        AstroMath.toHorizonVector(eq.raDeg, eq.decDeg, c.lst, c.lat, v, 0)
        val (alt, az) = AstroMath.altAzDeg(v)
        val st = skyState(c)

        val desig = designation(cat, i)
        val title = if (s.name[i].isNotEmpty()) s.name[i] else desig
        val con = cat.conByAbbr[s.con[i]]
        val spectClass = s.spect[i].firstOrNull()?.uppercaseChar()
        val spec = SPECTRAL[spectClass]

        val sb = StringBuilder(title)
        if (spec != null) sb.append(" is ${article(spec.first)} ${spec.first} star") else sb.append(" is a star")
        if (con != null) sb.append(" in the constellation ${con.latin}")
        if (s.distLy[i] > 0f) sb.append(", about ${fmtLy(s.distLy[i])} light-years from Earth")
        sb.append(".")
        BodyInfoDbFacts(s.name[i])?.let { sb.append(" ").append(it) }

        val rows = ArrayList<DetailRow>()
        rows.add(DetailRow("Magnitude", "%.2f (the naked-eye limit is about 6; smaller is brighter)".format(s.mag[i])))
        if (s.spect[i].isNotEmpty()) {
            val extra = if (spec != null) " (${spec.first}, about ${spec.second})" else ""
            rows.add(DetailRow("Spectral type", s.spect[i] + extra))
        }
        if (s.distLy[i] > 0f) rows.add(DetailRow("Distance", "${fmtLy(s.distLy[i])} light-years"))
        if (con != null) rows.add(DetailRow("Constellation", con.displayName))
        rows.add(DetailRow("Designation", desig))
        if (s.hip[i] != 0) rows.add(DetailRow("Catalogue number", "HIP ${s.hip[i]}"))
        rows.add(DetailRow("Altitude", fmtAltitude(alt)))
        rows.add(DetailRow("Direction", "${compass(az)}, azimuth ${az.roundToInt()}\u00B0"))
        rows.add(DetailRow("Right ascension / Declination", "${fmtRa(eq.raDeg)}  /  ${fmtDec(eq.decDeg)}"))
        rows.addAll(riseSetRows(c, -0.5667) { eq })

        val sep = AstroMath.angularSeparationDeg(eq, st.moonEq)
        val vis = VisibilityLite.compute(
            title, alt, s.mag[i].toDouble(), false, false,
            st.sunAlt, st.moonAlt, st.moonIllum, sep
        )
        val subtitle = if (con != null) "Star \u00B7 ${con.displayName}" else "Star"
        return ObjectDetails(title, subtitle, sb.toString(), vis, rows, emptyList())
    }

    private fun BodyInfoDbFacts(name: String): String? = BodyInfoDb.STAR_FACTS[name.lowercase()]

    private fun article(word: String): String = if (word.first() in "aeiou") "an" else "a"

    private fun fmtLy(ly: Float): String = if (ly < 100f) "%.1f".format(ly) else "%,.0f".format(ly)

    // ------------------------------------------------------------------ rise / set

    private class RiseSet(
        val riseMs: Long?, val setMs: Long?, val highAlt: Double, val highMs: Long,
        val alwaysUp: Boolean, val neverUp: Boolean
    )

    private fun riseSet(c: Ctx, horizon: Double, eqAt: (Double) -> Equatorial): RiseSet {
        val stepMs = 600_000L              // 10 minutes
        val steps = 144                    // 24 hours
        var prevAlt = Double.NaN
        var rise: Long? = null
        var set: Long? = null
        var maxAlt = -91.0
        var maxT = c.epochMs
        var minAlt = 91.0
        for (i in 0..steps) {
            val t = c.epochMs + i * stepMs
            val jd = AstroMath.julianDate(t)
            val eq = eqAt(jd)
            val alt = AstroMath.altitudeDeg(eq.raDeg, eq.decDeg, AstroMath.lstDeg(jd, c.lon), c.lat)
            if (alt > maxAlt) { maxAlt = alt; maxT = t }
            if (alt < minAlt) minAlt = alt
            if (i > 0) {
                val crossT = t - stepMs + (((horizon - prevAlt) / (alt - prevAlt)) * stepMs).toLong()
                if (rise == null && prevAlt < horizon && alt >= horizon) rise = crossT
                if (set == null && prevAlt >= horizon && alt < horizon) set = crossT
            }
            prevAlt = alt
        }
        return RiseSet(rise, set, maxAlt, maxT, minAlt >= horizon, maxAlt < horizon)
    }

    private fun riseSetRows(c: Ctx, horizon: Double, eqAt: (Double) -> Equatorial): List<DetailRow> {
        val r = riseSet(c, horizon, eqAt)
        val out = ArrayList<DetailRow>()
        when {
            r.alwaysUp -> {
                out.add(DetailRow("Rise / Set", "Always above the horizon (circumpolar)"))
                out.add(DetailRow("Highest", "${fmtTime(r.highMs, c)} (${r.highAlt.roundToInt()}\u00B0 high)"))
            }
            r.neverUp -> out.add(DetailRow("Rise / Set", "Does not rise in the next 24 hours"))
            else -> {
                val events = ArrayList<Pair<Long, DetailRow>>()
                r.riseMs?.let { events.add(it to DetailRow("Rises", fmtTime(it, c))) }
                r.setMs?.let { events.add(it to DetailRow("Sets", fmtTime(it, c))) }
                events.sortBy { it.first }
                events.forEach { out.add(it.second) }
                out.add(DetailRow("Highest", "${fmtTime(r.highMs, c)} (${r.highAlt.roundToInt()}\u00B0 high)"))
            }
        }
        return out
    }

    // ------------------------------------------------------------------ formatting

    private fun fmtTime(ms: Long, c: Ctx): String {
        val t = Instant.ofEpochMilli(ms).atZone(c.zone)
        val today = Instant.ofEpochMilli(c.epochMs).atZone(c.zone).toLocalDate()
        val suffix = if (t.toLocalDate().isAfter(today)) " (tomorrow)" else ""
        return t.format(timeFmt) + suffix
    }

    private fun fmtAltitude(alt: Double): String =
        if (alt >= 0) "%.1f\u00B0 above the horizon".format(alt) else "%.1f\u00B0 below the horizon".format(abs(alt))

    private val COMPASS = arrayOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW"
    )

    fun compass(azDeg: Double): String = COMPASS[(((azDeg + 11.25) / 22.5).toInt()) % 16]

    private fun fmtRa(raDeg: Double): String {
        val hours = raDeg / 15.0
        var h = floor(hours).toInt()
        var m = ((hours - h) * 60.0).roundToInt()
        if (m == 60) { m = 0; h = (h + 1) % 24 }
        return "%02dh %02dm".format(h, m)
    }

    private fun fmtDec(decDeg: Double): String {
        val sign = if (decDeg < 0) "\u2212" else "+"
        val a = abs(decDeg)
        var d = floor(a).toInt()
        var m = ((a - d) * 60.0).roundToInt()
        if (m == 60) { m = 0; d += 1 }
        return "$sign$d\u00B0 %02d\u2032".format(m)
    }
}
