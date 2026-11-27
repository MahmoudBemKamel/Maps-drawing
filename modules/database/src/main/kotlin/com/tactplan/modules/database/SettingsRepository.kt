package com.tactplan.modules.database

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.tactplan.core.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tactPlanDataStore by preferencesDataStore(name = "tactplan_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val DEFAULT_MAP_TYPE = stringPreferencesKey("default_map_type")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_enabled")
        val AUTO_SAVE_SEC = intPreferencesKey("auto_save_interval_sec")
        val ONLINE_SEARCH = booleanPreferencesKey("online_search_enabled")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only_mode")
        val SHOW_GRID = booleanPreferencesKey("show_grid_overlay")
    }

    val settingsFlow: Flow<AppSettings> = context.tactPlanDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            coordinateFormat = prefs[Keys.COORDINATE_FORMAT]?.let { runCatching { CoordinateFormat.valueOf(it) }.getOrNull() } ?: CoordinateFormat.DECIMAL,
            distanceUnit = prefs[Keys.DISTANCE_UNIT]?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() } ?: DistanceUnit.METRIC,
            defaultMapType = prefs[Keys.DEFAULT_MAP_TYPE]?.let { runCatching { MapType.valueOf(it) }.getOrNull() } ?: MapType.STANDARD,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            autoSaveIntervalSec = prefs[Keys.AUTO_SAVE_SEC] ?: 5,
            onlineSearchEnabled = prefs[Keys.ONLINE_SEARCH] ?: false,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: true,
            showGridOverlay = prefs[Keys.SHOW_GRID] ?: true
        )
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.tactPlanDataStore.edit { prefs ->
            val current = AppSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
                coordinateFormat = prefs[Keys.COORDINATE_FORMAT]?.let { runCatching { CoordinateFormat.valueOf(it) }.getOrNull() } ?: CoordinateFormat.DECIMAL,
                distanceUnit = prefs[Keys.DISTANCE_UNIT]?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() } ?: DistanceUnit.METRIC,
                defaultMapType = prefs[Keys.DEFAULT_MAP_TYPE]?.let { runCatching { MapType.valueOf(it) }.getOrNull() } ?: MapType.STANDARD,
                autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
                autoSaveIntervalSec = prefs[Keys.AUTO_SAVE_SEC] ?: 5,
                onlineSearchEnabled = prefs[Keys.ONLINE_SEARCH] ?: false,
                offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: true,
                showGridOverlay = prefs[Keys.SHOW_GRID] ?: true
            )
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.COORDINATE_FORMAT] = next.coordinateFormat.name
            prefs[Keys.DISTANCE_UNIT] = next.distanceUnit.name
            prefs[Keys.DEFAULT_MAP_TYPE] = next.defaultMapType.name
            prefs[Keys.AUTO_SAVE] = next.autoSaveEnabled
            prefs[Keys.AUTO_SAVE_SEC] = next.autoSaveIntervalSec
            prefs[Keys.ONLINE_SEARCH] = next.onlineSearchEnabled
            prefs[Keys.OFFLINE_ONLY] = next.offlineOnlyMode
            prefs[Keys.SHOW_GRID] = next.showGridOverlay
        }
    }
}
