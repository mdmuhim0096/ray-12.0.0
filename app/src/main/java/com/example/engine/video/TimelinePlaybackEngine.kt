package com.example.engine.video

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.model.MediaType
import com.example.domain.model.CanvasSettings
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal object PlaybackPlayPolicy {
    fun shouldRestartFromZero(
        isPlaybackEnded: Boolean,
        playheadMs: Long,
        videoTotalDurationMs: Long,
        totalDurationMs: Long,
        hasExplicitSeekTarget: Boolean
    ): Boolean {
        if (hasExplicitSeekTarget) return false
        if (isPlaybackEnded) return true
        val videoEndThreshold = (videoTotalDurationMs - 40L).coerceAtLeast(0L)
        if (videoTotalDurationMs > 40L && playheadMs >= videoEndThreshold) return true
        val totalEndThreshold = (totalDurationMs - 40L).coerceAtLeast(0L)
        return totalDurationMs > 40L && playheadMs >= totalEndThreshold
    }

    fun isBlurPreset(preset: VideoEffectPreset): Boolean = when (preset) {
        VideoEffectPreset.BLUR,
        VideoEffectPreset.GAUSSIAN_BLUR,
        VideoEffectPreset.MOTION_BLUR,
        VideoEffectPreset.HALO_BLUR,
        VideoEffectPreset.ZOOM_BLUR -> true
        else -> false
    }
}

@OptIn(UnstableApi::class)
class TimelinePlaybackEngine(
    context: Context,
    private val scope: CoroutineScope
) {
    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _activeClipIndex = MutableStateFlow(0)
    val activeClipIndex: StateFlow<Int> = _activeClipIndex.asStateFlow()

    private val _playerError = MutableStateFlow<String?>(null)
    val playerError: StateFlow<String?> = _playerError.asStateFlow()

    private var clipOffsets: List<Pair<VideoClipItem, Long>> = emptyList()
    private var currentCanvas: CanvasSettings = CanvasSettings()
    private var totalDurationMs: Long = 0L
    private var videoTotalDurationMs: Long = 0L
    private var playheadJob: Job? = null
    private var lastTimelineHash: Int = 0
    private var appliedEffectPayload: Any? = null
    private var appliedEffectsActive: Boolean = false
    private var glEffectsDisabledForPreview: Boolean = false
    private var recoveryAttemptedForCurrentMedia: Boolean = false
    private var hasExplicitSeekTarget: Boolean = false

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                _isPlaying.value = isPlayingNow
                if (isPlayingNow) startPlayheadPolling() else stopPlayheadPolling()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = runCatching { player.currentMediaItemIndex }.getOrDefault(0)
                if (index in clipOffsets.indices) {
                    _activeClipIndex.value = index
                    applyClipParametersForIndex(index)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    recoveryAttemptedForCurrentMedia = false
                } else if (playbackState == Player.STATE_ENDED) {
                    _isPlaying.value = false
                    stopPlayheadPolling()
                    hasExplicitSeekTarget = false
                    _playheadMs.value = videoTotalDurationMs.coerceAtMost(totalDurationMs)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.e("RayPlayback", "ExoPlayer error (${error.errorCodeName})", error)
                val wasPlayRequested = runCatching { player.playWhenReady || player.isPlaying }.getOrDefault(false)
                val isVideoSinkFailure = appliedEffectsActive ||
                    error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED

                if (isVideoSinkFailure || !recoveryAttemptedForCurrentMedia) {
                    if (isVideoSinkFailure) {
                        glEffectsDisabledForPreview = true
                    }
                    recoveryAttemptedForCurrentMedia = true
                    appliedEffectsActive = false
                    appliedEffectPayload = null
                    val recovered = runCatching {
                        val savedPos = _playheadMs.value.coerceIn(0L, totalDurationMs)
                        val (targetIdx, localPos) = resolveClipAndLocalPosition(savedPos)
                        player.stop()
                        runCatching { player.setVideoEffects(emptyList()) }
                        if (clipOffsets.isNotEmpty()) {
                            val mediaItems = clipOffsets.map { (clip, _) -> buildMediaItem(clip) }
                            val safeIdx = targetIdx.coerceIn(0, mediaItems.lastIndex)
                            player.setMediaItems(mediaItems, safeIdx, localPos.coerceAtLeast(0L))
                            player.prepare()
                            if (wasPlayRequested) {
                                player.playWhenReady = true
                                player.play()
                            }
                            true
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                    if (recovered && wasPlayRequested) {
                        return
                    }
                } else {
                    val causeMsg = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                    _playerError.value = causeMsg ?: error.localizedMessage ?: "Unsupported media format"
                }
                _isPlaying.value = false
                stopPlayheadPolling()
            }
        })
    }

    fun syncTimeline(data: TimelineProjectData) {
        currentCanvas = data.canvas
        totalDurationMs = data.totalDurationMillis()
        val newOffsets = data.clipStartOffsets()
        videoTotalDurationMs = newOffsets.sumOf { it.first.effectiveDurationMs }
        val structureHash = newOffsets.map { (c, _) ->
            listOf(
                c.id,
                c.sourceUri,
                c.trimStartMs,
                c.trimEndMs,
                c.speed,
                c.isFrozen,
                c.freezeDurationMs,
                c.isReversed,
                c.reversedFilePath
            )
        }.hashCode()

        clipOffsets = newOffsets

        if (newOffsets.isEmpty()) {
            lastTimelineHash = 0
            appliedEffectPayload = null
            hasExplicitSeekTarget = false
            runCatching { player.stop() }
            if (appliedEffectsActive) {
                appliedEffectsActive = false
                runCatching { player.setVideoEffects(emptyList()) }
            }
            runCatching { player.clearMediaItems() }
            _playheadMs.value = 0L
            return
        }

        if (structureHash != lastTimelineHash) {
            lastTimelineHash = structureHash
            runCatching {
                val wasPlayRequested = player.playWhenReady || player.isPlaying
                val savedPlayhead = _playheadMs.value.coerceIn(0L, totalDurationMs)
                val mediaItems = newOffsets.map { (clip, _) -> buildMediaItem(clip) }
                val (targetIdx, localPos) = resolveClipAndLocalPosition(savedPlayhead)
                val safeIdx = targetIdx.coerceIn(0, mediaItems.lastIndex)
                _activeClipIndex.value = safeIdx

                // Update video effects while player is stopped/idle to avoid VideoSink instability
                player.stop()
                applyClipParametersForIndex(safeIdx, allowEffectRebind = true)
                player.setMediaItems(mediaItems, safeIdx, localPos.coerceAtLeast(0L))
                player.prepare()
                if (wasPlayRequested) {
                    player.playWhenReady = true
                    player.play()
                }
            }.onFailure { err ->
                android.util.Log.e("RayPlayback", "syncTimeline failed", err)
                _playerError.value = err.localizedMessage ?: "Unable to load media clip"
            }
        } else {
            val itemCount = runCatching { player.mediaItemCount }.getOrDefault(0)
            val rawIdx = runCatching { player.currentMediaItemIndex }.getOrDefault(0)
            val maxValidIdx = minOf(newOffsets.lastIndex, (itemCount - 1).coerceAtLeast(0))
            val activeIdx = rawIdx.coerceIn(0, maxValidIdx)
            applyClipParametersForIndex(activeIdx, allowEffectRebind = true)
        }
    }

    fun play(restartIfAtEnd: Boolean = !hasExplicitSeekTarget) {
        if (clipOffsets.isEmpty()) return
        _playerError.value = null

        runCatching {
            if (player.mediaItemCount == 0) {
                val savedPlayhead = _playheadMs.value.coerceIn(0L, totalDurationMs)
                val (targetIdx, localPos) = resolveClipAndLocalPosition(savedPlayhead)
                val mediaItems = clipOffsets.map { (clip, _) -> buildMediaItem(clip) }
                val safeIdx = targetIdx.coerceIn(0, mediaItems.lastIndex)
                applyClipParametersForIndex(safeIdx, allowEffectRebind = true)
                player.setMediaItems(mediaItems, safeIdx, localPos.coerceAtLeast(0L))
                player.prepare()
            }

            val restartFromZero = PlaybackPlayPolicy.shouldRestartFromZero(
                isPlaybackEnded = player.playbackState == Player.STATE_ENDED,
                playheadMs = _playheadMs.value,
                videoTotalDurationMs = videoTotalDurationMs,
                totalDurationMs = totalDurationMs,
                hasExplicitSeekTarget = !restartIfAtEnd
            )
            hasExplicitSeekTarget = false

            if (restartFromZero) {
                seekToInternal(0L, markExplicit = false)
            } else if (player.playbackState == Player.STATE_ENDED) {
                seekToInternal(_playheadMs.value, markExplicit = false)
            }

            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
        }.onFailure { err ->
            android.util.Log.e("RayPlayback", "play failed", err)
            _isPlaying.value = false
            _playerError.value = err.localizedMessage ?: "Unable to start playback"
        }
    }

    fun playFrom(globalPositionMs: Long) {
        if (clipOffsets.isEmpty()) return
        val maxPlayable = (videoTotalDurationMs.takeIf { it > 0L } ?: totalDurationMs)
        val safeTarget = if (maxPlayable > 120L) {
            globalPositionMs.coerceIn(0L, maxPlayable - 80L)
        } else {
            0L
        }
        seekToInternal(safeTarget, markExplicit = true)
        play(restartIfAtEnd = false)
    }

    fun pause() {
        runCatching { player.pause() }
    }

    fun togglePlayPause() {
        val isActive = runCatching {
            player.isPlaying ||
                (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        }.getOrDefault(false)
        if (isActive) pause() else play()
    }

    fun seekTo(globalPositionMs: Long) {
        seekToInternal(globalPositionMs, markExplicit = true)
    }

    private fun seekToInternal(globalPositionMs: Long, markExplicit: Boolean) {
        val clamped = globalPositionMs.coerceIn(0L, totalDurationMs.coerceAtLeast(0L))
        _playheadMs.value = clamped
        hasExplicitSeekTarget = markExplicit
        if (clipOffsets.isEmpty()) return
        val (index, localMs) = resolveClipAndLocalPosition(clamped)
        if (index in clipOffsets.indices) {
            val clip = clipOffsets[index].first
            val mediaSeekMs = if (clip.mediaType == MediaType.IMAGE || clip.isFrozen) {
                localMs
            } else {
                (localMs * clip.speed).toLong().coerceAtLeast(0L)
            }
            runCatching {
                val count = player.mediaItemCount
                if (count <= 0 || index !in 0 until count) return@runCatching
                if (player.currentMediaItemIndex != index) {
                    player.seekTo(index, mediaSeekMs)
                    _activeClipIndex.value = index
                    applyClipParametersForIndex(index)
                } else {
                    player.seekTo(mediaSeekMs)
                }
            }.onFailure { err ->
                android.util.Log.w("RayPlayback", "seekToInternal failed at $index/$mediaSeekMs", err)
            }
        }
    }

    fun stepFrame(forward: Boolean) {
        pause()
        val delta = if (forward) 33L else -33L
        seekTo(_playheadMs.value + delta)
    }

    fun release() {
        stopPlayheadPolling()
        runCatching { player.release() }
    }

    private fun buildMediaItem(clip: VideoClipItem): MediaItem {
        val reversedFile = clip.reversedFilePath?.let { java.io.File(it) }?.takeIf { it.exists() && it.length() > 512L }
        val thumbFile = clip.thumbnailPath?.let { java.io.File(it) }?.takeIf { it.exists() && it.length() > 128L }

        val builder = MediaItem.Builder().setMediaId(clip.id)
        val parsedSourceUri = clip.sourceUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) } ?: Uri.EMPTY

        if (clip.mediaType == MediaType.IMAGE || (clip.isFrozen && thumbFile != null)) {
            val imageUri = if (thumbFile != null) Uri.fromFile(thumbFile) else parsedSourceUri
            builder.setUri(imageUri)
            if (thumbFile != null || clip.sourceUri.endsWith(".jpg", ignoreCase = true) || clip.sourceUri.endsWith(".jpeg", ignoreCase = true)) {
                builder.setMimeType(androidx.media3.common.MimeTypes.IMAGE_JPEG)
            } else if (clip.sourceUri.endsWith(".png", ignoreCase = true)) {
                builder.setMimeType(androidx.media3.common.MimeTypes.IMAGE_PNG)
            }
            builder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(200L))
        } else if (clip.isReversed && reversedFile != null) {
            builder.setUri(Uri.fromFile(reversedFile))
        } else {
            builder.setUri(parsedSourceUri)
            val start = clip.trimStartMs.coerceAtLeast(0L)
            val end = if (clip.isFrozen) {
                (start + clip.freezeDurationMs).coerceAtLeast(start + 200L)
            } else {
                clip.trimEndMs.coerceAtLeast(start + 200L)
            }
            val needsTrim = start > 0L || clip.isFrozen ||
                (clip.originalDurationMs > 0L && end < clip.originalDurationMs - 50L)
            if (needsTrim) {
                builder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(start)
                        .setEndPositionMs(end)
                        .build()
                )
            }
        }
        return builder.build()
    }

    private fun applyClipParametersForIndex(index: Int, allowEffectRebind: Boolean = true) {
        if (index !in clipOffsets.indices) return
        val clip = clipOffsets[index].first
        runCatching {
            val desiredVol = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 1f)
            if (kotlin.math.abs(player.volume - desiredVol) > 0.005f) {
                player.volume = desiredVol
            }
            val desiredSpeed = clip.speed.coerceIn(0.25f, 4f)
            val desiredPitch = clip.voiceEffect.pitch.coerceIn(0.25f, 4f)
            if (player.playbackParameters.speed != desiredSpeed || player.playbackParameters.pitch != desiredPitch) {
                player.playbackParameters = PlaybackParameters(desiredSpeed, desiredPitch)
            }
        }

        val sdkInt = android.os.Build.VERSION.SDK_INT
        if (sdkInt < android.os.Build.VERSION_CODES.TIRAMISU &&
            clip.mediaType == MediaType.VIDEO && !clip.isFrozen
        ) {
            val effects = if (glEffectsDisabledForPreview) {
                emptyList()
            } else if (sdkInt < android.os.Build.VERSION_CODES.S) {
                VideoEffectProcessor.buildClipVideoEffects(
                    clip = clip,
                    canvas = currentCanvas,
                    isExport = false
                )
            } else {
                buildList {
                    if (clip.chromaKey.enabled && clip.chromaKey.tolerance > 0.005f) {
                        add(ChromaKeyGlEffect(clip.chromaKey, backgroundArgb = null))
                    }
                    if (clip.mask.preset != com.example.domain.model.VideoMaskPreset.NONE) {
                        add(VideoMaskGlEffect(clip.mask, backgroundArgb = null))
                    }
                }
            }
            val blurPreset = if (PlaybackPlayPolicy.isBlurPreset(clip.effect.preset)) clip.effect.preset else null
            val blurIntensity = if (blurPreset != null) clip.effect.intensity else 0f
            val newPayload: Any? = if (effects.isEmpty()) {
                null
            } else if (sdkInt < android.os.Build.VERSION_CODES.S) {
                listOf(
                    clip.cropRect,
                    clip.filter,
                    clip.adjustments,
                    clip.chromaKey,
                    clip.mask,
                    blurPreset,
                    blurIntensity
                )
            } else {
                listOf(clip.chromaKey, clip.mask)
            }
            val needsUpdate = newPayload != appliedEffectPayload && (effects.isNotEmpty() || appliedEffectsActive)
            if (needsUpdate && allowEffectRebind && clipOffsets.isNotEmpty()) {
                appliedEffectPayload = newPayload
                appliedEffectsActive = effects.isNotEmpty()
                if (runCatching { player.playbackState }.getOrDefault(Player.STATE_IDLE) == Player.STATE_IDLE) {
                    runCatching { player.setVideoEffects(effects) }
                } else {
                    runCatching {
                        val wasPlayRequested = player.playWhenReady || player.isPlaying
                        val curIdx = player.currentMediaItemIndex.coerceIn(0, clipOffsets.lastIndex)
                        val curPos = player.currentPosition.coerceAtLeast(0L)
                        player.stop()
                        runCatching { player.setVideoEffects(effects) }
                        val mediaItems = clipOffsets.map { (c, _) -> buildMediaItem(c) }
                        player.setMediaItems(mediaItems, curIdx, curPos)
                        player.prepare()
                        if (wasPlayRequested) {
                            player.playWhenReady = true
                            player.play()
                        }
                    }.onFailure {
                        glEffectsDisabledForPreview = true
                        appliedEffectsActive = false
                        appliedEffectPayload = null
                        runCatching { player.setVideoEffects(emptyList()) }
                    }
                }
            }
        }
    }

    private fun resolveClipAndLocalPosition(globalMs: Long): Pair<Int, Long> {
        clipOffsets.forEachIndexed { idx, (clip, startOffset) ->
            val endOffset = startOffset + clip.effectiveDurationMs
            if (globalMs <= endOffset || idx == clipOffsets.lastIndex) {
                val local = (globalMs - startOffset).coerceIn(0L, clip.effectiveDurationMs)
                return idx to local
            }
        }
        return 0 to 0L
    }

    private fun startPlayheadPolling() {
        stopPlayheadPolling()
        playheadJob = scope.launch {
            while (isActive) {
                runCatching {
                    val idx = player.currentMediaItemIndex
                    if (idx in clipOffsets.indices) {
                        val (clip, startOffset) = clipOffsets[idx]
                        val rawPos = player.currentPosition.coerceAtLeast(0L)
                        val scaledPos = if (clip.mediaType == MediaType.IMAGE || clip.isFrozen) {
                            rawPos
                        } else {
                            (rawPos / clip.speed.coerceIn(0.25f, 4f)).toLong()
                        }
                        _playheadMs.value = (startOffset + scaledPos).coerceIn(0L, totalDurationMs)
                    }
                }
                delay(33L)
            }
        }
    }

    private fun stopPlayheadPolling() {
        playheadJob?.cancel()
        playheadJob = null
    }
}
