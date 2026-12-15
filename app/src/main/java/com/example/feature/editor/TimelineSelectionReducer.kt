package com.example.feature.editor

import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset

data class TimelineSelectionState(
    val activeTarget: ActiveLayerTarget = ActiveLayerTarget.NONE,
    val selectedVideoClipId: String? = null,
    val selectedAudioClipId: String? = null,
    val selectedTextId: String? = null,
    val selectedStickerId: String? = null,
    val selectedImageOverlayId: String? = null
)

object TimelineSelectionReducer {

    fun clear(): TimelineSelectionState = TimelineSelectionState()

    fun selectVideoClip(clipId: String?): TimelineSelectionState =
        if (clipId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.VIDEO_CLIP,
            selectedVideoClipId = clipId
        )

    fun selectAudioClip(audioId: String?): TimelineSelectionState =
        if (audioId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.AUDIO_CLIP,
            selectedAudioClipId = audioId
        )

    fun selectTextLayer(textId: String?): TimelineSelectionState =
        if (textId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.TEXT_LAYER,
            selectedTextId = textId
        )

    fun selectStickerLayer(stickerId: String?): TimelineSelectionState =
        if (stickerId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.STICKER_LAYER,
            selectedStickerId = stickerId
        )

    fun selectImageOverlay(overlayId: String?): TimelineSelectionState =
        if (overlayId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.IMAGE_OVERLAY,
            selectedImageOverlayId = overlayId
        )

    fun selectEffectForClip(clipId: String?): TimelineSelectionState =
        if (clipId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.EFFECT,
            selectedVideoClipId = clipId
        )

    fun selectFilterForClip(clipId: String?): TimelineSelectionState =
        if (clipId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.FILTER,
            selectedVideoClipId = clipId
        )

    fun selectMaskForClip(clipId: String?): TimelineSelectionState =
        if (clipId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.MASK,
            selectedVideoClipId = clipId
        )

    fun selectTransitionForClip(clipId: String?): TimelineSelectionState =
        if (clipId == null) clear()
        else TimelineSelectionState(
            activeTarget = ActiveLayerTarget.TRANSITION,
            selectedVideoClipId = clipId
        )

    fun resolveVideoClipId(
        current: TimelineSelectionState,
        timeline: TimelineProjectData,
        playheadMs: Long
    ): String? {
        val currentValid = current.selectedVideoClipId?.takeIf { id ->
            timeline.videoClips.any { it.id == id }
        }
        if (currentValid != null) return currentValid
        val atPlayhead = timeline.clipStartOffsets().firstOrNull { (clip, start) ->
            playheadMs >= start && playheadMs <= start + clip.effectiveDurationMs
        }?.first?.id
        return atPlayhead ?: timeline.videoClips.firstOrNull()?.id
    }

    fun forTool(
        current: TimelineSelectionState,
        tool: EditorToolTab,
        timeline: TimelineProjectData,
        playheadMs: Long
    ): TimelineSelectionState {
        return when (tool) {
            EditorToolTab.EDIT,
            EditorToolTab.ADJUST -> selectVideoClip(resolveVideoClipId(current, timeline, playheadMs))

            EditorToolTab.EFFECTS -> selectEffectForClip(resolveVideoClipId(current, timeline, playheadMs))

            EditorToolTab.FILTERS -> selectFilterForClip(resolveVideoClipId(current, timeline, playheadMs))

            EditorToolTab.MASK -> selectMaskForClip(resolveVideoClipId(current, timeline, playheadMs))

            EditorToolTab.TRANSITIONS -> selectTransitionForClip(resolveVideoClipId(current, timeline, playheadMs))

            EditorToolTab.AUDIO -> {
                val validExisting = current.selectedAudioClipId?.takeIf { id ->
                    current.activeTarget == ActiveLayerTarget.AUDIO_CLIP &&
                        timeline.audioClips.any { it.id == id }
                }
                val atPlayhead = timeline.audioClips.firstOrNull {
                    playheadMs in it.startTimeMs..(it.startTimeMs + it.effectiveDurationMs)
                }?.id
                val targetId = validExisting ?: atPlayhead ?: timeline.audioClips.firstOrNull()?.id
                selectAudioClip(targetId)
            }

            EditorToolTab.TEXT -> {
                val validExisting = current.selectedTextId?.takeIf { id ->
                    current.activeTarget == ActiveLayerTarget.TEXT_LAYER &&
                        timeline.textLayers.any { it.id == id }
                }
                val atPlayhead = timeline.textLayers.firstOrNull {
                    playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                }?.id
                selectTextLayer(validExisting ?: atPlayhead)
            }

            EditorToolTab.STICKERS -> {
                val validExisting = current.selectedStickerId?.takeIf { id ->
                    current.activeTarget == ActiveLayerTarget.STICKER_LAYER &&
                        timeline.stickerLayers.any { it.id == id }
                }
                val atPlayhead = timeline.stickerLayers.firstOrNull {
                    playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                }?.id
                selectStickerLayer(validExisting ?: atPlayhead)
            }

            EditorToolTab.OVERLAY -> {
                val validExisting = current.selectedImageOverlayId?.takeIf { id ->
                    current.activeTarget == ActiveLayerTarget.IMAGE_OVERLAY &&
                        timeline.imageOverlays.any { it.id == id }
                }
                val atPlayhead = timeline.imageOverlays.firstOrNull {
                    playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                }?.id
                selectImageOverlay(validExisting ?: atPlayhead)
            }

            EditorToolTab.CANVAS -> clear()
        }
    }

    fun reconcile(
        current: TimelineSelectionState,
        timeline: TimelineProjectData
    ): TimelineSelectionState {
        return when (current.activeTarget) {
            ActiveLayerTarget.NONE -> clear()

            ActiveLayerTarget.VIDEO_CLIP -> {
                val validId = current.selectedVideoClipId?.takeIf { id ->
                    timeline.videoClips.any { it.id == id }
                } ?: timeline.videoClips.firstOrNull()?.id
                selectVideoClip(validId)
            }

            ActiveLayerTarget.AUDIO_CLIP -> {
                val validId = current.selectedAudioClipId?.takeIf { id ->
                    timeline.audioClips.any { it.id == id }
                }
                selectAudioClip(validId)
            }

            ActiveLayerTarget.TEXT_LAYER -> {
                val validId = current.selectedTextId?.takeIf { id ->
                    timeline.textLayers.any { it.id == id }
                }
                selectTextLayer(validId)
            }

            ActiveLayerTarget.STICKER_LAYER -> {
                val validId = current.selectedStickerId?.takeIf { id ->
                    timeline.stickerLayers.any { it.id == id }
                }
                selectStickerLayer(validId)
            }

            ActiveLayerTarget.IMAGE_OVERLAY -> {
                val validId = current.selectedImageOverlayId?.takeIf { id ->
                    timeline.imageOverlays.any { it.id == id }
                }
                selectImageOverlay(validId)
            }

            ActiveLayerTarget.EFFECT -> {
                val clip = timeline.videoClips.firstOrNull { it.id == current.selectedVideoClipId }
                if (clip != null && clip.effect.preset != VideoEffectPreset.NONE) {
                    selectEffectForClip(clip.id)
                } else {
                    clear()
                }
            }

            ActiveLayerTarget.FILTER -> {
                val clip = timeline.videoClips.firstOrNull { it.id == current.selectedVideoClipId }
                if (clip != null && clip.filter.preset != VideoFilterPreset.NONE) {
                    selectFilterForClip(clip.id)
                } else {
                    clear()
                }
            }

            ActiveLayerTarget.MASK -> {
                val clip = timeline.videoClips.firstOrNull { it.id == current.selectedVideoClipId }
                if (clip != null && clip.mask.preset != VideoMaskPreset.NONE) {
                    selectMaskForClip(clip.id)
                } else {
                    clear()
                }
            }

            ActiveLayerTarget.TRANSITION -> {
                val clip = timeline.videoClips.firstOrNull { it.id == current.selectedVideoClipId }
                if (clip != null) {
                    selectTransitionForClip(clip.id)
                } else {
                    clear()
                }
            }
        }
    }
}
