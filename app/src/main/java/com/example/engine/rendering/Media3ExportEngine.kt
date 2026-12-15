package com.example.engine.rendering

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.ExportConfig
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoCodecPreset
import com.example.engine.audio.TimelineAudioMixRenderer
import com.example.engine.video.VideoEffectProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream

sealed interface ExportRenderState {
    data object Idle : ExportRenderState
    data class Exporting(val progressPercent: Int, val stage: String) : ExportRenderState
    data class Completed(
        val outputPath: String,
        val galleryUri: String?,
        val fileSizeBytes: Long
    ) : ExportRenderState

    data class Failed(val message: String) : ExportRenderState
    data object Cancelled : ExportRenderState
}

@OptIn(UnstableApi::class)
class Media3ExportEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prepJob: Job? = null
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null
    private var activeTempMixFile: File? = null

    private val _state = MutableStateFlow<ExportRenderState>(ExportRenderState.Idle)
    val state: StateFlow<ExportRenderState> = _state.asStateFlow()

    fun isHevcSupported(): Boolean {
        return runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            codecs.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MimeTypes.VIDEO_H265, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }

    fun startExport(
        projectName: String,
        projectData: TimelineProjectData,
        config: ExportConfig
    ) {
        if (projectData.videoClips.isEmpty()) {
            _state.value = ExportRenderState.Failed("Add at least one video or image clip before exporting.")
            return
        }

        val freeBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
        if (freeBytes < 40L * 1024L * 1024L) {
            _state.value = ExportRenderState.Failed("Insufficient device storage space for video export.")
            return
        }

        prepJob?.cancel()
        cleanupTempMix()

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "RayVideo" }
        val outputFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        if (outputFile.exists()) outputFile.delete()

        val (outW, outH) = computeOutputDimensions(config, projectData.canvas.aspectRatio)
        val videoDurationMs = projectData.videoClips.sumOf { it.effectiveDurationMs }.coerceAtLeast(200L)

        _state.value = ExportRenderState.Exporting(1, "Mixing audio & preparing overlays...")

        prepJob = ioScope.launch {
            val mixedAudioFile = runCatching {
                TimelineAudioMixRenderer.renderMixedAudioWav(
                    context = context,
                    timeline = projectData,
                    outputDurationMs = videoDurationMs
                )
            }.getOrNull()
            activeTempMixFile = mixedAudioFile

            val clipOffsets = projectData.clipStartOffsets()
            val preparedVideoItems = runCatching {
                clipOffsets.map { (clip, clipStartMs) ->
                    val clipEndMs = clipStartMs + clip.effectiveDurationMs
                    val mediaBuilder = MediaItem.Builder()
                    val reversedFile = clip.reversedFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 512L }
                    val thumbFile = clip.thumbnailPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 128L }
                    if (clip.mediaType == MediaType.IMAGE || (clip.isFrozen && thumbFile != null)) {
                        val imageUri = if (thumbFile != null) Uri.fromFile(thumbFile) else Uri.parse(clip.sourceUri)
                        mediaBuilder.setUri(imageUri)
                        if (thumbFile != null || clip.sourceUri.endsWith(".jpg", ignoreCase = true) || clip.sourceUri.endsWith(".jpeg", ignoreCase = true)) {
                            mediaBuilder.setMimeType(MimeTypes.IMAGE_JPEG)
                        } else if (clip.sourceUri.endsWith(".png", ignoreCase = true)) {
                            mediaBuilder.setMimeType(MimeTypes.IMAGE_PNG)
                        }
                        mediaBuilder.setImageDurationMs(clip.effectiveDurationMs)
                    } else if (clip.isReversed && reversedFile != null) {
                        mediaBuilder.setUri(Uri.fromFile(reversedFile))
                    } else {
                        mediaBuilder.setUri(Uri.parse(clip.sourceUri))
                        val s = clip.trimStartMs.coerceAtLeast(0L)
                        val e = clip.trimEndMs.coerceAtLeast(s + 200L)
                        mediaBuilder.setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(s)
                                .setEndPositionMs(e)
                                .build()
                        )
                    }

                    val overlayEffect = VideoEffectProcessor.buildExportOverlayEffect(
                        context = context,
                        projectData = projectData,
                        clip = clip,
                        clipStartMs = clipStartMs,
                        clipEndMs = clipEndMs,
                        outputWidth = outW,
                        outputHeight = outH
                    )

                    val videoEffects = VideoEffectProcessor.buildClipVideoEffects(
                        clip = clip,
                        canvas = projectData.canvas,
                        targetWidth = outW,
                        targetHeight = outH,
                        overlayEffects = listOfNotNull(overlayEffect),
                        isExport = true
                    )

                    EditedMediaItem.Builder(mediaBuilder.build())
                        .setRemoveAudio(true)
                        .setFrameRate(config.frameRate.fps)
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()
                }
            }

            val videoItems = preparedVideoItems.getOrElse { err ->
                cleanupTempMix()
                _state.value = ExportRenderState.Failed(err.localizedMessage ?: "Failed to prepare video timeline.")
                return@launch
            }

            mainHandler.post {
                runCatching {
                    _state.value = ExportRenderState.Exporting(4, "Initializing hardware encoder...")

                    val sequences = mutableListOf<EditedMediaItemSequence>()
                    sequences.add(EditedMediaItemSequence.withVideoFrom(videoItems))

                    if (mixedAudioFile != null && mixedAudioFile.exists() && mixedAudioFile.length() > 44L) {
                        val audioItem = EditedMediaItem.Builder(
                            MediaItem.fromUri(Uri.fromFile(mixedAudioFile))
                        ).build()
                        sequences.add(EditedMediaItemSequence.withAudioFrom(listOf(audioItem)))
                    }

                    val composition = Composition.Builder(sequences).build()

                    val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder()
                                .setBitrate(config.targetBitrateBps())
                                .build()
                        )
                        .build()

                    val mimeType = if (config.codec == VideoCodecPreset.H265 && isHevcSupported()) {
                        MimeTypes.VIDEO_H265
                    } else {
                        MimeTypes.VIDEO_H264
                    }

                    val transformer = Transformer.Builder(context.applicationContext)
                        .setVideoMimeType(mimeType)
                        .setEncoderFactory(encoderFactory)
                        .setMaxDelayBetweenMuxerSamplesMs(C.TIME_UNSET)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                stopProgressPolling()
                                cleanupTempMix()
                                val galleryUri = if (config.saveToGallery) {
                                    saveVideoToGallery(outputFile, "${safeName}_${System.currentTimeMillis()}.mp4")
                                } else null
                                _state.value = ExportRenderState.Completed(
                                    outputPath = outputFile.absolutePath,
                                    galleryUri = galleryUri,
                                    fileSizeBytes = outputFile.length()
                                )
                                activeTransformer = null
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                stopProgressPolling()
                                cleanupTempMix()
                                val detail = exportException.cause?.localizedMessage ?: exportException.localizedMessage
                                _state.value = ExportRenderState.Failed(
                                    detail ?: "Export failed during rendering."
                                )
                                activeTransformer = null
                            }
                        })
                        .build()

                    activeTransformer = transformer
                    transformer.start(composition, outputFile.absolutePath)
                    startProgressPolling(transformer)
                }.onFailure { err ->
                    stopProgressPolling()
                    cleanupTempMix()
                    _state.value = ExportRenderState.Failed(err.localizedMessage ?: "Failed to start export.")
                }
            }
        }
    }

    fun cancelExport() {
        prepJob?.cancel()
        prepJob = null
        mainHandler.post {
            stopProgressPolling()
            runCatching { activeTransformer?.cancel() }
            activeTransformer = null
            cleanupTempMix()
            _state.value = ExportRenderState.Cancelled
        }
    }

    fun resetState() {
        _state.value = ExportRenderState.Idle
    }

    private fun cleanupTempMix() {
        runCatching { activeTempMixFile?.delete() }
        activeTempMixFile = null
    }

    private fun startProgressPolling(transformer: Transformer) {
        stopProgressPolling()
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val progressState = transformer.getProgress(holder)
                when (progressState) {
                    Transformer.PROGRESS_STATE_AVAILABLE -> {
                        _state.value = ExportRenderState.Exporting(
                            progressPercent = holder.progress.coerceIn(0, 99),
                            stage = "Encoding video, overlays & audio..."
                        )
                        mainHandler.postDelayed(this, 250L)
                    }
                    Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> {
                        _state.value = ExportRenderState.Exporting(
                            progressPercent = 2,
                            stage = "Initializing hardware encoder..."
                        )
                        mainHandler.postDelayed(this, 250L)
                    }
                    else -> Unit
                }
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun computeOutputDimensions(config: ExportConfig, ratio: AspectRatioPreset): Pair<Int, Int> {
        val baseLong = config.resolution.width
        val wRatio = ratio.widthRatio.coerceAtLeast(1f)
        val hRatio = ratio.heightRatio.coerceAtLeast(1f)
        val (w, h) = if (wRatio >= hRatio) {
            baseLong to (baseLong * (hRatio / wRatio)).toInt()
        } else {
            val shortSide = config.resolution.height
            shortSide to (shortSide * (hRatio / wRatio)).toInt()
        }
        val evenW = (w / 2) * 2
        val evenH = (h / 2) * 2
        return evenW.coerceAtLeast(320) to evenH.coerceAtLeast(320)
    }

    private fun saveVideoToGallery(sourceFile: File, displayName: String): String? {
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Ray")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri.toString()
        }.getOrNull()
    }
}
