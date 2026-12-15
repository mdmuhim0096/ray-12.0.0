package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.ProjectSortOrder
import com.example.core.model.ResolutionPreset
import com.example.core.model.ThemeMode
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.cutFrameDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cutframe_preferences"
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FRAME_RATE = stringPreferencesKey("default_frame_rate")
        val AUTO_SAVE_ENABLED = booleanPreferencesKey("auto_save_enabled")
        val TIMELINE_SNAPPING_ENABLED = booleanPreferencesKey("timeline_snapping_enabled")
        val PROJECT_SORT_ORDER = stringPreferencesKey("project_sort_order")
    }

    val userPreferences: Flow<UserPreferences> = context.cutFrameDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            UserPreferences(
                themeMode = enumByName(prefs[Keys.THEME_MODE], ThemeMode.DARK),
                defaultAspectRatio = enumByName(
                    prefs[Keys.DEFAULT_ASPECT_RATIO],
                    AspectRatioPreset.RATIO_9_16
                ),
                defaultResolution = enumByName(
                    prefs[Keys.DEFAULT_RESOLUTION],
                    ResolutionPreset.P1080
                ),
                defaultFrameRate = enumByName(
                    prefs[Keys.DEFAULT_FRAME_RATE],
                    FrameRatePreset.FPS_30
                ),
                autoSaveEnabled = prefs[Keys.AUTO_SAVE_ENABLED] ?: true,
                timelineSnappingEnabled = prefs[Keys.TIMELINE_SNAPPING_ENABLED] ?: true,
                projectSortOrder = enumByName(
                    prefs[Keys.PROJECT_SORT_ORDER],
                    ProjectSortOrder.MODIFIED_DESC
                )
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.cutFrameDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setDefaultAspectRatio(aspectRatio: AspectRatioPreset) {
        context.cutFrameDataStore.edit { it[Keys.DEFAULT_ASPECT_RATIO] = aspectRatio.name }
    }

    suspend fun setDefaultResolution(resolution: ResolutionPreset) {
        context.cutFrameDataStore.edit { it[Keys.DEFAULT_RESOLUTION] = resolution.name }
    }

    suspend fun setDefaultFrameRate(frameRate: FrameRatePreset) {
        context.cutFrameDataStore.edit { it[Keys.DEFAULT_FRAME_RATE] = frameRate.name }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.cutFrameDataStore.edit { it[Keys.AUTO_SAVE_ENABLED] = enabled }
    }

    suspend fun setTimelineSnappingEnabled(enabled: Boolean) {
        context.cutFrameDataStore.edit { it[Keys.TIMELINE_SNAPPING_ENABLED] = enabled }
    }

    suspend fun setProjectSortOrder(sortOrder: ProjectSortOrder) {
        context.cutFrameDataStore.edit { it[Keys.PROJECT_SORT_ORDER] = sortOrder.name }
    }

    private inline fun <reified T : Enum<T>> enumByName(raw: String?, default: T): T {
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }
}
