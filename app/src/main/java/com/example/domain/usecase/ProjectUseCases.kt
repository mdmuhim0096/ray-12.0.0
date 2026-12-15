package com.example.domain.usecase

import com.example.core.model.AspectRatioPreset
import com.example.core.model.ProjectSortOrder
import com.example.domain.model.VideoProject
import com.example.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ObserveProjectsUseCase(
    private val projectRepository: ProjectRepository
) {
    operator fun invoke(
        query: String = "",
        sortOrder: ProjectSortOrder = ProjectSortOrder.MODIFIED_DESC
    ): Flow<List<VideoProject>> {
        val trimmedQuery = query.trim().lowercase()
        return projectRepository.observeProjects().map { projects ->
            val filtered = if (trimmedQuery.isEmpty()) {
                projects
            } else {
                projects.filter { it.name.lowercase().contains(trimmedQuery) }
            }
            when (sortOrder) {
                ProjectSortOrder.MODIFIED_DESC -> filtered.sortedByDescending { it.updatedAtMillis }
                ProjectSortOrder.CREATED_DESC -> filtered.sortedByDescending { it.createdAtMillis }
                ProjectSortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
                ProjectSortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationMillis }
            }
        }
    }
}

class CreateProjectUseCase(
    private val projectRepository: ProjectRepository
) {
    suspend operator fun invoke(
        name: String,
        aspectRatio: AspectRatioPreset
    ): VideoProject {
        val cleanName = name.trim().ifEmpty { "Untitled Project" }
        return projectRepository.createProject(cleanName, aspectRatio)
    }
}

class RenameProjectUseCase(
    private val projectRepository: ProjectRepository
) {
    suspend operator fun invoke(projectId: String, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isNotEmpty()) {
            projectRepository.renameProject(projectId, cleanName)
        }
    }
}

class DuplicateProjectUseCase(
    private val projectRepository: ProjectRepository
) {
    suspend operator fun invoke(projectId: String): VideoProject? {
        return projectRepository.duplicateProject(projectId)
    }
}

class DeleteProjectUseCase(
    private val projectRepository: ProjectRepository
) {
    suspend operator fun invoke(projectId: String) {
        projectRepository.deleteProject(projectId)
    }
}
