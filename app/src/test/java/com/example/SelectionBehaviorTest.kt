package com.example

import com.example.core.model.MediaType
import com.example.domain.model.AudioClipItem
import com.example.domain.model.EffectSettings
import com.example.domain.model.FilterSettings
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.MaskSettings
import com.example.domain.model.StickerOverlayItem
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset
import com.example.feature.editor.ActiveLayerTarget
import com.example.feature.editor.EditorToolTab
import com.example.feature.editor.TimelineSelectionReducer
import com.example.feature.editor.TimelineSelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectionBehaviorTest {

    private fun sampleTimeline(): TimelineProjectData {
        val clip1 = VideoClipItem(
            id = "clip-1",
            assetId = "asset-1",
            sourceUri = "file:///tmp/v1.mp4",
            mediaType = MediaType.VIDEO,
            displayName = "Clip 1",
            originalDurationMs = 4000L,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            effect = EffectSettings(preset = VideoEffectPreset.GLITCH, durationMs = 1500L),
            filter = FilterSettings(preset = VideoFilterPreset.VINTAGE),
            mask = MaskSettings(preset = VideoMaskPreset.CIRCLE),
            transitionOut = TransitionSettings(preset = TransitionPreset.WHIP_PAN, durationMs = 600L)
        )
        val clip2 = VideoClipItem(
            id = "clip-2",
            assetId = "asset-2",
            sourceUri = "file:///tmp/v2.mp4",
            mediaType = MediaType.VIDEO,
            displayName = "Clip 2",
            originalDurationMs = 4000L,
            trimStartMs = 0L,
            trimEndMs = 4000L
        )
        val text1 = TextOverlayItem(
            id = "txt-1",
            text = "Hello",
            startTimeMs = 500L,
            durationMs = 3000L
        )
        val sticker1 = StickerOverlayItem(
            id = "stk-1",
            emojiOrCode = "🔥",
            label = "Fire",
            startTimeMs = 500L,
            durationMs = 3000L
        )
        val overlay1 = ImageOverlayItem(
            id = "ovl-1",
            sourceUri = "file:///tmp/img.png",
            thumbnailPath = null,
            displayName = "Logo",
            startTimeMs = 500L,
            durationMs = 3000L
        )
        val audio1 = AudioClipItem(
            id = "aud-1",
            assetId = "aud-asset-1",
            sourceUri = "file:///tmp/bgm.mp3",
            displayName = "BGM",
            startTimeMs = 0L,
            originalDurationMs = 5000L,
            trimStartMs = 0L,
            trimEndMs = 5000L
        )
        return TimelineProjectData(
            videoClips = listOf(clip1, clip2),
            audioClips = listOf(audio1),
            textLayers = listOf(text1),
            stickerLayers = listOf(sticker1),
            imageOverlays = listOf(overlay1)
        )
    }

    private fun assertOnlyTargetSelected(
        state: TimelineSelectionState,
        expectedTarget: ActiveLayerTarget,
        expectedVideoId: String? = null,
        expectedAudioId: String? = null,
        expectedTextId: String? = null,
        expectedStickerId: String? = null,
        expectedOverlayId: String? = null
    ) {
        assertEquals(expectedTarget, state.activeTarget)
        assertEquals(expectedVideoId, state.selectedVideoClipId)
        assertEquals(expectedAudioId, state.selectedAudioClipId)
        assertEquals(expectedTextId, state.selectedTextId)
        assertEquals(expectedStickerId, state.selectedStickerId)
        assertEquals(expectedOverlayId, state.selectedImageOverlayId)
    }

    @Test
    fun `selecting each layer type automatically deselects the previous selection`() {
        var state = TimelineSelectionReducer.selectVideoClip("clip-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.VIDEO_CLIP, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.selectTextLayer("txt-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.TEXT_LAYER, expectedTextId = "txt-1")

        state = TimelineSelectionReducer.selectStickerLayer("stk-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.STICKER_LAYER, expectedStickerId = "stk-1")

        state = TimelineSelectionReducer.selectImageOverlay("ovl-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.IMAGE_OVERLAY, expectedOverlayId = "ovl-1")

        state = TimelineSelectionReducer.selectAudioClip("aud-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.AUDIO_CLIP, expectedAudioId = "aud-1")

        state = TimelineSelectionReducer.selectEffectForClip("clip-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.EFFECT, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.selectFilterForClip("clip-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.FILTER, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.selectMaskForClip("clip-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.MASK, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.selectTransitionForClip("clip-1")
        assertOnlyTargetSelected(state, ActiveLayerTarget.TRANSITION, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.clear()
        assertOnlyTargetSelected(state, ActiveLayerTarget.NONE)
    }

    @Test
    fun `switching across every EditorToolTab cleanly deselects previous tool layers`() {
        val timeline = sampleTimeline()
        val playheadMs = 1000L

        var state = TimelineSelectionReducer.forTool(
            current = TimelineSelectionState(),
            tool = EditorToolTab.EDIT,
            timeline = timeline,
            playheadMs = playheadMs
        )
        assertOnlyTargetSelected(state, ActiveLayerTarget.VIDEO_CLIP, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.TEXT, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.TEXT_LAYER, expectedTextId = "txt-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.STICKERS, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.STICKER_LAYER, expectedStickerId = "stk-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.OVERLAY, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.IMAGE_OVERLAY, expectedOverlayId = "ovl-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.AUDIO, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.AUDIO_CLIP, expectedAudioId = "aud-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.FILTERS, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.FILTER, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.EFFECTS, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.EFFECT, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.TRANSITIONS, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.TRANSITION, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.MASK, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.MASK, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.ADJUST, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.VIDEO_CLIP, expectedVideoId = "clip-1")

        state = TimelineSelectionReducer.forTool(state, EditorToolTab.CANVAS, timeline, playheadMs)
        assertOnlyTargetSelected(state, ActiveLayerTarget.NONE)
    }

    @Test
    fun `reconcile preserves NONE and clears missing deleted target without resurrecting others`() {
        val timeline = sampleTimeline()

        // Explicitly cleared selection stays cleared
        val clearedReconciled = TimelineSelectionReducer.reconcile(TimelineSelectionState(), timeline)
        assertOnlyTargetSelected(clearedReconciled, ActiveLayerTarget.NONE)

        // When selected text layer is removed from timeline, selection becomes NONE instead of selecting video/audio
        val hadText = TimelineSelectionReducer.selectTextLayer("txt-1")
        val withoutText = timeline.copy(textLayers = emptyList())
        val afterTextDeleted = TimelineSelectionReducer.reconcile(hadText, withoutText)
        assertOnlyTargetSelected(afterTextDeleted, ActiveLayerTarget.NONE)

        // When selected mask is reset to NONE on the clip, mask selection clears cleanly
        val hadMask = TimelineSelectionReducer.selectMaskForClip("clip-1")
        val withoutMask = timeline.copy(
            videoClips = timeline.videoClips.map {
                if (it.id == "clip-1") it.copy(mask = MaskSettings(preset = VideoMaskPreset.NONE)) else it
            }
        )
        val afterMaskReset = TimelineSelectionReducer.reconcile(hadMask, withoutMask)
        assertEquals(ActiveLayerTarget.NONE, afterMaskReset.activeTarget)
        assertNull(afterMaskReset.selectedVideoClipId)
    }
}
