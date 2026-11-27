package com.tactplan.modules.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tactplan.core.model.*
import com.tactplan.modules.map.MapController
import com.tactplan.modules.map.TacticalMapViewport
import com.tactplan.modules.measurement.GeodesicCalculator
import com.tactplan.modules.ui.sheets.*
import com.tactplan.modules.ui.theme.isDarkThemeResolved
import com.tactplan.modules.ui.viewmodel.MapWorkspaceUiState
import com.tactplan.modules.ui.viewmodel.MapWorkspaceViewModel
import java.io.File

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapWorkspaceScreen(
    viewModel: MapWorkspaceViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val driveAuthState by viewModel.driveAuthState.collectAsState()
    val isDark = isDarkThemeResolved(settings.themeMode)
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val mapController = remember { MapController() }
    val snackbarHostState = remember { SnackbarHostState() }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val activity = context.findActivity() ?: return@rememberLauncherForActivityResult
        viewModel.handleGoogleDriveSignInResult(activity, res.data)
    }

    var searchQuery by remember { mutableStateOf("") }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showSymbolLibrary by remember { mutableStateOf(false) }
    var showSymbolEditor by remember { mutableStateOf(false) }
    var showQuickToolsSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showDriveUploadDialog by remember { mutableStateOf(false) }
    var showCoordsDialog by remember { mutableStateOf(false) }
    var showControlPresets by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showMapTypeMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var textPromptValue by remember { mutableStateOf("") }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val project = state.project
    val activeMapType = project?.mapType ?: settings.defaultMapType
    val editingElement = state.elements.firstOrNull { it.id == state.editingElementId }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 1. Main Full-Screen Map + Independent Geographic Drawing Overlay
            if (project != null) {
                TacticalMapViewport(
                    controller = mapController,
                    centerLat = project.centerLat,
                    centerLng = project.centerLng,
                    zoomLevel = project.zoomLevel,
                    bearing = project.bearing,
                    mapType = activeMapType,
                    isDarkTheme = isDark,
                    offlineOnly = settings.offlineOnlyMode,
                    showGridOverlay = settings.showGridOverlay,
                    activeTool = state.activeTool,
                    layers = state.layers,
                    elements = state.elements,
                    customSymbols = state.customSymbols,
                    selectedElementIds = state.selectedElementIds,
                    draftPoints = state.draftPoints,
                    measurementPoints = state.measurementPoints,
                    searchMarker = state.searchMarker,
                    onCameraChanged = { center, zoom, bearing, mpp, _ ->
                        viewModel.onCameraChanged(center, zoom, bearing, mpp)
                    },
                    onTapCoordinate = viewModel::onTapCoordinate,
                    onDrawStrokeStart = viewModel::onDrawStrokeStart,
                    onDrawStrokeMove = viewModel::onDrawStrokeMove,
                    onDrawStrokeEnd = viewModel::onDrawStrokeEnd,
                    onElementTapped = viewModel::onElementTapped,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            // 2. Top Search & Map Controls Bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 6.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            mapController.captureSnapshot { bmp -> viewModel.saveNow(bmp) }
                            onNavigateBack()
                        }) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "رجوع")
                        }
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                if (it.isBlank()) viewModel.clearSearchResults()
                            },
                            placeholder = { Text("ابحث عن مدينة أو إحداثيات...") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { viewModel.searchLocation(searchQuery) }) {
                                    Icon(Icons.Rounded.Search, contentDescription = "بحث")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showCoordsDialog = true }) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "انتقال لإحداثيات")
                        }
                        Box {
                            IconButton(onClick = { showMapTypeMenu = true }) {
                                Icon(Icons.Rounded.Map, contentDescription = "نوع الخريطة")
                            }
                            DropdownMenu(expanded = showMapTypeMenu, onDismissRequest = { showMapTypeMenu = false }) {
                                DropdownMenuItem(text = { Text("خريطة جغرافية") }, onClick = { viewModel.setMapType(MapType.STANDARD); showMapTypeMenu = false })
                                DropdownMenuItem(text = { Text("صور الأقمار الصناعية") }, onClick = { viewModel.setMapType(MapType.SATELLITE); showMapTypeMenu = false })
                                DropdownMenuItem(text = { Text("تضاريس (Terrain)") }, onClick = { viewModel.setMapType(MapType.TERRAIN); showMapTypeMenu = false })
                                DropdownMenuItem(text = { Text("شبكة محلية (Offline)") }, onClick = { viewModel.setMapType(MapType.OFFLINE_GRID); showMapTypeMenu = false })
                            }
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات")
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("حفظ الآن") },
                                    leadingIcon = { Icon(Icons.Rounded.Save, null) },
                                    onClick = {
                                        showMoreMenu = false
                                        mapController.captureSnapshot { bmp -> viewModel.saveNow(bmp) }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("حفظ باسم (Save As)") },
                                    leadingIcon = { Icon(Icons.Rounded.SaveAs, null) },
                                    onClick = { showMoreMenu = false; showSaveAsDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("تصدير (PNG/PDF/GeoJSON/KML)") },
                                    leadingIcon = { Icon(Icons.Rounded.IosShare, null) },
                                    onClick = { showMoreMenu = false; showExportDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("حفظ إلى Google Drive") },
                                    leadingIcon = { Icon(Icons.Rounded.CloudUpload, null) },
                                    onClick = { showMoreMenu = false; showDriveUploadDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (state.multiSelectMode) "إنهاء التحديد المتعدد" else "تحديد متعدد للعناصر") },
                                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                                    onClick = { showMoreMenu = false; viewModel.toggleMultiSelectMode() }
                                )
                            }
                        }
                    }
                }

                // Search dropdown results
                if (state.searchResults.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            state.searchResults.forEach { res ->
                                ListItem(
                                    headlineContent = { Text(res.title) },
                                    supportingContent = { Text(res.subtitle) },
                                    leadingContent = { Icon(Icons.Rounded.Place, null) },
                                    modifier = Modifier.clickable {
                                        mapController.animateTo(res.point, 13.5)
                                        viewModel.setSearchMarker(res.point)
                                        viewModel.clearSearchResults()
                                    }
                                )
                            }
                        }
                    }
                }

                // Live Telemetry HUD: Scale Bar + Coordinates (Tap to Copy) + North Compass
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val displayedPoint = state.inspectedPoint ?: state.currentCenter
                    val formattedCoords = GeodesicCalculator.formatCoordinate(displayedPoint, settings.coordinateFormat)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        modifier = Modifier.clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("coordinates", formattedCoords))
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ الإحداثيات", modifier = Modifier.size(16.dp))
                            Text(formattedCoords, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ScaleBarPill(metersPerPixel = state.metersPerPixel, unit = settings.distanceUnit)
                        FilledTonalIconButton(
                            onClick = { mapController.resetNorth() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Navigation,
                                contentDescription = "الشمال",
                                modifier = Modifier.rotate(-state.currentBearing.toFloat())
                            )
                        }
                    }
                }

                // Active Measurement Readout or Polygon Finish Prompt
                val measureText = viewModel.measurementSummaryText()
                if (measureText != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(measureText, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearMeasurement) { Text("مسح") }
                        }
                    }
                }

                if (state.activeTool in setOf(DrawingTool.POLYGON, DrawingTool.SHADED_AREA) && state.draftPoints.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تم تحديد ${state.draftPoints.size} نقاط على الخريطة", style = MaterialTheme.typography.labelMedium)
                            Row {
                                TextButton(onClick = { viewModel.selectTool(DrawingTool.PAN_SELECT) }) { Text("إلغاء") }
                                Button(onClick = viewModel::finishPolygonDraft) { Text("إنهاء المضلع") }
                            }
                        }
                    }
                }

                // Tactical Control & Movement Graphics Presets Strip
                if (showControlPresets) {
                    TacticalPresetsBar(
                        activePreset = state.activePreset,
                        onSelectPreset = { tool, preset ->
                            viewModel.selectTool(tool, preset)
                            showControlPresets = false
                        }
                    )
                }

                // Multi-Select Group Action Bar
                if (state.selectedElementIds.size > 1 || (state.multiSelectMode && state.selectedElementIds.isNotEmpty())) {
                    MultiSelectActionBar(
                        selectedCount = state.selectedElementIds.size,
                        onMove = viewModel::moveSelectedElements,
                        onColor = viewModel::updateSelectedGroupColor,
                        onDelete = viewModel::deleteSelected
                    )
                }
            }

            // 3. Side Controls: Zoom +/- , Layers Button, Tactical Presets Toggle, Quick Tools FAB
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SmallFloatingActionButton(onClick = { mapController.zoomBy(1.0) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "تكبير")
                }
                SmallFloatingActionButton(onClick = { mapController.zoomBy(-1.0) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "تصغير")
                }
                FloatingActionButton(
                    onClick = { showLayersSheet = true },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = "الطبقات")
                }
                SmallFloatingActionButton(
                    onClick = { showControlPresets = !showControlPresets },
                    containerColor = if (showControlPresets) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Icon(Icons.Rounded.Route, contentDescription = "خطوط السيطرة والحركة")
                }
                FloatingActionButton(
                    onClick = { showQuickToolsSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = "الأدوات السريعة")
                }
            }

            // 4. Adaptive Floating Toolbar (Bottom Bar in Portrait, Left Rail in Landscape)
            FloatingDrawingToolbar(
                state = state,
                isLandscape = isLandscape,
                onSelectTool = { tool ->
                    if (tool == DrawingTool.SYMBOL) showSymbolLibrary = true
                    else viewModel.selectTool(tool)
                },
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onDelete = viewModel::deleteSelected,
                onOpenEditSelected = viewModel::openPropertiesForSelected,
                modifier = Modifier
                    .align(if (isLandscape) Alignment.CenterStart else Alignment.BottomCenter)
                    .padding(10.dp)
            )
        }
    }

    // Bottom Sheets & Dialogs
    if (editingElement != null) {
        ElementPropertiesBottomSheet(
            element = editingElement,
            onUpdate = viewModel::updateElement,
            onMoveNudge = viewModel::moveSelectedElements,
            onScale = viewModel::scaleSelectedElement,
            onRotate = viewModel::rotateSelectedElement,
            onDuplicate = viewModel::duplicateSelected,
            onDelete = viewModel::deleteSelected,
            onDismiss = viewModel::closeElementProperties
        )
    }

    if (showLayersSheet) {
        LayersBottomSheet(
            layers = state.layers,
            activeLayerId = state.activeLayerId,
            onSelectActive = viewModel::setActiveLayer,
            onToggleVisibility = viewModel::toggleLayerVisibility,
            onToggleLock = viewModel::toggleLayerLock,
            onUpdateOpacity = viewModel::updateLayerOpacity,
            onRename = viewModel::renameLayer,
            onMoveOrder = viewModel::moveLayer,
            onDelete = viewModel::deleteLayer,
            onAddLayer = viewModel::addLayer,
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showSymbolLibrary) {
        SymbolLibraryBottomSheet(
            customSymbols = state.customSymbols,
            onSelectSymbol = { sym ->
                viewModel.selectSymbolForPlacement(sym.id)
                showSymbolLibrary = false
            },
            onOpenSymbolEditor = {
                showSymbolLibrary = false
                showSymbolEditor = true
            },
            onDismiss = { showSymbolLibrary = false }
        )
    }

    if (showSymbolEditor) {
        SymbolEditorDialog(
            onSaveSymbol = {
                viewModel.saveCustomSymbol(it)
                showSymbolEditor = false
            },
            onDismiss = { showSymbolEditor = false }
        )
    }

    if (showQuickToolsSheet) {
        QuickToolsBottomSheet(
            onSelectTool = { tool ->
                showQuickToolsSheet = false
                if (tool == DrawingTool.SYMBOL) showSymbolLibrary = true
                else viewModel.selectTool(tool)
            },
            onCaptureMap = {
                showQuickToolsSheet = false
                showExportDialog = true
            },
            onSaveProject = {
                showQuickToolsSheet = false
                mapController.captureSnapshot { bmp -> viewModel.saveNow(bmp) }
            },
            onDismiss = { showQuickToolsSheet = false }
        )
    }

    if (showExportDialog) {
        ExportProjectDialog(
            onSelectFormat = { fmt ->
                showExportDialog = false
                val exportsDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports")
                if (fmt in setOf("PNG", "JPG", "PDF")) {
                    mapController.captureSnapshot { bmp ->
                        viewModel.exportGraphicFormat(
                            format = fmt,
                            baseMapBitmap = bmp,
                            projectPointToScreen = mapController::toScreenLocation,
                            metersPerPixel = state.metersPerPixel,
                            exportsDir = exportsDir,
                            onReady = {}
                        )
                    }
                } else {
                    viewModel.exportTextFormat(fmt, exportsDir) {}
                }
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showDriveUploadDialog) {
        DriveUploadFormatDialog(
            authState = driveAuthState,
            isUploading = state.isDriveUploading,
            onSignInClick = {
                val activity = context.findActivity()
                if (activity != null) {
                    viewModel.startGoogleDriveSignIn(activity) { intentSender ->
                        driveResolutionLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    }
                }
            },
            onSignOutClick = viewModel::signOutGoogleDrive,
            onSelectFormat = { fmt ->
                showDriveUploadDialog = false
                if (fmt in setOf("PNG", "PDF")) {
                    mapController.captureSnapshot { bmp ->
                        viewModel.uploadGraphicFormatToDrive(
                            format = fmt,
                            baseMapBitmap = bmp,
                            projectPointToScreen = mapController::toScreenLocation,
                            metersPerPixel = state.metersPerPixel,
                            cacheDir = context.cacheDir
                        )
                    }
                } else {
                    viewModel.uploadTextFormatToDrive(fmt)
                }
            },
            onDismiss = { showDriveUploadDialog = false }
        )
    }

    state.pendingDriveOverwrite?.let { pending ->
        ConfirmDriveOverwriteDialog(
            fileName = pending.fileName,
            onConfirm = viewModel::confirmDriveOverwrite,
            onDismiss = viewModel::dismissDriveOverwrite
        )
    }

    if (showCoordsDialog) {
        JumpToCoordinatesDialog(
            onJump = { pt ->
                showCoordsDialog = false
                mapController.animateTo(pt, 14.0)
                viewModel.setSearchMarker(pt)
            },
            onDismiss = { showCoordsDialog = false }
        )
    }

    if (showSaveAsDialog) {
        var newName by remember { mutableStateOf("${project?.name ?: "مشروع"} (نسخة)") }
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            title = { Text("حفظ المشروع باسم جديد") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
            confirmButton = {
                Button(onClick = { viewModel.saveAs(newName); showSaveAsDialog = false }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAsDialog = false }) { Text("إلغاء") }
            }
        )
    }

    state.pendingTextPlacementPoint?.let { pt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingText,
            title = { Text("إضافة نص على الخريطة") },
            text = {
                OutlinedTextField(
                    value = textPromptValue,
                    onValueChange = { textPromptValue = it },
                    label = { Text("النص") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTextAnnotation(pt, textPromptValue)
                    textPromptValue = ""
                }) { Text("إضافة") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingText) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun FloatingDrawingToolbar(
    state: MapWorkspaceUiState,
    isLandscape: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDelete: () -> Unit,
    onOpenEditSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tools: List<Triple<DrawingTool, ImageVector, String>> = listOf(
        Triple(DrawingTool.PAN_SELECT, Icons.Rounded.PanTool, "تحديد"),
        Triple(DrawingTool.FREEHAND, Icons.Rounded.Edit, "رسم"),
        Triple(DrawingTool.ARROW, Icons.Rounded.ArrowForward, "سهم"),
        Triple(DrawingTool.STRAIGHT_LINE, Icons.Rounded.Timeline, "خط"),
        Triple(DrawingTool.CURVED_LINE, Icons.Rounded.Gesture, "منحني"),
        Triple(DrawingTool.CIRCLE, Icons.Rounded.RadioButtonUnchecked, "دائرة"),
        Triple(DrawingTool.RECTANGLE, Icons.Rounded.CropSquare, "مستطيل"),
        Triple(DrawingTool.POLYGON, Icons.Rounded.Pentagon, "مضلع"),
        Triple(DrawingTool.SHADED_AREA, Icons.Rounded.Texture, "منطقة"),
        Triple(DrawingTool.POINT, Icons.Rounded.LocationOn, "نقطة"),
        Triple(DrawingTool.TEXT, Icons.Rounded.TextFields, "نص"),
        Triple(DrawingTool.SYMBOL, Icons.Rounded.GpsFixed, "رمز"),
        Triple(DrawingTool.MEASURE_DISTANCE, Icons.Rounded.Straighten, "مسافة"),
        Triple(DrawingTool.MEASURE_AREA, Icons.Rounded.SquareFoot, "مساحة"),
        Triple(DrawingTool.MEASURE_BEARING, Icons.Rounded.Explore, "اتجاه")
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        val content: @Composable () -> Unit = {
            tools.forEach { (tool, icon, label) ->
                val selected = state.activeTool == tool
                ToolButton(
                    icon = icon,
                    label = label,
                    selected = selected,
                    onClick = { onSelectTool(tool) }
                )
            }
            if (state.selectedElementIds.isNotEmpty()) {
                ToolButton(icon = Icons.Rounded.Tune, label = "تعديل", selected = false, onClick = onOpenEditSelected)
            }
            ToolButton(icon = Icons.Rounded.Undo, label = "تراجع", selected = false, enabled = state.canUndo, onClick = onUndo)
            ToolButton(icon = Icons.Rounded.Redo, label = "إعادة", selected = false, enabled = state.canRedo, onClick = onRedo)
            ToolButton(
                icon = Icons.Rounded.DeleteOutline,
                label = "حذف",
                selected = false,
                enabled = state.selectedElementIds.isNotEmpty(),
                onClick = onDelete
            )
        }

        if (isLandscape) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) { content() }
        } else {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) { content() }
        }
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
    }
}

@Composable
private fun ScaleBarPill(metersPerPixel: Double, unit: DistanceUnit) {
    val barMeters = metersPerPixel * 90.0
    val label = GeodesicCalculator.formatDistance(barMeters, unit)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
    }
}

@Composable
private fun TacticalPresetsBar(
    activePreset: TacticalPreset,
    onSelectPreset: (DrawingTool, TacticalPreset) -> Unit
) {
    val presets = listOf(
        Triple("حدود", DrawingTool.STRAIGHT_LINE, TacticalPreset.BOUNDARY_LINE),
        Triple("خط فصل", DrawingTool.STRAIGHT_LINE, TacticalPreset.PHASE_LINE),
        Triple("محور حركة", DrawingTool.ARROW, TacticalPreset.MOVEMENT_AXIS),
        Triple("سهم اتجاه", DrawingTool.ARROW, TacticalPreset.DIRECTION_ARROW),
        Triple("منطقة انتشار", DrawingTool.POLYGON, TacticalPreset.DEPLOYMENT_AREA),
        Triple("منطقة اهتمام", DrawingTool.CIRCLE, TacticalPreset.AREA_OF_INTEREST),
        Triple("مسار", DrawingTool.FREEHAND, TacticalPreset.ROUTE),
        Triple("منطقة محددة", DrawingTool.RECTANGLE, TacticalPreset.DESIGNATED_ZONE)
    )
    Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (title, tool, preset) ->
                FilterChip(
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(tool, preset) },
                    label = { Text(title) }
                )
            }
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onMove: (Double, Double) -> Unit,
    onColor: (Long) -> Unit,
    onDelete: () -> Unit
) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("محدد: $selectedCount", style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = { onMove(0.002, 0.0) }) { Icon(Icons.Rounded.ArrowUpward, "شمال") }
            IconButton(onClick = { onMove(-0.002, 0.0) }) { Icon(Icons.Rounded.ArrowDownward, "جنوب") }
            IconButton(onClick = { onMove(0.0, -0.002) }) { Icon(Icons.Rounded.ArrowBack, "غرب") }
            IconButton(onClick = { onMove(0.0, 0.002) }) { Icon(Icons.Rounded.ArrowForward, "شرق") }
            TacticalColorPalette.take(4).forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .clickable { onColor(argb) }
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, "حذف المجموعة", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickToolsBottomSheet(
    onSelectTool: (DrawingTool) -> Unit,
    onCaptureMap: () -> Unit,
    onSaveProject: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("الأدوات السريعة — Quick Tools", style = MaterialTheme.typography.titleMedium)
            val actions = listOf(
                Triple("📍 إضافة نقطة", Icons.Rounded.LocationOn) { onSelectTool(DrawingTool.POINT) },
                Triple("✏️ رسم خط", Icons.Rounded.Timeline) { onSelectTool(DrawingTool.STRAIGHT_LINE) },
                Triple("➡️ رسم سهم", Icons.Rounded.ArrowForward) { onSelectTool(DrawingTool.ARROW) },
                Triple("⬟ رسم منطقة", Icons.Rounded.Pentagon) { onSelectTool(DrawingTool.POLYGON) },
                Triple("🎯 إضافة رمز", Icons.Rounded.GpsFixed) { onSelectTool(DrawingTool.SYMBOL) },
                Triple("📏 قياس مسافة", Icons.Rounded.Straighten) { onSelectTool(DrawingTool.MEASURE_DISTANCE) },
                Triple("📐 قياس مساحة", Icons.Rounded.SquareFoot) { onSelectTool(DrawingTool.MEASURE_AREA) },
                Triple("🔤 إضافة نص", Icons.Rounded.TextFields) { onSelectTool(DrawingTool.TEXT) },
                Triple("📸 التقاط الخريطة", Icons.Rounded.PhotoCamera) { onCaptureMap() },
                Triple("💾 حفظ المشروع", Icons.Rounded.Save) { onSaveProject() }
            )
            actions.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (label, icon, act) ->
                        FilledTonalButton(
                            onClick = act,
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
