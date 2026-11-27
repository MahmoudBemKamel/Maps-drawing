package com.tactplan.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SymbolCategory {
    POINTS,
    UNITS,
    VEHICLES,
    POSITIONS,
    FACILITIES,
    COMMAND_CENTERS,
    OBSERVATION_POSTS,
    ZONES,
    GEOGRAPHIC,
    CUSTOM
}

@Serializable
enum class SymbolAffiliation {
    FRIENDLY,
    NEUTRAL,
    OPPOSING,
    UNKNOWN,
    GEOGRAPHIC,
    CUSTOM
}

@Serializable
sealed interface SymbolPrimitive {
    val colorArgb: Long
    val strokeWidth: Float
    val filled: Boolean

    @Serializable
    @SerialName("line")
    data class Line(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 3f,
        override val filled: Boolean = false
    ) : SymbolPrimitive

    @Serializable
    @SerialName("circle")
    data class Circle(
        val cx: Float,
        val cy: Float,
        val radius: Float,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 3f,
        override val filled: Boolean = false
    ) : SymbolPrimitive

    @Serializable
    @SerialName("rect")
    data class Rect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 3f,
        override val filled: Boolean = false
    ) : SymbolPrimitive

    @Serializable
    @SerialName("arrow")
    data class Arrow(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 3f,
        override val filled: Boolean = true
    ) : SymbolPrimitive

    @Serializable
    @SerialName("text")
    data class Text(
        val x: Float,
        val y: Float,
        val label: String,
        val sizeRatio: Float = 0.28f,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 2f,
        override val filled: Boolean = true
    ) : SymbolPrimitive

    @Serializable
    @SerialName("svg")
    data class SvgPath(
        val pathData: String,
        val viewportSize: Float = 100f,
        override val colorArgb: Long = 0xFF0F172A,
        override val strokeWidth: Float = 3f,
        override val filled: Boolean = false
    ) : SymbolPrimitive
}

@Serializable
data class TacticalSymbol(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val category: SymbolCategory,
    val affiliation: SymbolAffiliation = SymbolAffiliation.NEUTRAL,
    val defaultColorArgb: Long = 0xFF0284C7,
    val primitives: List<SymbolPrimitive>,
    val isCustom: Boolean = false,
    val createdAtEpochMs: Long = 0L
)
