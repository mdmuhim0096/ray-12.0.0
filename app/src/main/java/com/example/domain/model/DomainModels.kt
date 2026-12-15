package com.example.domain.model

import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.MediaType
import com.example.core.model.ProjectSortOrder
import com.example.core.model.ResolutionPreset
import com.example.core.model.ThemeMode

data class VideoProject(
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val durationMillis: Long,
    val aspectRatio: AspectRatioPreset,
    val thumbnailPath: String?,
    val clipCount: Int,
    val timelineJson: String
)

data class MediaAsset(
    val id: String,
    val projectId: String,
    val uriString: String,
    val displayName: String,
    val mediaType: MediaType,
    val mimeType: String,
    val durationMillis: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val thumbnailPath: String?,
    val addedAtMillis: Long
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultAspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val defaultResolution: ResolutionPreset = ResolutionPreset.P1080,
    val defaultFrameRate: FrameRatePreset = FrameRatePreset.FPS_30,
    val autoSaveEnabled: Boolean = true,
    val timelineSnappingEnabled: Boolean = true,
    val projectSortOrder: ProjectSortOrder = ProjectSortOrder.MODIFIED_DESC
)
