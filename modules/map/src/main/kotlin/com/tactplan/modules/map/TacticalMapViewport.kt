package com.tactplan.modules.map

import android.graphics.Bitmap
import android.graphics.PointF
import android.os.Bundle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tactplan.core.model.*
import com.tactplan.modules.drawing.TacticalGeometryEngine
import com.tactplan.modules.layer.LayerManager
import com.tactplan.modules.measurement.GeodesicCalculator
import com.tactplan.modules.symbol.BuiltInSymbolCatalog
import com.tactplan.modules.symbol.drawTacticalSymbol
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.*

class MapController {
    internal var mapLibreMap: MapLibreMap? = null

    fun animateTo(point: GeoPoint, zoom: Double? = null) {
        val map = mapLibreMap ?: return
        val current = map.cameraPosition
        val next = CameraPosition.Builder()
            .target(LatLng(point.latitude, point.longitude))
            .zoom(zoom ?: current.zoom)
            .bearing(current.bearing)
            .build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 450)
    }

    fun resetNorth() {
        val map = mapLibreMap ?: return
        val current = map.cameraPosition
        val next = CameraPosition.Builder(current).bearing(0.0).tilt(0.0).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 300)
    }

    fun zoomBy(delta: Double) {
        val map = mapLibreMap ?: return
        val current = map.cameraPosition
        val next = CameraPosition.Builder(current).zoom((current.zoom + delta).coerceIn(1.0, 21.0)).build()
        map.animateCamera(CameraUpdateFactory.newCameraPosition(next), 250)
    }

    fun toScreenLocation(point: GeoPoint): PointF? {
        val map = mapLibreMap ?: return null
        return map.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
    }

    fun fromScreenLocation(x: Float, y: Float): GeoPoint? {
        val map = mapLibreMap ?: return null
        val latLng = map.projection.fromScreenLocation(PointF(x, y))
        return GeoPoint(latLng.latitude, latLng.longitude)
    }

    fun metersPerPixel(): Double {
        val map = mapLibreMap ?: return 10.0
        val target = map.cameraPosition.target ?: return 10.0
        return map.projection.getMetersPerPixelAtLatitude(target.latitude).coerceAtLeast(0.05)
    }

    fun captureSnapshot(onReady: (Bitmap) -> Unit) {
        mapLibreMap?.snapshot { bitmap -> onReady(bitmap) }
    }
}

@Composable
fun TacticalMapViewport(
    controller: MapController,
    centerLat: Double,
    centerLng: Double,
    zoomLevel: Double,
    bearing: Double,
    mapType: MapType,
    isDarkTheme: Boolean,
    offlineOnly: Boolean,
    showGridOverlay: Boolean,
    activeTool: DrawingTool,
    layers: List<MapLayer>,
    elements: List<MapElement>,
    customSymbols: List<TacticalSymbol>,
    selectedElementIds: Set<String>,
    draftPoints: List<GeoPoint>,
    measurementPoints: List<GeoPoint>,
    searchMarker: GeoPoint?,
    onCameraChanged: (center: GeoPoint, zoom: Double, bearing: Double, metersPerPixel: Double, visibleBounds: GeoBoundingBox?) -> Unit,
    onTapCoordinate: (GeoPoint) -> Unit,
    onDrawStrokeStart: (GeoPoint) -> Unit,
    onDrawStrokeMove: (GeoPoint) -> Unit,
    onDrawStrokeEnd: () -> Unit,
    onElementTapped: (MapElement) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density

    remember { MapLibre.getInstance(context.applicationContext) }

    val mapView = remember {
        MapView(context).apply { onCreate(Bundle()) }
    }

    var cameraTick by remember { mutableIntStateOf(0) }
    var visibleBounds by remember { mutableStateOf<GeoBoundingBox?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Reload MapLibre style when mapType / theme / offlineOnly changes
    LaunchedEffect(mapType, isDarkTheme, offlineOnly) {
        val styleJson = MapStyleProvider.buildStyleJson(mapType, isDarkTheme, offlineOnly)
        controller.mapLibreMap?.setStyle(Style.Builder().fromJson(styleJson))
    }

    Box(modifier = modifier) {
        // 1. Underlying MapLibre Base Map (never mutated directly by drawings)
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        controller.mapLibreMap = map
                        map.uiSettings.isCompassEnabled = false
                        map.uiSettings.isLogoEnabled = false
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isRotateGesturesEnabled = true
                        map.uiSettings.isZoomGesturesEnabled = true
                        map.uiSettings.isScrollGesturesEnabled = true

                        val initialCam = CameraPosition.Builder()
                            .target(LatLng(centerLat, centerLng))
                            .zoom(zoomLevel)
                            .bearing(bearing)
                            .build()
                        map.cameraPosition = initialCam

                        val styleJson = MapStyleProvider.buildStyleJson(mapType, isDarkTheme, offlineOnly)
                        map.setStyle(Style.Builder().fromJson(styleJson))

                        map.addOnCameraMoveListener {
                            cameraTick++
                            val cam = map.cameraPosition
                            val target = cam.target
                            val region = map.projection.visibleRegion.latLngBounds
                            val bounds = GeoBoundingBox(
                                north = region.latitudeNorth,
                                south = region.latitudeSouth,
                                east = region.longitudeEast,
                                west = region.longitudeWest
                            )
                            visibleBounds = bounds
                            if (target != null) {
                                onCameraChanged(
                                    GeoPoint(target.latitude, target.longitude),
                                    cam.zoom,
                                    cam.bearing,
                                    map.projection.getMetersPerPixelAtLatitude(target.latitude),
                                    bounds
                                )
                            }
                        }

                        map.addOnMapClickListener { latLng ->
                            val tappedGeo = GeoPoint(latLng.latitude, latLng.longitude)
                            val screenTap = map.projection.toScreenLocation(latLng)
                            val hit = hitTestElement(
                                tapScreen = screenTap,
                                elements = LayerManager.filterRenderableElements(elements, layers).map { it.first },
                                controller = controller,
                                hitRadiusPx = 28f * density
                            )
                            if (hit != null && activeTool == DrawingTool.PAN_SELECT) {
                                onElementTapped(hit)
                            } else {
                                onTapCoordinate(tappedGeo)
                            }
                            true
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Independent Geographic Tactical Overlay (Canvas projected from GeoPoints -> Screen Pixels)
        val isTouchDrawingTool = activeTool in setOf(
            DrawingTool.FREEHAND,
            DrawingTool.STRAIGHT_LINE,
            DrawingTool.CURVED_LINE,
            DrawingTool.ARROW,
            DrawingTool.CIRCLE,
            DrawingTool.RECTANGLE
        )

        val renderables = remember(elements, layers, visibleBounds) {
            val layerVisible = LayerManager.filterRenderableElements(elements, layers)
            val layerById = layers.associateBy { it.id }
            val culled = TacticalGeometryEngine.cullToViewport(
                layerVisible.map { it.first },
                visibleBounds
            )
            culled.mapNotNull { el -> layerById[el.layerId]?.let { el to it } }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isTouchDrawingTool) {
                        Modifier.pointerInput(activeTool) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    controller.fromScreenLocation(offset.x, offset.y)?.let(onDrawStrokeStart)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    controller.fromScreenLocation(change.position.x, change.position.y)?.let(onDrawStrokeMove)
                                },
                                onDragEnd = { onDrawStrokeEnd() },
                                onDragCancel = { onDrawStrokeEnd() }
                            )
                        }
                    } else if (activeTool in setOf(
                            DrawingTool.POLYGON,
                            DrawingTool.SHADED_AREA,
                            DrawingTool.POINT,
                            DrawingTool.TEXT,
                            DrawingTool.SYMBOL,
                            DrawingTool.MEASURE_DISTANCE,
                            DrawingTool.MEASURE_AREA,
                            DrawingTool.MEASURE_BEARING,
                            DrawingTool.COORDINATE_INSPECT
                        )
                    ) {
                        Modifier.pointerInput(activeTool) {
                            detectTapGestures { offset ->
                                controller.fromScreenLocation(offset.x, offset.y)?.let(onTapCoordinate)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            // Force canvas invalidation when camera moves
            @Suppress("UNUSED_EXPRESSION")
            cameraTick

            if (showGridOverlay && (mapType == MapType.OFFLINE_GRID || offlineOnly)) {
                drawTacticalGrid(isDarkTheme)
            }

            val mpp = controller.metersPerPixel()

            // Render committed elements locked to geographic coordinates
            renderables.forEach { (element, layer) ->
                val isSelected = element.id in selectedElementIds
                drawMapElement(
                    element = element,
                    layerAlpha = layer.opacity,
                    isSelected = isSelected,
                    customSymbols = customSymbols,
                    controller = controller,
                    metersPerPixel = mpp,
                    density = density
                )
            }

            // Render active drawing draft
            if (draftPoints.isNotEmpty()) {
                drawDraftPreview(activeTool, draftPoints, controller, density)
            }

            // Render active measurement overlay
            if (measurementPoints.isNotEmpty()) {
                drawMeasurementOverlay(activeTool, measurementPoints, controller, density)
            }

            // Render search result marker
            if (searchMarker != null) {
                controller.toScreenLocation(searchMarker)?.let { pt ->
                    drawCircle(
                        color = Color(0xFFEF4444),
                        radius = 12f * density,
                        center = Offset(pt.x, pt.y),
                        style = Stroke(width = 3f * density)
                    )
                    drawCircle(
                        color = Color(0xFFEF4444),
                        radius = 5f * density,
                        center = Offset(pt.x, pt.y)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTacticalGrid(isDark: Boolean) {
    val lineColor = if (isDark) Color(0x2694A3B8) else Color(0x26475569)
    val step = 120f
    var x = 0f
    while (x < size.width) {
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawMapElement(
    element: MapElement,
    layerAlpha: Float,
    isSelected: Boolean,
    customSymbols: List<TacticalSymbol>,
    controller: MapController,
    metersPerPixel: Double,
    density: Float
) {
    val screenPts = element.coordinates.mapNotNull { pt ->
        controller.toScreenLocation(pt)?.let { Offset(it.x, it.y) }
    }
    if (screenPts.isEmpty()) return

    val strokeAlpha = (element.strokeOpacity * layerAlpha).coerceIn(0f, 1f)
    val fillAlpha = (element.fillOpacity * layerAlpha).coerceIn(0f, 1f)
    val strokeColor = Color(element.strokeColorArgb).copy(alpha = strokeAlpha)
    val fillColor = Color(element.fillColorArgb).copy(alpha = fillAlpha)
    val strokePx = element.strokeWidthDp * density

    val pathEffect = when (element.lineStyle) {
        LineStyle.SOLID -> null
        LineStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(14f * density, 9f * density), 0f)
        LineStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(4f * density, 7f * density), 0f)
    }

    when (element.type) {
        ElementType.CIRCLE -> {
            val c = screenPts.first()
            val radiusPx = (element.radiusMeters / metersPerPixel).toFloat().coerceAtLeast(8f)
            if (fillAlpha > 0f) drawCircle(fillColor, radiusPx, c, style = Fill)
            drawCircle(strokeColor, radiusPx, c, style = Stroke(width = strokePx, pathEffect = pathEffect))
            if (isSelected) {
                drawCircle(Color(0xFFFACC15), radiusPx + 4f * density, c, style = Stroke(width = 2.5f * density))
            }
        }
        ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA -> {
            if (screenPts.size >= 3) {
                val path = Path().apply {
                    moveTo(screenPts.first().x, screenPts.first().y)
                    screenPts.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
                if (fillAlpha > 0f) drawPath(path, fillColor, style = Fill)
                drawPath(path, strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect))
                if (isSelected) {
                    drawPath(path, Color(0xFFFACC15), style = Stroke(width = strokePx + 3f * density))
                }
            }
        }
        ElementType.POLYLINE, ElementType.CURVE, ElementType.ARROW -> {
            if (screenPts.size >= 2) {
                val path = Path().apply {
                    moveTo(screenPts.first().x, screenPts.first().y)
                    if (element.type == ElementType.CURVE && screenPts.size >= 3) {
                        for (i in 1 until screenPts.lastIndex) {
                            val midX = (screenPts[i].x + screenPts[i + 1].x) / 2f
                            val midY = (screenPts[i].y + screenPts[i + 1].y) / 2f
                            quadraticTo(screenPts[i].x, screenPts[i].y, midX, midY)
                        }
                        lineTo(screenPts.last().x, screenPts.last().y)
                    } else {
                        screenPts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                }
                if (isSelected) {
                    drawPath(path, Color(0xFFFACC15).copy(alpha = 0.7f), style = Stroke(width = strokePx + 5f * density, cap = StrokeCap.Round))
                }
                drawPath(path, strokeColor, style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect))
                if (element.arrowHeadMode == ArrowHeadMode.END || element.arrowHeadMode == ArrowHeadMode.BOTH) {
                    drawArrowHead(screenPts[screenPts.lastIndex - 1], screenPts.last(), element.arrowSizeDp * density, strokeColor)
                }
                if (element.arrowHeadMode == ArrowHeadMode.START || element.arrowHeadMode == ArrowHeadMode.BOTH) {
                    drawArrowHead(screenPts[1], screenPts.first(), element.arrowSizeDp * density, strokeColor)
                }
            }
        }
        ElementType.POINT -> {
            val pt = screenPts.first()
            if (isSelected) drawCircle(Color(0xFFFACC15), 14f * density, pt, style = Stroke(width = 3f * density))
            drawCircle(strokeColor, 8f * density, pt)
            drawCircle(Color.White.copy(alpha = strokeAlpha), 8f * density, pt, style = Stroke(width = 2f * density))
        }
        ElementType.TEXT -> {
            val pt = screenPts.first()
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(
                    (strokeAlpha * 255).toInt(),
                    (element.strokeColorArgb shr 16 and 0xFF).toInt(),
                    (element.strokeColorArgb shr 8 and 0xFF).toInt(),
                    (element.strokeColorArgb and 0xFF).toInt()
                )
                textSize = element.textSizeSp * density * element.scale
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setShadowLayer(4f, 0f, 1f, android.graphics.Color.argb(180, 0, 0, 0))
            }
            if (isSelected) {
                drawCircle(Color(0xFFFACC15), 18f * density, pt, style = Stroke(width = 2f * density))
            }
            drawContext.canvas.nativeCanvas.drawText(element.textContent.ifBlank { element.name }, pt.x, pt.y, paint)
        }
        ElementType.SYMBOL -> {
            val pt = screenPts.first()
            val sym = BuiltInSymbolCatalog.findById(element.symbolId, customSymbols)
            val boxSize = 42f * density * element.scale
            if (isSelected) {
                drawCircle(Color(0xFFFACC15), boxSize * 0.65f, pt, style = Stroke(width = 2.5f * density))
            }
            if (sym != null) {
                drawTacticalSymbol(
                    symbol = sym,
                    center = pt,
                    boxSize = boxSize,
                    overrideColorArgb = element.strokeColorArgb,
                    alpha = strokeAlpha,
                    rotationDegrees = element.rotationDegrees
                )
            } else {
                drawCircle(strokeColor, boxSize * 0.3f, pt)
            }
        }
    }

    if (element.name.isNotBlank() && element.type != ElementType.TEXT) {
        val anchor = screenPts.first()
        val label = if (element.designationNumber.isNotBlank()) "${element.name} [${element.designationNumber}]" else element.name
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11.5f * density
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(5f, 0f, 1.5f, android.graphics.Color.BLACK)
        }
        drawContext.canvas.nativeCanvas.drawText(label, anchor.x, anchor.y + 28f * density, paint)
    }
}

private fun DrawScope.drawDraftPreview(
    tool: DrawingTool,
    points: List<GeoPoint>,
    controller: MapController,
    density: Float
) {
    val pts = points.mapNotNull { controller.toScreenLocation(it)?.let { p -> Offset(p.x, p.y) } }
    if (pts.isEmpty()) return
    val color = Color(0xFF38BDF8)

    when (tool) {
        DrawingTool.CIRCLE -> if (pts.size >= 2) {
            val r = hypot(pts.last().x - pts.first().x, pts.last().y - pts.first().y)
            drawCircle(color.copy(alpha = 0.2f), r, pts.first(), style = Fill)
            drawCircle(color, r, pts.first(), style = Stroke(width = 3f * density))
        }
        DrawingTool.RECTANGLE -> if (pts.size >= 2) {
            val corners = TacticalGeometryEngine.rectangleCorners(points.first(), points.last())
                .mapNotNull { controller.toScreenLocation(it)?.let { p -> Offset(p.x, p.y) } }
            if (corners.size == 4) {
                val p = Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    lineTo(corners[1].x, corners[1].y)
                    lineTo(corners[2].x, corners[2].y)
                    lineTo(corners[3].x, corners[3].y)
                    close()
                }
                drawPath(p, color.copy(alpha = 0.2f), style = Fill)
                drawPath(p, color, style = Stroke(width = 3f * density))
            }
        }
        else -> {
            if (pts.size >= 2) {
                val p = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                    if (tool == DrawingTool.POLYGON || tool == DrawingTool.SHADED_AREA) close()
                }
                drawPath(p, color, style = Stroke(width = 3.5f * density, cap = StrokeCap.Round))
                if (tool == DrawingTool.ARROW) {
                    drawArrowHead(pts[pts.lastIndex - 1], pts.last(), 16f * density, color)
                }
            }
            pts.forEach { drawCircle(color, 5f * density, it) }
        }
    }
}

private fun DrawScope.drawMeasurementOverlay(
    tool: DrawingTool,
    points: List<GeoPoint>,
    controller: MapController,
    density: Float
) {
    val pts = points.mapNotNull { controller.toScreenLocation(it)?.let { p -> Offset(p.x, p.y) } }
    if (pts.isEmpty()) return
    val accent = Color(0xFFF59E0B)

    if (pts.size >= 2) {
        val path = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
            if (tool == DrawingTool.MEASURE_AREA && pts.size >= 3) close()
        }
        if (tool == DrawingTool.MEASURE_AREA && pts.size >= 3) {
            drawPath(path, accent.copy(alpha = 0.18f), style = Fill)
        }
        drawPath(
            path,
            accent,
            style = Stroke(
                width = 3f * density,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
            )
        )
    }
    pts.forEach { pt ->
        drawCircle(accent, 6f * density, pt)
        drawCircle(Color.White, 3f * density, pt)
    }
}

private fun DrawScope.drawArrowHead(from: Offset, to: Offset, headSize: Float, color: Color) {
    val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
    val a1 = angle - Math.toRadians(28.0)
    val a2 = angle + Math.toRadians(28.0)
    val path = Path().apply {
        moveTo(to.x, to.y)
        lineTo(to.x - (headSize * cos(a1)).toFloat(), to.y - (headSize * sin(a1)).toFloat())
        lineTo(to.x - (headSize * cos(a2)).toFloat(), to.y - (headSize * sin(a2)).toFloat())
        close()
    }
    drawPath(path, color = color)
}

private fun hitTestElement(
    tapScreen: PointF,
    elements: List<MapElement>,
    controller: MapController,
    hitRadiusPx: Float
): MapElement? {
    val mpp = controller.metersPerPixel()
    return elements.lastOrNull { el ->
        val pts = el.coordinates.mapNotNull { controller.toScreenLocation(it) }
        if (pts.isEmpty()) return@lastOrNull false
        when (el.type) {
            ElementType.POINT, ElementType.TEXT, ElementType.SYMBOL -> {
                val p = pts.first()
                hypot(tapScreen.x - p.x, tapScreen.y - p.y) <= hitRadiusPx * 1.4f
            }
            ElementType.CIRCLE -> {
                val c = pts.first()
                val rPx = (el.radiusMeters / mpp).toFloat()
                val d = hypot(tapScreen.x - c.x, tapScreen.y - c.y)
                d <= rPx + hitRadiusPx
            }
            else -> {
                if (pts.size == 1) {
                    hypot(tapScreen.x - pts[0].x, tapScreen.y - pts[0].y) <= hitRadiusPx
                } else {
                    pts.zipWithNext().any { (a, b) ->
                        pointToSegmentDist(tapScreen, a, b) <= hitRadiusPx
                    }
                }
            }
        }
    }
}

private fun pointToSegmentDist(p: PointF, a: PointF, b: PointF): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    if (dx == 0f && dy == 0f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
    val projX = a.x + t * dx
    val projY = a.y + t * dy
    return hypot(p.x - projX, p.y - projY)
}
