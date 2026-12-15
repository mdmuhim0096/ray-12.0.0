package com.example.app

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class MediaImportRoute(val projectId: String? = null)

@Serializable
data class MediaDownloadRoute(
    val projectId: String? = null,
    val initialUrl: String? = null
)

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data class ExportRoute(val projectId: String)

@Serializable
data object SettingsRoute
