package com.tactplan.modules.database

import androidx.room.withTransaction
import com.tactplan.core.model.*
import com.tactplan.modules.database.entities.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

interface ProjectRepository {
    fun observeProjectSummaries(): Flow<List<ProjectSummary>>
    fun observeProjectBundle(projectId: String): Flow<ProjectBundle?>
    fun observeCustomSymbols(): Flow<List<TacticalSymbol>>
    suspend fun saveProjectBundle(bundle: ProjectBundle)
    suspend fun getProjectBundle(projectId: String): ProjectBundle?
    suspend fun renameProject(projectId: String, newName: String)
    suspend fun duplicateProject(projectId: String, copySuffix: String): TacticalProject?
    suspend fun deleteProject(projectId: String)
    suspend fun updateThumbnail(projectId: String, thumbnailPath: String?)
    suspend fun saveCustomSymbol(symbol: TacticalSymbol)
    suspend fun deleteCustomSymbol(symbolId: String)
}

class RoomProjectRepository(
    private val db: TactPlanDatabase
) : ProjectRepository {

    private val converters = TactPlanTypeConverters()

    override fun observeProjectSummaries(): Flow<List<ProjectSummary>> {
        return db.projectDao().observeProjectSummaries().map { rows ->
            rows.map { row ->
                ProjectSummary(
                    project = TacticalProject(
                        id = row.id,
                        name = row.name,
                        locationLabel = row.locationLabel,
                        centerLat = row.centerLat,
                        centerLng = row.centerLng,
                        zoomLevel = row.zoomLevel,
                        bearing = row.bearing,
                        mapType = row.mapType,
                        thumbnailPath = row.thumbnailPath,
                        createdAtEpochMs = row.createdAtEpochMs,
                        updatedAtEpochMs = row.updatedAtEpochMs
                    ),
                    layerCount = row.layerCount,
                    elementCount = row.elementCount
                )
            }
        }
    }

    override fun observeProjectBundle(projectId: String): Flow<ProjectBundle?> {
        return combine(
            db.projectDao().observeProject(projectId),
            db.layerDao().observeLayers(projectId),
            db.elementDao().observeElements(projectId)
        ) { project, layers, elements ->
            if (project == null) null
            else ProjectBundle(
                project = project.toDomain(),
                layers = layers.map { it.toDomain() },
                elements = elements.map { it.toDomain() }
            )
        }
    }

    override fun observeCustomSymbols(): Flow<List<TacticalSymbol>> {
        return db.customSymbolDao().observeCustomSymbols().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun saveProjectBundle(bundle: ProjectBundle) {
        db.withTransaction {
            db.projectDao().upsertProject(bundle.project.toEntity())
            db.layerDao().deleteLayersForProject(bundle.project.id)
            db.layerDao().upsertLayers(bundle.layers.map { it.toEntity() })
            db.elementDao().deleteElementsForProject(bundle.project.id)
            db.elementDao().upsertElements(bundle.elements.map { it.toEntity() })
            bundle.customSymbols.forEach { sym ->
                db.customSymbolDao().upsertCustomSymbol(sym.toEntity())
            }
        }
    }

    override suspend fun getProjectBundle(projectId: String): ProjectBundle? {
        val project = db.projectDao().getProject(projectId)?.toDomain() ?: return null
        val layers = db.layerDao().getLayers(projectId).map { it.toDomain() }
        val elements = db.elementDao().getElements(projectId).map { it.toDomain() }
        val customSymbols = db.customSymbolDao().getCustomSymbols().map { it.toDomain() }
        return ProjectBundle(
            project = project,
            layers = layers,
            elements = elements,
            customSymbols = customSymbols
        )
    }

    override suspend fun renameProject(projectId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        db.projectDao().renameProject(projectId, clean, System.currentTimeMillis())
    }

    override suspend fun duplicateProject(projectId: String, copySuffix: String): TacticalProject? {
        val existing = getProjectBundle(projectId) ?: return null
        val now = System.currentTimeMillis()
        val newProjectId = UUID.randomUUID().toString()
        val layerIdMap = existing.layers.associate { it.id to UUID.randomUUID().toString() }

        val clonedProject = existing.project.copy(
            id = newProjectId,
            name = "${existing.project.name} $copySuffix",
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val clonedLayers = existing.layers.map { layer ->
            layer.copy(
                id = layerIdMap[layer.id] ?: UUID.randomUUID().toString(),
                projectId = newProjectId
            )
        }
        val clonedElements = existing.elements.map { element ->
            element.copy(
                id = UUID.randomUUID().toString(),
                projectId = newProjectId,
                layerId = layerIdMap[element.layerId] ?: clonedLayers.firstOrNull()?.id.orEmpty(),
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        }
        saveProjectBundle(
            ProjectBundle(
                project = clonedProject,
                layers = clonedLayers,
                elements = clonedElements
            )
        )
        return clonedProject
    }

    override suspend fun deleteProject(projectId: String) {
        db.projectDao().deleteProject(projectId)
    }

    override suspend fun updateThumbnail(projectId: String, thumbnailPath: String?) {
        db.projectDao().updateThumbnail(projectId, thumbnailPath, System.currentTimeMillis())
    }

    override suspend fun saveCustomSymbol(symbol: TacticalSymbol) {
        db.customSymbolDao().upsertCustomSymbol(symbol.toEntity())
    }

    override suspend fun deleteCustomSymbol(symbolId: String) {
        db.customSymbolDao().deleteCustomSymbol(symbolId)
    }

    private fun ProjectEntity.toDomain() = TacticalProject(
        id = id,
        name = name,
        locationLabel = locationLabel,
        centerLat = centerLat,
        centerLng = centerLng,
        zoomLevel = zoomLevel,
        bearing = bearing,
        mapType = mapType,
        thumbnailPath = thumbnailPath,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun TacticalProject.toEntity() = ProjectEntity(
        id = id,
        name = name,
        locationLabel = locationLabel,
        centerLat = centerLat,
        centerLng = centerLng,
        zoomLevel = zoomLevel,
        bearing = bearing,
        mapType = mapType,
        thumbnailPath = thumbnailPath,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun LayerEntity.toDomain() = MapLayer(
        id = id,
        projectId = projectId,
        name = name,
        role = role,
        isVisible = isVisible,
        isLocked = isLocked,
        opacity = opacity,
        sortOrder = sortOrder
    )

    private fun MapLayer.toEntity() = LayerEntity(
        id = id,
        projectId = projectId,
        name = name,
        role = role,
        isVisible = isVisible,
        isLocked = isLocked,
        opacity = opacity,
        sortOrder = sortOrder
    )

    private fun ElementEntity.toDomain() = MapElement(
        id = id,
        projectId = projectId,
        layerId = layerId,
        type = type,
        tacticalPreset = tacticalPreset,
        coordinates = converters.decodePoints(coordinatesJson),
        radiusMeters = radiusMeters,
        strokeColorArgb = strokeColorArgb,
        strokeOpacity = strokeOpacity,
        strokeWidthDp = strokeWidthDp,
        lineStyle = lineStyle,
        arrowHeadMode = arrowHeadMode,
        arrowSizeDp = arrowSizeDp,
        fillColorArgb = fillColorArgb,
        fillOpacity = fillOpacity,
        rotationDegrees = rotationDegrees,
        scale = scale,
        name = name,
        designationNumber = designationNumber,
        notes = notes,
        textContent = textContent,
        textSizeSp = textSizeSp,
        symbolId = symbolId,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun MapElement.toEntity() = ElementEntity(
        id = id,
        projectId = projectId,
        layerId = layerId,
        type = type,
        tacticalPreset = tacticalPreset,
        coordinatesJson = converters.encodePoints(coordinates),
        radiusMeters = radiusMeters,
        strokeColorArgb = strokeColorArgb,
        strokeOpacity = strokeOpacity,
        strokeWidthDp = strokeWidthDp,
        lineStyle = lineStyle,
        arrowHeadMode = arrowHeadMode,
        arrowSizeDp = arrowSizeDp,
        fillColorArgb = fillColorArgb,
        fillOpacity = fillOpacity,
        rotationDegrees = rotationDegrees,
        scale = scale,
        name = name,
        designationNumber = designationNumber,
        notes = notes,
        textContent = textContent,
        textSizeSp = textSizeSp,
        symbolId = symbolId,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun CustomSymbolEntity.toDomain() = TacticalSymbol(
        id = id,
        nameAr = nameAr,
        nameEn = nameEn,
        category = category,
        affiliation = affiliation,
        defaultColorArgb = defaultColorArgb,
        primitives = converters.decodePrimitives(primitivesJson),
        isCustom = true,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun TacticalSymbol.toEntity() = CustomSymbolEntity(
        id = id,
        nameAr = nameAr,
        nameEn = nameEn,
        category = category,
        affiliation = affiliation,
        defaultColorArgb = defaultColorArgb,
        primitivesJson = converters.encodePrimitives(primitives),
        createdAtEpochMs = createdAtEpochMs
    )
}
