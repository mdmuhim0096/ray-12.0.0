package com.example.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    DARK("Dark Studio"),
    LIGHT("Light Studio"),
    SYSTEM("System Default")
}

@Serializable
enum class AspectRatioPreset(
    val label: String,
    val widthRatio: Float,
    val heightRatio: Float
) {
    ORIGINAL("Original", 16f, 9f),
    RATIO_16_9("16:9", 16f, 9f),
    RATIO_9_16("9:16", 9f, 16f),
    RATIO_1_1("1:1", 1f, 1f),
    RATIO_4_5("4:5", 4f, 5f),
    RATIO_3_4("3:4", 3f, 4f)
}

@Serializable
enum class ResolutionPreset(val label: String, val width: Int, val height: Int) {
    P480("480p", 854, 480),
    P720("720p", 1280, 720),
    P1080("1080p", 1920, 1080),
    P2K("2K", 2560, 1440),
    P4K("4K", 3840, 2160)
}

@Serializable
enum class FrameRatePreset(val fps: Int, val label: String) {
    FPS_24(24, "24 FPS"),
    FPS_25(25, "25 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_60(60, "60 FPS")
}

@Serializable
enum class ProjectSortOrder(val label: String) {
    MODIFIED_DESC("Recently Edited"),
    CREATED_DESC("Newest Created"),
    NAME_ASC("Name (A–Z)"),
    DURATION_DESC("Longest Duration")
}

@Serializable
enum class MediaType {
    VIDEO,
    IMAGE,
    AUDIO
}
