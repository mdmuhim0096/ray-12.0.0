package com.example.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val durationMillis: Long,
    val aspectRatioName: String,
    val thumbnailPath: String?,
    val clipCount: Int,
    val timelineJson: String
)

@Entity(
    tableName = "media_assets",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val uriString: String,
    val displayName: String,
    val mediaTypeName: String,
    val mimeType: String,
    val durationMillis: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val thumbnailPath: String?,
    val addedAtMillis: Long
)
