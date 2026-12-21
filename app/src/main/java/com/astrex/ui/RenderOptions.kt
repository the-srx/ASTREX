package com.astrex.ui

/** What to draw. A plain copy of the menu switches, read once per frame by the renderer. */
class RenderOptions(
    val constellationLines: Boolean = true,
    val constellationNames: Boolean = true,
    val constellationArt: Boolean = false,
    val starNames: Boolean = true,
    val planetNames: Boolean = true,
    val cardinalPoints: Boolean = true,
    val azimuthalGrid: Boolean = false,
    val equatorialGrid: Boolean = false,
    val ecliptic: Boolean = false,
    val celestialEquator: Boolean = false,
    val milkyWay: Boolean = true,
    val atmosphere: Boolean = true,
    val landscape: Boolean = true,
    val landscapeStyle: Int = 1,
    val enlargeBodies: Boolean = true,
    val nightMode: Boolean = false
)
