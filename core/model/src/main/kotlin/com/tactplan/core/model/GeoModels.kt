package com.tactplan.core.model

import kotlinx.serialization.Serializable

@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double? = null
)

@Serializable
data class GeoBoundingBox(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double
) {
    fun contains(point: GeoPoint): Boolean =
        point.latitude in south..north && point.longitude in west..east

    fun intersects(other: GeoBoundingBox): Boolean =
        north >= other.south && south <= other.north && east >= other.west && west <= other.east

    companion object {
        fun fromPoints(points: List<GeoPoint>): GeoBoundingBox? {
            if (points.isEmpty()) return null
            var minLat = Double.POSITIVE_INFINITY
            var maxLat = Double.NEGATIVE_INFINITY
            var minLng = Double.POSITIVE_INFINITY
            var maxLng = Double.NEGATIVE_INFINITY
            for (p in points) {
                if (p.latitude < minLat) minLat = p.latitude
                if (p.latitude > maxLat) maxLat = p.latitude
                if (p.longitude < minLng) minLng = p.longitude
                if (p.longitude > maxLng) maxLng = p.longitude
            }
            return GeoBoundingBox(maxLat, minLat, maxLng, minLng)
        }
    }
}

@Serializable
enum class MapType {
    STANDARD,
    SATELLITE,
    TERRAIN,
    OFFLINE_GRID
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class CoordinateFormat {
    DECIMAL,
    DMS,
    MGRS_GRID
}

@Serializable
enum class DistanceUnit {
    METRIC,
    IMPERIAL,
    NAUTICAL
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL,
    val distanceUnit: DistanceUnit = DistanceUnit.METRIC,
    val defaultMapType: MapType = MapType.STANDARD,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 5,
    val onlineSearchEnabled: Boolean = false,
    val offlineOnlyMode: Boolean = true,
    val showGridOverlay: Boolean = true
)
