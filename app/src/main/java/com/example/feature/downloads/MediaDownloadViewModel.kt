package com.example.feature.downloads

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.MediaType
import com.example.core.util.IdGenerator
import com.example.data.media.MediaStorageManager
import com.example.domain.model.AudioClipItem
import com.example.domain.model.MediaAsset
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoClipItem
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.ProjectRepository
import com.example.engine.media.DownloadOutputFormat
import com.example.engine.media.DownloadProgressState
import com.example.engine.media.DownloadedMediaItem
import com.example.engine.media.MediaDownloadEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class DownloadedFilterTab(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio")
}

data class MediaDownloadUiState(
    val urlInput: String = "",
    val customTitleInput: String = "",
    val outputFormat: DownloadOutputFormat = DownloadOutputFormat.VIDEO,
    val saveToFileManager: Boolean = true,
    val filterTab: DownloadedFilterTab = DownloadedFilterTab.ALL,
    val progressState: DownloadProgressState = DownloadProgressState.Idle,
    val items: List<DownloadedMediaItem> = emptyList(),
    val previewItem: DownloadedMediaItem? = null,
    val isPreparingProject: Boolean = false
)

sealed interface MediaDownloadEvent {
    data class OpenEditor(val projectId: String) : MediaDownloadEvent
    data class ShowMessage(val message: String) : MediaDownloadEvent
}

class MediaDownloadViewModel(
    private val projectId: String?,
    initialUrl: String?,
    private val mediaDownloadEngine: MediaDownloadEngine,
    private val mediaStorageManager: MediaStorageManager,
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val urlInput = MutableStateFlow(initialUrl?.trim().orEmpty())
    private val customTitleInput = MutableStateFlow("")
    private val outputFormat = MutableStateFlow(DownloadOutputFormat.VIDEO)
    private val saveToFileManager = MutableStateFlow(true)
    private val filterTab = MutableStateFlow(DownloadedFilterTab.ALL)
    private val previewItem = MutableStateFlow<DownloadedMediaItem?>(null)
    private val isPreparingProject = MutableStateFlow(false)

    private val _events = MutableSharedFlow<MediaDownloadEvent>()
    val events: SharedFlow<MediaDownloadEvent> = _events.asSharedFlow()

    private var activeTaskJob: Job? = null

    val uiState: StateFlow<MediaDownloadUiState> = combine(
        urlInput,
        customTitleInput,
        outputFormat,
        saveToFileManager,
        filterTab,
        mediaDownloadEngine.progressState,
        mediaDownloadEngine.downloadedItems,
        previewItem,
        isPreparingProject
    ) { values ->
        val url = values[0] as String
        val title = values[1] as String
        val format = values[2] as DownloadOutputFormat
        val saveFiles = values[3] as Boolean
        val filter = values[4] as DownloadedFilterTab
        val progress = values[5] as DownloadProgressState
        @Suppress("UNCHECKED_CAST")
        val allItems = values[6] as List<DownloadedMediaItem>
        val preview = values[7] as DownloadedMediaItem?
        val preparing = values[8] as Boolean

        val filteredItems = when (filter) {
            DownloadedFilterTab.ALL -> allItems
            DownloadedFilterTab.VIDEO -> allItems.filter { it.mediaType == MediaType.VIDEO }
            DownloadedFilterTab.AUDIO -> allItems.filter { it.mediaType == MediaType.AUDIO }
        }

        MediaDownloadUiState(
            urlInput = url,
            customTitleInput = title,
            outputFormat = format,
            saveToFileManager = saveFiles,
            filterTab = filter,
            progressState = progress,
            items = filteredItems,
            previewItem = preview,
            isPreparingProject = preparing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MediaDownloadUiState(urlInput = initialUrl?.trim().orEmpty())
    )

    fun updateUrlInput(value: String) {
        urlInput.value = value
    }

    fun updateCustomTitle(value: String) {
        customTitleInput.value = value
    }

    fun selectOutputFormat(format: DownloadOutputFormat) {
        outputFormat.value = format
    }

    fun setSaveToFileManager(enabled: Boolean) {
        saveToFileManager.value = enabled
    }

    fun selectFilterTab(tab: DownloadedFilterTab) {
        filterTab.value = tab
    }

    fun dismissStatusBanner() {
        mediaDownloadEngine.resetProgressState()
    }

    fun startDownload() {
        val raw = urlInput.value.trim()
        if (raw.isEmpty()) {
            viewModelScope.launch {
                _events.emit(MediaDownloadEvent.ShowMessage("Paste a direct media link first"))
            }
            return
        }
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            val result = mediaDownloadEngine.downloadFromUrl(
                rawUrl = raw,
                outputFormat = outputFormat.value,
                customTitle = customTitleInput.value.takeIf { it.isNotBlank() },
                saveToFileManager = saveToFileManager.value
            )
            if (result != null) {
                urlInput.value = ""
                customTitleInput.value = ""
            }
        }
    }

    fun cancelActiveTask() {
        activeTaskJob?.cancel()
        activeTaskJob = null
        mediaDownloadEngine.resetProgressState()
    }

    fun extractAudioFromLocalVideo(uri: Uri) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            mediaDownloadEngine.extractAudioFromLocalUri(
                uri = uri,
                saveToFileManager = saveToFileManager.value
            )
        }
    }

    fun extractAudioFromItem(item: DownloadedMediaItem) {
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            mediaDownloadEngine.extractAudioFromDownloadedItem(
                item = item,
                saveToFileManager = saveToFileManager.value
            )
        }
    }

    fun saveToFileManager(item: DownloadedMediaItem) {
        viewModelScope.launch {
            val res = mediaDownloadEngine.saveItemToFileManager(item.id)
            val msg = if (res.success) {
                "Saved to ${res.folderLabel ?: "File Manager"}"
            } else {
                res.errorMessage ?: "Could not save file"
            }
            _events.emit(MediaDownloadEvent.ShowMessage(msg))
        }
    }

    fun saveItemToCustomUri(itemId: String, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = mediaDownloadEngine.saveItemToCustomSafUri(itemId, destinationUri)
            val msg = if (ok) "Saved to selected File Manager folder" else "Failed to write file"
            _events.emit(MediaDownloadEvent.ShowMessage(msg))
        }
    }

    fun deleteItem(itemId: String) {
        viewModelScope.launch {
            mediaDownloadEngine.deleteItem(itemId)
            if (previewItem.value?.id == itemId) {
                previewItem.value = null
            }
            _events.emit(MediaDownloadEvent.ShowMessage("Deleted from library"))
        }
    }

    fun openPreview(item: DownloadedMediaItem) {
        previewItem.value = item
    }

    fun dismissPreview() {
        previewItem.value = null
    }

    fun editInStudio(item: DownloadedMediaItem) {
        if (isPreparingProject.value) return
        val sourceFile = File(item.localFilePath)
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            viewModelScope.launch {
                _events.emit(MediaDownloadEvent.ShowMessage("Media file is missing on disk"))
            }
            return
        }

        isPreparingProject.value = true
        viewModelScope.launch {
            try {
                val existingFromRoute = projectId?.takeIf { it.isNotBlank() }?.let {
                    projectRepository.getProject(it)
                }
                val existing = existingFromRoute ?: run {
                    val prefs = preferencesRepository.userPreferences.first()
                    val cleanName = item.title.take(36).ifBlank { "Ray Edit" }
                    projectRepository.createProject(cleanName, prefs.defaultAspectRatio)
                }
                val targetProjectId = existing.id

                val asset = mediaStorageManager.importUri(
                    uri = Uri.fromFile(sourceFile),
                    projectId = targetProjectId,
                    fallbackType = item.mediaType
                ).copy(
                    displayName = item.title,
                    durationMillis = item.durationMillis.coerceAtLeast(1000L),
                    thumbnailPath = item.thumbnailPath
                )

                projectRepository.addMediaAssets(listOf(asset))

                val timeline = TimelineProjectData.fromJson(existing.timelineJson)
                val updatedTimeline = if (asset.mediaType == MediaType.AUDIO) {
                    val peaks = runCatching {
                        mediaStorageManager.extractAudioWaveform(asset.uriString)
                    }.getOrElse { List(36) { 0.35f } }
                    val dur = asset.durationMillis.coerceAtLeast(1000L)
                    val audioClip = AudioClipItem(
                        id = IdGenerator.newId(),
                        assetId = asset.id,
                        sourceUri = asset.uriString,
                        displayName = item.title,
                        startTimeMs = 0L,
                        originalDurationMs = dur,
                        trimStartMs = 0L,
                        trimEndMs = dur,
                        waveformPeaks = peaks
                    )
                    timeline.copy(
                        audioClips = timeline.audioClips + audioClip,
                        canvas = timeline.canvas.copy(aspectRatio = existing.aspectRatio)
                    )
                } else {
                    val dur = asset.durationMillis.coerceAtLeast(500L)
                    val videoClip = VideoClipItem(
                        id = IdGenerator.newId(),
                        assetId = asset.id,
                        sourceUri = asset.uriString,
                        displayName = item.title,
                        mediaType = asset.mediaType,
                        thumbnailPath = asset.thumbnailPath,
                        originalDurationMs = dur,
                        trimStartMs = 0L,
                        trimEndMs = dur
                    )
                    timeline.copy(
                        videoClips = timeline.videoClips + videoClip,
                        canvas = timeline.canvas.copy(aspectRatio = existing.aspectRatio)
                    )
                }

                val thumb = existing.thumbnailPath ?: asset.thumbnailPath
                projectRepository.updateProject(
                    existing.copy(
                        durationMillis = updatedTimeline.totalDurationMillis(),
                        clipCount = updatedTimeline.videoClips.size + updatedTimeline.audioClips.size,
                        thumbnailPath = thumb,
                        timelineJson = TimelineProjectData.toJson(updatedTimeline)
                    )
                )

                previewItem.value = null
                _events.emit(MediaDownloadEvent.OpenEditor(targetProjectId))
            } catch (t: Throwable) {
                _events.emit(
                    MediaDownloadEvent.ShowMessage(t.localizedMessage ?: "Failed to open in studio")
                )
            } finally {
                isPreparingProject.value = false
            }
        }
    }

    class Factory(
        private val projectId: String?,
        private val initialUrl: String?,
        private val mediaDownloadEngine: MediaDownloadEngine,
        private val mediaStorageManager: MediaStorageManager,
        private val projectRepository: ProjectRepository,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MediaDownloadViewModel(
                projectId = projectId,
                initialUrl = initialUrl,
                mediaDownloadEngine = mediaDownloadEngine,
                mediaStorageManager = mediaStorageManager,
                projectRepository = projectRepository,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
