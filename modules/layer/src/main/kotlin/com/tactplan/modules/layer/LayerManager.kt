package com.tactplan.modules.layer

import com.tactplan.core.model.ElementType
import com.tactplan.core.model.LayerRole
import com.tactplan.core.model.MapElement
import com.tactplan.core.model.MapLayer
import com.tactplan.core.model.TacticalPreset
import java.util.UUID

object LayerManager {

    fun createDefaultLayers(projectId: String): List<MapLayer> = listOf(
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "الحدود (Borders)",
            role = LayerRole.BORDERS,
            isVisible = true,
            isLocked = false,
            opacity = 1.0f,
            sortOrder = 0
        ),
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "الخطوط والمحاور (Lines)",
            role = LayerRole.LINES,
            isVisible = true,
            isLocked = false,
            opacity = 1.0f,
            sortOrder = 1
        ),
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "المناطق (Areas)",
            role = LayerRole.AREAS,
            isVisible = true,
            isLocked = false,
            opacity = 0.85f,
            sortOrder = 2
        ),
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "الرموز (Symbols)",
            role = LayerRole.SYMBOLS,
            isVisible = true,
            isLocked = false,
            opacity = 1.0f,
            sortOrder = 3
        ),
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "النصوص (Text)",
            role = LayerRole.TEXT,
            isVisible = true,
            isLocked = false,
            opacity = 1.0f,
            sortOrder = 4
        ),
        MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = "الملاحظات (Notes)",
            role = LayerRole.NOTES,
            isVisible = true,
            isLocked = false,
            opacity = 1.0f,
            sortOrder = 5
        )
    )

    fun resolveTargetLayer(
        layers: List<MapLayer>,
        activeLayerId: String?,
        elementType: ElementType,
        preset: TacticalPreset = TacticalPreset.NONE
    ): MapLayer? {
        val unlockedActive = layers.firstOrNull { it.id == activeLayerId && !it.isLocked }
        if (unlockedActive != null) return unlockedActive

        val preferredRole = when {
            preset == TacticalPreset.BOUNDARY_LINE || preset == TacticalPreset.PHASE_LINE -> LayerRole.BORDERS
            elementType == ElementType.SYMBOL -> LayerRole.SYMBOLS
            elementType == ElementType.TEXT -> LayerRole.TEXT
            elementType == ElementType.CIRCLE ||
                elementType == ElementType.RECTANGLE ||
                elementType == ElementType.POLYGON ||
                elementType == ElementType.SHADED_AREA -> LayerRole.AREAS
            else -> LayerRole.LINES
        }

        return layers.firstOrNull { it.role == preferredRole && !it.isLocked }
            ?: layers.firstOrNull { !it.isLocked }
    }

    fun moveLayer(layers: List<MapLayer>, layerId: String, delta: Int): List<MapLayer> {
        val sorted = layers.sortedBy { it.sortOrder }.toMutableList()
        val index = sorted.indexOfFirst { it.id == layerId }
        if (index == -1) return layers
        val targetIndex = (index + delta).coerceIn(0, sorted.lastIndex)
        if (targetIndex == index) return layers
        val item = sorted.removeAt(index)
        sorted.add(targetIndex, item)
        return sorted.mapIndexed { idx, layer -> layer.copy(sortOrder = idx) }
    }

    fun toggleVisibility(layers: List<MapLayer>, layerId: String): List<MapLayer> =
        layers.map { if (it.id == layerId) it.copy(isVisible = !it.isVisible) else it }

    fun toggleLock(layers: List<MapLayer>, layerId: String): List<MapLayer> =
        layers.map { if (it.id == layerId) it.copy(isLocked = !it.isLocked) else it }

    fun updateOpacity(layers: List<MapLayer>, layerId: String, opacity: Float): List<MapLayer> =
        layers.map { if (it.id == layerId) it.copy(opacity = opacity.coerceIn(0f, 1f)) else it }

    fun renameLayer(layers: List<MapLayer>, layerId: String, newName: String): List<MapLayer> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return layers
        return layers.map { if (it.id == layerId) it.copy(name = trimmed) else it }
    }

    fun filterRenderableElements(
        elements: List<MapElement>,
        layers: List<MapLayer>
    ): List<Pair<MapElement, MapLayer>> {
        val layerMap = layers.associateBy { it.id }
        val layerOrder = layers.sortedBy { it.sortOrder }.withIndex().associate { it.value.id to it.index }
        return elements
            .mapNotNull { elem ->
                val layer = layerMap[elem.layerId] ?: return@mapNotNull null
                if (!layer.isVisible || layer.opacity <= 0.01f) return@mapNotNull null
                elem to layer
            }
            .sortedBy { (elem, _) -> layerOrder[elem.layerId] ?: Int.MAX_VALUE }
    }
}
