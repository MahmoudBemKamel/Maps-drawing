package com.tactplan.modules.measurement

import com.tactplan.core.model.CoordinateFormat
import com.tactplan.core.model.DistanceUnit
import com.tactplan.core.model.GeoPoint
import kotlin.math.*

object GeodesicCalculator {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        val c = 2.0 * asin(min(1.0, sqrt(h)))
        return EARTH_RADIUS_METERS * c
    }

    fun segmentLengthsMeters(points: List<GeoPoint>): List<Double> {
        if (points.size < 2) return emptyList()
        return points.zipWithNext { a, b -> distanceMeters(a, b) }
    }

    fun polylineLengthMeters(points: List<GeoPoint>): Double =
        segmentLengthsMeters(points).sum()

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun reverseBearingDegrees(bearing: Double): Double = (bearing + 180.0) % 360.0

    fun destinationPoint(origin: GeoPoint, distanceMeters: Double, bearingDegrees: Double): GeoPoint {
        val angularDist = distanceMeters / EARTH_RADIUS_METERS
        val brng = Math.toRadians(bearingDegrees)
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)

        val lat2 = asin(
            sin(lat1) * cos(angularDist) +
                cos(lat1) * sin(angularDist) * cos(brng)
        )
        val lon2 = lon1 + atan2(
            sin(brng) * sin(angularDist) * cos(lat1),
            cos(angularDist) - sin(lat1) * sin(lat2)
        )
        val normLon = ((Math.toDegrees(lon2) + 540.0) % 360.0) - 180.0
        return GeoPoint(Math.toDegrees(lat2), normLon)
    }

    fun polygonAreaSquareMeters(vertices: List<GeoPoint>): Double {
        if (vertices.size < 3) return 0.0
        var total = 0.0
        val count = vertices.size
        for (i in 0 until count) {
            val p1 = vertices[i]
            val p2 = vertices[(i + 1) % count]
            val lon1 = Math.toRadians(p1.longitude)
            val lon2 = Math.toRadians(p2.longitude)
            val lat1 = Math.toRadians(p1.latitude)
            val lat2 = Math.toRadians(p2.latitude)
            total += (lon2 - lon1) * (2.0 + sin(lat1) + sin(lat2))
        }
        return abs(total * EARTH_RADIUS_METERS * EARTH_RADIUS_METERS / 2.0)
    }

    fun circleAreaSquareMeters(radiusMeters: Double): Double =
        PI * radiusMeters * radiusMeters

    fun polygonPerimeterMeters(vertices: List<GeoPoint>): Double {
        if (vertices.size < 2) return 0.0
        return polylineLengthMeters(vertices) + distanceMeters(vertices.last(), vertices.first())
    }

    fun formatDistance(meters: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.METRIC -> {
                if (meters >= 1000.0) String.format("%.2f كم", meters / 1000.0)
                else String.format("%.1f م", meters)
            }
            DistanceUnit.IMPERIAL -> {
                val feet = meters * 3.28084
                if (feet >= 5280.0) String.format("%.2f mi", feet / 5280.0)
                else String.format("%.0f ft", feet)
            }
            DistanceUnit.NAUTICAL -> {
                val nm = meters / 1852.0
                String.format("%.2f NM", nm)
            }
        }
    }

    fun formatArea(sqMeters: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.METRIC -> {
                when {
                    sqMeters >= 1_000_000.0 -> String.format("%.2f كم²", sqMeters / 1_000_000.0)
                    sqMeters >= 10_000.0 -> String.format("%.2f هكتار", sqMeters / 10_000.0)
                    else -> String.format("%.0f م²", sqMeters)
                }
            }
            DistanceUnit.IMPERIAL -> {
                val sqMiles = sqMeters / 2_589_988.11
                if (sqMiles >= 0.1) String.format("%.2f mi²", sqMiles)
                else String.format("%.2f acres", sqMeters / 4046.856)
            }
            DistanceUnit.NAUTICAL -> {
                val sqNm = sqMeters / (1852.0 * 1852.0)
                String.format("%.3f NM²", sqNm)
            }
        }
    }

    fun cardinalDirectionAr(bearingDeg: Double): String {
        val dirs = arrayOf("شمال", "شمال شرق", "شرق", "جنوب شرق", "جنوب", "جنوب غرب", "غرب", "شمال غرب")
        val idx = ((bearingDeg + 22.5) / 45.0).toInt() % 8
        return dirs[idx]
    }

    fun formatCoordinate(point: GeoPoint, format: CoordinateFormat): String {
        return when (format) {
            CoordinateFormat.DECIMAL ->
                String.format("%.5f, %.5f", point.latitude, point.longitude)
            CoordinateFormat.DMS ->
                "${toDms(point.latitude, isLat = true)}  ${toDms(point.longitude, isLat = false)}"
            CoordinateFormat.MGRS_GRID -> {
                val zone = ((point.longitude + 180.0) / 6.0).toInt() + 1
                val band = if (point.latitude >= 0) "N" else "S"
                String.format("UTM %02d%s %.4f / %.4f", zone, band, point.latitude, point.longitude)
            }
        }
    }

    fun toDms(decimal: Double, isLat: Boolean): String {
        val hemi = if (isLat) {
            if (decimal >= 0) "N" else "S"
        } else {
            if (decimal >= 0) "E" else "W"
        }
        val absVal = abs(decimal)
        val degrees = absVal.toInt()
        val minutesFull = (absVal - degrees) * 60.0
        val minutes = minutesFull.toInt()
        val seconds = (minutesFull - minutes) * 60.0
        return String.format("%d°%02d'%04.1f\"%s", degrees, minutes, seconds, hemi)
    }

    fun parseCoordinateInput(raw: String): GeoPoint? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Decimal format: "30.0444, 31.2357" or "30.0444 31.2357"
        val decimalRegex = Regex("""^(-?\d+(?:\.\d+)?)\s*[,;\s]\s*(-?\d+(?:\.\d+)?)$""")
        decimalRegex.matchEntire(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return null
            val lng = m.groupValues[2].toDoubleOrNull() ?: return null
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                return GeoPoint(lat, lng)
            }
        }

        // DMS format: e.g. 30°02'40"N 31°14'08"E
        val dmsRegex = Regex(
            """(\d{1,3})[°\s]+(\d{1,2})['′\s]+(\d{1,2}(?:\.\d+)?)["″\s]*([NSns])[\s,;]+(\d{1,3})[°\s]+(\d{1,2})['′\s]+(\d{1,2}(?:\.\d+)?)["″\s]*([EWew])"""
        )
        dmsRegex.find(trimmed)?.let { m ->
            val latDeg = m.groupValues[1].toDouble()
            val latMin = m.groupValues[2].toDouble()
            val latSec = m.groupValues[3].toDouble()
            val latH = m.groupValues[4].uppercase()
            val lngDeg = m.groupValues[5].toDouble()
            val lngMin = m.groupValues[6].toDouble()
            val lngSec = m.groupValues[7].toDouble()
            val lngH = m.groupValues[8].uppercase()
            var lat = latDeg + latMin / 60.0 + latSec / 3600.0
            if (latH == "S") lat = -lat
            var lng = lngDeg + lngMin / 60.0 + lngSec / 3600.0
            if (lngH == "W") lng = -lng
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                return GeoPoint(lat, lng)
            }
        }
        return null
    }
}
