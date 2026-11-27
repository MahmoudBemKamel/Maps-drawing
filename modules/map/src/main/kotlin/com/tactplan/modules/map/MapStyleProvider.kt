package com.tactplan.modules.map

import com.tactplan.core.model.MapType
import java.io.File

/**
 * Generates MapLibre Style JSONs for Geographic (OSM), Satellite, Terrain, and pure Offline Grid modes.
 * Supports local MBTiles or offline fallback styles so the map renders cleanly with zero internet.
 */
object MapStyleProvider {

    fun buildStyleJson(
        mapType: MapType,
        isDarkTheme: Boolean,
        offlineOnly: Boolean,
        localMbtilesFile: File? = null
    ): String {
        if (localMbtilesFile != null && localMbtilesFile.exists()) {
            val uri = "mbtiles://${localMbtilesFile.absolutePath}"
            return """
                {
                  "version": 8,
                  "name": "Local Offline MBTiles",
                  "sources": {
                    "offline-raster": {
                      "type": "raster",
                      "url": "$uri",
                      "tileSize": 256
                    }
                  },
                  "layers": [
                    { "id": "offline-layer", "type": "raster", "source": "offline-raster" }
                  ]
                }
            """.trimIndent()
        }

        if (offlineOnly || mapType == MapType.OFFLINE_GRID) {
            val bgColor = if (isDarkTheme) "#0F172A" else "#E2E8F0"
            return """
                {
                  "version": 8,
                  "name": "TactPlan Offline Canvas",
                  "sources": {},
                  "layers": [
                    {
                      "id": "background",
                      "type": "background",
                      "paint": { "background-color": "$bgColor" }
                    }
                  ]
                }
            """.trimIndent()
        }

        val (tileUrl, attribution) = when (mapType) {
            MapType.STANDARD -> "https://tile.openstreetmap.org/{z}/{x}/{y}.png" to "© OpenStreetMap contributors"
            MapType.TERRAIN -> "https://tile.opentopomap.org/{z}/{x}/{y}.png" to "© OpenTopoMap (CC-BY-SA)"
            MapType.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}" to "Imagery © Esri"
            MapType.OFFLINE_GRID -> "" to ""
        }

        val bgColor = if (isDarkTheme) "#0B1220" else "#F1F5F9"
        return """
            {
              "version": 8,
              "name": "TactPlan ${mapType.name}",
              "sources": {
                "basemap": {
                  "type": "raster",
                  "tiles": ["$tileUrl"],
                  "tileSize": 256,
                  "attribution": "$attribution"
                }
              },
              "layers": [
                {
                  "id": "bg",
                  "type": "background",
                  "paint": { "background-color": "$bgColor" }
                },
                {
                  "id": "basemap-layer",
                  "type": "raster",
                  "source": "basemap",
                  "paint": {
                    "raster-brightness-max": ${if (isDarkTheme && mapType == MapType.STANDARD) 0.85 else 1.0}
                  }
                }
              ]
            }
        """.trimIndent()
    }
}
