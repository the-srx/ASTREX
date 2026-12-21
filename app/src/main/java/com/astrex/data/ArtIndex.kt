package com.astrex.data

/** Where three known stars sit inside a constellation illustration, so it can be placed on the sky. */
class ArtInfo(
    val abbr: String,
    val width: Int,
    val height: Int,
    val hips: IntArray,       // 3 anchor stars (Hipparcos numbers)
    val xs: FloatArray,       // their pixel positions in the picture
    val ys: FloatArray
)

object ArtIndex {
    /** Parses constellation_art.csv (with header). */
    fun parse(lines: List<String>): Map<String, ArtInfo> {
        val out = HashMap<String, ArtInfo>()
        for (k in 1 until lines.size) {
            val c = lines[k].split(",")
            if (c.size < 12) continue
            try {
                out[c[0].trim()] = ArtInfo(
                    abbr = c[0].trim(), width = c[1].trim().toInt(), height = c[2].trim().toInt(),
                    hips = intArrayOf(c[3].trim().toInt(), c[6].trim().toInt(), c[9].trim().toInt()),
                    xs = floatArrayOf(c[4].trim().toFloat(), c[7].trim().toFloat(), c[10].trim().toFloat()),
                    ys = floatArrayOf(c[5].trim().toFloat(), c[8].trim().toFloat(), c[11].trim().toFloat())
                )
            } catch (e: NumberFormatException) {
                // skip a damaged row
            }
        }
        return out
    }
}
