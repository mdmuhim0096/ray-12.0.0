package com.example.feature.export

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.core.model.FrameRatePreset
import com.example.core.model.ResolutionPreset
import com.example.domain.model.ExportConfig
import com.example.domain.model.ExportQualityPreset
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoCodecPreset
import com.example.domain.model.VideoProject
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.ProjectRepository
import com.example.engine.rendering.ExportRenderState
import com.example.engine.rendering.ExportWorker
import com.example.engine.rendering.Media3ExportEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExportUiState(
    val project: VideoProject? = null,
    val timeline: TimelineProjectData = TimelineProjectData(),
    val config: ExportConfig = ExportConfig(),
    val isHevcSupported: Boolean = false,
    val renderState: ExportRenderState = ExportRenderState.Idle,
    val isLoading: Boolean = true
) {
    val estimatedSizeMb: Float
        get() {
            val durSec = (timeline.totalDurationMillis() / 1000f).coerceAtLeast(1f)
            val totalBps = config.targetBitrateBps() + 192_000L
            return (totalBps * durSec) / (8f * 1024f * 1024f)
        }
}

class ExportViewModel(
    private val appContext: Context,
    private val projectId: String,
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: PreferencesRepository,
    private val exportEngine: Media3ExportEngine
) : ViewModel() {

    private val workManager = WorkManager.getInstance(appContext)

    private val _uiState = MutableStateFlow(
        ExportUiState(isHevcSupported = exportEngine.isHevcSupported())
    )
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    init {
        exportEngine.resetState()
        viewModelScope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            val project = projectRepository.getProject(projectId)
            val timeline = TimelineProjectData.fromJson(project?.timelineJson)
            _uiState.update {
                it.copy(
                    project = project,
                    timeline = timeline,
                    config = ExportConfig(
                        resolution = prefs.defaultResolution,
                        frameRate = prefs.defaultFrameRate
                    ),
                    isLoading = false
                )
            }
        }
        viewModelScope.launch {
            exportEngine.state.collect { renderState ->
                _uiState.update { it.copy(renderState = renderState) }
            }
        }
    }

    fun selectResolution(resolution: ResolutionPreset) {
        _uiState.update { it.copy(config = it.config.copy(resolution = resolution)) }
    }

    fun selectFrameRate(fps: FrameRatePreset) {
        _uiState.update { it.copy(config = it.config.copy(frameRate = fps)) }
    }

    fun selectQuality(quality: ExportQualityPreset) {
        _uiState.update { it.copy(config = it.config.copy(quality = quality)) }
    }

    fun selectCodec(codec: VideoCodecPreset) {
        _uiState.update { it.copy(config = it.config.copy(codec = codec)) }
    }

    fun toggleSaveToGallery(save: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(saveToGallery = save)) }
    }

    fun startExport() {
        val cfg = _uiState.value.config
        val request = OneTimeWorkRequestBuilder<ExportWorker>()
            .setInputData(
                workDataOf(
                    ExportWorker.KEY_PROJECT_ID to projectId,
                    ExportWorker.KEY_RESOLUTION to cfg.resolution.name,
                    ExportWorker.KEY_FPS to cfg.frameRate.name,
                    ExportWorker.KEY_CODEC to cfg.codec.name,
                    ExportWorker.KEY_QUALITY to cfg.quality.name,
                    ExportWorker.KEY_SAVE_TO_GALLERY to cfg.saveToGallery
                )
            )
            .build()

        workManager.enqueueUniqueWork(
            "${ExportWorker.UNIQUE_WORK_PREFIX}$projectId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelExport() {
        workManager.cancelUniqueWork("${ExportWorker.UNIQUE_WORK_PREFIX}$projectId")
        exportEngine.cancelExport()
    }

    fun resetState() {
        exportEngine.resetState()
    }

    class Factory(
        private val appContext: Context,
        private val projectId: String,
        private val projectRepository: ProjectRepository,
        private val preferencesRepository: PreferencesRepository,
        private val exportEngine: Media3ExportEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExportViewModel(
                appContext = appContext,
                projectId = projectId,
                projectRepository = projectRepository,
                preferencesRepository = preferencesRepository,
                exportEngine = exportEngine
            ) as T
        }
    }
}
