package com.example.data.local.db

import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.MediaAsset
import com.example.domain.model.VideoProject

fun ProjectEntity.toDomain(): VideoProject {
    val ratio = AspectRatioPreset.entries.firstOrNull { it.name == aspectRatioName }
        ?: AspectRatioPreset.RATIO_9_16
    return VideoProject(
        id = id,
        name = name,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        durationMillis = durationMillis,
        aspectRatio = ratio,
        thumbnailPath = thumbnailPath,
        clipCount = clipCount,
        timelineJson = timelineJson
    )
}

fun VideoProject.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    name = name,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    durationMillis = durationMillis,
    aspectRatioName = aspectRatio.name,
    thumbnailPath = thumbnailPath,
    clipCount = clipCount,
    timelineJson = timelineJson
)

fun MediaAssetEntity.toDomain(): MediaAsset {
    val type = MediaType.entries.firstOrNull { it.name == mediaTypeName } ?: MediaType.VIDEO
    return MediaAsset(
        id = id,
        projectId = projectId,
        uriString = uriString,
        displayName = displayName,
        mediaType = type,
        mimeType = mimeType,
        durationMillis = durationMillis,
        width = width,
        height = height,
        fileSizeBytes = fileSizeBytes,
        thumbnailPath = thumbnailPath,
        addedAtMillis = addedAtMillis
    )
}

fun MediaAsset.toEntity(): MediaAssetEntity = MediaAssetEntity(
    id = id,
    projectId = projectId,
    uriString = uriString,
    displayName = displayName,
    mediaTypeName = mediaType.name,
    mimeType = mimeType,
    durationMillis = durationMillis,
    width = width,
    height = height,
    fileSizeBytes = fileSizeBytes,
    thumbnailPath = thumbnailPath,
    addedAtMillis = addedAtMillis
)
