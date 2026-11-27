package com.tactplan.modules.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tactplan.core.model.*
import com.tactplan.modules.drive.DriveFileItem
import com.tactplan.modules.drive.GoogleDriveAuthState
import com.tactplan.modules.drive.GoogleDriveClient
import com.tactplan.modules.symbol.BuiltInSymbolCatalog
import com.tactplan.modules.symbol.TacticalSymbolIcon
import com.tactplan.modules.ui.sheets.ConfirmDriveDeleteDialog
import com.tactplan.modules.ui.sheets.ConfirmDriveOverwriteDialog
import com.tactplan.modules.ui.sheets.GoogleSignInButton
import com.tactplan.modules.ui.sheets.SymbolEditorDialog
import com.tactplan.modules.ui.sheets.categoryLabelAr
import com.tactplan.modules.ui.viewmodel.DriveBrowserUiState
import com.tactplan.modules.ui.viewmodel.HomeViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeTab {
    PROJECTS,
    SYMBOLS,
    DRIVE,
    IMPORT,
    SETTINGS
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenProject: (String) -> Unit
) {
    val summaries by viewModel.projectSummaries.collectAsState()
    val customSymbols by viewModel.customSymbols.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val driveAuthState by viewModel.driveAuthState.collectAsState()
    val driveUiState by viewModel.driveUiState.collectAsState()

    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(HomeTab.PROJECTS) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showSymbolEditor by remember { mutableStateOf(false) }
    var showUploadToDrivePicker by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<TacticalProject?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.geojson"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                viewModel.importProjectBytes(fileName, bytes, onOpenProject)
            }
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val activity = context.findActivity() ?: return@rememberLauncherForActivityResult
        viewModel.handleGoogleDriveSignInResult(activity, res.data)
    }

    val triggerDriveSignIn: () -> Unit = {
        val activity = context.findActivity()
        if (activity != null) {
            viewModel.startGoogleDriveSignIn(activity) { intentSender ->
                driveResolutionLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("TactPlan", fontWeight = FontWeight.Bold)
                        Text(
                            "منصة المخططات التكتيكية وتحليل الخرائط",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (summaries.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { onOpenProject(summaries.first().project.id) },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("فتح السابق")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (activeTab == HomeTab.PROJECTS) {
                ExtendedFloatingActionButton(
                    onClick = { showNewProjectDialog = true },
                    icon = { Icon(Icons.Rounded.AddLocationAlt, contentDescription = null) },
                    text = { Text("مشروع جديد") }
                )
            } else if (activeTab == HomeTab.SYMBOLS) {
                ExtendedFloatingActionButton(
                    onClick = { showSymbolEditor = true },
                    icon = { Icon(Icons.Rounded.Draw, contentDescription = null) },
                    text = { Text("إنشاء رمز") }
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == HomeTab.PROJECTS,
                    onClick = { activeTab = HomeTab.PROJECTS },
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    label = { Text("المشاريع") }
                )
                NavigationBarItem(
                    selected = activeTab == HomeTab.SYMBOLS,
                    onClick = { activeTab = HomeTab.SYMBOLS },
                    icon = { Icon(Icons.Rounded.Interests, contentDescription = null) },
                    label = { Text("الرموز") }
                )
                NavigationBarItem(
                    selected = activeTab == HomeTab.DRIVE,
                    onClick = { activeTab = HomeTab.DRIVE },
                    icon = { Icon(Icons.Rounded.CloudSync, contentDescription = null) },
                    label = { Text("Drive") }
                )
                NavigationBarItem(
                    selected = activeTab == HomeTab.IMPORT,
                    onClick = { activeTab = HomeTab.IMPORT },
                    icon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                    label = { Text("استيراد") }
                )
                NavigationBarItem(
                    selected = activeTab == HomeTab.SETTINGS,
                    onClick = { activeTab = HomeTab.SETTINGS },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("الإعدادات") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (activeTab) {
                HomeTab.PROJECTS -> ProjectsHomeTab(
                    summaries = summaries,
                    searchQuery = searchQuery,
                    onSearchChange = viewModel::updateSearchQuery,
                    onNewProject = { showNewProjectDialog = true },
                    onOpenPrevious = { summaries.firstOrNull()?.let { onOpenProject(it.project.id) } },
                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                    onOpenSymbols = { activeTab = HomeTab.SYMBOLS },
                    onOpenDrive = { activeTab = HomeTab.DRIVE },
                    onOpenSettings = { activeTab = HomeTab.SETTINGS },
                    onOpenProject = onOpenProject,
                    onRename = { renameTarget = it },
                    onDuplicate = { viewModel.duplicateProject(it) },
                    onDelete = { viewModel.deleteProject(it) }
                )

                HomeTab.SYMBOLS -> SymbolsLibraryHomeTab(
                    customSymbols = customSymbols,
                    onOpenEditor = { showSymbolEditor = true },
                    onDeleteCustom = { viewModel.deleteCustomSymbol(it) }
                )

                HomeTab.DRIVE -> GoogleDriveHomeTab(
                    authState = driveAuthState,
                    driveState = driveUiState,
                    onSignIn = triggerDriveSignIn,
                    onSignOut = viewModel::signOutGoogleDrive,
                    onRefresh = viewModel::refreshDriveFiles,
                    onSearchChange = viewModel::updateDriveSearch,
                    onToggleOnlyTactical = viewModel::toggleDriveOnlyTactical,
                    onImportFile = { file -> viewModel.importFileFromDrive(file, onOpenProject) },
                    onRequestDeleteFile = viewModel::requestDeleteFromDrive,
                    onOpenUploadPicker = { showUploadToDrivePicker = true }
                )

                HomeTab.IMPORT -> ImportHomeTab(
                    onPickFile = { importLauncher.launch(arrayOf("*/*")) },
                    onImportSampleCsv = { csvText ->
                        viewModel.importProjectBytes("coordinates_import.csv", csvText.toByteArray(), onOpenProject)
                    }
                )

                HomeTab.SETTINGS -> SettingsTab(
                    settings = settings,
                    onUpdateSettings = viewModel::updateSettings
                )
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            defaultMapType = settings.defaultMapType,
            onCreate = { name, lat, lng, mapType ->
                showNewProjectDialog = false
                viewModel.createProject(name, lat, lng, mapType, onOpenProject)
            },
            onDismiss = { showNewProjectDialog = false }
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

    if (showUploadToDrivePicker) {
        AlertDialog(
            onDismissRequest = { showUploadToDrivePicker = false },
            title = { Text("اختر مشروعًا لرفعه إلى Google Drive") },
            text = {
                if (summaries.isEmpty()) {
                    Text("لا توجد مشاريع محفوظة محليًا حالياً.")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(summaries, key = { it.project.id }) { summary ->
                            OutlinedButton(
                                onClick = {
                                    showUploadToDrivePicker = false
                                    viewModel.requestUploadProjectToDrive(summary.project.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(summary.project.name, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUploadToDrivePicker = false }) { Text("إغلاق") }
            }
        )
    }

    driveUiState.pendingDeleteFile?.let { fileToDelete ->
        ConfirmDriveDeleteDialog(
            file = fileToDelete,
            onConfirm = viewModel::confirmDeleteFromDrive,
            onDismiss = viewModel::dismissDeleteFromDrive
        )
    }

    driveUiState.pendingOverwrite?.let { pending ->
        ConfirmDriveOverwriteDialog(
            fileName = pending.fileName,
            onConfirm = viewModel::confirmOverwriteOnDrive,
            onDismiss = viewModel::dismissOverwriteOnDrive
        )
    }

    renameTarget?.let { proj ->
        var buffer by remember(proj.id) { mutableStateOf(proj.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("إعادة تسمية المشروع") },
            text = {
                OutlinedTextField(value = buffer, onValueChange = { buffer = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameProject(proj.id, buffer)
                    renameTarget = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ProjectsHomeTab(
    summaries: List<ProjectSummary>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNewProject: () -> Unit,
    onOpenPrevious: () -> Unit,
    onImport: () -> Unit,
    onOpenSymbols: () -> Unit,
    onOpenDrive: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRename: (TacticalProject) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val filtered = remember(summaries, searchQuery) {
        if (searchQuery.isBlank()) summaries
        else summaries.filter {
            it.project.name.contains(searchQuery, true) || it.project.locationLabel.contains(searchQuery, true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp)
    ) {
        item {
            // Quick-start launcher grid matching Home Screen specification
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionTile(
                    title = "مشروع جديد",
                    icon = Icons.Rounded.AddCircleOutline,
                    onClick = onNewProject,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "فتح مشروع سابق",
                    icon = Icons.Rounded.History,
                    onClick = onOpenPrevious,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "استيراد مشروع",
                    icon = Icons.Rounded.FileUpload,
                    onClick = onImport,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionTile(
                    title = "مكتبة الرموز",
                    icon = Icons.Rounded.Interests,
                    onClick = onOpenSymbols,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Google Drive",
                    icon = Icons.Rounded.CloudSync,
                    onClick = onOpenDrive,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "الإعدادات",
                    icon = Icons.Rounded.Tune,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("ابحث في المشاريع المحفوظة...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text(
                "المشاريع المحفوظة محليًا (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (filtered.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(40.dp))
                        Text("لا توجد مشاريع مطابقة", style = MaterialTheme.typography.titleSmall)
                        Button(onClick = onNewProject) { Text("إنشاء مشروع جديد") }
                    }
                }
            }
        } else {
            items(filtered, key = { it.project.id }) { item ->
                ProjectCard(
                    summary = item,
                    onClick = { onOpenProject(item.project.id) },
                    onRename = { onRename(item.project) },
                    onDuplicate = { onDuplicate(item.project.id) },
                    onDelete = { onDelete(item.project.id) }
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = 76.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProjectCard(
    summary: ProjectSummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val proj = summary.project
    val dateFormatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }
    var menuExpanded by remember { mutableStateOf(false) }

    val thumbnailBitmap = remember(proj.thumbnailPath) {
        proj.thumbnailPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path) else null
        }
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnailBitmap != null) {
                    Image(
                        bitmap = thumbnailBitmap.asImageBitmap(),
                        contentDescription = proj.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.Terrain,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(proj.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "الموقع: ${proj.locationLabel.ifBlank { String.format("%.4f, %.4f", proj.centerLat, proj.centerLng) }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "الطبقات: ${summary.layerCount}  •  العناصر: ${summary.elementCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "الإنشاء: ${dateFormatter.format(Date(proj.createdAtEpochMs))} | التعديل: ${dateFormatter.format(Date(proj.updatedAtEpochMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات المشروع")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("إعادة تسمية") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("نسخ المشروع") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        onClick = { menuExpanded = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("حذف") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun SymbolsLibraryHomeTab(
    customSymbols: List<TacticalSymbol>,
    onOpenEditor: () -> Unit,
    onDeleteCustom: (String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    val all = remember(customSymbols) { customSymbols + BuiltInSymbolCatalog.symbols }
    val filtered = remember(all, selectedCategory) {
        if (selectedCategory == null) all else all.filter { it.category == selectedCategory }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("مكتبة الرموز التكتيكية (${filtered.size})", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(onClick = onOpenEditor) { Text("محرر الرموز") }
        }

        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("الكل") }
                )
            }
            items(SymbolCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(categoryLabelAr(cat)) }
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            items(filtered, key = { it.id }) { sym ->
                Card {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TacticalSymbolIcon(symbol = sym, modifier = Modifier.size(48.dp))
                        Text(sym.nameAr, style = MaterialTheme.typography.labelMedium, maxLines = 2)
                        if (sym.isCustom) {
                            TextButton(onClick = { onDeleteCustom(sym.id) }) {
                                Text("حذف", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportHomeTab(
    onPickFile: () -> Unit,
    onImportSampleCsv: (String) -> Unit
) {
    var coordsPaste by remember { mutableStateOf("30.0444, 31.2357, نقطة البداية\n30.0620, 31.2580, نقطة المراقبة 1") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("استيراد البيانات والمشاريع", style = MaterialTheme.typography.titleMedium)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("استيراد ملف GeoJSON / KML / KMZ / JSON", style = MaterialTheme.typography.titleSmall)
                Text(
                    "جميع الملفات تُستورد وتُعالج محليًا على الجهاز دون رفعها إلى أي خادم خارجي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("اختيار ملف من الجهاز")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("استيراد نقاط بإحداثيات (Latitude, Longitude, Name)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = coordsPaste,
                    onValueChange = { coordsPaste = it },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = { onImportSampleCsv(coordsPaste) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("تحويل الإحداثيات إلى مشروع خريطة")
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("إعدادات التطبيق", style = MaterialTheme.typography.titleLarge)

        Text("المظهر (Theme)", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                    label = {
                        Text(
                            when (mode) {
                                ThemeMode.SYSTEM -> "النظام"
                                ThemeMode.LIGHT -> "فاتح"
                                ThemeMode.DARK -> "داكن"
                            }
                        )
                    }
                )
            }
        }

        Text("صيغة الإحداثيات", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoordinateFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = settings.coordinateFormat == fmt,
                    onClick = { onUpdateSettings { it.copy(coordinateFormat = fmt) } },
                    label = {
                        Text(
                            when (fmt) {
                                CoordinateFormat.DECIMAL -> "عشرية"
                                CoordinateFormat.DMS -> "درجات DMS"
                                CoordinateFormat.MGRS_GRID -> "شبكة UTM"
                            }
                        )
                    }
                )
            }
        }

        Text("وحدة القياس", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DistanceUnit.entries.forEach { unit ->
                FilterChip(
                    selected = settings.distanceUnit == unit,
                    onClick = { onUpdateSettings { it.copy(distanceUnit = unit) } },
                    label = {
                        Text(
                            when (unit) {
                                DistanceUnit.METRIC -> "متري (م / كم)"
                                DistanceUnit.IMPERIAL -> "إمبراطوري (mi)"
                                DistanceUnit.NAUTICAL -> "بحري (NM)"
                            }
                        )
                    }
                )
            }
        }

        HorizontalDivider()

        SwitchRow(
            title = "الحفظ التلقائي (Auto Save)",
            subtitle = "حفظ كل تعديل محليًا في قاعدة بيانات Room",
            checked = settings.autoSaveEnabled,
            onCheckedChange = { checked -> onUpdateSettings { it.copy(autoSaveEnabled = checked) } }
        )

        SwitchRow(
            title = "العمل بدون إنترنت بالكامل (Offline-Only)",
            subtitle = "تعطيل استدعاء خرائط الشبكة واستخدام شبكة التخطيط المحلية",
            checked = settings.offlineOnlyMode,
            onCheckedChange = { checked -> onUpdateSettings { it.copy(offlineOnlyMode = checked) } }
        )

        SwitchRow(
            title = "تفعيل البحث الشبكي الاختياري",
            subtitle = "البحث عن أماكن عبر الإنترنت فقط عند تعطيل وضع Offline-Only",
            checked = settings.onlineSearchEnabled,
            onCheckedChange = { checked -> onUpdateSettings { it.copy(onlineSearchEnabled = checked) } }
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("الأمان والخصوصية", style = MaterialTheme.typography.titleSmall)
                Text(
                    "جميع المشاريع والرسومات والإحداثيات والرموز محفوظة محليًا على جهازك فقط. التطبيق مصمم لأغراض التخطيط الجغرافي والمحاكاة والتعليم.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NewProjectDialog(
    defaultMapType: MapType,
    onCreate: (name: String, lat: Double, lng: Double, mapType: MapType) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("مخطط ميداني جديد") }
    var latText by remember { mutableStateOf("30.0444") }
    var lngText by remember { mutableStateOf("31.2357") }
    var mapType by remember { mutableStateOf(defaultMapType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء مشروع جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المشروع") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("نوع الخريطة الافتراضي", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapType.entries.forEach { type ->
                        FilterChip(
                            selected = mapType == type,
                            onClick = { mapType = type },
                            label = {
                                Text(
                                    when (type) {
                                        MapType.STANDARD -> "جغرافية"
                                        MapType.SATELLITE -> "أقمار"
                                        MapType.TERRAIN -> "تضاريس"
                                        MapType.OFFLINE_GRID -> "أوفلاين"
                                    }
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val lat = latText.toDoubleOrNull()?.coerceIn(-85.0, 85.0) ?: 30.0444
                val lng = lngText.toDoubleOrNull()?.coerceIn(-180.0, 180.0) ?: 31.2357
                onCreate(name, lat, lng, mapType)
            }) { Text("إنشاء وفتح الخريطة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun GoogleDriveHomeTab(
    authState: GoogleDriveAuthState,
    driveState: DriveBrowserUiState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleOnlyTactical: (Boolean) -> Unit,
    onImportFile: (DriveFileItem) -> Unit,
    onRequestDeleteFile: (DriveFileItem) -> Unit,
    onOpenUploadPicker: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("مزامنة Google Drive", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        if (!authState.isSignedIn) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.CloudQueue,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("اتصل بـ Google Drive", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "بعد تسجيل الدخول ومنح الإذن، يمكنك تصفح واستيراد ملفات الخرائط (.tactmap.json وGeoJSON وKML وKMZ) أو رفع مشاريعك ونسخها احتياطياً على حسابك في Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GoogleSignInButton(
                        isLoading = authState.isAuthorizing,
                        onClick = onSignIn,
                        modifier = Modifier.fillMaxWidth()
                    )
                    authState.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            return
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(authState.userDisplayName ?: "حساب Google", style = MaterialTheme.typography.titleSmall)
                    authState.userEmail?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    authState.storageUsageLabel?.let {
                        Text("المساحة المستخدمة: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onSignOut) { Text("تسجيل الخروج") }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenUploadPicker, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("رفع مشروع محلي")
            }
            FilledTonalButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                Spacer(Modifier.width(4.dp))
                Text("تحديث")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = driveState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("بحث في ملفات Drive...") },
                trailingIcon = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Search, contentDescription = "بحث")
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = driveState.onlyTacticalFiles,
                onClick = { onToggleOnlyTactical(!driveState.onlyTacticalFiles) },
                label = { Text(if (driveState.onlyTacticalFiles) "ملفات الخرائط" else "كل الملفات") }
            )
        }

        if (driveState.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (driveState.files.isEmpty() && !driveState.isLoading) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.FolderOff, contentDescription = null, modifier = Modifier.size(36.dp))
                    Text("لا توجد ملفات مطابقة في Google Drive", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(driveState.files, key = { it.id }) { file ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sizeLabel = GoogleDriveClient.formatBytes(file.size)
                                val timeLabel = file.modifiedTime?.take(10).orEmpty()
                                Text(
                                    listOfNotNull(sizeLabel.takeIf { it.isNotBlank() }, timeLabel.takeIf { it.isNotBlank() })
                                        .joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(onClick = { onImportFile(file) }) {
                                Text("استيراد")
                            }
                            IconButton(onClick = { onRequestDeleteFile(file) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف من Drive", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

