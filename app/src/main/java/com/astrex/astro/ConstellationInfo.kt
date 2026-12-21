package com.astrex.astro

import com.astrex.data.Constellation
import com.astrex.data.SkyCatalog
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A flat map of one constellation (north up, east left) with coordinates scaled into -1..1. */
class ConChart(
    val x: FloatArray,
    val y: FloatArray,
    val mag: FloatArray,
    val label: Array<String>,
    val segA: IntArray,
    val segB: IntArray
)

object ConstellationText {
    /** Short stories and highlights, keyed by IAU abbreviation. Constellations not listed get a generic text. */
    val TEXT: Map<String, String> = mapOf(
        "Ori" to "Orion the Hunter is the most recognisable constellation, with the three stars of Orion's Belt in a row. Red Betelgeuse marks one shoulder and blue-white Rigel one foot. Below the belt hangs the Orion Nebula (M42), a glowing stellar nursery about 1,300 light-years away that shows as a fuzzy patch to the naked eye. In Greek myth Orion was a mighty hunter.",
        "UMa" to "Ursa Major, the Great Bear, is the third largest constellation. Its seven brightest stars form the Big Dipper (the Plough), a famous asterism. The two stars at the end of the bowl, Dubhe and Merak, point towards Polaris. Mizar and Alcor, in the handle, form a naked-eye double star.",
        "UMi" to "Ursa Minor, the Little Bear, contains Polaris, the North Star, at the tip of the Little Dipper's handle. Polaris lies within about 1 degree of the north celestial pole, so it barely moves while the rest of the sky turns.",
        "Cas" to "Cassiopeia is shaped like a W or an M. In Greek myth she was a vain queen of Ethiopia. From northern latitudes it never sets, and it lies in a rich part of the Milky Way. It sits on the opposite side of Polaris from the Big Dipper.",
        "Cep" to "Cepheus is a faint constellation named for the mythical king of Ethiopia, husband of Cassiopeia. It contains Delta Cephei, the prototype of the Cepheid variable stars used to measure distances across the universe, and the deep-red Garnet Star (Mu Cephei).",
        "And" to "Andromeda is the princess chained to a rock in Greek myth and rescued by Perseus. It holds the Andromeda Galaxy (M31), the nearest large galaxy, about 2.5 million light-years away, visible as a faint smudge to the naked eye under dark skies.",
        "Per" to "Perseus is the hero who slew Medusa. It contains Algol, the 'Demon Star', an eclipsing binary that dims noticeably about every 2.9 days, and the Double Cluster. The Perseid meteor shower, peaking around 12 August, appears to radiate from here.",
        "Peg" to "Pegasus is the winged horse of Greek myth. Its Great Square is a large, easy asterism in autumn skies. 51 Pegasi, a star in this constellation, was the first Sun-like star found to have a planet (in 1995).",
        "Cyg" to "Cygnus the Swan flies along the Milky Way. Its brightest stars form the Northern Cross, with Deneb at the top. Albireo, at the swan's head, is a beautiful double star of gold and blue, and Cygnus X-1 was one of the first black holes identified.",
        "Lyr" to "Lyra is the lyre of Orpheus. Its brightest star, Vega, is one of the brightest in the sky and a corner of the Summer Triangle. Lyra also holds the Ring Nebula (M57) and Epsilon Lyrae, the famous 'Double Double' star.",
        "Aql" to "Aquila is the eagle of Zeus. Its brightest star, Altair, is a corner of the Summer Triangle with Vega and Deneb. Altair spins so fast that it is noticeably flattened.",
        "Sco" to "Scorpius is a zodiac constellation shaped like a scorpion, with the red supergiant Antares marking its heart. The name Antares means 'rival of Mars' because of its colour. In myth the scorpion killed Orion, which is why the two are never in the sky together.",
        "Sgr" to "Sagittarius the Archer is a zodiac constellation in the direction of the centre of our Milky Way galaxy, so the Milky Way is brightest and richest here. Its main stars form the 'Teapot' asterism. It contains many nebulae and clusters, including the Lagoon (M8) and Trifid (M20) nebulae.",
        "Tau" to "Taurus the Bull is a zodiac constellation with orange Aldebaran as the bull's eye. It contains two famous clusters, the Pleiades (M45, the Seven Sisters) and the V-shaped Hyades. The Crab Nebula (M1) is the remains of a supernova seen in the year 1054.",
        "Gem" to "Gemini is a zodiac constellation named for the twins Castor and Pollux, whose stars mark their heads. The Geminid meteor shower peaks in mid-December and is one of the best of the year.",
        "Leo" to "Leo the Lion is a zodiac constellation. Its brightest star, Regulus, marks the lion's heart at the end of the 'Sickle', a backward question-mark shape. The Leonid meteor shower peaks in mid-November.",
        "Vir" to "Virgo is the second largest constellation and a zodiac constellation. Its brightest star is the blue-white Spica. The region contains the Virgo Cluster, a huge collection of galaxies.",
        "Lib" to "Libra, the Scales, is the only zodiac constellation named after an object rather than a creature. Its brightest stars, Zubenelgenubi and Zubeneschamali, have Arabic names meaning 'southern claw' and 'northern claw'.",
        "Ari" to "Aries the Ram is a small zodiac constellation. In Greek myth it is the ram with the Golden Fleece. About 2,000 years ago the Sun was in Aries at the March equinox, which is why that point is still called the First Point of Aries.",
        "Cnc" to "Cancer the Crab is the faintest zodiac constellation. It contains the Beehive Cluster (M44), a bright open cluster visible to the naked eye as a fuzzy patch.",
        "Psc" to "Pisces is a zodiac constellation of two fish tied together by cords. The Sun is currently in Pisces at the March equinox, so this is where the celestial equator and the ecliptic cross.",
        "Aqr" to "Aquarius the Water Bearer is a zodiac constellation. It is linked to the Eta Aquariid meteor shower in early May, and it contains the Helix Nebula, one of the nearest planetary nebulae.",
        "Cap" to "Capricornus, the Sea-Goat, is a faint zodiac constellation shaped like a large triangle. It is one of the oldest named constellations.",
        "CMa" to "Canis Major, the Greater Dog, follows Orion across the sky. It contains Sirius, the brightest star in the night sky, only about 8.6 light-years away.",
        "CMi" to "Canis Minor, the Lesser Dog, is a small constellation containing Procyon, the eighth brightest star in the sky, about 11.5 light-years away.",
        "Aur" to "Auriga the Charioteer contains Capella, one of the brightest stars in the northern sky. Its pentagon of stars is easy to spot in winter, and it holds three bright open clusters (M36, M37 and M38).",
        "Boo" to "Bootes the Herdsman contains orange Arcturus, the brightest star in the northern celestial hemisphere. Follow the curve of the Big Dipper's handle to find it: 'arc to Arcturus'.",
        "Cen" to "Centaurus is a large southern constellation. It contains Alpha Centauri, the closest star system to the Sun at about 4.4 light-years, and Omega Centauri, the largest globular cluster visible. Much of it is below the horizon for observers far to the north.",
        "Cru" to "Crux, the Southern Cross, is the smallest of the 88 constellations but one of the most famous. Its long axis points towards the south celestial pole. It is visible only from tropical and southern latitudes.",
        "Her" to "Hercules is the hero who performed twelve labours. The 'Keystone' of its stars contains the Great Globular Cluster (M13), a ball of several hundred thousand stars about 22,000 light-years away.",
        "Dra" to "Draco is a long, winding dragon that coils between the Big and Little Dippers. Thuban, a faint star in Draco, was the North Star when the Egyptian pyramids were built.",
        "CrB" to "Corona Borealis, the Northern Crown, is a small, neat semicircle of stars. Its brightest star is Alphecca (Gemma). In myth it is the crown given to Ariadne.",
        "Oph" to "Ophiuchus, the Serpent Bearer, is a large constellation. The Sun passes through it each December, so it is sometimes called the thirteenth zodiac constellation. Barnard's Star, one of the nearest stars to the Sun, lies here.",
        "Eri" to "Eridanus is a long, winding river that flows from near Rigel in Orion to the far southern sky, where it ends at bright Achernar.",
        "Cet" to "Cetus is the sea monster, often drawn as a whale, sent to devour Andromeda. It contains Mira, the first variable star discovered, which changes in brightness over about 11 months.",
        "Car" to "Carina, the Keel, was once part of the great ship Argo Navis. It contains Canopus, the second brightest star in the night sky, and the Carina Nebula with the unstable giant star Eta Carinae.",
        "Del" to "Delphinus, the Dolphin, is a small but distinct diamond-shaped constellation with a short tail, one of the more easily recognised small constellations in the summer sky.",
        "Sge" to "Sagitta, the Arrow, is one of the smallest constellations. It sits between Cygnus and Aquila.",
        "Lep" to "Lepus is the hare, crouching at the feet of Orion. It contains Hind's Crimson Star, a very red variable star.",
        "Crv" to "Corvus, the Crow, is a small constellation with a distinctive four-sided shape near Spica.",
        "Tri" to "Triangulum is a small triangle of stars. It contains the Triangulum Galaxy (M33), one of the closest large galaxies and a member of our Local Group."
    )

    fun generic(c: Constellation): String {
        val m = c.meaning.ifBlank { c.english }
        val meaning = if (m.isNotBlank() && !m.equals(c.latin, ignoreCase = true)) " Its name means \"$m\"." else ""
        return "${c.latin} is one of the 88 constellations recognised by the International Astronomical Union.$meaning"
    }
}

object ConstellationDetails {
    private fun starLabel(cat: SkyCatalog, i: Int): String =
        cat.stars.name[i].ifEmpty { DetailsBuilder.designation(cat, i) }

    /** Mean direction of the figure's stars: (RA, Dec) in J2000 degrees. */
    fun centre(cat: SkyCatalog, con: Constellation): Equatorial {
        var x = 0.0
        var y = 0.0
        var z = 0.0
        for (i in con.starIdx) {
            val ra = Math.toRadians(cat.stars.raDeg[i])
            val dec = Math.toRadians(cat.stars.decDeg[i])
            x += cos(dec) * cos(ra); y += cos(dec) * sin(ra); z += sin(dec)
        }
        val len = sqrt(x * x + y * y + z * z)
        val ra = AstroMath.norm360(Math.toDegrees(atan2(y, x)))
        val dec = Math.toDegrees(Math.asin((z / len).coerceIn(-1.0, 1.0)))
        return Equatorial(ra, dec)
    }

    private fun bestMonth(raDeg: Double): String {
        val sunRaHours = (((raDeg / 15.0) - 9.0) % 24.0 + 24.0) % 24.0       // Sun's RA when this culminates at 9 pm
        val day = ((79.0 + sunRaHours * 15.22) % 365.0).roundToInt().coerceIn(1, 365)
        return LocalDate.ofYearDay(2023, day).month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }

    fun build(idx: Int, cat: SkyCatalog, latDeg: Double, lonDeg: Double, epochMs: Long): ObjectDetails {
        val con = cat.constellations[idx]
        val s = cat.stars
        val c = centre(cat, con)
        val jd = AstroMath.julianDate(epochMs)
        val years = (jd - AstroMath.J2000) / 365.25
        val now = AstroMath.precess(c, years)
        val v = FloatArray(3)
        AstroMath.toHorizonVector(now.raDeg, now.decDeg, AstroMath.lstDeg(jd, lonDeg), latDeg, v, 0)
        val (alt, az) = AstroMath.altAzDeg(v)

        val figure = con.starIdx.sortedBy { s.mag[it] }
        val brightest = figure.first()
        val top = figure.take(5).joinToString(", ") { "${starLabel(cat, it)} (${"%.1f".format(s.mag[it])})" }
        val naked = (0 until s.n).count { s.con[it] == con.abbr && s.mag[it] <= 6.0f }

        val maxAlt = 90.0 - abs(latDeg - c.decDeg)
        val lowerAlt = abs(latDeg + c.decDeg) - 90.0
        val fromHere = when {
            lowerAlt >= 0 -> "Circumpolar: always above the horizon (rises to ${maxAlt.roundToInt()}\u00B0)"
            maxAlt >= 60 -> "High in the sky at best (up to ${maxAlt.roundToInt()}\u00B0)"
            maxAlt >= 30 -> "Well placed at best (up to ${maxAlt.roundToInt()}\u00B0)"
            maxAlt > 0 -> "Low in the sky at best (up to ${maxAlt.roundToInt()}\u00B0)"
            else -> "Never rises from your latitude"
        }
        val rows = listOf(
            DetailRow("Latin name", con.latin),
            DetailRow("Meaning", con.meaning.ifBlank { con.english }.ifBlank { con.latin }),
            DetailRow("IAU abbreviation", con.abbr),
            DetailRow("Brightest star", "${starLabel(cat, brightest)} (magnitude ${"%.2f".format(s.mag[brightest])})"),
            DetailRow("Main stars", top),
            DetailRow("Stars in the figure", figure.size.toString()),
            DetailRow("Naked-eye stars", "about $naked in this constellation"),
            DetailRow("Centre of figure", "${"%02d".format(floor(c.raDeg / 15.0).toInt())}h ${"%02d".format((((c.raDeg / 15.0) % 1.0) * 60).roundToInt() % 60)}m  /  ${if (c.decDeg < 0) "\u2212" else "+"}${abs(c.decDeg).roundToInt()}\u00B0"),
            DetailRow("Best seen", "evening skies around ${bestMonth(c.raDeg)}"),
            DetailRow("From your latitude", fromHere),
            DetailRow("Right now", "${"%.0f".format(abs(alt))}\u00B0 ${if (alt >= 0) "above" else "below"} the horizon, towards ${DetailsBuilder.compass(az)}")
        )
        val text = ConstellationText.TEXT[con.abbr] ?: ConstellationText.generic(con)
        return ObjectDetails(con.latin, "Constellation \u00B7 ${con.displayName}", text, null, rows, emptyList(), conIndex = idx)
    }

    /** A star chart of the figure, north up and east to the left, centred on the figure. */
    fun chart(cat: SkyCatalog, con: Constellation): ConChart {
        val s = cat.stars
        val c = centre(cat, con)
        val a0 = Math.toRadians(c.raDeg)
        val d0 = Math.toRadians(c.decDeg)
        val ids = con.starIdx
        val local = HashMap<Int, Int>()
        val x = FloatArray(ids.size)
        val y = FloatArray(ids.size)
        for ((k, i) in ids.withIndex()) {
            local[i] = k
            val a = Math.toRadians(s.raDeg[i])
            val d = Math.toRadians(s.decDeg[i])
            val cosc = sin(d0) * sin(d) + cos(d0) * cos(d) * cos(a - a0)
            val xi = cos(d) * sin(a - a0) / cosc
            val eta = (cos(d0) * sin(d) - sin(d0) * cos(d) * cos(a - a0)) / cosc
            x[k] = (-xi).toFloat()
            y[k] = eta.toFloat()
        }
        var m = 1e-6f
        for (k in ids.indices) m = max(m, max(abs(x[k]), abs(y[k])))
        for (k in ids.indices) { x[k] /= m; y[k] /= m }
        val order = ids.indices.sortedBy { s.mag[ids[it]] }.take(7).toSet()
        val labels = Array(ids.size) { k -> if (k in order && s.name[ids[k]].isNotEmpty()) s.name[ids[k]] else "" }
        return ConChart(
            x, y, FloatArray(ids.size) { s.mag[ids[it]] }, labels,
            IntArray(con.segA.size) { local.getValue(con.segA[it]) },
            IntArray(con.segB.size) { local.getValue(con.segB[it]) }
        )
    }
}
