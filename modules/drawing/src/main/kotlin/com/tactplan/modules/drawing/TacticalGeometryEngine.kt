package com.tactplan.modules.drawing

import com.tactplan.core.model.*
import com.tactplan.modules.measurement.GeodesicCalculator
import kotlin.math.*

/**
 * Pure Kotlin geometric and tactical styling utilities for the drawing engine.
 * Keeps coordinate math, path simplification, viewport culling, and transforms decoupled from Android Canvas.
 */
object TacticalGeometryEngine {

    /**
     * Douglas-Peucker simplification in geographic space to optimize rendering of freehand paths
     * across thousands of points.
     */
    fun simplifyPath(points: List<GeoPoint>, epsilonDegrees: Double = 0.00003): List<GeoPoint> {
        if (points.size < 3) return points
        var maxDist = 0.0
        var index = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }

        return if (maxDist > epsilonDegrees) {
            val left = simplifyPath(points.subList(0, index + 1), epsilonDegrees)
            val right = simplifyPath(points.subList(index, points.size), epsilonDegrees)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        val dx = b.longitude - a.longitude
        val dy = b.latitude - a.latitude
        if (dx == 0.0 && dy == 0.0) {
            return hypot(p.longitude - a.longitude, p.latitude - a.latitude)
        }
        val num = abs(dy * p.longitude - dx * p.latitude + b.longitude * a.latitude - b.latitude * a.longitude)
        val den = hypot(dy, dx)
        return num / den
    }

    /**
     * Spatial culling: retains only elements whose geographic bounding box intersects the visible viewport.
     */
    fun cullToViewport(elements: List<MapElement>, viewport: GeoBoundingBox?): List<MapElement> {
        if (viewport == null) return elements
        return elements.filter { element ->
            val box = element.boundingBox() ?: return@filter false
            box.intersects(viewport)
        }
    }

    fun translateElement(element: MapElement, deltaLat: Double, deltaLng: Double, nowMs: Long): MapElement {
        val movedCoords = element.coordinates.map { pt ->
            GeoPoint(
                latitude = (pt.latitude + deltaLat).coerceIn(-85.05, 85.05),
                longitude = ((pt.longitude + deltaLng + 540.0) % 360.0) - 180.0,
                altitude = pt.altitude
            )
        }
        return element.copy(coordinates = movedCoords, updatedAtEpochMs = nowMs)
    }

    fun scaleElement(element: MapElement, factor: Float, nowMs: Long): MapElement {
        val clampedScale = (element.scale * factor).coerceIn(0.35f, 4.0f)
        if (element.type == ElementType.CIRCLE) {
            val newRadius = (element.radiusMeters * factor).coerceIn(10.0, 500_000.0)
            return element.copy(radiusMeters = newRadius, scale = clampedScale, updatedAtEpochMs = nowMs)
        }
        if (element.coordinates.size <= 1) {
            return element.copy(scale = clampedScale, updatedAtEpochMs = nowMs)
        }
        val centroid = centroidOf(element.coordinates) ?: return element
        val scaledCoords = element.coordinates.map { pt ->
            GeoPoint(
                latitude = centroid.latitude + (pt.latitude - centroid.latitude) * factor,
                longitude = centroid.longitude + (pt.longitude - centroid.longitude) * factor,
                altitude = pt.altitude
            )
        }
        return element.copy(coordinates = scaledCoords, scale = clampedScale, updatedAtEpochMs = nowMs)
    }

    fun rotateElement(element: MapElement, deltaDegrees: Float, nowMs: Long): MapElement {
        val newRot = (element.rotationDegrees + deltaDegrees + 360f) % 360f
        if (element.coordinates.size <= 1) {
            return element.copy(rotationDegrees = newRot, updatedAtEpochMs = nowMs)
        }
        val centroid = centroidOf(element.coordinates) ?: return element
        val cosLat = cos(Math.toRadians(centroid.latitude)).coerceAtLeast(0.01)
        val rad = Math.toRadians(deltaDegrees.toDouble())
        val cosA = cos(rad)
        val sinA = sin(rad)
        val rotated = element.coordinates.map { pt ->
            val x = (pt.longitude - centroid.longitude) * cosLat
            val y = pt.latitude - centroid.latitude
            val rx = x * cosA - y * sinA
            val ry = x * sinA + y * cosA
            GeoPoint(
                latitude = centroid.latitude + ry,
                longitude = centroid.longitude + rx / cosLat,
                altitude = pt.altitude
            )
        }
        return element.copy(coordinates = rotated, rotationDegrees = newRot, updatedAtEpochMs = nowMs)
    }

    fun centroidOf(points: List<GeoPoint>): GeoPoint? {
        if (points.isEmpty()) return null
        val lat = points.map { it.latitude }.average()
        val lng = points.map { it.longitude }.average()
        return GeoPoint(lat, lng)
    }

    fun rectangleCorners(a: GeoPoint, b: GeoPoint): List<GeoPoint> {
        val north = max(a.latitude, b.latitude)
        val south = min(a.latitude, b.latitude)
        val west = min(a.longitude, b.longitude)
        val east = max(a.longitude, b.longitude)
        return listOf(
            GeoPoint(north, west),
            GeoPoint(north, east),
            GeoPoint(south, east),
            GeoPoint(south, west)
        )
    }

    fun createFromPreset(
        id: String,
        projectId: String,
        layerId: String,
        tool: DrawingTool,
        preset: TacticalPreset,
        points: List<GeoPoint>,
        nowMs: Long
    ): MapElement {
        val baseType = when (tool) {
            DrawingTool.POINT -> ElementType.POINT
            DrawingTool.TEXT -> ElementType.TEXT
            DrawingTool.SYMBOL -> ElementType.SYMBOL
            DrawingTool.ARROW -> ElementType.ARROW
            DrawingTool.CURVED_LINE -> ElementType.CURVE
            DrawingTool.CIRCLE -> ElementType.CIRCLE
            DrawingTool.RECTANGLE -> ElementType.RECTANGLE
            DrawingTool.POLYGON -> ElementType.POLYGON
            DrawingTool.SHADED_AREA -> ElementType.SHADED_AREA
            else -> ElementType.POLYLINE
        }

        val finalCoords = when (baseType) {
            ElementType.RECTANGLE -> if (points.size >= 2) rectangleCorners(points.first(), points.last()) else points
            ElementType.POLYLINE -> if (tool == DrawingTool.FREEHAND) simplifyPath(points) else points
            else -> points
        }

        val radius = if (baseType == ElementType.CIRCLE && points.size >= 2) {
            GeodesicCalculator.distanceMeters(points.first(), points.last()).coerceAtLeast(25.0)
        } else 0.0

        val (strokeColor, fillColor, lineStyle, arrowMode, strokeWidth, fillAlpha) = when (preset) {
            TacticalPreset.BOUNDARY_LINE -> StyleTuple(0xFFB91C1C, 0x00000000, LineStyle.DASHED, ArrowHeadMode.NONE, 4.5f, 0f)
            TacticalPreset.PHASE_LINE -> StyleTuple(0xFF7C3AED, 0x00000000, LineStyle.DASHED, ArrowHeadMode.NONE, 3.5f, 0f)
            TacticalPreset.MOVEMENT_AXIS -> StyleTuple(0xFF0284C7, 0xFF38BDF8, LineStyle.SOLID, ArrowHeadMode.END, 5.5f, 0.15f)
            TacticalPreset.DIRECTION_ARROW -> StyleTuple(0xFFEA580C, 0x00000000, LineStyle.SOLID, ArrowHeadMode.END, 4.0f, 0f)
            TacticalPreset.DEPLOYMENT_AREA -> StyleTuple(0xFF15803D, 0xFF22C55E, LineStyle.SOLID, ArrowHeadMode.NONE, 3.0f, 0.24f)
            TacticalPreset.AREA_OF_INTEREST -> StyleTuple(0xFFD97706, 0xFFF59E0B, LineStyle.DASHED, ArrowHeadMode.NONE, 3.5f, 0.22f)
            TacticalPreset.ROUTE -> StyleTuple(0xFF0D9488, 0x00000000, LineStyle.DOTTED, ArrowHeadMode.END, 4.0f, 0f)
            TacticalPreset.DESIGNATED_ZONE -> StyleTuple(0xFFDC2626, 0xFFEF4444, LineStyle.DASHED, ArrowHeadMode.NONE, 3.5f, 0.28f)
            TacticalPreset.NONE -> StyleTuple(
                strokeColor = 0xFF1D4ED8,
                fillColor = 0xFF3B82F6,
                lineStyle = LineStyle.SOLID,
                arrowMode = if (baseType == ElementType.ARROW) ArrowHeadMode.END else ArrowHeadMode.NONE,
                strokeWidth = 3.5f,
                fillAlpha = if (baseType in listOf(ElementType.CIRCLE, ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA)) 0.22f else 0f
            )
        }

        return MapElement(
            id = id,
            projectId = projectId,
            layerId = layerId,
            type = baseType,
            tacticalPreset = preset,
            coordinates = if (baseType == ElementType.CIRCLE && finalCoords.isNotEmpty()) listOf(finalCoords.first()) else finalCoords,
            radiusMeters = radius,
            strokeColorArgb = strokeColor,
            strokeOpacity = 1.0f,
            strokeWidthDp = strokeWidth,
            lineStyle = lineStyle,
            arrowHeadMode = arrowMode,
            fillColorArgb = fillColor,
            fillOpacity = fillAlpha,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs
        )
    }

    private data class StyleTuple(
        val strokeColor: Long,
        val fillColor: Long,
        val lineStyle: LineStyle,
        val arrowMode: ArrowHeadMode,
        val strokeWidth: Float,
        val fillAlpha: Float
    )
}
