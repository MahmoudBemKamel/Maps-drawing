package com.tactplan.modules.ui.viewmodel

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PointF
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tactplan.core.model.*
import com.tactplan.modules.database.SettingsRepository
import com.tactplan.modules.drawing.TacticalGeometryEngine
import com.tactplan.modules.drawing.UndoRedoManager
import com.tactplan.modules.drive.*
import com.tactplan.modules.export.GeoJsonCodec
import com.tactplan.modules.export.KmlCodec
import com.tactplan.modules.export.ProjectExporter
import com.tactplan.modules.layer.LayerManager
import com.tactplan.modules.map.MapSearchEngine
import com.tactplan.modules.map.SearchLocationResult
import com.tactplan.modules.measurement.GeodesicCalculator
import com.tactplan.modules.project.ProjectUseCases
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class MapWorkspaceUiState(
    val project: TacticalProject? = null,
    val layers: List<MapLayer> = emptyList(),
    val elements: List<MapElement> = emptyList(),
    val customSymbols: List<TacticalSymbol> = emptyList(),
    val activeLayerId: String? = null,
    val activeTool: DrawingTool = DrawingTool.PAN_SELECT,
    val activePreset: TacticalPreset = TacticalPreset.NONE,
    val activeSymbolId: String = "sym_pt_waypoint",
    val selectedElementIds: Set<String> = emptySet(),
    val multiSelectMode: Boolean = false,
    val draftPoints: List<GeoPoint> = emptyList(),
    val measurementPoints: List<GeoPoint> = emptyList(),
    val inspectedPoint: GeoPoint? = null,
    val searchMarker: GeoPoint? = null,
    val searchResults: List<SearchLocationResult> = emptyList(),
    val currentCenter: GeoPoint = GeoPoint(30.0444, 31.2357),
    val currentZoom: Double = 12.0,
    val currentBearing: Double = 0.0,
    val metersPerPixel: Double = 10.0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isDirty: Boolean = false,
    val pendingTextPlacementPoint: GeoPoint? = null,
    val editingElementId: String? = null,
    val isDriveUploading: Boolean = false,
    val pendingDriveOverwrite: PendingDriveOverwrite? = null,
    val statusMessage: String? = null
)

class MapWorkspaceViewModel(
    private val projectId: String,
    private val projectUseCases: ProjectUseCases,
    private val settingsRepository: SettingsRepository,
    private val exporter: ProjectExporter,
    private val driveAuthManager: GoogleDriveAuthManager
) : ViewModel() {

    val driveAuthState: StateFlow<GoogleDriveAuthState> = driveAuthManager.authState

    private val undoRedo = UndoRedoManager()
    private var autoSaveJob: Job? = null
    private var initializedFromDb = false

    private val _uiState = MutableStateFlow(MapWorkspaceUiState())
    val uiState: StateFlow<MapWorkspaceUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    init {
        viewModelScope.launch {
            projectUseCases.observeBundle(projectId).collect { bundle ->
                if (bundle != null && !initializedFromDb) {
                    initializedFromDb = true
                    _uiState.update { state ->
                        state.copy(
                            project = bundle.project,
                            layers = bundle.layers.sortedBy { it.sortOrder },
                            elements = bundle.elements,
                            activeLayerId = bundle.layers.firstOrNull()?.id,
                            currentCenter = GeoPoint(bundle.project.centerLat, bundle.project.centerLng),
                            currentZoom = bundle.project.zoomLevel,
                            currentBearing = bundle.project.bearing
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            projectUseCases.observeCustomSymbols().collect { syms ->
                _uiState.update { it.copy(customSymbols = syms) }
            }
        }
    }

    fun selectTool(tool: DrawingTool, preset: TacticalPreset = TacticalPreset.NONE) {
        _uiState.update {
            it.copy(
                activeTool = tool,
                activePreset = preset,
                draftPoints = emptyList(),
                measurementPoints = if (tool.name.startsWith("MEASURE")) emptyList() else it.measurementPoints
            )
        }
    }

    fun selectSymbolForPlacement(symbolId: String) {
        _uiState.update {
            it.copy(
                activeSymbolId = symbolId,
                activeTool = DrawingTool.SYMBOL,
                draftPoints = emptyList()
            )
        }
    }

    fun toggleMultiSelectMode() {
        _uiState.update {
            it.copy(
                multiSelectMode = !it.multiSelectMode,
                selectedElementIds = if (it.multiSelectMode) emptySet() else it.selectedElementIds
            )
        }
    }

    fun onCameraChanged(center: GeoPoint, zoom: Double, bearing: Double, metersPerPixel: Double) {
        _uiState.update { state ->
            state.copy(
                currentCenter = center,
                currentZoom = zoom,
                currentBearing = bearing,
                metersPerPixel = metersPerPixel,
                project = state.project?.copy(
                    centerLat = center.latitude,
                    centerLng = center.longitude,
                    zoomLevel = zoom,
                    bearing = bearing
                )
            )
        }
    }

    fun setMapType(mapType: MapType) {
        _uiState.update { state ->
            state.copy(
                project = state.project?.copy(mapType = mapType),
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun onDrawStrokeStart(point: GeoPoint) {
        _uiState.update { it.copy(draftPoints = listOf(point)) }
    }

    fun onDrawStrokeMove(point: GeoPoint) {
        val tool = _uiState.value.activeTool
        _uiState.update { state ->
            val updated = when (tool) {
                DrawingTool.FREEHAND, DrawingTool.CURVED_LINE -> state.draftPoints + point
                DrawingTool.STRAIGHT_LINE, DrawingTool.ARROW, DrawingTool.CIRCLE, DrawingTool.RECTANGLE -> {
                    val first = state.draftPoints.firstOrNull() ?: point
                    listOf(first, point)
                }
                else -> state.draftPoints
            }
            state.copy(draftPoints = updated)
        }
    }

    fun onDrawStrokeEnd() {
        val state = _uiState.value
        val pts = state.draftPoints
        if (pts.size < 2) {
            _uiState.update { it.copy(draftPoints = emptyList()) }
            return
        }
        commitDrawnElement(state.activeTool, state.activePreset, pts)
    }

    fun onTapCoordinate(point: GeoPoint) {
        val state = _uiState.value
        when (state.activeTool) {
            DrawingTool.PAN_SELECT -> {
                _uiState.update {
                    it.copy(
                        selectedElementIds = emptySet(),
                        editingElementId = null,
                        inspectedPoint = point
                    )
                }
            }
            DrawingTool.POINT -> {
                commitDrawnElement(DrawingTool.POINT, state.activePreset, listOf(point))
            }
            DrawingTool.TEXT -> {
                _uiState.update { it.copy(pendingTextPlacementPoint = point) }
            }
            DrawingTool.SYMBOL -> {
                placeSymbolAt(point, state.activeSymbolId)
            }
            DrawingTool.POLYGON, DrawingTool.SHADED_AREA -> {
                _uiState.update { it.copy(draftPoints = it.draftPoints + point) }
            }
            DrawingTool.MEASURE_DISTANCE, DrawingTool.MEASURE_AREA -> {
                _uiState.update { it.copy(measurementPoints = it.measurementPoints + point) }
            }
            DrawingTool.MEASURE_BEARING -> {
                val next = if (state.measurementPoints.size >= 2) listOf(point) else state.measurementPoints + point
                _uiState.update { it.copy(measurementPoints = next) }
            }
            DrawingTool.COORDINATE_INSPECT -> {
                _uiState.update { it.copy(inspectedPoint = point) }
            }
            else -> Unit
        }
    }

    fun finishPolygonDraft() {
        val state = _uiState.value
        if (state.draftPoints.size >= 3) {
            commitDrawnElement(state.activeTool, state.activePreset, state.draftPoints)
        } else {
            _uiState.update { it.copy(draftPoints = emptyList(), statusMessage = "أضف 3 نقاط على الأقل للمضلع") }
        }
    }

    fun clearMeasurement() {
        _uiState.update { it.copy(measurementPoints = emptyList()) }
    }

    fun addTextAnnotation(point: GeoPoint, text: String) {
        if (text.isBlank()) {
            _uiState.update { it.copy(pendingTextPlacementPoint = null) }
            return
        }
        val state = _uiState.value
        val project = state.project ?: return
        val targetLayer = LayerManager.resolveTargetLayer(state.layers, state.activeLayerId, ElementType.TEXT)
        if (targetLayer == null) {
            _uiState.update { it.copy(pendingTextPlacementPoint = null, statusMessage = "الطبقة مقفلة") }
            return
        }
        val now = System.currentTimeMillis()
        val elem = MapElement(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            layerId = targetLayer.id,
            type = ElementType.TEXT,
            coordinates = listOf(point),
            strokeColorArgb = 0xFFFFFFFF,
            textContent = text.trim(),
            name = text.trim(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        pushNewElement(elem, openProperties = false)
        _uiState.update { it.copy(pendingTextPlacementPoint = null) }
    }

    fun dismissPendingText() {
        _uiState.update { it.copy(pendingTextPlacementPoint = null) }
    }

    private fun placeSymbolAt(point: GeoPoint, symbolId: String) {
        val state = _uiState.value
        val project = state.project ?: return
        val targetLayer = LayerManager.resolveTargetLayer(state.layers, state.activeLayerId, ElementType.SYMBOL)
        if (targetLayer == null) {
            _uiState.update { it.copy(statusMessage = "طبقة الرموز مقفلة") }
            return
        }
        val sym = com.tactplan.modules.symbol.BuiltInSymbolCatalog.findById(symbolId, state.customSymbols)
        val now = System.currentTimeMillis()
        val elem = MapElement(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            layerId = targetLayer.id,
            type = ElementType.SYMBOL,
            coordinates = listOf(point),
            symbolId = symbolId,
            strokeColorArgb = sym?.defaultColorArgb ?: 0xFF0284C7,
            name = sym?.nameAr ?: "رمز",
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        pushNewElement(elem, openProperties = true)
    }

    private fun commitDrawnElement(tool: DrawingTool, preset: TacticalPreset, points: List<GeoPoint>) {
        val state = _uiState.value
        val project = state.project ?: return
        val draftElementType = when (tool) {
            DrawingTool.POINT -> ElementType.POINT
            DrawingTool.CIRCLE -> ElementType.CIRCLE
            DrawingTool.RECTANGLE -> ElementType.RECTANGLE
            DrawingTool.POLYGON -> ElementType.POLYGON
            DrawingTool.SHADED_AREA -> ElementType.SHADED_AREA
            DrawingTool.ARROW -> ElementType.ARROW
            DrawingTool.CURVED_LINE -> ElementType.CURVE
            else -> ElementType.POLYLINE
        }
        val layer = LayerManager.resolveTargetLayer(state.layers, state.activeLayerId, draftElementType, preset)
        if (layer == null) {
            _uiState.update { it.copy(draftPoints = emptyList(), statusMessage = "جميع الطبقات المستهدفة مقفلة") }
            return
        }
        val elem = TacticalGeometryEngine.createFromPreset(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            layerId = layer.id,
            tool = tool,
            preset = preset,
            points = points,
            nowMs = System.currentTimeMillis()
        )
        pushNewElement(elem, openProperties = true)
    }

    private fun pushNewElement(element: MapElement, openProperties: Boolean) {
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        _uiState.update {
            it.copy(
                elements = prev + element,
                draftPoints = emptyList(),
                selectedElementIds = setOf(element.id),
                editingElementId = if (openProperties) element.id else null,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun onElementTapped(element: MapElement) {
        val layer = _uiState.value.layers.firstOrNull { it.id == element.layerId }
        if (layer?.isLocked == true) {
            _uiState.update { it.copy(statusMessage = "العنصر في طبقة مقفلة (${layer.name})") }
            return
        }
        _uiState.update { state ->
            if (state.multiSelectMode) {
                val next = if (element.id in state.selectedElementIds) {
                    state.selectedElementIds - element.id
                } else {
                    state.selectedElementIds + element.id
                }
                state.copy(selectedElementIds = next, editingElementId = null)
            } else {
                state.copy(selectedElementIds = setOf(element.id), editingElementId = element.id)
            }
        }
    }

    fun openPropertiesForSelected() {
        val id = _uiState.value.selectedElementIds.firstOrNull() ?: return
        _uiState.update { it.copy(editingElementId = id) }
    }

    fun closeElementProperties() {
        _uiState.update { it.copy(editingElementId = null) }
    }

    fun updateElement(updated: MapElement) {
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val next = prev.map { if (it.id == updated.id) updated.copy(updatedAtEpochMs = System.currentTimeMillis()) else it }
        _uiState.update {
            it.copy(
                elements = next,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun moveSelectedElements(deltaLat: Double, deltaLng: Double) {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val now = System.currentTimeMillis()
        val next = prev.map { el ->
            if (el.id in selected) TacticalGeometryEngine.translateElement(el, deltaLat, deltaLng, now) else el
        }
        _uiState.update {
            it.copy(elements = next, canUndo = undoRedo.canUndo, canRedo = undoRedo.canRedo, isDirty = true)
        }
        scheduleAutoSave()
    }

    fun scaleSelectedElement(factor: Float) {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val now = System.currentTimeMillis()
        val next = prev.map { el ->
            if (el.id in selected) TacticalGeometryEngine.scaleElement(el, factor, now) else el
        }
        _uiState.update {
            it.copy(elements = next, canUndo = undoRedo.canUndo, canRedo = undoRedo.canRedo, isDirty = true)
        }
        scheduleAutoSave()
    }

    fun rotateSelectedElement(deltaDegrees: Float) {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val now = System.currentTimeMillis()
        val next = prev.map { el ->
            if (el.id in selected) TacticalGeometryEngine.rotateElement(el, deltaDegrees, now) else el
        }
        _uiState.update {
            it.copy(elements = next, canUndo = undoRedo.canUndo, canRedo = undoRedo.canRedo, isDirty = true)
        }
        scheduleAutoSave()
    }

    fun updateSelectedGroupColor(colorArgb: Long) {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val now = System.currentTimeMillis()
        val next = prev.map { el ->
            if (el.id in selected) el.copy(strokeColorArgb = colorArgb, fillColorArgb = colorArgb, updatedAtEpochMs = now) else el
        }
        _uiState.update {
            it.copy(elements = next, canUndo = undoRedo.canUndo, canRedo = undoRedo.canRedo, isDirty = true)
        }
        scheduleAutoSave()
    }

    fun duplicateSelected() {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        val now = System.currentTimeMillis()
        val clones = prev.filter { it.id in selected }.map { el ->
            TacticalGeometryEngine.translateElement(
                el.copy(id = UUID.randomUUID().toString(), name = if (el.name.isBlank()) "" else "${el.name} (نسخة)"),
                deltaLat = 0.002,
                deltaLng = 0.002,
                nowMs = now
            )
        }
        _uiState.update {
            it.copy(
                elements = prev + clones,
                selectedElementIds = clones.map { c -> c.id }.toSet(),
                editingElementId = clones.firstOrNull()?.id,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun deleteSelected() {
        val selected = _uiState.value.selectedElementIds
        if (selected.isEmpty()) return
        val prev = _uiState.value.elements
        undoRedo.recordSnapshot(prev)
        _uiState.update {
            it.copy(
                elements = prev.filterNot { el -> el.id in selected },
                selectedElementIds = emptySet(),
                editingElementId = null,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun undo() {
        val restored = undoRedo.undo(_uiState.value.elements) ?: return
        _uiState.update {
            it.copy(
                elements = restored,
                selectedElementIds = emptySet(),
                editingElementId = null,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun redo() {
        val restored = undoRedo.redo(_uiState.value.elements) ?: return
        _uiState.update {
            it.copy(
                elements = restored,
                selectedElementIds = emptySet(),
                editingElementId = null,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    // --- Layer Operations ---
    fun setActiveLayer(layerId: String) {
        _uiState.update { it.copy(activeLayerId = layerId) }
    }

    fun toggleLayerVisibility(layerId: String) {
        _uiState.update { it.copy(layers = LayerManager.toggleVisibility(it.layers, layerId), isDirty = true) }
        scheduleAutoSave()
    }

    fun toggleLayerLock(layerId: String) {
        _uiState.update { it.copy(layers = LayerManager.toggleLock(it.layers, layerId), isDirty = true) }
        scheduleAutoSave()
    }

    fun updateLayerOpacity(layerId: String, opacity: Float) {
        _uiState.update { it.copy(layers = LayerManager.updateOpacity(it.layers, layerId, opacity), isDirty = true) }
        scheduleAutoSave()
    }

    fun renameLayer(layerId: String, newName: String) {
        _uiState.update { it.copy(layers = LayerManager.renameLayer(it.layers, layerId, newName), isDirty = true) }
        scheduleAutoSave()
    }

    fun moveLayer(layerId: String, delta: Int) {
        _uiState.update { it.copy(layers = LayerManager.moveLayer(it.layers, layerId, delta), isDirty = true) }
        scheduleAutoSave()
    }

    fun addLayer(name: String) {
        val project = _uiState.value.project ?: return
        val nextOrder = (_uiState.value.layers.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val created = MapLayer(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            name = name.trim().ifBlank { "طبقة جديدة" },
            role = LayerRole.CUSTOM,
            sortOrder = nextOrder
        )
        _uiState.update {
            it.copy(
                layers = it.layers + created,
                activeLayerId = created.id,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    fun deleteLayer(layerId: String) {
        val currentLayers = _uiState.value.layers
        if (currentLayers.size <= 1) {
            _uiState.update { it.copy(statusMessage = "يجب الإبقاء على طبقة واحدة على الأقل") }
            return
        }
        val remaining = currentLayers.filterNot { it.id == layerId }.mapIndexed { i, l -> l.copy(sortOrder = i) }
        val fallbackId = remaining.first().id
        val reassignedElements = _uiState.value.elements.map { el ->
            if (el.layerId == layerId) el.copy(layerId = fallbackId) else el
        }
        _uiState.update {
            it.copy(
                layers = remaining,
                elements = reassignedElements,
                activeLayerId = if (it.activeLayerId == layerId) fallbackId else it.activeLayerId,
                isDirty = true
            )
        }
        scheduleAutoSave()
    }

    // --- Search ---
    fun searchLocation(query: String) {
        viewModelScope.launch {
            val allowOnline = settings.value.onlineSearchEnabled && !settings.value.offlineOnlyMode
            val results = MapSearchEngine.search(query, allowOnline)
            _uiState.update {
                it.copy(
                    searchResults = results,
                    statusMessage = if (results.isEmpty()) "لم يتم العثور على نتائج" else null
                )
            }
        }
    }

    fun clearSearchResults() {
        _uiState.update { it.copy(searchResults = emptyList()) }
    }

    fun setSearchMarker(point: GeoPoint?) {
        _uiState.update { it.copy(searchMarker = point) }
    }

    // --- Custom Symbol ---
    fun saveCustomSymbol(symbol: TacticalSymbol) {
        viewModelScope.launch {
            projectUseCases.saveCustomSymbol(symbol)
            _uiState.update { it.copy(activeSymbolId = symbol.id, activeTool = DrawingTool.SYMBOL, statusMessage = "تم حفظ الرمز المخصص") }
        }
    }

    // --- Save & Export ---
    fun saveNow(snapshotBitmap: Bitmap? = null) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            projectUseCases.saveProject(ProjectBundle(project = project, layers = state.layers, elements = state.elements))
            if (snapshotBitmap != null) {
                projectUseCases.saveThumbnail(project.id, snapshotBitmap)
            }
            _uiState.update { it.copy(isDirty = false, statusMessage = "تم حفظ المشروع محليًا") }
        }
    }

    fun saveAs(newName: String) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            projectUseCases.saveProjectAs(ProjectBundle(project = project, layers = state.layers, elements = state.elements), newName)
            _uiState.update { it.copy(statusMessage = "تم الحفظ باسم: $newName") }
        }
    }

    fun exportTextFormat(format: String, exportsDir: File, onReady: (File) -> Unit) {
        val state = _uiState.value
        val project = state.project ?: return
        val bundle = ProjectBundle(project = project, layers = state.layers, elements = state.elements, customSymbols = state.customSymbols)
        viewModelScope.launch {
            exportsDir.mkdirs()
            val safeName = project.name.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
            val file = when (format) {
                "GEOJSON" -> File(exportsDir, "$safeName.geojson").apply { writeText(GeoJsonCodec.exportToGeoJson(bundle)) }
                "KML" -> File(exportsDir, "$safeName.kml").apply { writeText(KmlCodec.exportToKml(bundle)) }
                "KMZ" -> File(exportsDir, "$safeName.kmz").apply { writeBytes(KmlCodec.exportToKmzBytes(bundle)) }
                else -> File(exportsDir, "$safeName.tactmap.json").apply { writeText(exporter.exportProjectJson(bundle)) }
            }
            _uiState.update { it.copy(statusMessage = "تم التصدير إلى ${file.name}") }
            onReady(file)
        }
    }

    fun exportGraphicFormat(
        format: String,
        baseMapBitmap: Bitmap,
        projectPointToScreen: (GeoPoint) -> PointF?,
        metersPerPixel: Double,
        exportsDir: File,
        onReady: (File) -> Unit
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        val bundle = ProjectBundle(project = project, layers = state.layers, elements = state.elements, customSymbols = state.customSymbols)
        viewModelScope.launch {
            val composite = exporter.compositeMapWithOverlays(baseMapBitmap, bundle, projectPointToScreen, metersPerPixel)
            val safeName = project.name.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
            val file = when (format) {
                "JPG" -> exporter.saveBitmapToFile(composite, File(exportsDir, "$safeName.jpg"), isJpeg = true)
                "PDF" -> exporter.exportToPdf(composite, bundle, File(exportsDir, "$safeName.pdf"))
                else -> exporter.saveBitmapToFile(composite, File(exportsDir, "$safeName.png"), isJpeg = false)
            }
            _uiState.update { it.copy(statusMessage = "تم حفظ الملف: ${file.name}") }
            onReady(file)
        }
    }

    // --- Google Drive Upload & Auth ---

    fun startGoogleDriveSignIn(
        activity: Activity,
        onNeedsResolution: (android.content.IntentSender) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = driveAuthManager.requestAuthorization(activity)) {
                is DriveAuthorizationOutcome.Authorized -> {
                    _uiState.update { it.copy(statusMessage = "تم تسجيل الدخول إلى Google Drive") }
                }
                is DriveAuthorizationOutcome.NeedsResolution -> onNeedsResolution(outcome.intentSender)
                is DriveAuthorizationOutcome.Failed -> {
                    _uiState.update { it.copy(statusMessage = outcome.message) }
                }
            }
        }
    }

    fun handleGoogleDriveSignInResult(activity: Activity, data: Intent?) {
        viewModelScope.launch {
            val ok = driveAuthManager.handleResolutionResult(activity, data)
            if (ok) {
                _uiState.update { it.copy(statusMessage = "تم الاتصال بـ Google Drive") }
            }
        }
    }

    fun signOutGoogleDrive() {
        viewModelScope.launch {
            driveAuthManager.signOut()
            _uiState.update { it.copy(statusMessage = "تم تسجيل الخروج من Google Drive") }
        }
    }

    fun uploadTextFormatToDrive(format: String) {
        val token = driveAuthManager.getAccessToken()
        if (token == null) {
            _uiState.update { it.copy(statusMessage = "يرجى تسجيل الدخول بحساب Google أولاً") }
            return
        }
        val state = _uiState.value
        val project = state.project ?: return
        val bundle = ProjectBundle(project = project, layers = state.layers, elements = state.elements, customSymbols = state.customSymbols)
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_").ifBlank { "tactplan_project" }
        val (fileName, mimeType, bytes) = when (format) {
            "GEOJSON" -> Triple("$safeName.geojson", "application/geo+json", GeoJsonCodec.exportToGeoJson(bundle).toByteArray())
            "KML" -> Triple("$safeName.kml", "application/vnd.google-earth.kml+xml", KmlCodec.exportToKml(bundle).toByteArray())
            "KMZ" -> Triple("$safeName.kmz", "application/vnd.google-earth.kmz", KmlCodec.exportToKmzBytes(bundle))
            else -> Triple("$safeName.tactmap.json", "application/json", exporter.exportProjectJson(bundle).toByteArray())
        }
        performOrConfirmDriveUpload(token, fileName, mimeType, bytes)
    }

    fun uploadGraphicFormatToDrive(
        format: String,
        baseMapBitmap: Bitmap,
        projectPointToScreen: (GeoPoint) -> PointF?,
        metersPerPixel: Double,
        cacheDir: File
    ) {
        val token = driveAuthManager.getAccessToken()
        if (token == null) {
            _uiState.update { it.copy(statusMessage = "يرجى تسجيل الدخول بحساب Google أولاً") }
            return
        }
        val state = _uiState.value
        val project = state.project ?: return
        val bundle = ProjectBundle(project = project, layers = state.layers, elements = state.elements, customSymbols = state.customSymbols)
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_").ifBlank { "tactplan_project" }

        viewModelScope.launch {
            _uiState.update { it.copy(isDriveUploading = true) }
            runCatching {
                val composite = exporter.compositeMapWithOverlays(baseMapBitmap, bundle, projectPointToScreen, metersPerPixel)
                if (format == "PDF") {
                    val tempFile = File(cacheDir, "drive_tmp_$safeName.pdf")
                    exporter.exportToPdf(composite, bundle, tempFile)
                    val bytes = tempFile.readBytes()
                    tempFile.delete()
                    Triple("$safeName.pdf", "application/pdf", bytes)
                } else {
                    val out = ByteArrayOutputStream()
                    composite.compress(Bitmap.CompressFormat.PNG, 95, out)
                    Triple("$safeName.png", "image/png", out.toByteArray())
                }
            }.onSuccess { (fileName, mimeType, bytes) ->
                performOrConfirmDriveUpload(token, fileName, mimeType, bytes)
            }.onFailure { err ->
                _uiState.update { it.copy(isDriveUploading = false, statusMessage = err.localizedMessage ?: "تعذر تجهيز الملف للرفع") }
            }
        }
    }

    private fun performOrConfirmDriveUpload(
        token: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDriveUploading = true) }
            runCatching {
                val existing = GoogleDriveClient.findExistingFileByName(token, fileName)
                if (existing != null) {
                    _uiState.update {
                        it.copy(
                            isDriveUploading = false,
                            pendingDriveOverwrite = PendingDriveOverwrite(
                                existingFile = existing,
                                fileName = fileName,
                                mimeType = mimeType,
                                contentBytes = bytes
                            )
                        )
                    }
                } else {
                    GoogleDriveClient.createFile(
                        accessToken = token,
                        name = fileName,
                        mimeType = mimeType,
                        contentBytes = bytes,
                        description = "TactPlan Export"
                    )
                    _uiState.update {
                        it.copy(isDriveUploading = false, statusMessage = "تم رفع $fileName إلى Google Drive")
                    }
                }
            }.onFailure { err ->
                if (err is GoogleDriveApiException && err.statusCode == 401) {
                    driveAuthManager.markTokenExpired(err.message)
                }
                _uiState.update {
                    it.copy(isDriveUploading = false, statusMessage = err.localizedMessage ?: "تعذر الرفع إلى Google Drive")
                }
            }
        }
    }

    fun confirmDriveOverwrite() {
        val pending = _uiState.value.pendingDriveOverwrite ?: return
        val token = driveAuthManager.getAccessToken() ?: return
        _uiState.update { it.copy(pendingDriveOverwrite = null, isDriveUploading = true) }
        viewModelScope.launch {
            runCatching {
                GoogleDriveClient.updateFileContent(
                    accessToken = token,
                    fileId = pending.existingFile.id,
                    name = pending.fileName,
                    mimeType = pending.mimeType,
                    contentBytes = pending.contentBytes
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(isDriveUploading = false, statusMessage = "تم تحديث ${pending.fileName} على Google Drive")
                }
            }.onFailure { err ->
                if (err is GoogleDriveApiException && err.statusCode == 401) {
                    driveAuthManager.markTokenExpired(err.message)
                }
                _uiState.update {
                    it.copy(isDriveUploading = false, statusMessage = err.localizedMessage ?: "تعذر تحديث الملف على Google Drive")
                }
            }
        }
    }

    fun dismissDriveOverwrite() {
        _uiState.update { it.copy(pendingDriveOverwrite = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun scheduleAutoSave() {
        if (!settings.value.autoSaveEnabled) return
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(settings.value.autoSaveIntervalSec.coerceIn(2, 30) * 1000L)
            val state = _uiState.value
            val project = state.project ?: return@launch
            projectUseCases.saveProject(ProjectBundle(project = project, layers = state.layers, elements = state.elements))
            _uiState.update { it.copy(isDirty = false) }
        }
    }

    fun measurementSummaryText(): String? {
        val state = _uiState.value
        val pts = state.measurementPoints
        val unit = settings.value.distanceUnit
        return when (state.activeTool) {
            DrawingTool.MEASURE_DISTANCE -> {
                if (pts.size < 2) "انقر لإضافة نقاط قياس المسافة (${pts.size})"
                else {
                    val total = GeodesicCalculator.polylineLengthMeters(pts)
                    "المسافة الإجمالية: ${GeodesicCalculator.formatDistance(total, unit)} (${pts.size} نقاط)"
                }
            }
            DrawingTool.MEASURE_AREA -> {
                if (pts.size < 3) "انقر لوضع 3 نقاط على الأقل لحساب المساحة (${pts.size})"
                else {
                    val area = GeodesicCalculator.polygonAreaSquareMeters(pts)
                    val perim = GeodesicCalculator.polygonPerimeterMeters(pts)
                    "المساحة: ${GeodesicCalculator.formatArea(area, unit)} | المحيط: ${GeodesicCalculator.formatDistance(perim, unit)}"
                }
            }
            DrawingTool.MEASURE_BEARING -> {
                if (pts.size < 2) "حدد نقطتين لحساب الاتجاه والزاوية (${pts.size}/2)"
                else {
                    val brg = GeodesicCalculator.bearingDegrees(pts[0], pts[1])
                    val rev = GeodesicCalculator.reverseBearingDegrees(brg)
                    val dist = GeodesicCalculator.distanceMeters(pts[0], pts[1])
                    String.format(
                        "الاتجاه: %.1f° (%s) | العكسي: %.1f° | %s",
                        brg,
                        GeodesicCalculator.cardinalDirectionAr(brg),
                        rev,
                        GeodesicCalculator.formatDistance(dist, unit)
                    )
                }
            }
            else -> null
        }
    }
}
