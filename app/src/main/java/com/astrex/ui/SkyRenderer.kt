package com.astrex.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.astrex.astro.Body
import com.astrex.astro.BodyInfoDb
import com.astrex.astro.BodySel
import com.astrex.astro.ConSel
import com.astrex.astro.Landscape
import com.astrex.astro.PolyLines
import com.astrex.astro.Selection
import com.astrex.astro.SkyColors
import com.astrex.astro.SkyCompute
import com.astrex.astro.SkySnapshot
import com.astrex.astro.StarSel
import com.astrex.astro.VisibilityLite
import com.astrex.data.SkyCatalog
import com.astrex.sensor.Basis
import java.util.Arrays
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws the whole sky straight onto an android.graphics.Canvas.
 * Layers, back to front: sky colour, Milky Way picture, grids, constellation art and lines, stars,
 * Sun / Moon / planets, landscape (semi-transparent), labels, selection ring, night filter.
 */
class SkyRenderer(
    private val cat: SkyCatalog,
    private val assets: SkyAssets,
    private val density: Float
) {
    private val stars = cat.stars
    private val proj = Projector()
    private val labels = LabelPlacer(240)
    private val p = FloatArray(2)
    private val p2 = FloatArray(2)

    private companion object {
        val SIZE_DP = floatArrayOf(4.4f, 3.6f, 2.9f, 2.3f, 1.8f, 1.3f)
        val SIZE_ALPHA = intArrayOf(255, 255, 245, 225, 195, 160)
        val COLOR_RGB = arrayOf(
            intArrayOf(155, 176, 255), intArrayOf(202, 216, 255), intArrayOf(248, 247, 255),
            intArrayOf(255, 233, 200), intArrayOf(255, 200, 140), intArrayOf(255, 160, 110)
        )
        const val GHOST_MAG = 3.0f           // in daylight, stars brighter than this still show faintly
        const val GHOST_ALPHA = 0.40f
        val PLANET_COLOR = mapOf(
            "Mercury" to Color.rgb(184, 184, 184), "Venus" to Color.rgb(255, 242, 194),
            "Mars" to Color.rgb(255, 122, 77), "Jupiter" to Color.rgb(232, 201, 160),
            "Saturn" to Color.rgb(230, 211, 140), "Uranus" to Color.rgb(143, 227, 232),
            "Neptune" to Color.rgb(111, 140, 255)
        )
        val MIN_RADIUS_DP = mapOf(
            "Sun" to 15f, "Moon" to 13f, "Venus" to 7f, "Jupiter" to 7f, "Saturn" to 6f,
            "Mars" to 5.5f, "Mercury" to 4.5f, "Uranus" to 4f, "Neptune" to 3.5f
        )
        const val SKY_W = 36
        const val SKY_H = 64
    }

    // ------------------------------------------------------------ buffers
    private val bucketPts = Array(36) { FloatArray(max(2, stars.bucketCount[it] * 2)) }
    private val ghostPts = Array(36) { FloatArray(max(2, stars.bucketCount[it] * 2)) }
    private val bucketN = IntArray(36)
    private val ghostN = IntArray(36)
    private val starXY = FloatArray(stars.n * 2)
    private val starShown = BooleanArray(stars.n)

    private val lineBuf = FloatArray(max(4, cat.totalSegments * 4))
    private val hiBuf = FloatArray(max(4, cat.totalSegments * 4))
    private val lineCon = IntArray(max(1, cat.totalSegments))
    private val hiCon = IntArray(max(1, cat.totalSegments))
    private var lineN = 0
    private var hiN = 0

    private val conLabelRect = FloatArray(cat.constellations.size * 4)
    private val conLabelShown = BooleanArray(cat.constellations.size)

    private val bodyXY = FloatArray(24)
    private val bodyR = FloatArray(12)
    private val bodyShown = BooleanArray(12)
    private var bodies: List<Body> = emptyList()
    private val pendText = arrayOfNulls<String>(12)
    private val pendX = FloatArray(12)
    private val pendY = FloatArray(12)
    private val pendAlpha = IntArray(12)

    private val artAnchors: Array<IntArray?> = Array(cat.constellations.size) { ci ->
        val info = assets.artIndex[cat.constellations[ci].abbr]
        val idx = info?.hips?.map { stars.hipIndex[it] }
        if (idx != null && idx.all { it != null }) idx.map { it!! }.toIntArray() else null
    }
    private val artMatrix = Matrix()
    private val artSrc = FloatArray(6)
    private val artDst = FloatArray(6)

    // Milky Way picture mesh (positions change every frame, texture coordinates never do)
    private val mwCols = SkyCompute.MW_NX + 1
    private val mwRows = SkyCompute.MW_NY + 1
    private val mwVerts = FloatArray(mwCols * mwRows * 2)
    private val mwTex = FloatArray(mwCols * mwRows * 2)
    private val mwOk = BooleanArray(mwCols * mwRows)
    private val mwIdx = ShortArray(SkyCompute.MW_NX * SkyCompute.MW_NY * 6)

    // Landscape
    private val landscapes = arrayOfNulls<Landscape>(Landscape.STYLE_NAMES.size)
    private val landVerts = FloatArray(Landscape.COLS * Landscape.RINGS * 2)
    private val landOk = BooleanArray(Landscape.COLS * Landscape.RINGS)
    private val landColors = IntArray(Landscape.COLS * Landscape.RINGS)
    private val landIdx = ShortArray((Landscape.COLS - 1) * (Landscape.RINGS - 1) * 6)

    // Sky colour (drawn small and stretched)
    private val skyPx = IntArray(SKY_W * SKY_H)
    private val skyBmp: Bitmap = Bitmap.createBitmap(SKY_W, SKY_H, Bitmap.Config.ARGB_8888)
    private val skyDst = RectF()

    private val azGrid: PolyLines = com.astrex.astro.Grids.azimuthal()

    private val horizonVec = FloatArray(72 * 3).also {
        for (i in 0 until 72) {
            val az = Math.toRadians(i * 5.0)
            it[i * 3] = sin(az).toFloat(); it[i * 3 + 1] = cos(az).toFloat(); it[i * 3 + 2] = 0f
        }
    }

    // ------------------------------------------------------------ paints
    private val bg = Color.rgb(5, 7, 15)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val skyPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val landPaint = Paint()
    private val artPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val mwPaint: Paint by lazy {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(assets.milkyWay, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
    }
    private val starText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f * density }
    private val bodyText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * density; typeface = Typeface.DEFAULT_BOLD
    }
    private val conText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f * density; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    }
    private val conTextHi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16f * density; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    }
    private val cardinal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16f * density; typeface = Typeface.DEFAULT_BOLD
    }
    private val path = Path()
    private val rectF = RectF()

    init {
        val bw = assets.milkyWay.width.toFloat()
        val bh = assets.milkyWay.height.toFloat()
        for (i in 0 until mwRows) {
            for (j in 0 until mwCols) {
                val v = i * mwCols + j
                mwTex[v * 2] = j.toFloat() / SkyCompute.MW_NX * bw
                mwTex[v * 2 + 1] = i.toFloat() / SkyCompute.MW_NY * bh
            }
        }
    }

    private fun landscape(style: Int): Landscape {
        val s = style.coerceIn(0, landscapes.size - 1)
        return landscapes[s] ?: Landscape(s).also { landscapes[s] = it }
    }

    private fun mix(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).toInt().coerceIn(0, 255)

    // ============================================================ main entry

    fun draw(
        canvas: Canvas, w: Float, h: Float, basis: Basis, fovDeg: Float,
        snap: SkySnapshot, sel: Selection?, o: RenderOptions
    ) {
        proj.set(basis, w, h, fovDeg)
        labels.reset()
        Arrays.fill(conLabelShown, false)
        val zoom = (70f / fovDeg).pow(0.3f).coerceIn(0.85f, 1.8f)
        val day = if (o.atmosphere) SkyColors.dayFactor(snap.sunAltDeg) else 0f
        val limMag = if (o.atmosphere) VisibilityLite.limitingMagnitude(snap.sunAltDeg.toDouble()).toFloat() else 99f
        val land = if (o.landscape) landscape(o.landscapeStyle) else null

        if (o.atmosphere) drawSkyColour(canvas, w, h, snap) else canvas.drawColor(bg)
        if (o.milkyWay) drawMilkyWay(canvas, snap, w, h, limMag)
        drawGrids(canvas, snap, o, w, day)

        val near = cat.nearestConstellation(
            snap.conVec, proj.fx, proj.fy, proj.fz,
            cos(Math.toRadians(min(fovDeg * 0.6, 60.0))).toFloat()
        )
        val focus = if (sel is ConSel) sel.index else near
        if (o.constellationArt) drawConstellationArt(canvas, snap, w, h, day)
        drawConstellationLines(canvas, snap, focus, w, h, o, day)
        drawStars(canvas, snap, fovDeg, zoom, w, h, limMag)
        drawBodies(canvas, snap, zoom, w, h, limMag, day, o, land)
        if (land != null) drawLandscape(canvas, land, w, h, day)
        drawLabels(canvas, snap, fovDeg, focus, zoom, w, h, day, o, land)
        drawSelection(canvas, snap, sel, zoom)
        if (o.nightMode) canvas.drawColor(Color.rgb(200, 0, 0), PorterDuff.Mode.MULTIPLY)
    }

    // ============================================================ layers

    private fun drawSkyColour(canvas: Canvas, w: Float, h: Float, snap: SkySnapshot) {
        SkyColors.render(skyPx, SKY_W, SKY_H, w, h, proj, snap.sunVec, snap.sunAltDeg)
        skyBmp.setPixels(skyPx, 0, SKY_W, 0, 0, SKY_W, SKY_H)
        skyDst.set(0f, 0f, w, h)
        canvas.drawBitmap(skyBmp, null, skyDst, skyPaint)
    }

    private fun drawMilkyWay(canvas: Canvas, snap: SkySnapshot, w: Float, h: Float, limMag: Float) {
        val alpha = ((limMag - 2.5f) / 3.5f).coerceIn(0f, 1f) * 0.9f
        if (alpha < 0.03f) return
        val mesh = snap.milkyWayMesh
        for (v in 0 until mwCols * mwRows) {
            val ok = proj.project(mesh, v * 3, p, -0.2f)
            mwOk[v] = ok
            if (ok) { mwVerts[v * 2] = p[0]; mwVerts[v * 2 + 1] = p[1] }
        }
        var n = 0
        val lim = max(w, h) * 0.9f
        for (i in 0 until SkyCompute.MW_NY) {
            for (j in 0 until SkyCompute.MW_NX) {
                val a = i * mwCols + j
                val b = a + 1
                val c = a + mwCols
                val d = c + 1
                if (!(mwOk[a] && mwOk[b] && mwOk[c] && mwOk[d])) continue
                if (tooLong(mwVerts, a, b, lim) || tooLong(mwVerts, a, c, lim) || tooLong(mwVerts, b, d, lim) || tooLong(mwVerts, c, d, lim)) continue
                val minX = min(min(mwVerts[a * 2], mwVerts[b * 2]), min(mwVerts[c * 2], mwVerts[d * 2]))
                val maxX = max(max(mwVerts[a * 2], mwVerts[b * 2]), max(mwVerts[c * 2], mwVerts[d * 2]))
                val minY = min(min(mwVerts[a * 2 + 1], mwVerts[b * 2 + 1]), min(mwVerts[c * 2 + 1], mwVerts[d * 2 + 1]))
                val maxY = max(max(mwVerts[a * 2 + 1], mwVerts[b * 2 + 1]), max(mwVerts[c * 2 + 1], mwVerts[d * 2 + 1]))
                if (maxX < 0f || minX > w || maxY < 0f || minY > h) continue
                mwIdx[n++] = a.toShort(); mwIdx[n++] = b.toShort(); mwIdx[n++] = c.toShort()
                mwIdx[n++] = b.toShort(); mwIdx[n++] = d.toShort(); mwIdx[n++] = c.toShort()
            }
        }
        if (n == 0) return
        mwPaint.alpha = (alpha * 255f).toInt()
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mwVerts.size, mwVerts, 0, mwTex, 0, null, 0, mwIdx, 0, n, mwPaint)
    }

    private fun tooLong(v: FloatArray, a: Int, b: Int, lim: Float): Boolean {
        val dx = v[a * 2] - v[b * 2]
        val dy = v[a * 2 + 1] - v[b * 2 + 1]
        return dx * dx + dy * dy > lim * lim
    }

    private fun drawPolyLines(canvas: Canvas, pl: PolyLines, w: Float) {
        path.reset()
        for (k in 0 until pl.count) {
            var pen = false
            var lx = 0f
            var ly = 0f
            for (i in pl.starts[k] until pl.starts[k + 1]) {
                if (proj.project(pl.pts, i * 3, p, -0.3f)) {
                    if (pen && abs(p[0] - lx) < w && abs(p[1] - ly) < w) path.lineTo(p[0], p[1]) else path.moveTo(p[0], p[1])
                    pen = true; lx = p[0]; ly = p[1]
                } else {
                    pen = false
                }
            }
        }
        canvas.drawPath(path, line)
    }

    private fun drawGrids(canvas: Canvas, snap: SkySnapshot, o: RenderOptions, w: Float, day: Float) {
        if (!(o.azimuthalGrid || o.equatorialGrid || o.ecliptic || o.celestialEquator)) return
        val a = (95 + 45 * day).toInt()
        line.strokeWidth = 1f * density
        if (o.azimuthalGrid) { line.color = Color.argb(a, 110, 200, 140); drawPolyLines(canvas, azGrid, w) }
        if (o.equatorialGrid) { line.color = Color.argb(a, 120, 150, 255); drawPolyLines(canvas, snap.eqGrid, w) }
        if (o.celestialEquator) { line.strokeWidth = 1.6f * density; line.color = Color.argb(a + 40, 235, 110, 110); drawPolyLines(canvas, snap.celEquator, w) }
        if (o.ecliptic) { line.strokeWidth = 1.6f * density; line.color = Color.argb(a + 40, 240, 210, 100); drawPolyLines(canvas, snap.ecliptic, w) }
    }

    private fun drawConstellationArt(canvas: Canvas, snap: SkySnapshot, w: Float, h: Float, day: Float) {
        val v = snap.starVec
        artPaint.alpha = (110 * (1f - 0.6f * day)).toInt()
        var drawn = 0
        for (ci in cat.constellations.indices) {
            val anchors = artAnchors[ci] ?: continue
            if (!proj.project(snap.conVec, ci * 3, p) || p[0] < -w || p[0] > 2 * w || p[1] < -h || p[1] > 2 * h) continue
            val info = assets.artIndex[cat.constellations[ci].abbr] ?: continue
            val bmp = assets.artForSky(info.abbr) ?: continue
            val scale = bmp.width.toFloat() / info.width         // pictures are loaded at reduced size
            var ok = true
            for (k in 0..2) {
                if (!proj.project(v, anchors[k] * 3, p2)) { ok = false; break }
                artDst[k * 2] = p2[0]; artDst[k * 2 + 1] = p2[1]
                artSrc[k * 2] = info.xs[k] * scale
                artSrc[k * 2 + 1] = info.ys[k] * scale
            }
            if (!ok) continue
            artMatrix.setPolyToPoly(artSrc, 0, artDst, 0, 3)
            canvas.drawBitmap(bmp, artMatrix, artPaint)
            if (++drawn >= 14) break
        }
    }

    private fun drawConstellationLines(canvas: Canvas, snap: SkySnapshot, focus: Int, w: Float, h: Float, o: RenderOptions, day: Float) {
        lineN = 0
        hiN = 0
        val v = snap.starVec
        val margin = 60f
        for (ci in cat.constellations.indices) {
            val con = cat.constellations[ci]
            for (s in con.segA.indices) {
                val a = con.segA[s]
                val b = con.segB[s]
                if (!proj.project(v, a * 3, p) || !proj.project(v, b * 3, p2)) continue
                if ((p[0] < -margin && p2[0] < -margin) || (p[0] > w + margin && p2[0] > w + margin) ||
                    (p[1] < -margin && p2[1] < -margin) || (p[1] > h + margin && p2[1] > h + margin)
                ) continue
                if (ci == focus) {
                    hiBuf[hiN] = p[0]; hiBuf[hiN + 1] = p[1]; hiBuf[hiN + 2] = p2[0]; hiBuf[hiN + 3] = p2[1]
                    hiCon[hiN / 4] = ci; hiN += 4
                } else {
                    lineBuf[lineN] = p[0]; lineBuf[lineN + 1] = p[1]; lineBuf[lineN + 2] = p2[0]; lineBuf[lineN + 3] = p2[1]
                    lineCon[lineN / 4] = ci; lineN += 4
                }
            }
        }
        if (!o.constellationLines && focus < 0) return
        if (o.constellationLines) {
            line.strokeWidth = 1f * density
            line.color = Color.argb(mix(70, 95, day), mix(120, 235, day), mix(160, 245, day), mix(230, 255, day))
            canvas.drawLines(lineBuf, 0, lineN, line)
        }
        line.strokeWidth = 1.7f * density
        line.color = Color.argb(mix(175, 215, day), mix(150, 255, day), mix(190, 255, day), 255)
        canvas.drawLines(hiBuf, 0, hiN, line)
    }

    private fun drawStars(canvas: Canvas, snap: SkySnapshot, fovDeg: Float, zoom: Float, w: Float, h: Float, limMag: Float) {
        val magLimit = when {
            fovDeg > 100f -> 5.4f
            fovDeg > 70f -> 6.0f
            else -> 6.8f
        }
        Arrays.fill(bucketN, 0)
        Arrays.fill(ghostN, 0)
        Arrays.fill(starShown, false)
        val v = snap.starVec
        for (i in 0 until stars.n) {
            val m = stars.mag[i]
            if (m > magLimit) break                           // stars are sorted brightest first
            val ghost = m > limMag
            if (ghost && m > GHOST_MAG) break                 // faint stars vanish in daylight
            if (!proj.project(v, i * 3, p)) continue
            val x = p[0]
            val y = p[1]
            if (x < -20f || x > w + 20f || y < -20f || y > h + 20f) continue
            val b = stars.sizeBucket[i] * 6 + stars.colorBucket[i]
            val arr = if (ghost) ghostPts[b] else bucketPts[b]
            val c = if (ghost) ghostN[b] else bucketN[b]
            arr[c] = x; arr[c + 1] = y
            if (ghost) ghostN[b] = c + 2 else bucketN[b] = c + 2
            starXY[i * 2] = x; starXY[i * 2 + 1] = y
            starShown[i] = true
        }
        // soft glow behind the brightest stars (only while they are properly visible)
        for (i in 0 until stars.brightCount) {
            if (!starShown[i] || stars.mag[i] > limMag) continue
            val rgb = COLOR_RGB[stars.colorBucket[i].toInt()]
            fill.color = Color.argb(46, rgb[0], rgb[1], rgb[2])
            canvas.drawCircle(starXY[i * 2], starXY[i * 2 + 1], 11f * density * zoom, fill)
        }
        for (pass in 0..1) {
            val pts = if (pass == 0) bucketPts else ghostPts
            val cnt = if (pass == 0) bucketN else ghostN
            val mul = if (pass == 0) 1f else GHOST_ALPHA
            for (sb in 0 until 6) {
                dot.strokeWidth = 2f * SIZE_DP[sb] * density * zoom
                for (cb in 0 until 6) {
                    val n = cnt[sb * 6 + cb]
                    if (n == 0) continue
                    val rgb = COLOR_RGB[cb]
                    dot.color = Color.argb((SIZE_ALPHA[sb] * mul).toInt(), rgb[0], rgb[1], rgb[2])
                    canvas.drawPoints(pts[sb * 6 + cb], 0, n, dot)
                }
            }
        }
    }

    private fun drawGlow(canvas: Canvas, glow: Bitmap, x: Float, y: Float, radius: Float, alpha: Float) {
        rectF.set(x - radius, y - radius, x + radius, y + radius)
        bmpPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(glow, null, rectF, bmpPaint)
    }

    private fun drawBodies(
        canvas: Canvas, snap: SkySnapshot, zoom: Float, w: Float, h: Float,
        limMag: Float, day: Float, o: RenderOptions, land: Landscape?
    ) {
        bodies = snap.bodies
        Arrays.fill(bodyShown, false)
        Arrays.fill(pendText, null)
        val north = snap.northPole
        for (i in snap.bodies.indices) {
            val b = snap.bodies[i]
            if (!proj.project(b.vec, 0, p)) continue
            val x = p[0]
            val y = p[1]
            val pxPerRad = proj.lastScale
            if (x < -80f || x > w + 80f || y < -80f || y > h + 80f) continue
            val trueR = Math.toRadians(b.angRadiusDeg.toDouble()).toFloat() * pxPerRad
            val minR = if (o.enlargeBodies) (MIN_RADIUS_DP[b.name] ?: 4f) * density else 2.5f * density
            val r = max(trueR, minR)
            val ghost = b.kind == 2 && BodyInfoDb.get(b.name).typicalMag > limMag
            val a = if (ghost) GHOST_ALPHA else 1f
            bodyXY[i * 2] = x; bodyXY[i * 2 + 1] = y; bodyR[i] = r; bodyShown[i] = true

            when (b.kind) {
                0 -> drawGlow(canvas, assets.sunGlow, x, y, r * (3.5f + 5f * day), 0.55f + 0.3f * day)
                1 -> drawGlow(canvas, assets.moonGlow, x, y, r * 2.6f, 0.7f * (1f - 0.7f * day))
                else -> drawGlow(canvas, assets.planetGlow, x, y, r * 3.2f, 0.55f * a)
            }
            val sp = assets.sprite(b.name)
            if (sp != null) {
                canvas.save()
                canvas.translate(x, y)
                if (b.kind != 0) {
                    // turn the picture so its north points the way celestial north points on screen
                    val m = b.vec
                    val d = north[0] * m[0] + north[1] * m[1] + north[2] * m[2]
                    val ne = north[0] - d * m[0]
                    val nn = north[1] - d * m[1]
                    val nu = north[2] - d * m[2]
                    val right = ne * proj.rx + nn * proj.ry + nu * proj.rz
                    val up = ne * proj.ux + nn * proj.uy + nu * proj.uz
                    val angle = Math.toDegrees(atan2(right.toDouble(), up.toDouble())).toFloat()
                    canvas.rotate(angle - (if (b.name == "Saturn") b.polePaDeg else 0f))
                }
                val scale = r / sp.bodyRadiusPx
                canvas.scale(scale, scale)
                bmpPaint.alpha = (a * 255f).toInt()
                canvas.drawBitmap(sp.bitmap, -sp.bitmap.width / 2f, -sp.bitmap.height / 2f, bmpPaint)
                canvas.restore()
            } else {
                fill.color = if (b.kind == 0) Color.rgb(255, 224, 120) else if (b.kind == 1) Color.rgb(235, 235, 225) else (PLANET_COLOR[b.name] ?: Color.WHITE)
                canvas.drawCircle(x, y, r, fill)
            }

            // name: placed now (so it wins its spot), drawn after the landscape
            if (o.planetNames && aboveGround(b.vec, 0, land)) {
                val tw = bodyText.measureText(b.name)
                val x0 = x + r + 5f * density
                val y0 = y - bodyText.textSize * 0.6f
                if (labels.tryPlace(x0, y0, tw, bodyText.textSize + 4f * density)) {
                    pendText[i] = b.name; pendX[i] = x0; pendY[i] = y0 + bodyText.textSize * 0.85f
                    pendAlpha[i] = if (ghost) 120 else 245
                }
            }
        }
    }

    private fun drawLandscape(canvas: Canvas, land: Landscape, w: Float, h: Float, day: Float) {
        val n = Landscape.COLS * Landscape.RINGS
        for (v in 0 until n) {
            val ok = proj.project(land.vec, v * 3, p, -0.2f)
            landOk[v] = ok
            if (ok) { landVerts[v * 2] = p[0]; landVerts[v * 2 + 1] = p[1] }
        }
        land.colors(landColors, day, 224)
        var cnt = 0
        val lim = max(w, h) * 6f
        for (r in 0 until Landscape.RINGS - 1) {
            for (c in 0 until Landscape.COLS - 1) {
                val a = r * Landscape.COLS + c
                val b = a + 1
                val d = a + Landscape.COLS
                val e = d + 1
                if (!(landOk[a] && landOk[b] && landOk[d] && landOk[e])) continue
                if (tooLong(landVerts, a, d, lim) || tooLong(landVerts, b, e, lim)) continue
                val minX = min(min(landVerts[a * 2], landVerts[b * 2]), min(landVerts[d * 2], landVerts[e * 2]))
                val maxX = max(max(landVerts[a * 2], landVerts[b * 2]), max(landVerts[d * 2], landVerts[e * 2]))
                val minY = min(min(landVerts[a * 2 + 1], landVerts[b * 2 + 1]), min(landVerts[d * 2 + 1], landVerts[e * 2 + 1]))
                val maxY = max(max(landVerts[a * 2 + 1], landVerts[b * 2 + 1]), max(landVerts[d * 2 + 1], landVerts[e * 2 + 1]))
                if (maxX < 0f || minX > w || maxY < 0f || minY > h) continue
                landIdx[cnt++] = a.toShort(); landIdx[cnt++] = b.toShort(); landIdx[cnt++] = d.toShort()
                landIdx[cnt++] = b.toShort(); landIdx[cnt++] = e.toShort(); landIdx[cnt++] = d.toShort()
            }
        }
        if (cnt == 0) return
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, landVerts, 0, null, 0, landColors, 0, landIdx, 0, cnt, landPaint)
    }

    /** True if the direction is above the ground (and above the skyline when a landscape is drawn). */
    private fun aboveGround(v: FloatArray, i: Int, land: Landscape?): Boolean {
        val u = v[i + 2]
        if (land == null) return u >= 0f
        if (u > 0.22f) return true
        val az = Math.toDegrees(atan2(v[i].toDouble(), v[i + 1].toDouble())).toFloat()
        return u > Math.toRadians(land.heightAt(az).toDouble()).toFloat()
    }

    private fun drawLabels(
        canvas: Canvas, snap: SkySnapshot, fovDeg: Float, focus: Int, zoom: Float,
        w: Float, h: Float, day: Float, o: RenderOptions, land: Landscape?
    ) {
        val textA = (215 - 60 * day).toInt()
        starText.color = Color.argb(textA, mix(200, 255, day), mix(212, 255, day), 255)
        conText.color = Color.argb((130 - 20 * day).toInt(), mix(150, 235, day), mix(180, 240, day), 255)
        conTextHi.color = Color.argb(240, mix(190, 255, day), mix(212, 255, day), 255)
        cardinal.color = Color.argb(235, 210, 230, 255)

        // pending Sun / Moon / planet names
        for (i in pendText.indices) {
            val t = pendText[i] ?: continue
            bodyText.color = Color.argb(pendAlpha[i], 255, 255, 255)
            canvas.drawText(t, pendX[i], pendY[i], bodyText)
        }
        // 1) the constellation you are pointing at (highest priority)
        if (o.constellationNames && focus >= 0) drawConstellationName(canvas, snap, focus, true, w, h, land)

        // 2) only the brightest stars, more of them as you zoom in
        if (o.starNames) {
            val labelMag = when {
                fovDeg > 90f -> 0.9f
                fovDeg > 55f -> 1.7f
                fovDeg > 35f -> 2.6f
                fovDeg > 20f -> 3.6f
                else -> 4.8f
            }
            val v = snap.starVec
            for (i in 0 until stars.n) {
                if (stars.mag[i] > labelMag) break
                if (!starShown[i]) continue
                val nm = stars.name[i]
                if (nm.isEmpty() || !aboveGround(v, i * 3, land)) continue
                val tw = starText.measureText(nm)
                val r = SIZE_DP[stars.sizeBucket[i].toInt()] * density * zoom
                val x0 = starXY[i * 2] + r + 4f * density
                val y0 = starXY[i * 2 + 1] - starText.textSize * 0.9f
                if (labels.tryPlace(x0, y0, tw, starText.textSize + 4f * density)) {
                    canvas.drawText(nm, x0, y0 + starText.textSize * 0.85f, starText)
                }
            }
        }

        // 3) other constellation names, faint, only when there is room
        if (o.constellationNames && fovDeg >= 25f) {
            for (ci in cat.constellations.indices) {
                if (ci != focus) drawConstellationName(canvas, snap, ci, false, w, h, land)
            }
        }

        // cardinal points sit just above the skyline
        if (o.cardinalPoints) {
            val names = arrayOf("N", "E", "S", "W")
            val v = FloatArray(3)
            for (k in 0 until 4) {
                val az = k * 90f
                val alt = (land?.heightAt(az) ?: 0f) + 3f
                val azR = Math.toRadians(az.toDouble())
                val altR = Math.toRadians(alt.toDouble())
                v[0] = (sin(azR) * cos(altR)).toFloat(); v[1] = (cos(azR) * cos(altR)).toFloat(); v[2] = sin(altR).toFloat()
                if (proj.project(v, 0, p)) {
                    val tw = cardinal.measureText(names[k])
                    canvas.drawText(names[k], p[0] - tw / 2f, p[1], cardinal)
                }
            }
        }
    }

    private fun drawConstellationName(canvas: Canvas, snap: SkySnapshot, ci: Int, highlight: Boolean, w: Float, h: Float, land: Landscape?) {
        if (!aboveGround(snap.conVec, ci * 3, land)) return
        if (!proj.project(snap.conVec, ci * 3, p)) return
        if (p[0] < 0f || p[0] > w || p[1] < 0f || p[1] > h) return
        val paint = if (highlight) conTextHi else conText
        val name = cat.constellations[ci].latin
        val tw = paint.measureText(name)
        val x0 = p[0] - tw / 2f
        val y0 = p[1] - paint.textSize
        val free = labels.tryPlace(x0, y0, tw, paint.textSize + 4f * density)
        if (free || highlight) {
            canvas.drawText(name, x0, y0 + paint.textSize * 0.85f, paint)
            conLabelShown[ci] = true
            conLabelRect[ci * 4] = x0; conLabelRect[ci * 4 + 1] = y0
            conLabelRect[ci * 4 + 2] = x0 + tw; conLabelRect[ci * 4 + 3] = y0 + paint.textSize + 4f * density
        }
    }

    private fun drawSelection(canvas: Canvas, snap: SkySnapshot, sel: Selection?, zoom: Float) {
        var x = 0f
        var y = 0f
        var r = 18f * density * zoom.coerceIn(1f, 1.4f)
        var found = false
        when (sel) {
            is BodySel -> for (i in bodies.indices) {
                if (bodies[i].name == sel.name && bodyShown[i]) {
                    x = bodyXY[i * 2]; y = bodyXY[i * 2 + 1]; r = bodyR[i] + 9f * density; found = true
                }
            }
            is StarSel -> if (proj.project(snap.starVec, sel.index * 3, p)) { x = p[0]; y = p[1]; found = true }
            else -> {}
        }
        if (!found) return
        line.strokeWidth = 1.8f * density
        line.color = Color.argb(235, 255, 255, 255)
        canvas.drawCircle(x, y, r, line)
        line.color = Color.argb(120, 255, 255, 255)
        canvas.drawCircle(x, y, r + 5f * density, line)
    }

    // ============================================================ tapping

    /** Finds what was tapped, using the positions from the last drawn frame. */
    fun hitTest(x: Float, y: Float): Selection? {
        var bestBody = -1
        var bestD = Float.MAX_VALUE
        for (i in bodies.indices) {
            if (!bodyShown[i]) continue
            val dx = bodyXY[i * 2] - x
            val dy = bodyXY[i * 2 + 1] - y
            val d = dx * dx + dy * dy
            val reach = max(30f * density, bodyR[i] + 10f * density)
            if (d < reach * reach && d < bestD) { bestD = d; bestBody = i }
        }
        if (bestBody >= 0) return BodySel(bodies[bestBody].name)

        val pad = 8f * density
        for (ci in cat.constellations.indices) {
            if (!conLabelShown[ci]) continue
            if (x >= conLabelRect[ci * 4] - pad && x <= conLabelRect[ci * 4 + 2] + pad &&
                y >= conLabelRect[ci * 4 + 1] - pad && y <= conLabelRect[ci * 4 + 3] + pad
            ) return ConSel(ci)
        }

        var bestStar = -1
        var bestScore = (26f * density).pow(2)
        for (i in 0 until stars.n) {
            if (!starShown[i]) continue
            val dx = starXY[i * 2] - x
            val dy = starXY[i * 2 + 1] - y
            val score = (dx * dx + dy * dy) * (1f + 0.08f * max(0f, stars.mag[i]))   // prefer brighter stars
            if (score < bestScore) { bestScore = score; bestStar = i }
        }
        if (bestStar >= 0) return StarSel(bestStar)

        // finally: a tap close to a constellation line selects that constellation
        var bestCon = -1
        var bestLine = (18f * density).pow(2)
        for (k in 0 until lineN / 4) {
            val d = segDist2(x, y, lineBuf, k * 4)
            if (d < bestLine) { bestLine = d; bestCon = lineCon[k] }
        }
        for (k in 0 until hiN / 4) {
            val d = segDist2(x, y, hiBuf, k * 4)
            if (d < bestLine) { bestLine = d; bestCon = hiCon[k] }
        }
        return if (bestCon >= 0) ConSel(bestCon) else null
    }

    private fun segDist2(px: Float, py: Float, s: FloatArray, o: Int): Float {
        val ax = s[o]; val ay = s[o + 1]; val bx = s[o + 2]; val by = s[o + 3]
        val vx = bx - ax; val vy = by - ay
        val len2 = vx * vx + vy * vy
        val t = if (len2 < 1e-6f) 0f else (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f)
        val cx = ax + t * vx - px
        val cy = ay + t * vy - py
        return cx * cx + cy * cy
    }
}
