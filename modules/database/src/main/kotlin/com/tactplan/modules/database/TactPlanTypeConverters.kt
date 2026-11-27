package com.tactplan.modules.database

import androidx.room.TypeConverter
import com.tactplan.core.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TactPlanTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromMapType(value: MapType): String = value.name

    @TypeConverter
    fun toMapType(value: String): MapType = enumValueOf(value)

    @TypeConverter
    fun fromLayerRole(value: LayerRole): String = value.name

    @TypeConverter
    fun toLayerRole(value: String): LayerRole = enumValueOf(value)

    @TypeConverter
    fun fromElementType(value: ElementType): String = value.name

    @TypeConverter
    fun toElementType(value: String): ElementType = enumValueOf(value)

    @TypeConverter
    fun fromTacticalPreset(value: TacticalPreset): String = value.name

    @TypeConverter
    fun toTacticalPreset(value: String): TacticalPreset = enumValueOf(value)

    @TypeConverter
    fun fromLineStyle(value: LineStyle): String = value.name

    @TypeConverter
    fun toLineStyle(value: String): LineStyle = enumValueOf(value)

    @TypeConverter
    fun fromArrowHeadMode(value: ArrowHeadMode): String = value.name

    @TypeConverter
    fun toArrowHeadMode(value: String): ArrowHeadMode = enumValueOf(value)

    @TypeConverter
    fun fromSymbolCategory(value: SymbolCategory): String = value.name

    @TypeConverter
    fun toSymbolCategory(value: String): SymbolCategory = enumValueOf(value)

    @TypeConverter
    fun fromSymbolAffiliation(value: SymbolAffiliation): String = value.name

    @TypeConverter
    fun toSymbolAffiliation(value: String): SymbolAffiliation = enumValueOf(value)

    fun encodePoints(points: List<GeoPoint>): String = json.encodeToString(points)
    fun decodePoints(raw: String): List<GeoPoint> = json.decodeFromString(raw)

    fun encodePrimitives(primitives: List<SymbolPrimitive>): String = json.encodeToString(primitives)
    fun decodePrimitives(raw: String): List<SymbolPrimitive> = json.decodeFromString(raw)
}
