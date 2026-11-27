package com.tactplan.modules.ui.sheets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tactplan.core.model.*
import com.tactplan.modules.drive.DriveFileItem
import com.tactplan.modules.drive.GoogleDriveAuthState
import com.tactplan.modules.measurement.GeodesicCalculator
import com.tactplan.modules.symbol.BuiltInSymbolCatalog
import com.tactplan.modules.symbol.TacticalSymbolIcon
import com.tactplan.modules.symbol.drawTacticalSymbol
import java.util.UUID

val TacticalColorPalette: List<Long> = listOf(
    0xFF0284C7, // Tactical Blue
    0xFFDC2626, // Red
    0xFF16A34A, // Green
    0xFFD97706, // Amber
    0xFF7C3AED, // Violet
    0xFF0D9488, // Teal
    0xFFEA580C, // Orange
    0xFF0F172A, // Slate Black
    0xFFFFFFFF  // White
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElementPropertiesBottomSheet(
    element: MapElement,
    onUpdate: (MapElement) -> Unit,
    onMoveNudge: (Double, Double) -> Unit,
    onScale: (Float) -> Unit,
    onRotate: (Float) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("خصائص العنصر", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Quick Transform Controls (Move / Rotate / Scale)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("التحريك والتدوير والحجم", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FilledTonalIconButton(onClick = { onMoveNudge(0.001, 0.0) }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "شمال")
                        }
                        FilledTonalIconButton(onClick = { onMoveNudge(-0.001, 0.0) }) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "جنوب")
                        }
                        FilledTonalIconButton(onClick = { onMoveNudge(0.0, -0.001) }) {
                            Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "غرب")
                        }
                        FilledTonalIconButton(onClick = { onMoveNudge(0.0, 0.001) }) {
                            Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "شرق")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        OutlinedButton(onClick = { onRotate(-15f) }) { Text("↺ -15°") }
                        OutlinedButton(onClick = { onRotate(15f) }) { Text("↻ +15°") }
                        OutlinedButton(onClick = { onScale(0.85f) }) { Text("تصغير") }
                        OutlinedButton(onClick = { onScale(1.15f) }) { Text("تكبير") }
                    }
                }
            }

            OutlinedTextField(
                value = element.name,
                onValueChange = { onUpdate(element.copy(name = it)) },
                label = { Text("الاسم / التسمية") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = element.designationNumber,
                    onValueChange = { onUpdate(element.copy(designationNumber = it)) },
                    label = { Text("الرقم / الرمز التعريفي") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (element.type == ElementType.TEXT) {
                    OutlinedTextField(
                        value = element.textContent,
                        onValueChange = { onUpdate(element.copy(textContent = it, name = it)) },
                        label = { Text("النص الظاهر") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = element.notes,
                onValueChange = { onUpdate(element.copy(notes = it)) },
                label = { Text("الملاحظات / الوصف") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Text("لون الخط / الرمز", style = MaterialTheme.typography.labelLarge)
            ColorSwatchRow(
                selectedArgb = element.strokeColorArgb,
                onSelect = { onUpdate(element.copy(strokeColorArgb = it)) }
            )

            Text("الشفافية: ${(element.strokeOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = element.strokeOpacity,
                onValueChange = { onUpdate(element.copy(strokeOpacity = it)) },
                valueRange = 0.1f..1f
            )

            Text("سماكة الخط: ${String.format("%.1f", element.strokeWidthDp)} dp", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = element.strokeWidthDp,
                onValueChange = { onUpdate(element.copy(strokeWidthDp = it)) },
                valueRange = 1f..12f
            )

            Text("نوع الخط", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineStyle.entries.forEach { style ->
                    FilterChip(
                        selected = element.lineStyle == style,
                        onClick = { onUpdate(element.copy(lineStyle = style)) },
                        label = {
                            Text(
                                when (style) {
                                    LineStyle.SOLID -> "متصل"
                                    LineStyle.DASHED -> "متقطع"
                                    LineStyle.DOTTED -> "منقط"
                                }
                            )
                        }
                    )
                }
            }

            if (element.type in setOf(ElementType.POLYLINE, ElementType.CURVE, ElementType.ARROW)) {
                Text("رأس السهم والحجم", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ArrowHeadMode.entries.forEach { mode ->
                        FilterChip(
                            selected = element.arrowHeadMode == mode,
                            onClick = { onUpdate(element.copy(arrowHeadMode = mode)) },
                            label = {
                                Text(
                                    when (mode) {
                                        ArrowHeadMode.NONE -> "بدون"
                                        ArrowHeadMode.START -> "بداية"
                                        ArrowHeadMode.END -> "نهاية"
                                        ArrowHeadMode.BOTH -> "مزدوج"
                                    }
                                )
                            }
                        )
                    }
                }
                Slider(
                    value = element.arrowSizeDp,
                    onValueChange = { onUpdate(element.copy(arrowSizeDp = it)) },
                    valueRange = 8f..32f
                )
            }

            if (element.type in setOf(ElementType.CIRCLE, ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA)) {
                Text("لون التعبئة وشفافية التعبئة (${(element.fillOpacity * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge)
                ColorSwatchRow(
                    selectedArgb = element.fillColorArgb,
                    onSelect = { onUpdate(element.copy(fillColorArgb = it)) }
                )
                Slider(
                    value = element.fillOpacity,
                    onValueChange = { onUpdate(element.copy(fillOpacity = it)) },
                    valueRange = 0f..0.85f
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun ColorSwatchRow(selectedArgb: Long, onSelect: (Long) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TacticalColorPalette.forEach { argb ->
            val selected = argb == selectedArgb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersBottomSheet(
    layers: List<MapLayer>,
    activeLayerId: String?,
    onSelectActive: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onUpdateOpacity: (String, Float) -> Unit,
    onRename: (String, String) -> Unit,
    onMoveOrder: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onAddLayer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newLayerName by remember { mutableStateOf("") }
    var renamingLayer by remember { mutableStateOf<MapLayer?>(null) }
    var renameBuffer by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("نظام الطبقات — Map Layers", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newLayerName,
                    onValueChange = { newLayerName = it },
                    placeholder = { Text("اسم الطبقة الجديدة...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (newLayerName.isNotBlank()) {
                        onAddLayer(newLayerName)
                        newLayerName = ""
                    }
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة")
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(layers.sortedBy { it.sortOrder }, key = { it.id }) { layer ->
                    val isActive = layer.id == activeLayerId
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectActive(layer.id) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isActive) "├── ★ ${layer.name}" else "├── ${layer.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onToggleVisibility(layer.id) }) {
                                    Icon(
                                        if (layer.isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = "إظهار/إخفاء"
                                    )
                                }
                                IconButton(onClick = { onToggleLock(layer.id) }) {
                                    Icon(
                                        if (layer.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = "قفل/فتح"
                                    )
                                }
                                IconButton(onClick = {
                                    renamingLayer = layer
                                    renameBuffer = layer.name
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "تسمية")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("الشفافية ${(layer.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = layer.opacity,
                                    onValueChange = { onUpdateOpacity(layer.id, it) },
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )
                                IconButton(onClick = { onMoveOrder(layer.id, -1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "أعلى")
                                }
                                IconButton(onClick = { onMoveOrder(layer.id, 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "أسفل")
                                }
                                IconButton(onClick = { onDelete(layer.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    renamingLayer?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingLayer = null },
            title = { Text("إعادة تسمية الطبقة") },
            text = {
                OutlinedTextField(
                    value = renameBuffer,
                    onValueChange = { renameBuffer = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.id, renameBuffer)
                    renamingLayer = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { renamingLayer = null }) { Text("إلغاء") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolLibraryBottomSheet(
    customSymbols: List<TacticalSymbol>,
    onSelectSymbol: (TacticalSymbol) -> Unit,
    onOpenSymbolEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<SymbolCategory?>(null) }
    var query by remember { mutableStateOf("") }

    val allSymbols = remember(customSymbols) { customSymbols + BuiltInSymbolCatalog.symbols }
    val filtered = remember(allSymbols, selectedCategory, query) {
        allSymbols.filter { sym ->
            (selectedCategory == null || sym.category == selectedCategory) &&
                (query.isBlank() || sym.nameAr.contains(query, true) || sym.nameEn.contains(query, true))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("مكتبة الرموز التكتيكية", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(onClick = onOpenSymbolEditor) {
                    Icon(Icons.Rounded.Draw, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("إنشاء رمز مخصص")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("بحث في الرموز...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("الكل") }
                )
                SymbolCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(categoryLabelAr(cat)) }
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { sym ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSymbol(sym) }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TacticalSymbolIcon(symbol = sym, modifier = Modifier.size(44.dp))
                            Text(sym.nameAr, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

fun categoryLabelAr(cat: SymbolCategory): String = when (cat) {
    SymbolCategory.POINTS -> "نقاط"
    SymbolCategory.UNITS -> "وحدات"
    SymbolCategory.VEHICLES -> "مركبات"
    SymbolCategory.POSITIONS -> "مواقع"
    SymbolCategory.FACILITIES -> "منشآت"
    SymbolCategory.COMMAND_CENTERS -> "مراكز"
    SymbolCategory.OBSERVATION_POSTS -> "نقاط مراقبة"
    SymbolCategory.ZONES -> "مناطق"
    SymbolCategory.GEOGRAPHIC -> "جغرافية"
    SymbolCategory.CUSTOM -> "رموزي (My Symbols)"
}

@Composable
fun SymbolEditorDialog(
    onSaveSymbol: (TacticalSymbol) -> Unit,
    onDismiss: () -> Unit
) {
    var nameAr by remember { mutableStateOf("") }
    var colorArgb by remember { mutableLongStateOf(0xFF0284C7) }
    var primitives by remember {
        mutableStateOf(
            listOf<SymbolPrimitive>(
                SymbolPrimitive.Rect(20f, 20f, 80f, 80f, 0xFF0284C7, 4f)
            )
        )
    }
    var customText by remember { mutableStateOf("T1") }
    var customSvg by remember { mutableStateOf("M 50 15 L 85 80 L 15 80 Z") }
    var showSvgInput by remember { mutableStateOf(false) }

    val previewSymbol = remember(nameAr, colorArgb, primitives) {
        TacticalSymbol(
            id = "preview",
            nameAr = nameAr.ifBlank { "رمز مخصص" },
            nameEn = "Custom Symbol",
            category = SymbolCategory.CUSTOM,
            affiliation = SymbolAffiliation.CUSTOM,
            defaultColorArgb = colorArgb,
            primitives = primitives,
            isCustom = true
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("محرر الرموز المخصصة — Symbol Editor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = nameAr,
                    onValueChange = { nameAr = it },
                    label = { Text("اسم الرمز") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live 100x100 vector grid preview
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        drawTacticalSymbol(
                            symbol = previewSymbol,
                            center = Offset(size.width / 2f, size.height / 2f),
                            boxSize = size.minDimension
                        )
                    }
                }

                ColorSwatchRow(selectedArgb = colorArgb, onSelect = { colorArgb = it })

                Text("إضافة عناصر الشكل:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(onClick = {
                        primitives = primitives + SymbolPrimitive.Line(15f, 50f, 85f, 50f, colorArgb, 4f)
                    }) { Text("خط") }
                    FilledTonalButton(onClick = {
                        primitives = primitives + SymbolPrimitive.Circle(50f, 50f, 26f, colorArgb, 4f)
                    }) { Text("دائرة") }
                    FilledTonalButton(onClick = {
                        primitives = primitives + SymbolPrimitive.Rect(22f, 26f, 78f, 74f, colorArgb, 4f)
                    }) { Text("مستطيل") }
                    FilledTonalButton(onClick = {
                        primitives = primitives + SymbolPrimitive.Arrow(20f, 75f, 80f, 25f, colorArgb, 4f)
                    }) { Text("سهم") }
                    FilledTonalButton(onClick = { showSvgInput = !showSvgInput }) { Text("SVG") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        label = { Text("نص") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (customText.isNotBlank()) {
                            primitives = primitives + SymbolPrimitive.Text(50f, 58f, customText.take(5), 0.30f, colorArgb)
                        }
                    }) { Text("+ نص") }
                }

                if (showSvgInput) {
                    OutlinedTextField(
                        value = customSvg,
                        onValueChange = { customSvg = it },
                        label = { Text("مسار SVG (0..100)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        if (customSvg.isNotBlank()) {
                            primitives = primitives + SymbolPrimitive.SvgPath(customSvg, 100f, colorArgb, 4f)
                        }
                    }) { Text("إضافة مسار SVG") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { if (primitives.isNotEmpty()) primitives = primitives.dropLast(1) }) {
                        Text("تراجع عن عنصر")
                    }
                    TextButton(onClick = { primitives = emptyList() }) {
                        Text("مسح الكل")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = primitives.isNotEmpty(),
                onClick = {
                    val saved = TacticalSymbol(
                        id = "custom_${UUID.randomUUID()}",
                        nameAr = nameAr.ifBlank { "رمز مخصص" },
                        nameEn = nameAr.ifBlank { "Custom" },
                        category = SymbolCategory.CUSTOM,
                        affiliation = SymbolAffiliation.CUSTOM,
                        defaultColorArgb = colorArgb,
                        primitives = primitives,
                        isCustom = true,
                        createdAtEpochMs = System.currentTimeMillis()
                    )
                    onSaveSymbol(saved)
                }
            ) {
                Text("حفظ في رموزي")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ExportProjectDialog(
    onSelectFormat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val formats = listOf(
        "PNG" to "صورة PNG عالية الدقة (خريطة + طبقات + رموز)",
        "JPG" to "صورة JPG مضغوطة",
        "PDF" to "مستند PDF جاهز للطباعة",
        "GEOJSON" to "ملف GeoJSON قياسي",
        "KML" to "ملف KML متوافق مع أنظمة GIS",
        "KMZ" to "ملف KMZ مضغوط",
        "PROJECT_JSON" to "ملف المشروع الكامل (.tactmap.json)"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تصدير المشروع") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                formats.forEach { (code, label) ->
                    OutlinedButton(
                        onClick = { onSelectFormat(code) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(label, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun JumpToCoordinatesDialog(
    onJump: (GeoPoint) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("30.0444, 31.2357") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الانتقال إلى إحداثيات") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("أدخل Latitude, Longitude أو صيغة DMS:", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = null },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = GeodesicCalculator.parseCoordinateInput(input)
                if (parsed != null) onJump(parsed) else error = "صيغة الإحداثيات غير صحيحة"
            }) { Text("انتقال") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun GoogleSignInButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "تسجيل الدخول بحساب Google"
) {
    Surface(
        onClick = { if (!isLoading) onClick() },
        enabled = !isLoading,
        shape = RoundedCornerShape(24.dp),
        color = Color.White,
        contentColor = Color(0xFF1F1F1F),
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF747775)),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFF4285F4)
                )
            } else {
                GoogleLogoMark(modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF1F1F1F)
            )
        }
    }
}

@Composable
private fun GoogleLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.21f
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)

        // Red arc (top)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -145f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow arc (left)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green arc (bottom)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 40f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue arc (right) + crossbar
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width - inset * 0.4f, size.height * 0.50f),
            strokeWidth = stroke
        )
    }
}

@Composable
fun ConfirmDriveDeleteDialog(
    file: DriveFileItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("تأكيد الحذف من Google Drive") },
        text = {
            Text(
                "هل أنت متأكد من حذف الملف «${file.name}» من Google Drive؟ لا يمكن التراجع عن هذا الإجراء بعد التنفيذ."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("حذف نهائيًا")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ConfirmDriveOverwriteDialog(
    fileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("تأكيد تحديث ملف موجود") },
        text = {
            Text(
                "يوجد ملف باسم «$fileName» مسبقًا في Google Drive. هل تريد استبدال محتواه بالنسخة الحالية؟"
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("تأكيد التحديث")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun DriveUploadFormatDialog(
    authState: GoogleDriveAuthState,
    isUploading: Boolean,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSelectFormat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val formats = listOf(
        "PROJECT_JSON" to "حفظ المشروع الكامل (.tactmap.json)",
        "GEOJSON" to "رفع طبقات GeoJSON",
        "KML" to "رفع ملف KML",
        "KMZ" to "رفع ملف KMZ مضغوط",
        "PNG" to "رفع لقطة الخريطة مع الرسومات (PNG)",
        "PDF" to "رفع تقرير الخريطة (PDF)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الحفظ إلى Google Drive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!authState.isSignedIn) {
                    Text(
                        "سجّل الدخول بحساب Google لمنح التطبيق إذن حفظ وتحديث ملفات المشاريع في Google Drive.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    GoogleSignInButton(
                        isLoading = authState.isAuthorizing,
                        onClick = onSignInClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    authState.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(authState.userDisplayName ?: "حساب Google", style = MaterialTheme.typography.labelLarge)
                                authState.userEmail?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = onSignOutClick) { Text("خروج") }
                        }
                    }

                    if (isUploading) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("جاري الرفع إلى Google Drive...")
                        }
                    } else {
                        formats.forEach { (code, label) ->
                            OutlinedButton(
                                onClick = { onSelectFormat(code) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(label, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

