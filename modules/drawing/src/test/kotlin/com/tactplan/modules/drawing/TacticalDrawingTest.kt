package com.tactplan.modules.drawing

import com.tactplan.core.model.*
import org.junit.Assert.*
import org.junit.Test

class TacticalDrawingTest {

    @Test
    fun douglasPeuckerReducesCollinearPoints() {
        val points = listOf(
            GeoPoint(30.0, 31.0),
            GeoPoint(30.001, 31.001),
            GeoPoint(30.002, 31.002),
            GeoPoint(30.003, 31.003),
            GeoPoint(30.004, 31.004)
        )
        val simplified = TacticalGeometryEngine.simplifyPath(points, 0.0001)
        assertEquals(2, simplified.size)
        assertEquals(points.first(), simplified.first())
        assertEquals(points.last(), simplified.last())
    }

    @Test
    fun undoRedoRestoresExactElementStates() {
        val mgr = UndoRedoManager()
        val e1 = TacticalGeometryEngine.createFromPreset(
            id = "e1",
            projectId = "p1",
            layerId = "l1",
            tool = DrawingTool.ARROW,
            preset = TacticalPreset.MOVEMENT_AXIS,
            points = listOf(GeoPoint(30.0, 31.0), GeoPoint(30.1, 31.1)),
            nowMs = 100L
        )
        mgr.recordSnapshot(emptyList())
        val afterUndo = mgr.undo(listOf(e1))
        assertNotNull(afterUndo)
        assertTrue(afterUndo!!.isEmpty())
        assertTrue(mgr.canRedo)

        val afterRedo = mgr.redo(afterUndo)
        assertNotNull(afterRedo)
        assertEquals(1, afterRedo!!.size)
        assertEquals("e1", afterRedo.first().id)
    }

    @Test
    fun translateElementMovesGeographicCoordinatesWithoutScreenDrift() {
        val e1 = TacticalGeometryEngine.createFromPreset(
            id = "e1",
            projectId = "p1",
            layerId = "l1",
            tool = DrawingTool.POINT,
            preset = TacticalPreset.NONE,
            points = listOf(GeoPoint(30.0, 31.0)),
            nowMs = 100L
        )
        val moved = TacticalGeometryEngine.translateElement(e1, 0.5, -0.25, 200L)
        assertEquals(30.5, moved.coordinates.first().latitude, 1e-6)
        assertEquals(30.75, moved.coordinates.first().longitude, 1e-6)
    }
}
