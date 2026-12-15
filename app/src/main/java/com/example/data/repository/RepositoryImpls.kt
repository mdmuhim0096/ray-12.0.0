package com.example.data.repository

import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.ProjectSortOrder
import com.example.core.model.ResolutionPreset
import com.example.core.model.ThemeMode
import com.example.core.util.IdGenerator
import com.example.data.local.db.ProjectDao
import com.example.data.local.db.ProjectEntity
import com.example.data.local.db.toDomain
import com.example.data.local.db.toEntity
import com.example.data.preferences.UserPreferencesDataStore
import com.example.domain.model.MediaAsset
import com.example.domain.model.UserPreferences
import com.example.domain.model.VideoProject
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProjectRepositoryImpl(
    private val projectDao: ProjectDao
) : ProjectRepository {

    override fun observeProjects(): Flow<List<VideoProject>> {
        return projectDao.observeAllProjects().map { list -> list.map { it.toDomain() } }
    }

    override fun observeProject(projectId: String): Flow<VideoProject?> {
        return projectDao.observeProjectById(projectId).map { it?.toDomain() }
    }

    override suspend fun getProject(projectId: String): VideoProject? {
        return projectDao.getProjectById(projectId)?.toDomain()
    }

    override suspend fun createProject(name: String, aspectRatio: AspectRatioPreset): VideoProject {
        val now = System.currentTimeMillis()
        val entity = ProjectEntity(
            id = IdGenerator.newId(),
            name = name,
            createdAtMillis = now,
            updatedAtMillis = now,
            durationMillis = 0L,
            aspectRatioName = aspectRatio.name,
            thumbnailPath = null,
            clipCount = 0,
            timelineJson = "{}"
        )
        projectDao.insertProject(entity)
        return entity.toDomain()
    }

    override suspend fun renameProject(projectId: String, newName: String) {
        projectDao.renameProject(
            projectId = projectId,
            newName = newName,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    override suspend fun duplicateProject(projectId: String): VideoProject? {
        val original = projectDao.getProjectById(projectId) ?: return null
        val now = System.currentTimeMillis()
        val newId = IdGenerator.newId()
        val copyEntity = original.copy(
            id = newId,
            name = "${original.name} (Copy)",
            createdAtMillis = now,
            updatedAtMillis = now
        )
        projectDao.insertProject(copyEntity)
        val originalMedia = projectDao.getMediaForProject(projectId)
        if (originalMedia.isNotEmpty()) {
            val copiedMedia = originalMedia.map { asset ->
                asset.copy(
                    id = IdGenerator.newId(),
                    projectId = newId,
                    addedAtMillis = now
                )
            }
            projectDao.insertMediaAssets(copiedMedia)
        }
        return copyEntity.toDomain()
    }

    override suspend fun deleteProject(projectId: String) {
        projectDao.deleteProjectById(projectId)
    }

    override suspend fun updateProject(project: VideoProject) {
        projectDao.updateProject(
            project.copy(updatedAtMillis = System.currentTimeMillis()).toEntity()
        )
    }

    override fun observeMediaAssets(projectId: String): Flow<List<MediaAsset>> {
        return projectDao.observeMediaForProject(projectId).map { list -> list.map { it.toDomain() } }
    }

    override fun observeAllMediaAssets(): Flow<List<MediaAsset>> {
        return projectDao.observeAllMedia().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun addMediaAssets(assets: List<MediaAsset>) {
        if (assets.isNotEmpty()) {
            projectDao.insertMediaAssets(assets.map { it.toEntity() })
        }
    }
}

class PreferencesRepositoryImpl(
    private val dataStore: UserPreferencesDataStore
) : PreferencesRepository {

    override val userPreferences: Flow<UserPreferences> = dataStore.userPreferences

    override suspend fun setThemeMode(themeMode: ThemeMode) = dataStore.setThemeMode(themeMode)

    override suspend fun setDefaultAspectRatio(aspectRatio: AspectRatioPreset) =
        dataStore.setDefaultAspectRatio(aspectRatio)

    override suspend fun setDefaultResolution(resolution: ResolutionPreset) =
        dataStore.setDefaultResolution(resolution)

    override suspend fun setDefaultFrameRate(frameRate: FrameRatePreset) =
        dataStore.setDefaultFrameRate(frameRate)

    override suspend fun setAutoSaveEnabled(enabled: Boolean) =
        dataStore.setAutoSaveEnabled(enabled)

    override suspend fun setTimelineSnappingEnabled(enabled: Boolean) =
        dataStore.setTimelineSnappingEnabled(enabled)

    override suspend fun setProjectSortOrder(sortOrder: ProjectSortOrder) =
        dataStore.setProjectSortOrder(sortOrder)
}
