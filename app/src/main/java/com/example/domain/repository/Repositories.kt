package com.example.domain.repository

import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.ProjectSortOrder
import com.example.core.model.ResolutionPreset
import com.example.core.model.ThemeMode
import com.example.domain.model.MediaAsset
import com.example.domain.model.UserPreferences
import com.example.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeProjects(): Flow<List<VideoProject>>
    fun observeProject(projectId: String): Flow<VideoProject?>
    suspend fun getProject(projectId: String): VideoProject?
    suspend fun createProject(name: String, aspectRatio: AspectRatioPreset): VideoProject
    suspend fun renameProject(projectId: String, newName: String)
    suspend fun duplicateProject(projectId: String): VideoProject?
    suspend fun deleteProject(projectId: String)
    suspend fun updateProject(project: VideoProject)
    fun observeMediaAssets(projectId: String): Flow<List<MediaAsset>>
    fun observeAllMediaAssets(): Flow<List<MediaAsset>>
    suspend fun addMediaAssets(assets: List<MediaAsset>)
}

interface PreferencesRepository {
    val userPreferences: Flow<UserPreferences>
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setDefaultAspectRatio(aspectRatio: AspectRatioPreset)
    suspend fun setDefaultResolution(resolution: ResolutionPreset)
    suspend fun setDefaultFrameRate(frameRate: FrameRatePreset)
    suspend fun setAutoSaveEnabled(enabled: Boolean)
    suspend fun setTimelineSnappingEnabled(enabled: Boolean)
    suspend fun setProjectSortOrder(sortOrder: ProjectSortOrder)
}
