package com.astrex.astro

import com.astrex.data.CatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyLogicTest {
    @Test fun moonDistanceIsPlausible() {
        val jd = AstroMath.julianDate(1_800_000_000_000L)
        val d = AstroMath.moon(jd).distKm
        assertTrue("moon distance $d km", d in 356_000.0..407_000.0)
    }

    @Test fun venusDistanceIsPlausible() {
        val jd = AstroMath.julianDate(1_800_000_000_000L)
        val d = AstroMath.planets(jd).getValue("Venus").distAu
        assertTrue("venus distance $d AU", d in 0.26..1.74)
    }

    @Test fun objectBelowHorizonIsNotVisible() {
        val v = VisibilityLite.compute("Star", -5.0, 1.0, false, false, -30.0, -20.0, 0.0, 90.0)
        assertEquals(0f, v.score, 1e-6f)
    }

    @Test fun brightStarOnDarkNightIsVisible() {
        val v = VisibilityLite.compute("Star", 60.0, 1.0, false, false, -30.0, -20.0, 0.0, 90.0)
        assertTrue("score ${v.score}", v.score > 0.9f)
    }

    @Test fun faintStarNearFullMoonIsHidden() {
        val v = VisibilityLite.compute("Star", 60.0, 5.5, false, false, -30.0, 50.0, 1.0, 10.0)
        assertEquals(0f, v.score, 1e-6f)
    }

    @Test fun catalogueIsSortedAndConstellationIsBuilt() {
        val stars = listOf(
            "hip,ra_deg,dec_deg,mag,ci,name,con,spect,dist_ly,bayer,flam",
            "2,10.0,20.0,3.0,0.5,,And,A0V,100,Bet,",
            "1,5.0,10.0,-1.0,0.0,Testa,And,A0V,8.6,Alp,",
            "3,15.0,30.0,6.0,1.2,,And,K0III,200,,"
        )
        val segments = listOf("abbr,hipA,hipB", "And,1,2", "And,2,3")
        val names = listOf("abbr,latin,english", "And,Andromeda,Andromeda")
        val cat = CatalogParser.build(stars, segments, names)
        assertEquals("Testa", cat.stars.name[0])
        assertEquals(1, cat.constellations.size)
        assertEquals(2, cat.constellations[0].segA.size)
    }

    @Test fun detailsCanBeBuiltForEveryBody() {
        val stars = listOf(
            "hip,ra_deg,dec_deg,mag,ci,name,con,spect,dist_ly,bayer,flam",
            "1,5.0,10.0,-1.0,0.0,Testa,And,A0V,8.6,Alp,"
        )
        val cat = CatalogParser.build(stars, listOf("abbr,hipA,hipB"), listOf("abbr,latin,english"))
        for (name in Ephemeris.BODY_NAMES) {
            val d = DetailsBuilder.build(BodySel(name), cat, 12.97, 77.59, 1_800_000_000_000L)
            assertTrue("rows for $name", d.rows.isNotEmpty())
        }
        val star = DetailsBuilder.build(StarSel(0), cat, 12.97, 77.59, 1_800_000_000_000L)
        assertEquals("Testa", star.title)
    }
}
