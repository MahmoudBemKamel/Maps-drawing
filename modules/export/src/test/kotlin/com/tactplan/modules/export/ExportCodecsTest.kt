package com.tactplan.modules.export

import com.tactplan.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportCodecsTest {

    private fun sampleBundle(): ProjectBundle {
        val layer = MapLayer("l1", "p1", "Lines", LayerRole.LINES, isVisible = true)
        val el = MapElement(
            id = "e1",
            projectId = "p1",
            layerId = "l1",
            type = ElementType.ARROW,
            tacticalPreset = TacticalPreset.MOVEMENT_AXIS,
            coordinates = listOf(GeoPoint(30.0, 31.0), GeoPoint(30.1, 31.1)),
            name = "Axis Alpha"
        )
        val proj = TacticalProject("p1", "Test Op", "Cairo", 30.0, 31.0, 12.0, 0.0, MapType.STANDARD, null, 1L, 1L)
        return ProjectBundle(project = proj, layers = listOf(layer), elements = listOf(el))
    }

    @Test
    fun geoJsonRoundTripPreservesCoordinatesAndMetadata() {
        val bundle = sampleBundle()
        val geoJson = GeoJsonCodec.exportToGeoJson(bundle)
        assertTrue(geoJson.contains("FeatureCollection"))
        assertTrue(geoJson.contains("Axis Alpha"))

        val imported = GeoJsonCodec.importFromGeoJson(geoJson, "p2", "l2")
        assertEquals(1, imported.size)
        assertEquals("Axis Alpha", imported.first().name)
        assertEquals(ElementType.ARROW, imported.first().type)
        assertEquals(2, imported.first().coordinates.size)
    }

    @Test
    fun kmlAndKmzRoundTripWorkCorrectly() {
        val bundle = sampleBundle()
        val kml = KmlCodec.exportToKml(bundle)
        assertTrue(kml.contains("<LineString>"))
        val importedFromKml = KmlCodec.importFromKml(kml, "p2", "l2")
        assertEquals(1, importedFromKml.size)

        val kmz = KmlCodec.exportToKmzBytes(bundle)
        val importedFromKmz = KmlCodec.importFromKmzBytes(kmz, "p2", "l2")
        assertEquals(1, importedFromKmz.size)
        assertEquals("Axis Alpha", importedFromKmz.first().name)
    }

    @Test
    fun csvCoordinateImportParsesNamedPoints() {
        val csv = """
            # Sample points
            30.0444, 31.2357, Cairo Center
            Alexandria, 31.2001, 29.9187
        """.trimIndent()
        val pts = KmlCodec.importPointsFromCsv(csv, "p1", "l1")
        assertEquals(2, pts.size)
        assertEquals("Cairo Center", pts[0].name)
        assertEquals("Alexandria", pts[1].name)
    }
}
