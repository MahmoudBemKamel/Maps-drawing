package com.tactplan.modules.symbol

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import com.tactplan.core.model.SymbolPrimitive
import com.tactplan.core.model.TacticalSymbol
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TacticalSymbolIcon(
    symbol: TacticalSymbol,
    modifier: Modifier = Modifier,
    overrideColorArgb: Long? = null,
    alpha: Float = 1f,
    rotationDegrees: Float = 0f
) {
    Canvas(modifier = modifier) {
        drawTacticalSymbol(
            symbol = symbol,
            center = Offset(size.width / 2f, size.height / 2f),
            boxSize = size.minDimension,
            overrideColorArgb = overrideColorArgb,
            alpha = alpha,
            rotationDegrees = rotationDegrees
        )
    }
}

fun DrawScope.drawTacticalSymbol(
    symbol: TacticalSymbol,
    center: Offset,
    boxSize: Float,
    overrideColorArgb: Long? = null,
    alpha: Float = 1f,
    rotationDegrees: Float = 0f
) {
    val half = boxSize / 2f
    val topLeftX = center.x - half
    val topLeftY = center.y - half
    val scaleFactor = boxSize / 100f

    withTransform({
        rotate(degrees = rotationDegrees, pivot = center)
        translate(left = topLeftX, top = topLeftY)
    }) {
        symbol.primitives.forEach { prim ->
            val argb = overrideColorArgb ?: prim.colorArgb
            val tint = Color(argb).copy(alpha = alpha)
            val strokePx = (prim.strokeWidth * scaleFactor).coerceAtLeast(1.5f)

            when (prim) {
                is SymbolPrimitive.Line -> {
                    drawLine(
                        color = tint,
                        start = Offset(prim.x1 * scaleFactor, prim.y1 * scaleFactor),
                        end = Offset(prim.x2 * scaleFactor, prim.y2 * scaleFactor),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                is SymbolPrimitive.Circle -> {
                    drawCircle(
                        color = tint,
                        radius = prim.radius * scaleFactor,
                        center = Offset(prim.cx * scaleFactor, prim.cy * scaleFactor),
                        style = if (prim.filled) Fill else Stroke(width = strokePx)
                    )
                }

                is SymbolPrimitive.Rect -> {
                    drawRect(
                        color = tint,
                        topLeft = Offset(prim.left * scaleFactor, prim.top * scaleFactor),
                        size = Size(
                            (prim.right - prim.left) * scaleFactor,
                            (prim.bottom - prim.top) * scaleFactor
                        ),
                        style = if (prim.filled) Fill else Stroke(width = strokePx, join = StrokeJoin.Round)
                    )
                }

                is SymbolPrimitive.Arrow -> {
                    val start = Offset(prim.x1 * scaleFactor, prim.y1 * scaleFactor)
                    val end = Offset(prim.x2 * scaleFactor, prim.y2 * scaleFactor)
                    drawLine(color = tint, start = start, end = end, strokeWidth = strokePx, cap = StrokeCap.Round)
                    val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                    val headLen = 12f * scaleFactor
                    val a1 = angle - Math.toRadians(28.0)
                    val a2 = angle + Math.toRadians(28.0)
                    val headPath = Path().apply {
                        moveTo(end.x, end.y)
                        lineTo(end.x - (headLen * cos(a1)).toFloat(), end.y - (headLen * sin(a1)).toFloat())
                        lineTo(end.x - (headLen * cos(a2)).toFloat(), end.y - (headLen * sin(a2)).toFloat())
                        close()
                    }
                    drawPath(headPath, color = tint)
                }

                is SymbolPrimitive.Text -> {
                    val paint = Paint().apply {
                        isAntiAlias = true
                        color = android.graphics.Color.argb(
                            (alpha * 255).toInt().coerceIn(0, 255),
                            (argb shr 16 and 0xFF).toInt(),
                            (argb shr 8 and 0xFF).toInt(),
                            (argb and 0xFF).toInt()
                        )
                        textSize = boxSize * prim.sizeRatio
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        prim.label,
                        prim.x * scaleFactor,
                        prim.y * scaleFactor,
                        paint
                    )
                }

                is SymbolPrimitive.SvgPath -> {
                    runCatching {
                        val parsed = PathParser().parsePathString(prim.pathData).toPath()
                        val svgScale = boxSize / prim.viewportSize
                        withTransform({
                            scale(svgScale, svgScale, pivot = Offset.Zero)
                        }) {
                            drawPath(
                                path = parsed,
                                color = tint,
                                style = if (prim.filled) Fill else Stroke(
                                    width = prim.strokeWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
