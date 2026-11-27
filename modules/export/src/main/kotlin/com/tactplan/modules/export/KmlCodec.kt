package com.tactplan.modules.export

import com.tactplan.core.model.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object KmlCodec {

    fun exportToKml(bundle: ProjectBundle): String {
        val visibleLayers = bundle.layers.filter { it.isVisible }.map { it.id }.toSet()
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        sb.appendLine("  <Document>")
        sb.appendLine("    <name>${escapeXml(bundle.project.name)}</name>")

        bundle.elements.filter { it.layerId in visibleLayers }.forEach { el ->
            val styleId = "style_${el.id.take(8)}"
            val kmlStroke = argbToKmlAbgr(el.strokeColorArgb, el.strokeOpacity)
            val kmlFill = argbToKmlAbgr(el.fillColorArgb, el.fillOpacity)
            sb.appendLine("""    <Style id="$styleId">""")
            sb.appendLine("""      <LineStyle><color>$kmlStroke</color><width>${el.strokeWidthDp}</width></LineStyle>""")
            sb.appendLine("""      <PolyStyle><color>$kmlFill</color></PolyStyle>""")
            sb.appendLine("""    </Style>""")

            sb.appendLine("    <Placemark>")
            sb.appendLine("      <name>${escapeXml(el.name.ifBlank { el.textContent.ifBlank { el.type.name } })}</name>")
            if (el.notes.isNotBlank()) {
                sb.appendLine("      <description>${escapeXml(el.notes)}</description>")
            }
            sb.appendLine("      <styleUrl>#$styleId</styleUrl>")

            when (el.type) {
                ElementType.POINT, ElementType.TEXT, ElementType.SYMBOL -> {
                    val p = el.coordinates.firstOrNull()
                    if (p != null) {
                        sb.appendLine("      <Point><coordinates>${p.longitude},${p.latitude},0</coordinates></Point>")
                    }
                }
                ElementType.CIRCLE -> {
                    val center = el.coordinates.firstOrNull()
                    if (center != null) {
                        val ring = GeoJsonCodec.approximateCircleRing(center, el.radiusMeters.coerceAtLeast(10.0), 36)
                        val coordStr = ring.joinToString(" ") { "${it.longitude},${it.latitude},0" }
                        sb.appendLine("      <Polygon><outerBoundaryIs><LinearRing><coordinates>$coordStr</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                    }
                }
                ElementType.RECTANGLE, ElementType.POLYGON, ElementType.SHADED_AREA -> {
                    if (el.coordinates.size >= 3) {
                        val closed = el.coordinates + el.coordinates.first()
                        val coordStr = closed.joinToString(" ") { "${it.longitude},${it.latitude},0" }
                        sb.appendLine("      <Polygon><outerBoundaryIs><LinearRing><coordinates>$coordStr</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                    }
                }
                else -> {
                    val coordStr = el.coordinates.joinToString(" ") { "${it.longitude},${it.latitude},0" }
                    sb.appendLine("      <LineString><tessellate>1</tessellate><coordinates>$coordStr</coordinates></LineString>")
                }
            }
            sb.appendLine("    </Placemark>")
        }
        sb.appendLine("  </Document>")
        sb.appendLine("</kml>")
        return sb.toString()
    }

    fun exportToKmzBytes(bundle: ProjectBundle): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("doc.kml"))
            zos.write(exportToKml(bundle).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    fun importFromKmzBytes(
        bytes: ByteArray,
        projectId: String,
        layerId: String
    ): List<MapElement> {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".kml", ignoreCase = true)) {
                    val kmlText = zis.readBytes().toString(Charsets.UTF_8)
                    return importFromKml(kmlText, projectId, layerId)
                }
                entry = zis.nextEntry
            }
        }
        return emptyList()
    }

    fun importFromKml(
        kmlContent: String,
        projectId: String,
        layerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<MapElement> {
        val results = mutableListOf<MapElement>()
        val placemarkRegex = Regex("""<Placemark\b[^>]*>(.*?)</Placemark>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("""<name>(.*?)</name>""", RegexOption.DOT_MATCHES_ALL)
        val descRegex = Regex("""<description>(.*?)</description>""", RegexOption.DOT_MATCHES_ALL)
        val coordsRegex = Regex("""<coordinates>(.*?)</coordinates>""", RegexOption.DOT_MATCHES_ALL)

        placemarkRegex.findAll(kmlContent).forEach { match ->
            val block = match.groupValues[1]
            val name = nameRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val desc = descRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val coordRaw = coordsRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val points = parseKmlCoordinates(coordRaw)
            if (points.isEmpty()) return@forEach

            val type = when {
                block.contains("<Polygon", ignoreCase = true) -> ElementType.POLYGON
                block.contains("<LineString", ignoreCase = true) -> ElementType.POLYLINE
                else -> ElementType.POINT
            }
            val cleaned = if (type == ElementType.POLYGON && points.size > 3 && points.first() == points.last()) {
                points.dropLast(1)
            } else points

            results.add(
                MapElement(
                    id = UUID.randomUUID().toString(),
                    projectId = projectId,
                    layerId = layerId,
                    type = type,
                    coordinates = cleaned,
                    name = name,
                    notes = desc,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs
                )
            )
        }
        return results
    }

    fun importPointsFromCsv(
        csvContent: String,
        projectId: String,
        layerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<MapElement> {
        val list = mutableListOf<MapElement>()
        csvContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size >= 2) {
                val latFirst = parts[0].toDoubleOrNull()
                val lngSecond = parts[1].toDoubleOrNull()
                if (latFirst != null && lngSecond != null && latFirst in -90.0..90.0 && lngSecond in -180.0..180.0) {
                    val label = parts.getOrNull(2).orEmpty()
                    list.add(
                        MapElement(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            layerId = layerId,
                            type = ElementType.POINT,
                            coordinates = listOf(GeoPoint(latFirst, lngSecond)),
                            name = label,
                            createdAtEpochMs = nowMs,
                            updatedAtEpochMs = nowMs
                        )
                    )
                } else if (parts.size >= 3) {
                    val lat = parts[1].toDoubleOrNull()
                    val lng = parts[2].toDoubleOrNull()
                    if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                        list.add(
                            MapElement(
                                id = UUID.randomUUID().toString(),
                                projectId = projectId,
                                layerId = layerId,
                                type = ElementType.POINT,
                                coordinates = listOf(GeoPoint(lat, lng)),
                                name = parts[0],
                                createdAtEpochMs = nowMs,
                                updatedAtEpochMs = nowMs
                            )
                        )
                    }
                }
            }
        }
        return list
    }

    private fun parseKmlCoordinates(raw: String): List<GeoPoint> {
        return raw.split(Regex("""\s+""")).mapNotNull { token ->
            val parts = token.split(',')
            if (parts.size < 2) return@mapNotNull null
            val lng = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            val alt = parts.getOrNull(2)?.toDoubleOrNull()
            GeoPoint(lat, lng, alt)
        }
    }

    private fun argbToKmlAbgr(argb: Long, opacity: Float): String {
        val alpha = (opacity.coerceIn(0f, 1f) * 255).toInt()
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return String.format("%02X%02X%02X%02X", alpha, b, g, r)
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
