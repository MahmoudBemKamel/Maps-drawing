package com.tactplan.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DrawingTool {
    PAN_SELECT,
    FREEHAND,
    STRAIGHT_LINE,
    CURVED_LINE,
    ARROW,
    CIRCLE,
    RECTANGLE,
    POLYGON,
    SHADED_AREA,
    POINT,
    TEXT,
    SYMBOL,
    MEASURE_DISTANCE,
    MEASURE_AREA,
    MEASURE_BEARING,
    COORDINATE_INSPECT
}

@Serializable
enum class TacticalPreset {
    NONE,
    BOUNDARY_LINE,
    PHASE_LINE,
    MOVEMENT_AXIS,
    DIRECTION_ARROW,
    DEPLOYMENT_AREA,
    AREA_OF_INTEREST,
    ROUTE,
    DESIGNATED_ZONE
}

@Serializable
enum class LineStyle {
    SOLID,
    DASHED,
    DOTTED
}

@Serializable
enum class ArrowHeadMode {
    NONE,
    START,
    END,
    BOTH
}

@Serializable
enum class ElementType {
    POINT,
    POLYLINE,
    CURVE,
    ARROW,
    CIRCLE,
    RECTANGLE,
    POLYGON,
    SHADED_AREA,
    TEXT,
    SYMBOL
}

@Serializable
data class MapElement(
    val id: String,
    val projectId: String,
    val layerId: String,
    val type: ElementType,
    val tacticalPreset: TacticalPreset = TacticalPreset.NONE,
    val coordinates: List<GeoPoint>,
    val radiusMeters: Double = 0.0,
    val strokeColorArgb: Long = 0xFF1D4ED8,
    val strokeOpacity: Float = 1.0f,
    val strokeWidthDp: Float = 3.5f,
    val lineStyle: LineStyle = LineStyle.SOLID,
    val arrowHeadMode: ArrowHeadMode = ArrowHeadMode.NONE,
    val arrowSizeDp: Float = 16f,
    val fillColorArgb: Long = 0xFF3B82F6,
    val fillOpacity: Float = 0.22f,
    val rotationDegrees: Float = 0f,
    val scale: Float = 1.0f,
    val name: String = "",
    val designationNumber: String = "",
    val notes: String = "",
    val textContent: String = "",
    val textSizeSp: Float = 14f,
    val symbolId: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
) {
    fun boundingBox(): GeoBoundingBox? {
        if (coordinates.isEmpty()) return null
        val base = GeoBoundingBox.fromPoints(coordinates) ?: return null
        if (type == ElementType.CIRCLE && radiusMeters > 0.0) {
            val center = coordinates.first()
            val latDelta = radiusMeters / 111_320.0
            val cosLat = kotlin.math.cos(Math.toRadians(center.latitude)).coerceAtLeast(0.01)
            val lngDelta = radiusMeters / (111_320.0 * cosLat)
            return GeoBoundingBox(
                north = center.latitude + latDelta,
                south = center.latitude - latDelta,
                east = center.longitude + lngDelta,
                west = center.longitude - lngDelta
            )
        }
        return base
    }
}
