package com.astrex.data

/** All stars in parallel arrays, sorted brightest first (index 0 = brightest). */
class StarCatalog(
    val n: Int,
    val hip: IntArray,
    val raDeg: DoubleArray,
    val decDeg: DoubleArray,
    val mag: FloatArray,
    val ci: FloatArray,
    val name: Array<String>,
    val con: Array<String>,       // IAU abbreviation, e.g. "Ori"
    val spect: Array<String>,
    val distLy: FloatArray,       // 0 = unknown
    val bayer: Array<String>,
    val flam: Array<String>,
    val sizeBucket: ByteArray,    // 0..5, from magnitude
    val colorBucket: ByteArray,   // 0..5, from colour index
    val bucketCount: IntArray,    // 36 entries: stars per (size * 6 + colour) bucket
    val brightCount: Int,         // number of stars brighter than magnitude 1.6
    val hipIndex: HashMap<Int, Int>
)

class Constellation(
    val abbr: String,
    val latin: String,
    val english: String,
    val meaning: String,          // e.g. "Hunter"; falls back to the English name
    val segA: IntArray,           // star indices, one entry per line segment
    val segB: IntArray,
    val starIdx: IntArray         // distinct stars used by this figure
) {
    /** "Orion" or "Aquila (Eagle)". */
    val displayName: String
        get() {
            val m = meaning.ifBlank { english }
            return if (m.isBlank() || m.equals(latin, ignoreCase = true)) latin else "$latin ($m)"
        }
}

class SkyCatalog(
    val stars: StarCatalog,
    val constellations: List<Constellation>
) {
    val totalSegments: Int = constellations.sumOf { it.segA.size }
    val conByAbbr: Map<String, Constellation> = constellations.associateBy { it.abbr }

    /**
     * Index of the constellation whose centre is closest to the view direction
     * (fx, fy, fz), or -1 if none is within [minDot] (cosine of the maximum angle).
     * [conVec] holds one unit vector (E, N, U) per constellation.
     */
    fun nearestConstellation(conVec: FloatArray, fx: Float, fy: Float, fz: Float, minDot: Float): Int {
        var best = -1
        var bestDot = minDot
        for (i in constellations.indices) {
            val d = conVec[i * 3] * fx + conVec[i * 3 + 1] * fy + conVec[i * 3 + 2] * fz
            if (d > bestDot) { bestDot = d; best = i }
        }
        return best
    }
}

object CatalogParser {
    private class Row(
        val hip: Int, val ra: Double, val dec: Double, val mag: Float, val ci: Float,
        val name: String, val con: String, val spect: String, val distLy: Float,
        val bayer: String, val flam: String
    )

    fun sizeBucketOf(mag: Float): Int = when {
        mag < 0.5f -> 0
        mag < 1.5f -> 1
        mag < 2.5f -> 2
        mag < 3.8f -> 3
        mag < 5.2f -> 4
        else -> 5
    }

    fun colorBucketOf(ci: Float): Int = when {
        ci < -0.05f -> 0
        ci < 0.3f -> 1
        ci < 0.6f -> 2
        ci < 1.0f -> 3
        ci < 1.5f -> 4
        else -> 5
    }

    /** [lines] includes the header line. Works with the old 6-column file as well as the new 11-column one. */
    fun parseStars(lines: List<String>): StarCatalog {
        val rows = ArrayList<Row>(12_000)
        for (k in 1 until lines.size) {
            val c = lines[k].split(",")
            if (c.size < 5) continue
            val ra = c[1].toDoubleOrNull() ?: continue
            val dec = c[2].toDoubleOrNull() ?: continue
            val mag = c[3].toFloatOrNull() ?: continue
            rows.add(
                Row(
                    hip = c[0].toIntOrNull() ?: 0, ra = ra, dec = dec, mag = mag,
                    ci = c[4].toFloatOrNull() ?: 0.6f,
                    name = c.getOrElse(5) { "" }.trim(),
                    con = c.getOrElse(6) { "" }.trim(),
                    spect = c.getOrElse(7) { "" }.trim(),
                    distLy = c.getOrElse(8) { "" }.toFloatOrNull() ?: 0f,
                    bayer = c.getOrElse(9) { "" }.trim(),
                    flam = c.getOrElse(10) { "" }.trim()
                )
            )
        }
        rows.sortBy { it.mag }
        val n = rows.size
        val hipIndex = HashMap<Int, Int>(n * 2)
        val sizeB = ByteArray(n)
        val colorB = ByteArray(n)
        val counts = IntArray(36)
        var bright = 0
        for (i in 0 until n) {
            val r = rows[i]
            if (r.hip != 0) hipIndex[r.hip] = i
            val sb = sizeBucketOf(r.mag)
            val cb = colorBucketOf(r.ci)
            sizeB[i] = sb.toByte()
            colorB[i] = cb.toByte()
            counts[sb * 6 + cb]++
            if (r.mag < 1.6f) bright++
        }
        return StarCatalog(
            n = n,
            hip = IntArray(n) { rows[it].hip },
            raDeg = DoubleArray(n) { rows[it].ra },
            decDeg = DoubleArray(n) { rows[it].dec },
            mag = FloatArray(n) { rows[it].mag },
            ci = FloatArray(n) { rows[it].ci },
            name = Array(n) { rows[it].name },
            con = Array(n) { rows[it].con },
            spect = Array(n) { rows[it].spect },
            distLy = FloatArray(n) { rows[it].distLy },
            bayer = Array(n) { rows[it].bayer },
            flam = Array(n) { rows[it].flam },
            sizeBucket = sizeB, colorBucket = colorB, bucketCount = counts,
            brightCount = bright, hipIndex = hipIndex
        )
    }

    /**
     * [segmentLines]: "abbr,hipA,hipB" (with header). [nameLines]: "abbr,latin,english" (with header).
     * Segments whose stars are not in the catalogue are skipped.
     */
    fun parseConstellations(segmentLines: List<String>, nameLines: List<String>, stars: StarCatalog): List<Constellation> {
        val a = LinkedHashMap<String, MutableList<Int>>()
        val b = LinkedHashMap<String, MutableList<Int>>()
        for (k in 1 until segmentLines.size) {
            val c = segmentLines[k].split(",")
            if (c.size < 3) continue
            val h1 = c[1].trim().toIntOrNull() ?: continue
            val h2 = c[2].trim().toIntOrNull() ?: continue
            val i1 = stars.hipIndex[h1] ?: continue
            val i2 = stars.hipIndex[h2] ?: continue
            a.getOrPut(c[0].trim()) { ArrayList() }.add(i1)
            b.getOrPut(c[0].trim()) { ArrayList() }.add(i2)
        }
        val out = ArrayList<Constellation>()
        for (k in 1 until nameLines.size) {
            val c = nameLines[k].split(",")
            val abbr = c.getOrElse(0) { "" }.trim()
            val sa = a[abbr] ?: continue
            val sb = b[abbr] ?: continue
            val distinct = LinkedHashSet<Int>()
            distinct.addAll(sa)
            distinct.addAll(sb)
            out.add(
                Constellation(
                    abbr = abbr,
                    latin = c.getOrElse(1) { abbr }.trim().ifEmpty { abbr },
                    english = c.getOrElse(2) { "" }.trim(),
                    meaning = c.getOrElse(3) { "" }.trim(),
                    segA = sa.toIntArray(), segB = sb.toIntArray(),
                    starIdx = distinct.toIntArray()
                )
            )
        }
        return out
    }

    fun build(starLines: List<String>, segmentLines: List<String>, nameLines: List<String>): SkyCatalog {
        val stars = parseStars(starLines)
        return SkyCatalog(stars, parseConstellations(segmentLines, nameLines, stars))
    }
}
