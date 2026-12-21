package com.astrex.ui

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue

/** The menu switches. Every change is saved, so the app starts the way you left it. */
class SkySettings(private val prefs: SharedPreferences) {
    companion object {
        val DEFAULTS: Map<String, Boolean> = mapOf(
            "conLines" to true, "conNames" to true, "conArt" to false,
            "starNames" to true, "planetNames" to true, "cardinal" to true,
            "azGrid" to false, "eqGrid" to false, "celEq" to false, "ecliptic" to false,
            "milkyWay" to true, "atmosphere" to true, "landscape" to true, "enlarge" to true,
            "night" to false
        )
    }

    private val flags = mutableStateMapOf<String, Boolean>()
    var landscapeStyle by mutableIntStateOf(prefs.getInt("landscapeStyle", 1))
        private set

    init {
        for ((k, v) in DEFAULTS) flags[k] = prefs.getBoolean(k, v)
    }

    fun get(key: String): Boolean = flags[key] ?: DEFAULTS[key] ?: false

    fun set(key: String, value: Boolean) {
        flags[key] = value
        prefs.edit().putBoolean(key, value).apply()
    }

    fun toggle(key: String) = set(key, !get(key))

    fun chooseLandscape(style: Int) {
        landscapeStyle = style
        prefs.edit().putInt("landscapeStyle", style).apply()
    }

    val night: Boolean get() = get("night")

    fun options(): RenderOptions = RenderOptions(
        constellationLines = get("conLines"),
        constellationNames = get("conNames"),
        constellationArt = get("conArt"),
        starNames = get("starNames"),
        planetNames = get("planetNames"),
        cardinalPoints = get("cardinal"),
        azimuthalGrid = get("azGrid"),
        equatorialGrid = get("eqGrid"),
        ecliptic = get("ecliptic"),
        celestialEquator = get("celEq"),
        milkyWay = get("milkyWay"),
        atmosphere = get("atmosphere"),
        landscape = get("landscape"),
        landscapeStyle = landscapeStyle,
        enlargeBodies = get("enlarge"),
        nightMode = get("night")
    )
}
