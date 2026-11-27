package com.tactplan.modules.export

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.tactplan.core.model.*
import com.tactplan.modules.layer.LayerManager
import com.tactplan.modules.measurement.GeodesicCalculator
import com.tactplan.modules.symbol.BuiltInSymbolCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ProjectExporter(private val context: Context) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun exportProjectJson(bundle: ProjectBundle): String = json.encodeToString(bundle)

    fun importProjectJson(raw: String): ProjectBundle = json.decodeFromString(raw)

    /**
     * Renders a high-resolution composite bitmap merging the base map snapshot + all visible
     * tactical layers, drawings, symbols, text annotations, and north/title watermark.
     */
    suspend fun compositeMapWithOverlays(
        baseMapBitmap: Bitmap,
        bundle: ProjectBundle,
        projectPointToScreen: (GeoPoint) -> PointF?,
        metersPerPixel: Double
    ): Bitmap = withContext(Dispatchers.Default) {
        val output = baseMapBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)

        val renderables = LayerManager.filterRenderableElements(bundle.elements, bundle.layers)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        renderables.forEach { (el, layer) ->
            val layerAlpha = layer.opacity.coerceIn(0f, 1f)
            val screenPts = el.coordinates.mapNotNull(projectPointToScreen)
            if (screenPts.isEmpty()) return@forEach

            val strokeAlpha = (el.strokeOpacity * layerAlpha * 255).toInt().coerceIn(0, 255)
            val fillAlpha = (el.fillOpacity * layerAlpha * 255).toInt().coerceIn(0, 255)

            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeWidth = el.strokeWidthDp * density
            strokePaint.color = applyAlpha(el.strokeColorArgb, strokeAlpha)
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.pathEffect = when (el.lineStyle) {
                LineStyle.SOLID -> null
                LineStyle.DASHED -> DashPathEffect(floatArrayOf(14f * density, 9f * density), 0f)
                LineStyle.DOTTED -> DashPathEffect(floatArrayOf(4f * density, 7f * density), 0f)
            }

            fillPaint.color = applyAlpha(el.fillColorArgb, fillAlpha)

            when (el.type) {
                ElementType.CIRCLE -> {
                    val center = screenPts.first()
                    val rPx = (el.radiusMeters / metersPerPixel.coerceAtLeast(0.05)).toFloat()
                    if (fillAlpha > 0) canvas.drawCircle(center.x, center.y, rPx, fillPaint)
                    canvas.drawCircle(center.x, center.y, rPx, strokePaint)
                }
                ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA -> {
                    if (screenPts.size >= 3) {
                        val path = Path().apply {
                            moveTo(screenPts.first().x, screenPts.first().y)
                            screenPts.drop(1).forEach { lineTo(it.x, it.y) }
                            close()
                        }
                        if (fillAlpha > 0) canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                }
                ElementType.POLYLINE, ElementType.CURVE, ElementType.ARROW -> {
                    if (screenPts.size >= 2) {
                        val path = Path().apply {
                            moveTo(screenPts.first().x, screenPts.first().y)
                            for (i in 1 until screenPts.size) {
                                lineTo(screenPts[i].x, screenPts[i].y)
                            }
                        }
                        canvas.drawPath(path, strokePaint)
                        if (el.arrowHeadMode == ArrowHeadMode.END || el.arrowHeadMode == ArrowHeadMode.BOTH) {
                            drawArrowHead(canvas, screenPts[screenPts.lastIndex - 1], screenPts.last(), el.arrowSizeDp * density, strokePaint.color)
                        }
                        if (el.arrowHeadMode == ArrowHeadMode.START || el.arrowHeadMode == ArrowHeadMode.BOTH) {
                            drawArrowHead(canvas, screenPts[1], screenPts.first(), el.arrowSizeDp * density, strokePaint.color)
                        }
                    }
                }
                ElementType.POINT -> {
                    val pt = screenPts.first()
                    fillPaint.color = applyAlpha(el.strokeColorArgb, strokeAlpha)
                    canvas.drawCircle(pt.x, pt.y, 7f * density, fillPaint)
                    strokePaint.color = Color.WHITE
                    strokePaint.strokeWidth = 2f * density
                    strokePaint.pathEffect = null
                    canvas.drawCircle(pt.x, pt.y, 7f * density, strokePaint)
                }
                ElementType.TEXT -> {
                    val pt = screenPts.first()
                    textPaint.textSize = el.textSizeSp * density
                    textPaint.color = applyAlpha(el.strokeColorArgb, strokeAlpha)
                    canvas.drawText(el.textContent.ifBlank { el.name }, pt.x, pt.y, textPaint)
                }
                ElementType.SYMBOL -> {
                    val pt = screenPts.first()
                    val sym = BuiltInSymbolCatalog.findById(el.symbolId, bundle.customSymbols)
                    val symBox = 38f * density * el.scale
                    canvas.save()
                    canvas.rotate(el.rotationDegrees, pt.x, pt.y)
                    if (sym != null) {
                        drawSymbolOnNativeCanvas(canvas, sym, pt, symBox, el.strokeColorArgb, layerAlpha * el.strokeOpacity)
                    } else {
                        fillPaint.color = applyAlpha(el.strokeColorArgb, strokeAlpha)
                        canvas.drawRect(pt.x - symBox / 3f, pt.y - symBox / 3f, pt.x + symBox / 3f, pt.y + symBox / 3f, fillPaint)
                    }
                    canvas.restore()
                }
            }

            if (el.name.isNotBlank() && el.type != ElementType.TEXT) {
                val anchor = screenPts.first()
                textPaint.textSize = 11f * density
                textPaint.color = Color.WHITE
                textPaint.setShadowLayer(4f, 0f, 1f, Color.BLACK)
                val label = if (el.designationNumber.isNotBlank()) "${el.name} [${el.designationNumber}]" else el.name
                canvas.drawText(label, anchor.x, anchor.y + 26f * density, textPaint)
                textPaint.clearShadowLayer()
            }
        }

        // Stamp North indicator & project title banner
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 15, 23, 42) }
        canvas.drawRoundRect(24f, 24f, 440f, 96f, 16f, 16f, bannerPaint)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.WHITE
        textPaint.textSize = 15f * density
        canvas.drawText(bundle.project.name, 44f, 66f, textPaint)

        output
    }

    suspend fun saveBitmapToFile(bitmap: Bitmap, targetFile: File, isJpeg: Boolean): File = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        FileOutputStream(targetFile).use { out ->
            val fmt = if (isJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
            bitmap.compress(fmt, 95, out)
        }
        targetFile
    }

    suspend fun exportToPdf(bitmap: Bitmap, bundle: ProjectBundle, targetFile: File): File = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        val doc = PdfDocument()
        val pageWidth = 1120
        val pageHeight = 792
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 12f
        }

        canvas.drawText(bundle.project.name, 36f, 42f, titlePaint)
        val centerTxt = GeodesicCalculator.formatCoordinate(
            GeoPoint(bundle.project.centerLat, bundle.project.centerLng),
            CoordinateFormat.DECIMAL
        )
        canvas.drawText(
            "Center: $centerTxt  |  Layers: ${bundle.layers.size}  |  Elements: ${bundle.elements.size}",
            36f,
            64f,
            subPaint
        )

        val mapRect = RectF(36f, 84f, pageWidth - 36f, pageHeight - 48f)
        val scaled = scaleBitmapFit(bitmap, mapRect.width().toInt(), mapRect.height().toInt())
        canvas.drawBitmap(scaled, mapRect.left, mapRect.top, null)

        doc.finishPage(page)
        FileOutputStream(targetFile).use { out -> doc.writeTo(out) }
        doc.close()
        targetFile
    }

    private fun scaleBitmapFit(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val ratio = minOf(maxW.toFloat() / src.width, maxH.toFloat() / src.height)
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun drawArrowHead(canvas: Canvas, from: PointF, to: PointF, size: Float, colorInt: Int) {
        val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
        val a1 = angle - Math.toRadians(28.0)
        val a2 = angle + Math.toRadians(28.0)
        val path = Path().apply {
            moveTo(to.x, to.y)
            lineTo(to.x - (size * cos(a1)).toFloat(), to.y - (size * sin(a1)).toFloat())
            lineTo(to.x - (size * cos(a2)).toFloat(), to.y - (size * sin(a2)).toFloat())
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorInt
        }
        canvas.drawPath(path, paint)
    }

    private fun drawSymbolOnNativeCanvas(
        canvas: Canvas,
        symbol: TacticalSymbol,
        center: PointF,
        boxSize: Float,
        overrideColorArgb: Long?,
        alpha: Float
    ) {
        val scale = boxSize / 100f
        val left = center.x - boxSize / 2f
        val top = center.y - boxSize / 2f
        val alphaInt = (alpha.coerceIn(0f, 1f) * 255).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.save()
        canvas.translate(left, top)
        symbol.primitives.forEach { prim ->
            val argb = overrideColorArgb ?: prim.colorArgb
            paint.color = applyAlpha(argb, alphaInt)
            paint.strokeWidth = (prim.strokeWidth * scale).coerceAtLeast(2f)
            paint.style = if (prim.filled) Paint.Style.FILL else Paint.Style.STROKE
            when (prim) {
                is SymbolPrimitive.Line ->
                    canvas.drawLine(prim.x1 * scale, prim.y1 * scale, prim.x2 * scale, prim.y2 * scale, paint)
                is SymbolPrimitive.Circle ->
                    canvas.drawCircle(prim.cx * scale, prim.cy * scale, prim.radius * scale, paint)
                is SymbolPrimitive.Rect ->
                    canvas.drawRect(prim.left * scale, prim.top * scale, prim.right * scale, prim.bottom * scale, paint)
                is SymbolPrimitive.Arrow -> {
                    canvas.drawLine(prim.x1 * scale, prim.y1 * scale, prim.x2 * scale, prim.y2 * scale, paint)
                    drawArrowHead(canvas, PointF(prim.x1 * scale, prim.y1 * scale), PointF(prim.x2 * scale, prim.y2 * scale), 12f * scale, paint.color)
                }
                is SymbolPrimitive.Text -> {
                    paint.style = Paint.Style.FILL
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = boxSize * prim.sizeRatio
                    paint.typeface = Typeface.DEFAULT_BOLD
                    canvas.drawText(prim.label, prim.x * scale, prim.y * scale, paint)
                }
                is SymbolPrimitive.SvgPath -> {
                    canvas.drawCircle(50f * scale, 50f * scale, 22f * scale, paint)
                }
            }
        }
        canvas.restore()
    }

    private fun applyAlpha(argb: Long, alphaInt: Int): Int {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return Color.argb(alphaInt, r, g, b)
    }
}
