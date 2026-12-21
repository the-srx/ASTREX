package com.astrex.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.astrex.astro.Body
import com.astrex.astro.GlowMaker
import com.astrex.astro.SphereRenderer
import com.astrex.astro.Texture
import com.astrex.data.ArtIndex
import com.astrex.data.ArtInfo
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A ready-made picture of a Sun, Moon or planet. [bodyRadiusPx] is the radius of the globe itself inside the bitmap. */
class Sprite(val bitmap: Bitmap, val bodyRadiusPx: Float)

/**
 * Loads the images in app/src/main/assets and turns them into pictures of the Sun, Moon and planets
 * (with the correct phase). Sprites are rebuilt on a background thread, never while drawing.
 */
class SkyAssets(private val ctx: Context) {
    private val textures = HashMap<String, Texture>()
    private val sprites = ConcurrentHashMap<String, Sprite>()
    private val spriteKeys = HashMap<String, FloatArray>()
    private val artCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 10
    }
    private val artLoading = HashSet<String>()

    /** Called (on a background thread) whenever a new sprite or picture became available. */
    @Volatile var onImageReady: (() -> Unit)? = null

    val artIndex: Map<String, ArtInfo> by lazy {
        ArtIndex.parse(ctx.assets.open("constellation_art.csv").bufferedReader().use { it.readLines() })
    }

    val milkyWay: Bitmap by lazy { decode("tex/milkyway.jpg") }

    private val ringProfile: IntArray by lazy {
        val bmp = decode("tex/saturn_rings.png")
        IntArray(bmp.width) { bmp.getPixel(it, 0) }
    }

    val sunGlow: Bitmap by lazy { glow(128, 255, 220, 150, 0.9f, 2.2f) }
    val moonGlow: Bitmap by lazy { glow(96, 215, 225, 255, 0.55f, 2.6f) }
    val planetGlow: Bitmap by lazy { glow(64, 255, 255, 255, 0.5f, 2.4f) }

    private fun decode(path: String): Bitmap =
        ctx.assets.open(path).use { BitmapFactory.decodeStream(it) }

    private fun glow(size: Int, r: Int, g: Int, b: Int, peak: Float, power: Float): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(GlowMaker.radial(size, r, g, b, peak, power), 0, size, 0, 0, size, size)
        return bmp
    }

    @Synchronized
    private fun texture(name: String): Texture = textures.getOrPut(name) {
        val bmp = decode("tex/$name")
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val t = Texture(bmp.width, bmp.height, px)
        bmp.recycle()
        t
    }

    fun sprite(name: String): Sprite? = sprites[name]

    /**
     * Rebuilds the sprites whose appearance changed noticeably (phase, direction of the lit side, ring tilt).
     * Call from a background thread.
     */
    fun updateSprites(bodies: List<Body>) {
        var changed = false
        for (b in bodies) {
            val key = floatArrayOf(b.phaseAngleDeg, b.sunPaDeg, b.ringTiltDeg)
            val old = spriteKeys[b.name]
            if (old != null && sprites.containsKey(b.name) &&
                abs(old[0] - key[0]) < 0.6f && angleDiff(old[1], key[1]) < 1.5f && abs(old[2] - key[2]) < 0.4f
            ) continue
            sprites[b.name] = build(b)
            spriteKeys[b.name] = key
            changed = true
        }
        if (changed) onImageReady?.invoke()
    }

    private fun angleDiff(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun lightVector(phaseAngleDeg: Float, paDeg: Float): FloatArray {
        val p = Math.toRadians(phaseAngleDeg.toDouble())
        val pa = Math.toRadians(paDeg.toDouble())
        // image frame: x right (celestial west), y up (celestial north), z towards the viewer
        return floatArrayOf((-sin(pa) * sin(p)).toFloat(), (cos(pa) * sin(p)).toFloat(), cos(p).toFloat())
    }

    private fun build(b: Body): Sprite {
        val tilt = 0f
        return when (b.name) {
            "Sun" -> {
                val size = 192
                val px = SphereRenderer.render(
                    texture("sun.jpg"), size, size / 2f - 3f, floatArrayOf(0f, 0f, 1f), 0f, 0f,
                    SphereRenderer.SUN, 0f, 0, 0xFFD070
                )
                Sprite(bitmapOf(px, size), size / 2f - 3f)
            }
            "Moon" -> {
                val size = 256
                val px = SphereRenderer.render(
                    texture("moon.jpg"), size, size / 2f - 3f, lightVector(b.phaseAngleDeg, b.sunPaDeg), 0f, 0f,
                    SphereRenderer.LOMMEL, 0.035f, 0xB4D2FF, 0xFFFFFF
                )
                Sprite(bitmapOf(px, size), size / 2f - 3f)
            }
            "Saturn" -> {
                val size = 224
                // the sprite's "up" is Saturn's pole, so the Sun's direction is measured from the pole
                val light = lightVector(b.phaseAngleDeg, b.sunPaDeg - b.polePaDeg)
                val px = SphereRenderer.renderSaturn(texture("saturn.jpg"), ringProfile, size, light, b.ringTiltDeg)
                Sprite(bitmapOf(px, size), (size / 2f - 2f) / 2.327f)
            }
            else -> {
                val size = 144
                val model = if (b.name == "Mercury" || b.name == "Mars") SphereRenderer.LOMMEL else SphereRenderer.LAMBERT
                val lon0 = if (b.name == "Jupiter") -48f else 0f      // central longitude is illustrative
                val px = SphereRenderer.render(
                    texture(b.name.lowercase() + ".jpg"), size, size / 2f - 2f,
                    lightVector(b.phaseAngleDeg, b.sunPaDeg), tilt, lon0, model, 0.015f, 0xFFFFFF, 0xFFFFFF
                )
                Sprite(bitmapOf(px, size), size / 2f - 2f)
            }
        }
    }

    private fun bitmapOf(px: IntArray, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }

    // ------------------------------------------------------------------ constellation art

    /** Returns the cached (half-size) picture, or null and starts loading it in the background. */
    fun artForSky(abbr: String): Bitmap? {
        synchronized(artCache) {
            artCache[abbr]?.let { return it }
            if (!artLoading.add(abbr)) return null
        }
        Thread {
            try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val bmp = ctx.assets.open("art/$abbr.png").use { BitmapFactory.decodeStream(it, null, opts) }
                if (bmp != null) synchronized(artCache) { artCache[abbr] = bmp }
            } catch (e: java.io.IOException) {
                // no picture for this constellation
            } finally {
                synchronized(artCache) { artLoading.remove(abbr) }
                onImageReady?.invoke()
            }
        }.start()
        return null
    }

    /** Full-size picture for the details card. Call from a background thread. */
    fun artFull(abbr: String): Bitmap? = try {
        ctx.assets.open("art/$abbr.png").use { BitmapFactory.decodeStream(it) }
    } catch (e: java.io.IOException) {
        null
    }
}
