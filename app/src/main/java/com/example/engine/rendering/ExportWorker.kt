package com.example.engine.rendering

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.app.CutFrameApplication
import com.example.core.model.FrameRatePreset
import com.example.core.model.ResolutionPreset
import com.example.domain.model.ExportConfig
import com.example.domain.model.ExportQualityPreset
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoCodecPreset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * WorkManager background worker that executes Media3 Transformer video rendering
 * and reports progress/results via WorkInfo.
 */
class ExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CutFrameApplication ?: return Result.failure()
        val container = app.container

        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val resolutionName = inputData.getString(KEY_RESOLUTION) ?: ResolutionPreset.P1080.name
        val fpsName = inputData.getString(KEY_FPS) ?: FrameRatePreset.FPS_30.name
        val codecName = inputData.getString(KEY_CODEC) ?: VideoCodecPreset.H264.name
        val qualityName = inputData.getString(KEY_QUALITY) ?: ExportQualityPreset.HIGH.name
        val saveToGallery = inputData.getBoolean(KEY_SAVE_TO_GALLERY, true)

        val project = container.projectRepository.getProject(projectId) ?: return Result.failure()
        val timeline = TimelineProjectData.fromJson(project.timelineJson)
        val config = ExportConfig(
            resolution = runCatching { ResolutionPreset.valueOf(resolutionName) }.getOrDefault(ResolutionPreset.P1080),
            frameRate = runCatching { FrameRatePreset.valueOf(fpsName) }.getOrDefault(FrameRatePreset.FPS_30),
            codec = runCatching { VideoCodecPreset.valueOf(codecName) }.getOrDefault(VideoCodecPreset.H264),
            quality = runCatching { ExportQualityPreset.valueOf(qualityName) }.getOrDefault(ExportQualityPreset.HIGH),
            saveToGallery = saveToGallery
        )

        val engine = container.media3ExportEngine
        engine.resetState()
        engine.startExport(project.name, timeline, config)

        while (!isStopped) {
            when (val st = engine.state.first()) {
                is ExportRenderState.Exporting -> {
                    setProgress(
                        workDataOf(
                            KEY_PROGRESS to st.progressPercent,
                            KEY_STAGE to st.stage
                        )
                    )
                    delay(250L)
                }
                is ExportRenderState.Completed -> {
                    return Result.success(
                        workDataOf(
                            KEY_OUTPUT_PATH to st.outputPath,
                            KEY_GALLERY_URI to (st.galleryUri ?: ""),
                            KEY_FILE_SIZE to st.fileSizeBytes
                        )
                    )
                }
                is ExportRenderState.Failed -> {
                    return Result.failure(workDataOf(KEY_ERROR to st.message))
                }
                is ExportRenderState.Cancelled -> {
                    return Result.failure(workDataOf(KEY_ERROR to "Cancelled"))
                }
                ExportRenderState.Idle -> delay(120L)
            }
        }

        engine.cancelExport()
        return Result.failure()
    }

    companion object {
        const val UNIQUE_WORK_PREFIX = "ray_export_"
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_FPS = "fps"
        const val KEY_CODEC = "codec"
        const val KEY_QUALITY = "quality"
        const val KEY_SAVE_TO_GALLERY = "save_to_gallery"
        const val KEY_PROGRESS = "progress"
        const val KEY_STAGE = "stage"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_GALLERY_URI = "gallery_uri"
        const val KEY_FILE_SIZE = "file_size"
        const val KEY_ERROR = "error"
    }
}
