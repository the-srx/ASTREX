package com.astrex.astro

import com.astrex.data.CatalogParser
import com.astrex.sensor.Basis
import com.astrex.ui.Projector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class VisualLogicTest {
    private fun brightness(argb: Int): Int = ((argb shr 16 and 255) + (argb shr 8 and 255) + (argb and 255)) / 3

    private val flat = Texture(4, 2, IntArray(8) { 0xFFC0C0C0.toInt() })

    private fun moon(light: FloatArray): IntArray = SphereRenderer.render(
        flat, 65, 30f, light, 0f, 0f, SphereRenderer.LOMMEL, 0.03f, 0xB4D2FF, 0xFFFFFF
    )

    @Test fun fullMoonIsLitAndNewMoonIsDark() {
        val centre = 32 * 65 + 32
        assertTrue(brightness(moon(floatArrayOf(0f, 0f, 1f))[centre]) > 150)
        assertTrue(brightness(moon(floatArrayOf(0f, 0f, -1f))[centre]) < 30)
    }

    @Test fun firstQuarterIsLitOnTheRightOnly() {
        val img = moon(floatArrayOf(1f, 0f, 0f))        // Sun towards the right of the picture
        val row = 32 * 65
        assertTrue(brightness(img[row + 48]) > 100)      // right of centre
        assertTrue(brightness(img[row + 16]) < 30)       // left of centre
    }

    @Test fun skyIsBlueAtNoonAndDarkAtNight() {
        val proj = Projector()
        proj.set(Basis.fromAzAlt(180f, 60f), 1080f, 2400f, 70f)
        val px = IntArray(36 * 64)
        val noonSun = floatArrayOf(0f, -0.5f, 0.866f)
        SkyColors.render(px, 36, 64, 1080f, 2400f, proj, noonSun, 60f)
        val noon = px[10 * 36 + 18]
        assertTrue("blue should exceed red at noon", (noon and 255) > (noon shr 16 and 255))
        assertTrue("noon sky is bright", brightness(noon) > 80)
        SkyColors.render(px, 36, 64, 1080f, 2400f, proj, floatArrayOf(0f, 0.5f, -0.866f), -60f)
        assertTrue("night sky is dark", brightness(px[10 * 36 + 18]) < 30)
    }

    @Test fun planetPhaseAnglesAreValid() {
        val jd = AstroMath.julianDate(1_800_000_000_000L)
        for ((name, pos) in AstroMath.planets(jd)) {
            assertTrue("$name phase angle ${pos.phaseAngleDeg}", pos.phaseAngleDeg in 0.0..180.0)
            if (name != "Mercury" && name != "Venus") assertTrue("$name stays near full", pos.phaseAngleDeg < 50.0)
        }
    }

    @Test fun saturnRingTiltIsWithinLimits() {
        val jd = AstroMath.julianDate(1_800_000_000_000L)
        val sat = AstroMath.planets(jd).getValue("Saturn")
        val ring = AstroMath.saturnRing(sat.eq)
        assertTrue("tilt ${ring.tiltBDeg}", abs(ring.tiltBDeg) <= 28.0)
    }

    @Test fun landscapeMeshIsValid() {
        for (style in 0 until Landscape.STYLE_NAMES.size) {
            val l = Landscape(style)
            assertEquals(Landscape.COLS * Landscape.RINGS, l.vertexCount)
            assertTrue(l.indices.all { it >= 0 && it < l.vertexCount })
            assertTrue("ridge height ${l.maxHeight()}", l.maxHeight() in 0f..14f)
            val colors = IntArray(l.vertexCount)
            l.colors(colors, 0.5f, 224)
            assertEquals(224, colors[0] ushr 24)
        }
    }

    @Test fun gridsHaveTheExpectedNumberOfLines() {
        assertEquals(10 + 24, Grids.equatorial(100.0, 13.0).count)
        assertEquals(1, Grids.celestialEquator(100.0, 13.0).count)
        assertEquals(1, Grids.ecliptic(100.0, 13.0, 2461000.0).count)
        assertTrue(Grids.azimuthal().count > 10)
    }

    @Test fun constellationDetailsAndChartWork() {
        val stars = listOf(
            "hip,ra_deg,dec_deg,mag,ci,name,con,spect,dist_ly,bayer,flam",
            "1,5.0,10.0,-1.0,0.0,Testa,And,A0V,8.6,Alp,",
            "2,10.0,20.0,3.0,0.5,,And,A0V,100,Bet,",
            "3,15.0,30.0,4.0,1.2,,And,K0III,200,,"
        )
        val cat = CatalogParser.build(
            stars, listOf("abbr,hipA,hipB", "And,1,2", "And,2,3"),
            listOf("abbr,latin,english,meaning", "And,Andromeda,Andromeda,Chained Princess")
        )
        val d = ConstellationDetails.build(0, cat, 12.97, 77.59, 1_800_000_000_000L)
        assertEquals("Andromeda", d.title)
        assertEquals(0, d.conIndex)
        assertTrue(d.rows.any { it.label == "Brightest star" && it.value.startsWith("Testa") })
        val chart = ConstellationDetails.chart(cat, cat.constellations[0])
        assertEquals(3, chart.x.size)
        assertEquals(2, chart.segA.size)
        assertTrue(chart.x.all { abs(it) <= 1.0001f } && chart.y.all { abs(it) <= 1.0001f })
        assertTrue(sin(0.0) + cos(0.0) > 0)
    }
}
