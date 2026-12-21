package com.astrex.astro

import org.junit.Assert.assertEquals
import org.junit.Test

class AstroMathTest {
    @Test fun unixEpochIsJd2440587_5() {
        assertEquals(2440587.5, AstroMath.julianDate(0L), 1e-9)
    }

    @Test fun gmstAtJ2000() {
        assertEquals(280.46061837, AstroMath.gmstDeg(2451545.0), 1e-6)
    }

    @Test fun objectAtLatitudeOnMeridianIsAtZenith() {
        val out = FloatArray(3)
        AstroMath.toHorizonVector(100.0, 13.0, 100.0, 13.0, out, 0)   // dec == lat, HA == 0
        assertEquals(1f, out[2], 1e-4f)
    }

    @Test fun galacticCentreCoordinates() {
        val gc = AstroMath.galacticToEquatorial(0.0, 0.0)
        assertEquals(266.4, gc.raDeg, 0.1)
        assertEquals(-28.94, gc.decDeg, 0.1)
    }
}
