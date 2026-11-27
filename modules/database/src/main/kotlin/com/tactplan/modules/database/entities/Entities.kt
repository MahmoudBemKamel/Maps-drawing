package com.tactplan.modules.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tactplan.core.model.*

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val locationLabel: String,
    val centerLat: Double,
    val centerLng: Double,
    val zoomLevel: Double,
    val bearing: Double,
    val mapType: MapType,
    val thumbnailPath: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "layers",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class LayerEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val role: LayerRole,
    val isVisible: Boolean,
    val isLocked: Boolean,
    val opacity: Float,
    val sortOrder: Int
)

@Entity(
    tableName = "elements",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("layerId")]
)
data class ElementEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val layerId: String,
    val type: ElementType,
    val tacticalPreset: TacticalPreset,
    val coordinatesJson: String,
    val radiusMeters: Double,
    val strokeColorArgb: Long,
    val strokeOpacity: Float,
    val strokeWidthDp: Float,
    val lineStyle: LineStyle,
    val arrowHeadMode: ArrowHeadMode,
    val arrowSizeDp: Float,
    val fillColorArgb: Long,
    val fillOpacity: Float,
    val rotationDegrees: Float,
    val scale: Float,
    val name: String,
    val designationNumber: String,
    val notes: String,
    val textContent: String,
    val textSizeSp: Float,
    val symbolId: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "custom_symbols")
data class CustomSymbolEntity(
    @PrimaryKey val id: String,
    val nameAr: String,
    val nameEn: String,
    val category: SymbolCategory,
    val affiliation: SymbolAffiliation,
    val defaultColorArgb: Long,
    val primitivesJson: String,
    val createdAtEpochMs: Long
)

data class ProjectSummaryRow(
    val id: String,
    val name: String,
    val locationLabel: String,
    val centerLat: Double,
    val centerLng: Double,
    val zoomLevel: Double,
    val bearing: Double,
    val mapType: MapType,
    val thumbnailPath: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val layerCount: Int,
    val elementCount: Int
)
