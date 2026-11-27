package com.tactplan.modules.project

import android.content.Context
import android.graphics.Bitmap
import com.tactplan.core.model.*
import com.tactplan.modules.database.ProjectRepository
import com.tactplan.modules.export.GeoJsonCodec
import com.tactplan.modules.export.KmlCodec
import com.tactplan.modules.export.ProjectExporter
import com.tactplan.modules.layer.LayerManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

class ProjectUseCases(
    private val context: Context,
    private val repository: ProjectRepository,
    private val exporter: ProjectExporter
) {

    fun observeSummaries(): Flow<List<ProjectSummary>> = repository.observeProjectSummaries()

    fun observeBundle(projectId: String): Flow<ProjectBundle?> = repository.observeProjectBundle(projectId)

    fun observeCustomSymbols(): Flow<List<TacticalSymbol>> = repository.observeCustomSymbols()

    suspend fun ensureStarterSampleIfEmpty() {
        val current = repository.observeProjectSummaries().first()
        if (current.isNotEmpty()) return

        val now = System.currentTimeMillis()
        val projectId = UUID.randomUUID().toString()
        val layers = LayerManager.createDefaultLayers(projectId)
        val bordersLayer = layers.first { it.role == LayerRole.BORDERS }
        val linesLayer = layers.first { it.role == LayerRole.LINES }
        val areasLayer = layers.first { it.role == LayerRole.AREAS }
        val symbolsLayer = layers.first { it.role == LayerRole.SYMBOLS }

        val sampleElements = listOf(
            MapElement(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                layerId = bordersLayer.id,
                type = ElementType.POLYLINE,
                tacticalPreset = TacticalPreset.PHASE_LINE,
                coordinates = listOf(
                    GeoPoint(30.072, 31.185),
                    GeoPoint(30.068, 31.235),
                    GeoPoint(30.075, 31.285)
                ),
                strokeColorArgb = 0xFF7C3AED,
                strokeWidthDp = 3.5f,
                lineStyle = LineStyle.DASHED,
                name = "خط الفصل ألفا",
                notes = "خط مرجعي تعليمي لمحاكاة التمارين الميدانية",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            ),
            MapElement(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                layerId = linesLayer.id,
                type = ElementType.ARROW,
                tacticalPreset = TacticalPreset.MOVEMENT_AXIS,
                coordinates = listOf(
                    GeoPoint(30.025, 31.210),
                    GeoPoint(30.044, 31.235),
                    GeoPoint(30.064, 31.258)
                ),
                strokeColorArgb = 0xFF0284C7,
                strokeWidthDp = 5f,
                arrowHeadMode = ArrowHeadMode.END,
                name = "محور الحركة الرئيسي",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            ),
            MapElement(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                layerId = areasLayer.id,
                type = ElementType.CIRCLE,
                tacticalPreset = TacticalPreset.AREA_OF_INTEREST,
                coordinates = listOf(GeoPoint(30.0444, 31.2357)),
                radiusMeters = 1200.0,
                strokeColorArgb = 0xFFD97706,
                fillColorArgb = 0xFFF59E0B,
                fillOpacity = 0.22f,
                lineStyle = LineStyle.DASHED,
                name = "منطقة الاهتمام المركزية",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            ),
            MapElement(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                layerId = symbolsLayer.id,
                type = ElementType.SYMBOL,
                coordinates = listOf(GeoPoint(30.032, 31.222)),
                symbolId = "sym_cmd_hq",
                strokeColorArgb = 0xFF1E40AF,
                name = "مركز القيادة التدريبي",
                designationNumber = "HQ-01",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )

        val project = TacticalProject(
            id = projectId,
            name = "تمرين التخطيط التكتيكي — نموذج",
            locationLabel = "القاهرة الكبرى (30.0444, 31.2357)",
            centerLat = 30.0444,
            centerLng = 31.2357,
            zoomLevel = 12.2,
            bearing = 0.0,
            mapType = MapType.STANDARD,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )

        repository.saveProjectBundle(
            ProjectBundle(project = project, layers = layers, elements = sampleElements)
        )
    }

    suspend fun createNewProject(
        name: String,
        locationLabel: String = "موقع افتراضي",
        centerLat: Double = 30.0444,
        centerLng: Double = 31.2357,
        mapType: MapType = MapType.STANDARD
    ): TacticalProject {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val project = TacticalProject(
            id = id,
            name = name.ifBlank { "مخطط تكتيكي جديد" },
            locationLabel = locationLabel,
            centerLat = centerLat,
            centerLng = centerLng,
            zoomLevel = 12.0,
            bearing = 0.0,
            mapType = mapType,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val layers = LayerManager.createDefaultLayers(id)
        repository.saveProjectBundle(ProjectBundle(project = project, layers = layers, elements = emptyList()))
        return project
    }

    suspend fun saveProject(bundle: ProjectBundle) {
        val updated = bundle.copy(
            project = bundle.project.copy(updatedAtEpochMs = System.currentTimeMillis())
        )
        repository.saveProjectBundle(updated)
    }

    suspend fun saveProjectAs(bundle: ProjectBundle, newName: String): TacticalProject {
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val layerMap = bundle.layers.associate { it.id to UUID.randomUUID().toString() }
        val newProj = bundle.project.copy(
            id = newId,
            name = newName.trim().ifBlank { "${bundle.project.name} (نسخة)" },
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            thumbnailPath = null
        )
        val newLayers = bundle.layers.map {
            it.copy(id = layerMap[it.id] ?: UUID.randomUUID().toString(), projectId = newId)
        }
        val newElements = bundle.elements.map {
            it.copy(
                id = UUID.randomUUID().toString(),
                projectId = newId,
                layerId = layerMap[it.layerId] ?: newLayers.first().id,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        }
        repository.saveProjectBundle(ProjectBundle(project = newProj, layers = newLayers, elements = newElements))
        return newProj
    }

    suspend fun duplicateProject(projectId: String): TacticalProject? =
        repository.duplicateProject(projectId, "(نسخة)")

    suspend fun renameProject(projectId: String, newName: String) =
        repository.renameProject(projectId, newName)

    suspend fun deleteProject(projectId: String) =
        repository.deleteProject(projectId)

    suspend fun saveThumbnail(projectId: String, bitmap: Bitmap): String? {
        return runCatching {
            val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val file = File(dir, "$projectId.jpg")
            val scaled = Bitmap.createScaledBitmap(bitmap, 420, 240, true)
            exporter.saveBitmapToFile(scaled, file, isJpeg = true)
            repository.updateThumbnail(projectId, file.absolutePath)
            file.absolutePath
        }.getOrNull()
    }

    suspend fun importFromFileContent(
        fileName: String,
        bytes: ByteArray,
        targetProjectId: String? = null
    ): TacticalProject {
        val lower = fileName.lowercase()
        val now = System.currentTimeMillis()

        if (lower.endsWith(".tactmap.json") || (lower.endsWith(".json") && bytes.decodeToString().contains("\"schemaVersion\""))) {
            val imported = exporter.importProjectJson(bytes.decodeToString())
            val newId = UUID.randomUUID().toString()
            val layerMap = imported.layers.associate { it.id to UUID.randomUUID().toString() }
            val newProj = imported.project.copy(id = newId, createdAtEpochMs = now, updatedAtEpochMs = now, thumbnailPath = null)
            val newLayers = imported.layers.map { it.copy(id = layerMap[it.id] ?: UUID.randomUUID().toString(), projectId = newId) }
            val newElements = imported.elements.map {
                it.copy(
                    id = UUID.randomUUID().toString(),
                    projectId = newId,
                    layerId = layerMap[it.layerId] ?: newLayers.firstOrNull()?.id.orEmpty()
                )
            }
            repository.saveProjectBundle(ProjectBundle(project = newProj, layers = newLayers, elements = newElements, customSymbols = imported.customSymbols))
            return newProj
        }

        val existingBundle = targetProjectId?.let { repository.getProjectBundle(it) }
        val projectId = existingBundle?.project?.id ?: UUID.randomUUID().toString()
        val layers = existingBundle?.layers ?: LayerManager.createDefaultLayers(projectId)
        val defaultLayerId = layers.first().id

        val parsedElements = when {
            lower.endsWith(".kmz") -> KmlCodec.importFromKmzBytes(bytes, projectId, defaultLayerId)
            lower.endsWith(".kml") -> KmlCodec.importFromKml(bytes.decodeToString(), projectId, defaultLayerId)
            lower.endsWith(".csv") || lower.endsWith(".txt") -> KmlCodec.importPointsFromCsv(bytes.decodeToString(), projectId, defaultLayerId)
            else -> GeoJsonCodec.importFromGeoJson(bytes.decodeToString(), projectId, defaultLayerId)
        }

        val firstCoord = parsedElements.firstOrNull()?.coordinates?.firstOrNull()
        val project = existingBundle?.project?.copy(updatedAtEpochMs = now)
            ?: TacticalProject(
                id = projectId,
                name = fileName.substringBeforeLast('.').ifBlank { "مشروع مستورد" },
                locationLabel = if (firstCoord != null) String.format("%.4f, %.4f", firstCoord.latitude, firstCoord.longitude) else "مستورد",
                centerLat = firstCoord?.latitude ?: 30.0444,
                centerLng = firstCoord?.longitude ?: 31.2357,
                zoomLevel = 12.0,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )

        val mergedElements = (existingBundle?.elements ?: emptyList()) + parsedElements
        repository.saveProjectBundle(ProjectBundle(project = project, layers = layers, elements = mergedElements))
        return project
    }

    suspend fun exportProjectBundleJsonBytes(projectId: String): Pair<String, ByteArray>? {
        val bundle = repository.getProjectBundle(projectId) ?: return null
        val customSymbols = repository.observeCustomSymbols().first()
        val fullBundle = bundle.copy(customSymbols = customSymbols)
        val safeName = fullBundle.project.name
            .replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
            .ifBlank { "tactplan_project" }
        val bytes = exporter.exportProjectJson(fullBundle).toByteArray(Charsets.UTF_8)
        return "$safeName.tactmap.json" to bytes
    }

    suspend fun saveCustomSymbol(symbol: TacticalSymbol) = repository.saveCustomSymbol(symbol)

    suspend fun deleteCustomSymbol(symbolId: String) = repository.deleteCustomSymbol(symbolId)
}
