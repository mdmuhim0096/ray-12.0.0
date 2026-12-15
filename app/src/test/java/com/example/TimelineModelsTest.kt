package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.MediaType
import com.example.core.model.ResolutionPreset
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.AudioClipItem
import com.example.domain.model.CanvasSettings
import com.example.domain.model.ChromaKeySettings
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.EffectSettings
import com.example.domain.model.ExportConfig
import com.example.domain.model.ExportQualityPreset
import com.example.domain.model.FilterSettings
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.LayerAnimationSettings
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.StickerOverlayItem
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoCodecPreset
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.engine.audio.GainFadeAudioProcessor
import com.example.engine.video.VideoEffectProcessor
import com.example.feature.editor.MotionAnimationEvaluator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineModelsTest {

    @Test
    fun `video clip effectiveDurationMs accounts for trim and speed`() {
        val clip = VideoClipItem(
            id = "v1",
            assetId = "a1",
            sourceUri = "file:///tmp/test.mp4",
            displayName = "Clip 1",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 8_000L,
            speed = 2.0f
        )
        assertEquals(3_000L, clip.effectiveDurationMs)
    }

    @Test
    fun `frozen clip uses freezeDurationMs`() {
        val clip = VideoClipItem(
            id = "v2",
            assetId = "a2",
            sourceUri = "file:///tmp/test.mp4",
            displayName = "Frozen",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 10_000L,
            isFrozen = true,
            freezeDurationMs = 4_200L
        )
        assertEquals(4_200L, clip.effectiveDurationMs)
    }

    @Test
    fun `timeline json roundtrip preserves clips overlays chroma and text spacing`() {
        val original = TimelineProjectData(
            videoClips = listOf(
                VideoClipItem(
                    id = "c1",
                    assetId = "a1",
                    sourceUri = "file:///tmp/1.mp4",
                    displayName = "One",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 5_000L,
                    chromaKey = ChromaKeySettings(
                        enabled = true,
                        keyColorArgb = 0xFF00FF00L,
                        tolerance = 0.4f,
                        softness = 0.2f
                    ),
                    filter = FilterSettings(VideoFilterPreset.CINEMATIC, 0.8f),
                    adjustments = AdjustmentSettings(brightness = 0.2f, vignette = 0.4f),
                    transitionOut = TransitionSettings(TransitionPreset.CROSS_DISSOLVE, 700L)
                )
            ),
            audioClips = listOf(
                AudioClipItem(
                    id = "au1",
                    assetId = "aa1",
                    sourceUri = "file:///tmp/music.mp3",
                    displayName = "Music",
                    startTimeMs = 1_000L,
                    originalDurationMs = 6_000L
                )
            ),
            textLayers = listOf(
                TextOverlayItem(
                    id = "t1",
                    text = "Ray Studio",
                    startTimeMs = 500L,
                    durationMs = 2_500L,
                    letterSpacing = 0.08f,
                    lineHeightMultiplier = 1.4f,
                    rotationDegrees = 15f,
                    outlineColorArgb = 0xFF000000L
                )
            ),
            canvas = CanvasSettings(aspectRatio = AspectRatioPreset.RATIO_16_9)
        )

        val json = TimelineProjectData.toJson(original)
        val restored = TimelineProjectData.fromJson(json)
        assertEquals(original, restored)
        assertEquals(7_000L, restored.totalDurationMillis())
    }

    @Test
    fun `export config scales target bitrate cleanly`() {
        val cfg = ExportConfig(
            resolution = ResolutionPreset.P1080,
            frameRate = FrameRatePreset.FPS_60,
            codec = VideoCodecPreset.H264,
            quality = ExportQualityPreset.HIGH
        )
        assertTrue(cfg.targetBitrateBps() > 10_000_000)
    }

    @Test
    fun `gain fade audio processor scales pcm volume and fade envelope`() {
        val processor = GainFadeAudioProcessor(
            volume = 0.5f,
            clipDurationMs = 2000L,
            fadeInMs = 1000L,
            fadeOutMs = 0L
        )
        processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val sampleCount = 1000 // 1000 ms @ 1000 Hz
        val input = ByteBuffer.allocateDirect(sampleCount * 2).order(ByteOrder.nativeOrder())
        repeat(sampleCount) {
            input.putShort(10_000.toShort())
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())

        val firstSample = output.getShort(0).toInt()
        val midSample = output.getShort(500 * 2).toInt()
        val endSample = output.getShort(999 * 2).toInt()

        assertEquals(0, firstSample)
        assertTrue("Expected mid sample near 2500, got $midSample", midSample in 2300..2700)
        assertTrue("Expected end sample near 5000, got $endSample", endSample in 4700..5100)
    }

    @Test
    fun `chroma key green suppression attenuates green channel in matrix`() {
        val defaultMatrix = VideoEffectProcessor.chromaKeySpillMatrix(
            ChromaKeySettings(enabled = false)
        )
        val greenKeyMatrix = VideoEffectProcessor.chromaKeySpillMatrix(
            ChromaKeySettings(
                enabled = true,
                keyColorArgb = 0xFF00FF00L,
                tolerance = 0.6f
            )
        )
        // Green diagonal element index is 6 in 4x5 ColorMatrix
        assertTrue(greenKeyMatrix[6] < defaultMatrix[6])
    }

    @Test
    fun `audio clip targetDurationMs extends effectiveDurationMs and preserves json roundtrip`() {
        val sfx = AudioClipItem(
            id = "sfx1",
            assetId = "sfx_BOOM",
            sourceUri = "file:///tmp/boom.wav",
            displayName = "Cinematic Boom",
            startTimeMs = 1_000L,
            originalDurationMs = 950L,
            trimStartMs = 0L,
            trimEndMs = 950L,
            targetDurationMs = 4_500L,
            isSoundEffect = true
        )
        assertEquals(950L, sfx.sourceTrimDurationMs)
        assertEquals(4_500L, sfx.effectiveDurationMs)

        val timeline = TimelineProjectData(audioClips = listOf(sfx))
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(timeline))
        assertEquals(4_500L, restored.audioClips.single().effectiveDurationMs)
        assertEquals(5_500L, restored.totalDurationMillis())
    }

    @Test
    fun `new text overlay defaults to NONE animation for immediate preview visibility`() {
        val text = TextOverlayItem(id = "t_new", text = "Visible Now")
        assertEquals(TextAnimationType.NONE, text.animation)
    }

    @Test
    fun `effect settings support start offset, extended duration, and reset`() {
        val fx = EffectSettings(
            preset = VideoEffectPreset.RGB_SPLIT,
            intensity = 0.8f,
            startOffsetMs = 1_200L,
            durationMs = 8_000L
        )
        assertEquals(VideoEffectPreset.RGB_SPLIT, fx.preset)
        assertEquals(1_200L, fx.startOffsetMs)
        assertEquals(8_000L, fx.durationMs)
        val cleared = EffectSettings()
        assertEquals(VideoEffectPreset.NONE, cleared.preset)
    }

    @Test
    fun `reversed video clip and custom text size survive json roundtrip`() {
        val timeline = TimelineProjectData(
            videoClips = listOf(
                VideoClipItem(
                    id = "rev1",
                    assetId = "a_rev",
                    sourceUri = "file:///tmp/src.mp4",
                    displayName = "Clip",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 4_000L,
                    isReversed = true,
                    reversedFilePath = "/data/user/0/com.aistudio.cutframe.kxmpzq/files/reversed/rev_1.mp4"
                )
            ),
            textLayers = listOf(
                TextOverlayItem(
                    id = "txt_big",
                    text = "Title",
                    fontSizeSp = 72f
                )
            )
        )
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(timeline))
        assertTrue(restored.videoClips.single().isReversed)
        assertEquals(
            "/data/user/0/com.aistudio.cutframe.kxmpzq/files/reversed/rev_1.mp4",
            restored.videoClips.single().reversedFilePath
        )
        assertEquals(72f, restored.textLayers.single().fontSizeSp, 0.01f)
    }

    @Test
    fun `chroma key math removes matching green screen and preserves foreground skin tone`() {
        val bgKey = com.example.engine.video.ChromaKeyMath.evaluatePixel(
            r = 0.08f, g = 0.92f, b = 0.10f,
            keyColorArgb = 0xFF00FF00L,
            intensity = 0.35f,
            shadow = 0.15f
        )
        assertTrue("Expected green background alpha near 0, got ${bgKey.alpha}", bgKey.alpha < 0.05f)

        val darkGreenShadow = com.example.engine.video.ChromaKeyMath.evaluatePixel(
            r = 0.04f, g = 0.36f, b = 0.05f,
            keyColorArgb = 0xFF00FF00L,
            intensity = 0.40f,
            shadow = 0.70f
        )
        assertTrue("Expected shaded green alpha < 0.2, got ${darkGreenShadow.alpha}", darkGreenShadow.alpha < 0.2f)

        val skinForeground = com.example.engine.video.ChromaKeyMath.evaluatePixel(
            r = 0.85f, g = 0.65f, b = 0.52f,
            keyColorArgb = 0xFF00FF00L,
            intensity = 0.40f,
            shadow = 0.70f
        )
        assertTrue("Expected skin foreground preserved (alpha > 0.95), got ${skinForeground.alpha}", skinForeground.alpha > 0.95f)

        val zeroIntensity = com.example.engine.video.ChromaKeyMath.evaluatePixel(
            r = 0.0f, g = 1.0f, b = 0.0f,
            keyColorArgb = 0xFF00FF00L,
            intensity = 0f,
            shadow = 0.5f
        )
        assertEquals(1f, zeroIntensity.alpha, 0.001f)
    }

    @Test
    fun `audio split halves preserve total trimmed duration`() {
        val original = AudioClipItem(
            id = "au_orig",
            assetId = "asset_a",
            sourceUri = "file:///tmp/song.mp3",
            displayName = "Song",
            startTimeMs = 1_000L,
            originalDurationMs = 10_000L,
            trimStartMs = 0L,
            trimEndMs = 8_000L,
            waveformPeaks = listOf(0.2f, 0.4f, 0.8f, 0.6f, 0.3f, 0.5f)
        )
        val localSplit = 3_000L
        val firstHalf = original.copy(trimEndMs = original.trimStartMs + localSplit)
        val secondHalf = original.copy(
            id = "au_second",
            startTimeMs = original.startTimeMs + localSplit,
            trimStartMs = original.trimStartMs + localSplit
        )
        assertEquals(3_000L, firstHalf.effectiveDurationMs)
        assertEquals(5_000L, secondHalf.effectiveDurationMs)
        assertEquals(original.effectiveDurationMs, firstHalf.effectiveDurationMs + secondHalf.effectiveDurationMs)
    }

    @Test
    fun `layer animation settings survive json roundtrip on video image sticker and text`() {
        val anim = LayerAnimationSettings(
            inPreset = InAnimationPreset.POP_UP,
            inDurationMs = 750L,
            outPreset = OutAnimationPreset.BLUR_OUT,
            outDurationMs = 620L,
            comboPreset = ComboAnimationPreset.PENDULUM_1,
            comboSpeed = 1.4f
        )
        val timeline = TimelineProjectData(
            videoClips = listOf(
                VideoClipItem(
                    id = "vc1",
                    assetId = "a1",
                    sourceUri = "file:///tmp/v.mp4",
                    displayName = "Vid",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 4_000L,
                    clipAnimation = anim
                )
            ),
            textLayers = listOf(
                TextOverlayItem(
                    id = "tx1",
                    text = "Viral Hook",
                    animation = TextAnimationType.KARAOKE_POP,
                    layerAnimation = anim
                )
            ),
            stickerLayers = listOf(
                StickerOverlayItem(
                    id = "st1",
                    emojiOrCode = "🔥",
                    label = "Fire",
                    layerAnimation = anim
                )
            ),
            imageOverlays = listOf(
                ImageOverlayItem(
                    id = "im1",
                    sourceUri = "file:///tmp/img.png",
                    thumbnailPath = null,
                    displayName = "Overlay",
                    layerAnimation = anim
                )
            )
        )
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(timeline))
        assertEquals(anim, restored.videoClips.single().clipAnimation)
        assertEquals(anim, restored.textLayers.single().layerAnimation)
        assertEquals(anim, restored.stickerLayers.single().layerAnimation)
        assertEquals(anim, restored.imageOverlays.single().layerAnimation)
        assertEquals(TextAnimationType.KARAOKE_POP, restored.textLayers.single().animation)
    }

    @Test
    fun `motion evaluator evaluates initial in, continuous combo, and ending out phases`() {
        val settings = LayerAnimationSettings(
            inPreset = InAnimationPreset.FADE_IN,
            inDurationMs = 500L,
            outPreset = OutAnimationPreset.BLUR_OUT,
            outDurationMs = 600L,
            comboPreset = ComboAnimationPreset.PENDULUM_1,
            comboSpeed = 1.0f
        )
        val atStart = MotionAnimationEvaluator.evaluateLayerAnimation(settings, 0L, 4_000L)
        assertEquals(0f, atStart.alphaMult, 0.01f)

        val mid = MotionAnimationEvaluator.evaluateLayerAnimation(settings, 1_500L, 4_000L)
        assertEquals(1f, mid.alphaMult, 0.01f)
        assertTrue("Expected pendulum scale > 1.0, got ${mid.scaleX}", mid.scaleX > 1.05f)
        assertEquals(0f, mid.blurSigma, 0.01f)

        val nearEnd = MotionAnimationEvaluator.evaluateLayerAnimation(settings, 3_900L, 4_000L)
        assertTrue("Expected ending blur sigma > 5f, got ${nearEnd.blurSigma}", nearEnd.blurSigma > 5f)
        assertTrue("Expected ending alpha fade < 0.6, got ${nearEnd.alphaMult}", nearEnd.alphaMult < 0.6f)
    }

    @Test
    fun `motion evaluator produces distinct transforms for viral transitions and effects`() {
        val whip = MotionAnimationEvaluator.evaluateTransitionOut(
            transition = TransitionSettings(TransitionPreset.WHIP_PAN_LEFT, 600L),
            clipDurationMs = 3_000L,
            localTimeMs = 2_700L
        )
        assertTrue("Whip pan left should shift negative X", whip.txNorm < -0.1f)
        assertTrue("Whip pan should apply motion blur", whip.blurSigma > 4f)

        val velocity = MotionAnimationEvaluator.evaluateVideoEffectMotion(
            effect = EffectSettings(VideoEffectPreset.VELOCITY_PULSE, intensity = 0.8f, startOffsetMs = 0L, durationMs = 2_000L),
            localTimeMs = 20L
        )
        assertTrue("Velocity beat spike should scale > 1.05", velocity.scaleX > 1.05f)
    }
}
