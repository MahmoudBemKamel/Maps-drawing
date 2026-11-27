package com.tactplan.modules.export

import com.tactplan.core.model.*
import com.tactplan.modules.measurement.GeodesicCalculator
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.util.UUID

object GeoJsonCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun exportToGeoJson(bundle: ProjectBundle): String {
        val visibleLayers = bundle.layers.filter { it.isVisible }.associateBy { it.id }
        val features = bundle.elements.mapNotNull { el ->
            val layer = visibleLayers[el.layerId] ?: return@mapNotNull null
            buildFeatureJson(el, layer)
        }
        val root = buildJsonObject {
            put("type", "FeatureCollection")
            put("name", bundle.project.name)
            putJsonObject("tactplan_meta") {
                put("projectId", bundle.project.id)
                put("centerLat", bundle.project.centerLat)
                put("centerLng", bundle.project.centerLng)
                put("zoomLevel", bundle.project.zoomLevel)
            }
            put("features", JsonArray(features))
        }
        return json.encodeToString(root)
    }

    private fun buildFeatureJson(el: MapElement, layer: MapLayer): JsonObject {
        val geometry = when (el.type) {
            ElementType.POINT, ElementType.TEXT, ElementType.SYMBOL -> {
                val p = el.coordinates.firstOrNull() ?: GeoPoint(0.0, 0.0)
                buildJsonObject {
                    put("type", "Point")
                    putJsonArray("coordinates") {
                        add(p.longitude)
                        add(p.latitude)
                    }
                }
            }
            ElementType.CIRCLE -> {
                val center = el.coordinates.firstOrNull() ?: GeoPoint(0.0, 0.0)
                val ring = approximateCircleRing(center, el.radiusMeters.coerceAtLeast(10.0), 36)
                buildJsonObject {
                    put("type", "Polygon")
                    putJsonArray("coordinates") {
                        addJsonArray {
                            ring.forEach { pt ->
                                addJsonArray { add(pt.longitude); add(pt.latitude) }
                            }
                        }
                    }
                }
            }
            ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA -> {
                val closed = if (el.coordinates.size >= 3) {
                    el.coordinates + el.coordinates.first()
                } else el.coordinates
                buildJsonObject {
                    put("type", "Polygon")
                    putJsonArray("coordinates") {
                        addJsonArray {
                            closed.forEach { pt ->
                                addJsonArray { add(pt.longitude); add(pt.latitude) }
                            }
                        }
                    }
                }
            }
            else -> {
                buildJsonObject {
                    put("type", "LineString")
                    putJsonArray("coordinates") {
                        el.coordinates.forEach { pt ->
                            addJsonArray { add(pt.longitude); add(pt.latitude) }
                        }
                    }
                }
            }
        }

        return buildJsonObject {
            put("type", "Feature")
            put("id", el.id)
            put("geometry", geometry)
            putJsonObject("properties") {
                put("name", el.name)
                put("notes", el.notes)
                put("designation", el.designationNumber)
                put("textContent", el.textContent)
                put("elementType", el.type.name)
                put("tacticalPreset", el.tacticalPreset.name)
                put("layerName", layer.name)
                put("strokeColor", String.format("#%08X", el.strokeColorArgb))
                put("strokeOpacity", el.strokeOpacity)
                put("strokeWidth", el.strokeWidthDp)
                put("fillColor", String.format("#%08X", el.fillColorArgb))
                put("fillOpacity", el.fillOpacity)
                put("lineStyle", el.lineStyle.name)
                put("arrowHeadMode", el.arrowHeadMode.name)
                put("rotationDegrees", el.rotationDegrees)
                put("scale", el.scale)
                el.symbolId?.let { put("symbolId", it) }
                if (el.type == ElementType.CIRCLE) put("radiusMeters", el.radiusMeters)
            }
        }
    }

    fun importFromGeoJson(
        rawJson: String,
        projectId: String,
        defaultLayerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<MapElement> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val features = root["features"]?.jsonArray ?: return emptyList()
        return features.mapNotNull { item ->
            val obj = item.jsonObject
            val geom = obj["geometry"]?.jsonObject ?: return@mapNotNull null
            val props = obj["properties"]?.jsonObject
            val geomType = geom["type"]?.jsonPrimitive?.content ?: return@mapNotNull null

            val explicitType = props?.get("elementType")?.jsonPrimitive?.contentOrNull
                ?.let { runCatching { ElementType.valueOf(it) }.getOrNull() }
            val preset = props?.get("tacticalPreset")?.jsonPrimitive?.contentOrNull
                ?.let { runCatching { TacticalPreset.valueOf(it) }.getOrNull() } ?: TacticalPreset.NONE

            val (type, coords) = when (geomType) {
                "Point" -> {
                    val c = geom["coordinates"]?.jsonArray ?: return@mapNotNull null
                    val pt = GeoPoint(c[1].jsonPrimitive.double, c[0].jsonPrimitive.double)
                    (explicitType ?: ElementType.POINT) to listOf(pt)
                }
                "LineString" -> {
                    val arr = geom["coordinates"]?.jsonArray ?: return@mapNotNull null
                    val pts = arr.map {
                        val c = it.jsonArray
                        GeoPoint(c[1].jsonPrimitive.double, c[0].jsonPrimitive.double)
                    }
                    (explicitType ?: ElementType.POLYLINE) to pts
                }
                "Polygon" -> {
                    val rings = geom["coordinates"]?.jsonArray ?: return@mapNotNull null
                    val outer = rings.firstOrNull()?.jsonArray ?: return@mapNotNull null
                    val pts = outer.map {
                        val c = it.jsonArray
                        GeoPoint(c[1].jsonPrimitive.double, c[0].jsonPrimitive.double)
                    }
                    val trimmed = if (pts.size > 3 && pts.first() == pts.last()) pts.dropLast(1) else pts
                    (explicitType ?: ElementType.POLYGON) to trimmed
                }
                else -> return@mapNotNull null
            }

            val radius = props?.get("radiusMeters")?.jsonPrimitive?.doubleOrNull ?: 0.0
            val finalCoords = if (type == ElementType.CIRCLE && coords.isNotEmpty()) {
                val avgLat = coords.map { it.latitude }.average()
                val avgLng = coords.map { it.longitude }.average()
                listOf(GeoPoint(avgLat, avgLng))
            } else coords

            MapElement(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                layerId = defaultLayerId,
                type = type,
                tacticalPreset = preset,
                coordinates = finalCoords,
                radiusMeters = radius,
                strokeColorArgb = parseHexColor(props?.get("strokeColor")?.jsonPrimitive?.contentOrNull) ?: 0xFF1D4ED8,
                strokeOpacity = props?.get("strokeOpacity")?.jsonPrimitive?.floatOrNull ?: 1f,
                strokeWidthDp = props?.get("strokeWidth")?.jsonPrimitive?.floatOrNull ?: 3.5f,
                fillColorArgb = parseHexColor(props?.get("fillColor")?.jsonPrimitive?.contentOrNull) ?: 0xFF3B82F6,
                fillOpacity = props?.get("fillOpacity")?.jsonPrimitive?.floatOrNull ?: 0.22f,
                lineStyle = props?.get("lineStyle")?.jsonPrimitive?.contentOrNull
                    ?.let { runCatching { LineStyle.valueOf(it) }.getOrNull() } ?: LineStyle.SOLID,
                arrowHeadMode = props?.get("arrowHeadMode")?.jsonPrimitive?.contentOrNull
                    ?.let { runCatching { ArrowHeadMode.valueOf(it) }.getOrNull() } ?: ArrowHeadMode.NONE,
                rotationDegrees = props?.get("rotationDegrees")?.jsonPrimitive?.floatOrNull ?: 0f,
                scale = props?.get("scale")?.jsonPrimitive?.floatOrNull ?: 1f,
                name = props?.get("name")?.jsonPrimitive?.contentOrNull ?: "",
                designationNumber = props?.get("designation")?.jsonPrimitive?.contentOrNull ?: "",
                notes = props?.get("notes")?.jsonPrimitive?.contentOrNull ?: "",
                textContent = props?.get("textContent")?.jsonPrimitive?.contentOrNull ?: "",
                symbolId = props?.get("symbolId")?.jsonPrimitive?.contentOrNull,
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs
            )
        }
    }

    fun approximateCircleRing(center: GeoPoint, radiusMeters: Double, steps: Int = 36): List<GeoPoint> {
        val list = mutableListOf<GeoPoint>()
        for (i in 0..steps) {
            val bearing = (360.0 / steps) * (i % steps)
            list.add(GeodesicCalculator.destinationPoint(center, radiusMeters, bearing))
        }
        return list
    }

    private fun parseHexColor(hex: String?): Long? {
        if (hex == null || !hex.startsWith("#")) return null
        val clean = hex.removePrefix("#")
        return when (clean.length) {
            6 -> ("FF$clean").toLongOrNull(16)
            8 -> clean.toLongOrNull(16)
            else -> null
        }
    }
}
