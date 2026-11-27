package com.tactplan.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class LayerRole {
    BORDERS,
    LINES,
    AREAS,
    SYMBOLS,
    TEXT,
    NOTES,
    CUSTOM
}

@Serializable
data class MapLayer(
    val id: String,
    val projectId: String,
    val name: String,
    val role: LayerRole = LayerRole.CUSTOM,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val opacity: Float = 1.0f,
    val sortOrder: Int = 0
)

@Serializable
data class TacticalProject(
    val id: String,
    val name: String,
    val locationLabel: String = "",
    val centerLat: Double = 30.0444,
    val centerLng: Double = 31.2357,
    val zoomLevel: Double = 11.5,
    val bearing: Double = 0.0,
    val mapType: MapType = MapType.STANDARD,
    val thumbnailPath: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class ProjectSummary(
    val project: TacticalProject,
    val layerCount: Int,
    val elementCount: Int
)

@Serializable
data class ProjectBundle(
    val schemaVersion: Int = 1,
    val project: TacticalProject,
    val layers: List<MapLayer>,
    val elements: List<MapElement>,
    val customSymbols: List<TacticalSymbol> = emptyList()
)
