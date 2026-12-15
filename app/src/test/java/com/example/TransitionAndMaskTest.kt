package com.example

import com.example.core.model.MediaType
import com.example.domain.model.MaskCategory
import com.example.domain.model.MaskSettings
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionCategory
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoMaskPreset
import com.example.engine.video.VideoMaskMath
import com.example.feature.editor.TransitionMotionEvaluator
import com.example.feature.editor.TransitionOverlayStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TransitionAndMaskTest {

    @Test
    fun `every non-none transition produces non-default motion or overlay`() {
        val activePresets = TransitionPreset.entries.filter { it != TransitionPreset.NONE }
        assertTrue("Expected at least 120 transitions", activePresets.size >= 120)

        activePresets.forEach { preset ->
            val samples = listOf(0.25f, 0.5f, 0.75f, 0.95f)
            val hasEffect = samples.any { p ->
                val m = TransitionMotionEvaluator.evaluateMotionAtProgress(preset, p)
                val o = TransitionMotionEvaluator.resolveOverlayEffect(preset, p)
                m.scaleX != 1f ||
                    m.scaleY != 1f ||
                    m.txNorm != 0f ||
                    m.tyNorm != 0f ||
                    m.rotationDeg != 0f ||
                    m.alphaMult != 1f ||
                    m.blurSigma != 0f ||
                    m.flashLift != 0f ||
                    o.style != TransitionOverlayStyle.NONE
            }
            assertTrue("Transition $preset has no observable effect", hasEffect)
            assertTrue("Transition $preset must belong to a specific category", preset.category != TransitionCategory.ALL)
        }
    }

    @Test
    fun `all 100 video masks belong to valid categories and evaluate valid alpha`() {
        val masks = VideoMaskPreset.entries.filter { it != VideoMaskPreset.NONE }
        assertEquals("Expected exact 100 video masks", 100, masks.size)

        MaskCategory.entries.filter { it != MaskCategory.ALL }.forEach { category ->
            val count = masks.count { it.category == category }
            assertTrue("Category $category should contain masks", count >= 10)
        }

        masks.forEach { preset ->
            val spec = VideoMaskMath.resolveSpec(preset)
            assertTrue("Spec variant for $preset should be >= 0", spec.variant >= 0)
            val settings = MaskSettings(preset = preset, intensity = 1f, feather = 0.05f)
            val centerAlpha = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, settings, timeSec = 0.4f)
            val cornerAlpha = VideoMaskMath.evaluateMaskAlpha(0.02f, 0.02f, settings, timeSec = 0.4f)
            assertTrue("Center alpha out of range for $preset: $centerAlpha", centerAlpha in 0f..1f)
            assertTrue("Corner alpha out of range for $preset: $cornerAlpha", cornerAlpha in 0f..1f)
        }
    }

    @Test
    fun `mask inversion flips evaluated alpha`() {
        val normal = MaskSettings(preset = VideoMaskPreset.CIRCLE, intensity = 1f, inverted = false)
        val inverted = normal.copy(inverted = true)
        val aNormal = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, normal)
        val aInverted = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, inverted)
        assertTrue(aNormal > 0.9f)
        assertTrue(aInverted < 0.1f)
        assertTrue(abs((aNormal + aInverted) - 1f) < 0.01f)
    }

    @Test
    fun `timeline serialization roundtrip preserves new transitions and mask settings`() {
        val clip = VideoClipItem(
            id = "clip-1",
            assetId = "asset-1",
            sourceUri = "file:///tmp/demo.mp4",
            mediaType = MediaType.VIDEO,
            displayName = "demo.mp4",
            originalDurationMs = 5000L,
            trimStartMs = 0L,
            trimEndMs = 5000L,
            transitionOut = TransitionSettings(preset = TransitionPreset.DOLLY_ZOOM, durationMs = 850L),
            mask = MaskSettings(
                preset = VideoMaskPreset.HEADLIGHT_REVEAL,
                centerX = 0.42f,
                centerY = 0.58f,
                scaleX = 0.9f,
                scaleY = 0.9f,
                rotationDeg = 15f,
                feather = 0.12f,
                inverted = true
            )
        )
        val json = TimelineProjectData.toJson(TimelineProjectData(videoClips = listOf(clip)))
        val decoded = TimelineProjectData.fromJson(json)
        val restored = decoded.videoClips.single()
        assertEquals(TransitionPreset.DOLLY_ZOOM, restored.transitionOut.preset)
        assertEquals(850L, restored.transitionOut.durationMs)
        assertEquals(VideoMaskPreset.HEADLIGHT_REVEAL, restored.mask.preset)
        assertEquals(0.42f, restored.mask.centerX, 0.001f)
        assertTrue(restored.mask.inverted)
        assertFalse(restored.mask.preset == VideoMaskPreset.NONE)
    }
}
