package com.example.feature.media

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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MediaFilterTab(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    IMAGE("Photos"),
    AUDIO("Audio")
}

enum class MediaSortOption(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    DURATION("Duration")
}

data class MediaImportUiState(
    val stagedAssets: List<MediaAsset> = emptyList(),
    val libraryAssets: List<MediaAsset> = emptyList(),
    val selectedFilter: MediaFilterTab = MediaFilterTab.ALL,
    val sortOption: MediaSortOption = MediaSortOption.NEWEST,
    val searchQuery: String = "",
    val previewAsset: MediaAsset? = null,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null
)

sealed interface MediaImportEvent {
    data class OpenEditor(val projectId: String) : MediaImportEvent
    data class ShowMessage(val message: String) : MediaImportEvent
}

class MediaImportViewModel(
    private val projectId: String?,
    private val projectRepository: ProjectRepository,
    private val preferencesRepository: PreferencesRepository,
    private val mediaStorageManager: MediaStorageManager
) : ViewModel() {

    private val stagedAssets = MutableStateFlow<List<MediaAsset>>(emptyList())
    private val selectedFilter = MutableStateFlow(MediaFilterTab.ALL)
    private val sortOption = MutableStateFlow(MediaSortOption.NEWEST)
    private val searchQuery = MutableStateFlow("")
    private val previewAsset = MutableStateFlow<MediaAsset?>(null)
    private val isProcessing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<MediaImportEvent>()
    val events: SharedFlow<MediaImportEvent> = _events.asSharedFlow()

    val uiState: StateFlow<MediaImportUiState> = combine(
        stagedAssets,
        projectRepository.observeAllMediaAssets(),
        selectedFilter,
        sortOption,
        searchQuery,
        previewAsset,
        isProcessing,
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val staged = values[0] as List<MediaAsset>
        @Suppress("UNCHECKED_CAST")
        val allSaved = values[1] as List<MediaAsset>
        val filter = values[2] as MediaFilterTab
        val sort = values[3] as MediaSortOption
        val query = values[4] as String
        val preview = values[5] as MediaAsset?
        val processing = values[6] as Boolean
        val msg = values[7] as String?

        val stagedIds = staged.map { it.id }.toSet()
        val dedupLibrary = allSaved
            .filter { lib -> staged.none { assetMatches(it, lib) } }
            .distinctBy { "${it.displayName}_${it.fileSizeBytes}" }

        val filteredLibrary = applyFilterAndSort(dedupLibrary, filter, sort, query).distinctBy { it.id }
        val filteredStaged = applyFilterAndSort(staged, filter, sort, query).distinctBy { it.id }

        MediaImportUiState(
            stagedAssets = filteredStaged,
            libraryAssets = filteredLibrary,
            selectedFilter = filter,
            sortOption = sort,
            searchQuery = query,
            previewAsset = preview,
            isProcessing = processing,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MediaImportUiState()
    )

    private fun assetMatches(a: MediaAsset, b: MediaAsset): Boolean =
        a.id == b.id || (a.uriString == b.uriString && a.displayName == b.displayName)

    private fun isLocalFileMissing(uriString: String): Boolean {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return true
        if (parsed.scheme != "file") return false
        val path = parsed.path ?: return true
        val file = java.io.File(path)
        return !file.exists() || file.length() <= 0L
    }

    private fun applyFilterAndSort(
        list: List<MediaAsset>,
        filter: MediaFilterTab,
        sort: MediaSortOption,
        query: String
    ): List<MediaAsset> {
        val q = query.trim().lowercase()
        return list
            .filter { asset ->
                val typeMatches = when (filter) {
                    MediaFilterTab.ALL -> true
                    MediaFilterTab.VIDEO -> asset.mediaType == MediaType.VIDEO
                    MediaFilterTab.IMAGE -> asset.mediaType == MediaType.IMAGE
                    MediaFilterTab.AUDIO -> asset.mediaType == MediaType.AUDIO
                }
                val queryMatches = q.isEmpty() || asset.displayName.lowercase().contains(q)
                typeMatches && queryMatches
            }
            .let { filtered ->
                when (sort) {
                    MediaSortOption.NEWEST -> filtered.sortedByDescending { it.addedAtMillis }
                    MediaSortOption.NAME -> filtered.sortedBy { it.displayName.lowercase() }
                    MediaSortOption.DURATION -> filtered.sortedByDescending { it.durationMillis }
                }
            }
    }

    fun importUris(uris: List<Uri>, fallbackType: MediaType) {
        if (uris.isEmpty() || isProcessing.value) return
        viewModelScope.launch {
            isProcessing.value = true
            statusMessage.value = "Importing ${uris.size} file(s)..."
            val imported = mutableListOf<MediaAsset>()
            var failedCount = 0
            for (uri in uris) {
                val result = runCatching {
                    mediaStorageManager.importUri(
                        uri = uri,
                        projectId = projectId.orEmpty(),
                        fallbackType = fallbackType
                    )
                }
                val asset = result.getOrNull()
                if (asset != null && (asset.fileSizeBytes > 0L || asset.durationMillis > 0L || asset.width > 0)) {
                    imported.add(asset)
                } else {
                    failedCount++
                }
            }
            if (imported.isNotEmpty()) {
                stagedAssets.update { (it + imported).distinctBy { asset -> asset.id } }
            }
            isProcessing.value = false
            val msg = when {
                imported.isNotEmpty() && failedCount > 0 ->
                    "Imported ${imported.size} clip(s); $failedCount file(s) couldn't be read"
                imported.isNotEmpty() ->
                    "Added ${imported.size} clip(s) to selection"
                else ->
                    "Couldn't read selected media file(s)"
            }
            statusMessage.value = msg
            _events.emit(MediaImportEvent.ShowMessage(msg))
        }
    }

    fun stageFromLibrary(asset: MediaAsset) {
        if (isLocalFileMissing(asset.uriString)) {
            viewModelScope.launch {
                _events.emit(MediaImportEvent.ShowMessage("This media file is no longer available on device"))
            }
            return
        }
        if (stagedAssets.value.any { assetMatches(it, asset) }) return
        stagedAssets.update { it + asset.copy(id = IdGenerator.newId(), addedAtMillis = System.currentTimeMillis()) }
    }

    fun removeStagedAsset(assetId: String) {
        stagedAssets.update { list -> list.filterNot { it.id == assetId } }
    }

    fun toggleStageFromPreview(asset: MediaAsset) {
        val existingStaged = stagedAssets.value.firstOrNull { assetMatches(it, asset) }
        if (existingStaged != null) {
            removeStagedAsset(existingStaged.id)
        } else {
            stageFromLibrary(asset)
        }
    }

    fun selectFilter(tab: MediaFilterTab) {
        selectedFilter.value = tab
    }

    fun selectSort(option: MediaSortOption) {
        sortOption.value = option
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun openPreview(asset: MediaAsset) {
        previewAsset.value = asset
    }

    fun dismissPreview() {
        previewAsset.value = null
    }

    fun confirmImportAndOpenEditor() {
        val staged = stagedAssets.value
        if (staged.isEmpty() || isProcessing.value) return
        isProcessing.value = true

        viewModelScope.launch {
            try {
                val existingFromRoute = projectId?.takeIf { it.isNotBlank() }?.let {
                    projectRepository.getProject(it)
                }
                val existing = existingFromRoute ?: run {
                    val prefs = preferencesRepository.userPreferences.first()
                    val baseName = staged.first().displayName
                        .substringBeforeLast(".")
                        .ifBlank { "Ray Edit" }
                    projectRepository.createProject(baseName, prefs.defaultAspectRatio)
                }
                val targetProjectId = existing.id

                val resolvedAssets = mutableListOf<MediaAsset>()
                for (rawAsset in staged.distinctBy { it.id }) {
                    val normalized = if (rawAsset.uriString.startsWith("content://")) {
                        runCatching {
                            mediaStorageManager.importUri(
                                uri = Uri.parse(rawAsset.uriString),
                                projectId = targetProjectId,
                                fallbackType = rawAsset.mediaType
                            ).copy(
                                id = rawAsset.id,
                                displayName = rawAsset.displayName
                            )
                        }.getOrElse { rawAsset.copy(projectId = targetProjectId) }
                    } else {
                        rawAsset.copy(projectId = targetProjectId)
                    }
                    if (!isLocalFileMissing(normalized.uriString)) {
                        resolvedAssets.add(normalized)
                    }
                }

                if (resolvedAssets.isEmpty()) {
                    _events.emit(MediaImportEvent.ShowMessage("Selected media file(s) could not be accessed"))
                    return@launch
                }

                projectRepository.addMediaAssets(resolvedAssets)

                val timeline = TimelineProjectData.fromJson(existing.timelineJson)
                val newVideoClips = mutableListOf<VideoClipItem>()
                val newAudioClips = mutableListOf<AudioClipItem>()

                for (asset in resolvedAssets) {
                    if (asset.mediaType == MediaType.AUDIO) {
                        val peaks = runCatching {
                            mediaStorageManager.extractAudioWaveform(asset.uriString)
                        }.getOrElse { List(36) { 0.35f } }
                        val dur = asset.durationMillis.coerceAtLeast(1000L)
                        newAudioClips.add(
                            AudioClipItem(
                                id = IdGenerator.newId(),
                                assetId = asset.id,
                                sourceUri = asset.uriString,
                                displayName = asset.displayName,
                                startTimeMs = 0L,
                                originalDurationMs = dur,
                                trimStartMs = 0L,
                                trimEndMs = dur,
                                waveformPeaks = peaks
                            )
                        )
                    } else {
                        val dur = if (asset.mediaType == MediaType.IMAGE) {
                            3000L
                        } else {
                            asset.durationMillis.coerceAtLeast(500L)
                        }
                        newVideoClips.add(
                            VideoClipItem(
                                id = IdGenerator.newId(),
                                assetId = asset.id,
                                sourceUri = asset.uriString,
                                displayName = asset.displayName,
                                mediaType = asset.mediaType,
                                thumbnailPath = asset.thumbnailPath,
                                originalDurationMs = dur,
                                trimStartMs = 0L,
                                trimEndMs = dur
                            )
                        )
                    }
                }

                val updatedTimeline = timeline.copy(
                    videoClips = timeline.videoClips + newVideoClips,
                    audioClips = timeline.audioClips + newAudioClips,
                    canvas = timeline.canvas.copy(aspectRatio = existing.aspectRatio)
                )

                val firstThumb = existing.thumbnailPath
                    ?: resolvedAssets.firstOrNull { !it.thumbnailPath.isNullOrBlank() }?.thumbnailPath

                projectRepository.updateProject(
                    existing.copy(
                        durationMillis = updatedTimeline.totalDurationMillis(),
                        clipCount = updatedTimeline.videoClips.size + updatedTimeline.audioClips.size,
                        thumbnailPath = firstThumb,
                        timelineJson = TimelineProjectData.toJson(updatedTimeline)
                    )
                )

                _events.emit(MediaImportEvent.OpenEditor(targetProjectId))
            } catch (t: Throwable) {
                _events.emit(MediaImportEvent.ShowMessage(t.message ?: "Failed to add clips to project"))
            } finally {
                isProcessing.value = false
            }
        }
    }

    class Factory(
        private val projectId: String?,
        private val projectRepository: ProjectRepository,
        private val preferencesRepository: PreferencesRepository,
        private val mediaStorageManager: MediaStorageManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MediaImportViewModel(
                projectId = projectId,
                projectRepository = projectRepository,
                preferencesRepository = preferencesRepository,
                mediaStorageManager = mediaStorageManager
            ) as T
        }
    }
}
