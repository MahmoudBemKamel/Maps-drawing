package com.tactplan.modules.measurement

import com.tactplan.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeodesicCalculatorTest {

    @Test
    fun distanceBetweenCairoAndAlexandriaIsApprox179Km() {
        val cairo = GeoPoint(30.0444, 31.2357)
        val alexandria = GeoPoint(31.2001, 29.9187)
        val distKm = GeodesicCalculator.distanceMeters(cairo, alexandria) / 1000.0
        assertTrue("Expected ~179km, got $distKm", distKm in 175.0..185.0)
    }

    @Test
    fun bearingDueEastIs90Degrees() {
        val a = GeoPoint(0.0, 0.0)
        val b = GeoPoint(0.0, 1.0)
        val bearing = GeodesicCalculator.bearingDegrees(a, b)
        assertEquals(90.0, bearing, 0.1)
        assertEquals(270.0, GeodesicCalculator.reverseBearingDegrees(bearing), 0.1)
    }

    @Test
    fun polygonAreaSquareNearEquatorMatchesExpected() {
        val poly = listOf(
            GeoPoint(0.0, 0.0),
            GeoPoint(0.0, 0.01),
            GeoPoint(0.01, 0.01),
            GeoPoint(0.01, 0.0)
        )
        val areaSqKm = GeodesicCalculator.polygonAreaSquareMeters(poly) / 1_000_000.0
        assertTrue("Expected ~1.23 km^2, got $areaSqKm", areaSqKm in 1.20..1.26)
    }

    @Test
    fun parseCoordinateInputSupportsDecimalAndDms() {
        val dec = GeodesicCalculator.parseCoordinateInput("30.0444, 31.2357")
        assertNotNull(dec)
        assertEquals(30.0444, dec!!.latitude, 1e-4)
        assertEquals(31.2357, dec.longitude, 1e-4)

        val dms = GeodesicCalculator.parseCoordinateInput("""30°02'40"N 31°14'08"E""")
        assertNotNull(dms)
        assertEquals(30.0444, dms!!.latitude, 1e-3)
        assertEquals(31.2355, dms.longitude, 1e-3)
    }
}
