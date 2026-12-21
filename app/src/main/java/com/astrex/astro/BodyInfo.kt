package com.astrex.astro

class BodyInfo(
    val type: String,
    val typicalMag: Double,          // used for the basic visibility estimate
    val summary: String,
    val facts: List<DetailRow>
)

object BodyInfoDb {
    private val db: Map<String, BodyInfo> = mapOf(
        "Sun" to BodyInfo(
            "Star (our Sun)", -26.7,
            "Our star: a huge ball of hot plasma that holds 99.86% of the solar system's mass. Its light takes about 8 minutes to reach us. NEVER look at the Sun directly, or through binoculars or a telescope, without a certified solar filter.",
            listOf(
                DetailRow("Type", "G-type main-sequence star (yellow dwarf)"),
                DetailRow("Diameter", "1.39 million km (about 109 Earths)"),
                DetailRow("Surface temperature", "about 5,500 \u00B0C"),
                DetailRow("Age", "about 4.6 billion years")
            )
        ),
        "Moon" to BodyInfo(
            "Natural satellite of Earth", -12.0,
            "Earth's only natural satellite and the brightest object in the night sky. It always shows us the same face. Its phases come from the changing angle between the Sun, Moon and Earth.",
            listOf(
                DetailRow("Diameter", "3,474 km (about 27% of Earth)"),
                DetailRow("Orbit", "27.3 days around Earth; 29.5 days from New Moon to New Moon"),
                DetailRow("Surface temperature", "about \u2212170 \u00B0C to 120 \u00B0C"),
                DetailRow("Gravity", "about one sixth of Earth's")
            )
        ),
        "Mercury" to BodyInfo(
            "Planet (terrestrial)", 0.0,
            "The smallest planet and the closest to the Sun. It never strays far from the Sun in our sky, so it is only seen low in the twilight, just after sunset or before sunrise.",
            listOf(
                DetailRow("Diameter", "4,879 km (about 38% of Earth)"),
                DetailRow("Year (orbit)", "88 Earth days"),
                DetailRow("Day length", "about 176 Earth days, sunrise to sunrise"),
                DetailRow("Moons", "None"),
                DetailRow("Surface temperature", "about \u2212180 \u00B0C at night to 430 \u00B0C by day"),
                DetailRow("Typical brightness", "roughly \u22122 to +3, depending on its position")
            )
        ),
        "Venus" to BodyInfo(
            "Planet (terrestrial)", -4.2,
            "The brightest planet, and after the Sun and Moon the brightest object in the sky. Often called the Evening Star or Morning Star. Thick carbon-dioxide clouds trap heat, making it the hottest planet. Through a telescope it shows phases like the Moon.",
            listOf(
                DetailRow("Diameter", "12,104 km (almost Earth-sized)"),
                DetailRow("Year (orbit)", "225 Earth days"),
                DetailRow("Day length", "243 Earth days, spinning backwards"),
                DetailRow("Moons", "None"),
                DetailRow("Surface temperature", "about 465 \u00B0C"),
                DetailRow("Typical brightness", "\u22124.9 to \u22123.0")
            )
        ),
        "Mars" to BodyInfo(
            "Planet (terrestrial)", 1.0,
            "The Red Planet, coloured by iron-oxide (rust) dust. A cold desert world with the tallest volcano (Olympus Mons) and the longest canyon (Valles Marineris) in the solar system, and signs of ancient rivers.",
            listOf(
                DetailRow("Diameter", "6,779 km (about half of Earth)"),
                DetailRow("Year (orbit)", "687 Earth days"),
                DetailRow("Day length", "24 hours 37 minutes"),
                DetailRow("Moons", "Two small ones: Phobos and Deimos"),
                DetailRow("Surface temperature", "about \u2212125 \u00B0C to 20 \u00B0C"),
                DetailRow("Typical brightness", "\u22122.9 to +1.8; brightest near opposition, about every 26 months")
            )
        ),
        "Jupiter" to BodyInfo(
            "Planet (gas giant)", -2.2,
            "The largest planet: over 1,300 Earths would fit inside. A gas giant with banded clouds and the Great Red Spot, a storm larger than Earth that has raged for centuries. Its four big moons (Io, Europa, Ganymede and Callisto) can be seen with binoculars.",
            listOf(
                DetailRow("Diameter", "139,820 km (about 11 Earths)"),
                DetailRow("Year (orbit)", "11.9 Earth years"),
                DetailRow("Day length", "about 9 hours 56 minutes (fastest spin of any planet)"),
                DetailRow("Moons", "95 or more known, including four large Galilean moons"),
                DetailRow("Typical brightness", "\u22122.9 to \u22121.6")
            )
        ),
        "Saturn" to BodyInfo(
            "Planet (gas giant)", 0.8,
            "Famous for its spectacular rings of ice and rock, visible even in a small telescope. A gas giant so light for its size that it would float in water.",
            listOf(
                DetailRow("Diameter", "116,460 km (about 9 Earths)"),
                DetailRow("Year (orbit)", "29.4 Earth years"),
                DetailRow("Day length", "about 10 hours 33 minutes"),
                DetailRow("Moons", "Over 140 known; Titan is the largest and has a thick atmosphere"),
                DetailRow("Typical brightness", "\u22120.5 to +1.5, depending on the tilt of its rings")
            )
        ),
        "Uranus" to BodyInfo(
            "Planet (ice giant)", 5.7,
            "An ice giant that rolls around the Sun tilted on its side (axis tilt about 98\u00B0). Discovered in 1781 by William Herschel, the first planet found with a telescope. Under very dark skies it is just visible to the naked eye if you know where to look.",
            listOf(
                DetailRow("Diameter", "50,724 km (about 4 Earths)"),
                DetailRow("Year (orbit)", "84 Earth years"),
                DetailRow("Day length", "about 17 hours (spins backwards)"),
                DetailRow("Moons", "27 known"),
                DetailRow("Typical brightness", "about +5.7 (barely naked-eye)")
            )
        ),
        "Neptune" to BodyInfo(
            "Planet (ice giant)", 7.8,
            "The farthest planet: a deep-blue ice giant with the fastest winds in the solar system (up to about 2,000 km/h). Its existence was predicted by mathematics before it was seen, and it was found in 1846. Too faint for the naked eye; you need binoculars or a telescope.",
            listOf(
                DetailRow("Diameter", "49,244 km (about 3.9 Earths)"),
                DetailRow("Year (orbit)", "165 Earth years"),
                DetailRow("Day length", "about 16 hours"),
                DetailRow("Moons", "Over a dozen known; Triton is the largest"),
                DetailRow("Typical brightness", "about +7.8 (needs binoculars)")
            )
        )
    )

    fun get(name: String): BodyInfo = db.getValue(name)

    /** Short notes about famous stars, keyed by lower-case proper name. */
    val STAR_FACTS: Map<String, String> = mapOf(
        "sirius" to "The brightest star in the night sky. It has a faint white-dwarf companion, Sirius B.",
        "canopus" to "The second brightest star in the sky, a supergiant. Spacecraft often use it to navigate.",
        "arcturus" to "The brightest star of the northern celestial hemisphere, an orange giant.",
        "vega" to "A corner of the Summer Triangle. It was the pole star long ago and will be again in about 12,000 years.",
        "capella" to "Actually a system of four stars arranged as two close pairs.",
        "rigel" to "A blue supergiant, roughly 120,000 times more luminous than the Sun. The foot of Orion.",
        "procyon" to "One of our nearest bright neighbours, with a faint white-dwarf companion.",
        "betelgeuse" to "A red supergiant marking Orion's shoulder. It varies in brightness and will end as a supernova one day.",
        "achernar" to "A very fast spinner, so flattened that it is noticeably squashed.",
        "altair" to "A corner of the Summer Triangle. It spins once in only about 9 hours.",
        "aldebaran" to "An orange giant: the red eye of Taurus the Bull.",
        "antares" to "A red supergiant, the heart of Scorpius. Its name means 'rival of Mars'.",
        "spica" to "A hot blue-white binary star, the brightest in Virgo.",
        "pollux" to "An orange giant with a confirmed planet, one of the twins of Gemini.",
        "fomalhaut" to "Surrounded by a dusty debris disc, with a planet candidate.",
        "deneb" to "A corner of the Summer Triangle: a highly luminous supergiant over a thousand light-years away.",
        "regulus" to "The heart of Leo the Lion, a fast-spinning blue-white star system.",
        "polaris" to "The North Star, within about 1\u00B0 of the north celestial pole. It barely moves while the sky turns.",
        "rigil kentaurus" to "Part of the Alpha Centauri system, the closest star system to the Sun at about 4.4 light-years."
    )
}
