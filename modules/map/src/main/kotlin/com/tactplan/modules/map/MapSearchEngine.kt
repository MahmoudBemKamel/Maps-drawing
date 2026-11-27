package com.tactplan.modules.map

import com.tactplan.core.model.GeoPoint
import com.tactplan.modules.measurement.GeodesicCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SearchLocationResult(
    val title: String,
    val subtitle: String,
    val point: GeoPoint,
    val isCoordinate: Boolean = false
)

/**
 * Dual-mode Search Engine:
 * 1) Always parses direct coordinates (Decimal & DMS) and searches an offline regional/world gazetteer locally.
 * 2) Optionally queries OpenStreetMap Nominatim only if the user explicitly enabled online search.
 */
object MapSearchEngine {

    private val offlineGazetteer = listOf(
        SearchLocationResult("القاهرة — Cairo", "مصر | عاصمة", GeoPoint(30.0444, 31.2357)),
        SearchLocationResult("الإسكندرية — Alexandria", "مصر | ميناء", GeoPoint(31.2001, 29.9187)),
        SearchLocationResult("السويس — Suez", "مصر | قناة السويس", GeoPoint(29.9668, 32.5498)),
        SearchLocationResult("الرياض — Riyadh", "السعودية | عاصمة", GeoPoint(24.7136, 46.6753)),
        SearchLocationResult("جدة — Jeddah", "السعودية | ميناء", GeoPoint(21.4858, 39.1925)),
        SearchLocationResult("دبي — Dubai", "الإمارات", GeoPoint(25.2048, 55.2708)),
        SearchLocationResult("أبوظبي — Abu Dhabi", "الإمارات | عاصمة", GeoPoint(24.4539, 54.3773)),
        SearchLocationResult("عمان — Amman", "الأردن | عاصمة", GeoPoint(31.9454, 35.9284)),
        SearchLocationResult("بيروت — Beirut", "لبنان | عاصمة", GeoPoint(33.8938, 35.5018)),
        SearchLocationResult("بغداد — Baghdad", "العراق | عاصمة", GeoPoint(33.3152, 44.3661)),
        SearchLocationResult("الدوحة — Doha", "قطر | عاصمة", GeoPoint(25.2854, 51.5310)),
        SearchLocationResult("الكويت — Kuwait City", "الكويت | عاصمة", GeoPoint(29.3759, 47.9774)),
        SearchLocationResult("الرباط — Rabat", "المغرب | عاصمة", GeoPoint(34.0209, -6.8416)),
        SearchLocationResult("تونس — Tunis", "تونس | عاصمة", GeoPoint(36.8065, 10.1815)),
        SearchLocationResult("الجزائر — Algiers", "الجزائر | عاصمة", GeoPoint(36.7538, 3.0588)),
        SearchLocationResult("إسطنبول — Istanbul", "تركيا", GeoPoint(41.0082, 28.9784)),
        SearchLocationResult("لندن — London", "المملكة المتحدة", GeoPoint(51.5074, -0.1278)),
        SearchLocationResult("جنيف — Geneva", "سويسرا", GeoPoint(46.2044, 6.1432))
    )

    suspend fun search(query: String, allowOnlineSearch: Boolean): List<SearchLocationResult> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()

        // 1. Direct coordinate parsing (works 100% offline)
        GeodesicCalculator.parseCoordinateInput(clean)?.let { pt ->
            return listOf(
                SearchLocationResult(
                    title = String.format("%.5f, %.5f", pt.latitude, pt.longitude),
                    subtitle = "إحداثيات مباشرة (Lat / Lng)",
                    point = pt,
                    isCoordinate = true
                )
            )
        }

        // 2. Local offline gazetteer match
        val localMatches = offlineGazetteer.filter {
            it.title.contains(clean, ignoreCase = true) || it.subtitle.contains(clean, ignoreCase = true)
        }

        if (!allowOnlineSearch) {
            return localMatches
        }

        // 3. Optional online Nominatim lookup when user explicitly opts in
        val onlineMatches = withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "TactPlanAndroid/1.0")
                }
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(response)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val lat = obj.getString("lat").toDoubleOrNull() ?: continue
                        val lon = obj.getString("lon").toDoubleOrNull() ?: continue
                        val display = obj.optString("display_name", clean)
                        val parts = display.split(",")
                        add(
                            SearchLocationResult(
                                title = parts.firstOrNull()?.trim() ?: display,
                                subtitle = parts.drop(1).take(2).joinToString("، ").trim(),
                                point = GeoPoint(lat, lon)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        return (onlineMatches + localMatches).distinctBy { "${it.point.latitude.toInt()}_${it.title}" }
    }
}
