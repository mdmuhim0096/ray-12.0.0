package com.example.domain.model

import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.MediaType
import com.example.core.model.ResolutionPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class VideoFilterPreset(val label: String) {
    NONE("Original"),
    CINEMATIC("Cinematic"),
    VINTAGE("Vintage"),
    BLACK_AND_WHITE("B&W"),
    WARM("Warm"),
    COOL("Cool"),
    RETRO("Retro"),
    BRIGHT("Bright"),
    DARK("Dark"),
    NATURAL("Natural"),
    FILM("Film"),
    SEPIA("Sepia"),
    VIVID("Vivid")
}

@Serializable
enum class VideoEffectPreset(val label: String, val isViral: Boolean = false) {
    NONE("None"),
    VELOCITY_PULSE("Velocity", isViral = true),
    PENDULUM_SWING("Pendulum", isViral = true),
    CAMERA_BOUNCE("Cam Bounce", isViral = true),
    HALO_BLUR("Halo Blur", isViral = true),
    ZOOM_BLUR("Zoom Blur", isViral = true),
    CHROMATIC("Chromatic", isViral = true),
    STROBE_FLASH("Strobe", isViral = true),
    RETRO_DV("90s DV", isViral = true),
    NEON_AURA("Neon Aura", isViral = true),
    DREAMY("Dreamy"),
    SCAN_PULSE("Beat Scan"),
    GLITCH("Glitch", isViral = true),
    VHS("VHS", isViral = true),
    SHAKE("Shake", isViral = true),
    LIGHT_LEAK("Light Leak", isViral = true),
    BLUR("Blur"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    MOTION_BLUR("Motion Blur"),
    FILM_GRAIN("Film Grain"),
    GLOW("Glow"),
    FADE("Fade"),
    RGB_SPLIT("RGB Split"),
    PIXELATE("Pixelate"),
    ZOOM("Zoom"),
    FLASH("Flash")
}

@Serializable
enum class TextAnimationType(val label: String, val isViral: Boolean = false) {
    NONE("None"),
    POP_UP("Pop Up", isViral = true),
    FLICKER_HOOK("Flicker Hook", isViral = true),
    KARAOKE_POP("Word Pop", isViral = true),
    OUTLINE_GLOW("Neon Glow", isViral = true),
    PENDULUM("Pendulum", isViral = true),
    WAVE("Wave", isViral = true),
    SPRING_DROP("Spring Drop", isViral = true),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    SLIDE_IN("Slide In"),
    SLIDE_OUT("Slide Out"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    BOUNCE("Bounce"),
    TYPEWRITER("Typewriter")
}

@Serializable
enum class InAnimationPreset(val label: String, val isViral: Boolean = false) {
    NONE("None"),
    POP_UP("Pop Up", isViral = true),
    FLICKER_HOOK("Flicker Hook", isViral = true),
    BOUNCE_IN("Bounce In", isViral = true),
    SWING_TOP("Swing Top", isViral = true),
    SHAKE_IN("Shake In", isViral = true),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    MINI_ZOOM("Mini Zoom"),
    FADE_IN("Fade In"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    SPIN_IN("Spin In"),
    SWING_BOTTOM("Swing Bottom")
}

@Serializable
enum class OutAnimationPreset(val label: String, val isViral: Boolean = false) {
    NONE("None"),
    SHRINK_DROP("Shrink Drop", isViral = true),
    BLUR_OUT("Blur Out", isViral = true),
    FLASH_OUT("Flash Out", isViral = true),
    SWING_OUT("Swing Out", isViral = true),
    FADE_OUT("Fade Out"),
    ZOOM_OUT("Zoom Out"),
    ZOOM_IN("Zoom In"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    SPIN_OUT("Spin Out")
}

@Serializable
enum class ComboAnimationPreset(val label: String, val isViral: Boolean = false) {
    NONE("None"),
    PENDULUM_1("Pendulum 1", isViral = true),
    PENDULUM_2("Pendulum 2", isViral = true),
    BOUNCE_1("Bounce 1", isViral = true),
    PULSE_BEAT("Beat Pulse", isViral = true),
    WHIRL_FLOAT("3D Float", isViral = true),
    DISTORT_LEFT("Distort L", isViral = true),
    DISTORT_RIGHT("Distort R", isViral = true),
    SPIN_SLIP("Spin & Slip", isViral = true),
    FLICKER_PULSE("Flicker Pulse", isViral = true),
    ZOOM_1("Zoom 1"),
    ZOOM_2("Zoom 2"),
    SLIDE_WAVE("Slide Wave"),
    WOBBLE("Wobble")
}

@Serializable
data class LayerAnimationSettings(
    val inPreset: InAnimationPreset = InAnimationPreset.NONE,
    val inDurationMs: Long = 550L,
    val outPreset: OutAnimationPreset = OutAnimationPreset.NONE,
    val outDurationMs: Long = 550L,
    val comboPreset: ComboAnimationPreset = ComboAnimationPreset.NONE,
    val comboSpeed: Float = 1.0f
)

@Serializable
enum class TextFontOption(val label: String) {
    SANS("Clean Sans"),
    SERIF("Classic Serif"),
    MONO("Studio Mono"),
    BOLD_DISPLAY("Bold Impact"),
    CONDENSED("Condensed")
}

@Serializable
enum class TextAlignOption(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Serializable
enum class VoiceEffectType(val label: String, val pitch: Float, val speedMultiplier: Float) {
    NONE("Normal", 1.0f, 1.0f),
    CHIPMUNK("High Pitch", 1.45f, 1.0f),
    DEEP("Deep Voice", 0.72f, 1.0f),
    ROBOT("Robot", 0.88f, 0.95f),
    ECHO("Studio Echo", 1.05f, 0.98f)
}

@Serializable
enum class CanvasBackgroundMode(val label: String) {
    BLACK("Black"),
    WHITE("White"),
    CUSTOM("Custom Color"),
    BLUR("Blur")
}

@Serializable
enum class CanvasFitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    CUSTOM("Custom")
}

@Serializable
enum class KeyframeProperty(val label: String) {
    POSITION_X("Pos X"),
    POSITION_Y("Pos Y"),
    SCALE("Scale"),
    ROTATION("Rotation"),
    OPACITY("Opacity")
}

@Serializable
enum class KeyframeEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In/Out")
}

@Serializable
data class KeyframePoint(
    val id: String,
    val timeOffsetMs: Long,
    val property: KeyframeProperty,
    val value: Float,
    val easing: KeyframeEasing = KeyframeEasing.LINEAR
)

@Serializable
data class CropRectData(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

@Serializable
data class ChromaKeySettings(
    val enabled: Boolean = false,
    val keyColorArgb: Long = 0xFF00FF00L,
    val tolerance: Float = 0.25f,
    val softness: Float = 0.1f
)

@Serializable
data class FilterSettings(
    val preset: VideoFilterPreset = VideoFilterPreset.NONE,
    val intensity: Float = 1f
)

@Serializable
data class AdjustmentSettings(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 0f,        // -1f..1f
    val saturation: Float = 0f,      // -1f..1f
    val exposure: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,     // -1f..1f
    val tint: Float = 0f,            // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val sharpen: Float = 0f,         // 0f..1f
    val fade: Float = 0f,            // 0f..1f
    val vignette: Float = 0f         // 0f..1f
) {
    fun isDefault(): Boolean =
        brightness == 0f && contrast == 0f && saturation == 0f && exposure == 0f &&
            temperature == 0f && tint == 0f && highlights == 0f && shadows == 0f &&
            sharpen == 0f && fade == 0f && vignette == 0f
}

@Serializable
data class EffectSettings(
    val preset: VideoEffectPreset = VideoEffectPreset.NONE,
    val intensity: Float = 0.65f,
    val startOffsetMs: Long = 0L,
    val durationMs: Long = 3000L
)

@Serializable
data class TransitionSettings(
    val preset: TransitionPreset = TransitionPreset.NONE,
    val durationMs: Long = 600L
)

@Serializable
data class CanvasSettings(
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val backgroundMode: CanvasBackgroundMode = CanvasBackgroundMode.BLACK,
    val customColorArgb: Long = 0xFF1E2334L,
    val fitMode: CanvasFitMode = CanvasFitMode.FIT
)

@Serializable
data class VideoClipItem(
    val id: String,
    val assetId: String,
    val sourceUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val thumbnailPath: String? = null,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val speed: Float = 1f,
    val isReversed: Boolean = false,
    val reversedFilePath: String? = null,
    val isFrozen: Boolean = false,
    val freezeDurationMs: Long = 3000L,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val voiceEffect: VoiceEffectType = VoiceEffectType.NONE,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: CropRectData = CropRectData(),
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val chromaKey: ChromaKeySettings = ChromaKeySettings(),
    val mask: MaskSettings = MaskSettings(),
    val filter: FilterSettings = FilterSettings(),
    val adjustments: AdjustmentSettings = AdjustmentSettings(),
    val effect: EffectSettings = EffectSettings(),
    val transitionOut: TransitionSettings = TransitionSettings(),
    val clipAnimation: LayerAnimationSettings = LayerAnimationSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = if (isFrozen) {
            freezeDurationMs.coerceAtLeast(300L)
        } else {
            val trimmed = (trimEndMs - trimStartMs).coerceAtLeast(200L)
            (trimmed / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(200L)
        }
}

@Serializable
data class AudioClipItem(
    val id: String,
    val assetId: String,
    val sourceUri: String,
    val displayName: String,
    val startTimeMs: Long = 0L,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val targetDurationMs: Long = 0L,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val voiceEffect: VoiceEffectType = VoiceEffectType.NONE,
    val waveformPeaks: List<Float> = emptyList(),
    val isVoiceover: Boolean = false,
    val isSoundEffect: Boolean = false
) {
    val sourceTrimDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(200L)

    val effectiveDurationMs: Long
        get() = if (targetDurationMs > 0L) targetDurationMs.coerceIn(200L, 120_000L)
        else sourceTrimDurationMs
}

@Serializable
data class TextOverlayItem(
    val id: String,
    val text: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val fontOption: TextFontOption = TextFontOption.SANS,
    val fontSizeSp: Float = 28f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val alignment: TextAlignOption = TextAlignOption.CENTER,
    val outlineWidth: Float = 0f,
    val outlineColorArgb: Long = 0xFF000000L,
    val hasShadow: Boolean = true,
    val backgroundColorArgb: Long = 0x00000000L,
    val backgroundAlpha: Float = 0f,
    val letterSpacing: Float = 0f,
    val lineHeightMultiplier: Float = 1.2f,
    val rotationDegrees: Float = 0f,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val animation: TextAnimationType = TextAnimationType.NONE,
    val layerAnimation: LayerAnimationSettings = LayerAnimationSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class StickerOverlayItem(
    val id: String,
    val emojiOrCode: String,
    val label: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val layerAnimation: LayerAnimationSettings = LayerAnimationSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class ImageOverlayItem(
    val id: String,
    val sourceUri: String,
    val thumbnailPath: String?,
    val displayName: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 0.45f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val layerAnimation: LayerAnimationSettings = LayerAnimationSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class TimelineProjectData(
    val videoClips: List<VideoClipItem> = emptyList(),
    val audioClips: List<AudioClipItem> = emptyList(),
    val textLayers: List<TextOverlayItem> = emptyList(),
    val stickerLayers: List<StickerOverlayItem> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val canvas: CanvasSettings = CanvasSettings()
) {
    fun totalDurationMillis(): Long {
        val videoTotal = videoClips.sumOf { it.effectiveDurationMs }
        val audioMax = audioClips.maxOfOrNull { it.startTimeMs + it.effectiveDurationMs } ?: 0L
        val textMax = textLayers.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        val stickerMax = stickerLayers.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        val overlayMax = imageOverlays.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        return maxOf(videoTotal, audioMax, textMax, stickerMax, overlayMax)
    }

    fun clipStartOffsets(): List<Pair<VideoClipItem, Long>> {
        var cursor = 0L
        return videoClips.map { clip ->
            val pair = clip to cursor
            cursor += clip.effectiveDurationMs
            pair
        }
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun fromJson(raw: String?): TimelineProjectData {
            if (raw.isNullOrBlank() || raw == "{}") return TimelineProjectData()
            return runCatching { json.decodeFromString<TimelineProjectData>(raw) }
                .getOrDefault(TimelineProjectData())
        }

        fun toJson(data: TimelineProjectData): String {
            return json.encodeToString(data)
        }
    }
}

@Serializable
enum class VideoCodecPreset(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    H265("H.265 (HEVC)", "video/hevc")
}

@Serializable
enum class ExportQualityPreset(val label: String, val bitrateMultiplier: Float) {
    LOW("Compact", 0.6f),
    MEDIUM("Balanced", 1.0f),
    HIGH("High Quality", 1.6f),
    ULTRA("Master", 2.4f)
}

data class ExportConfig(
    val resolution: ResolutionPreset = ResolutionPreset.P1080,
    val frameRate: FrameRatePreset = FrameRatePreset.FPS_30,
    val codec: VideoCodecPreset = VideoCodecPreset.H264,
    val quality: ExportQualityPreset = ExportQualityPreset.HIGH,
    val saveToGallery: Boolean = true
) {
    fun targetBitrateBps(): Int {
        val base = when (resolution) {
            ResolutionPreset.P480 -> 2_500_000
            ResolutionPreset.P720 -> 5_000_000
            ResolutionPreset.P1080 -> 10_000_000
            ResolutionPreset.P2K -> 18_000_000
            ResolutionPreset.P4K -> 35_000_000
        }
        return (base * quality.bitrateMultiplier).toInt()
    }
}

data class SafeEffectBounds(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val maxStartMs: Long,
    val minEndMs: Long,
    val maxEndMs: Long
)

data class SafeTrimBounds(
    val startMs: Long,
    val endMs: Long,
    val maxDurationMs: Long,
    val maxStartMs: Long,
    val minEndMs: Long
)

object TimelineRangeGuards {
    fun resolveEffectBounds(
        clipDurationMs: Long,
        requestedStartMs: Long,
        requestedDurationMs: Long
    ): SafeEffectBounds {
        val safeClipDur = clipDurationMs.coerceAtLeast(500L)
        val maxStartMs = (safeClipDur - 400L).coerceAtLeast(100L)
        val safeStart = requestedStartMs.coerceIn(0L, (safeClipDur - 400L).coerceAtLeast(0L))
        val minEndMs = safeStart + 300L
        val maxEndMs = maxOf(safeClipDur, minEndMs + 100L, 30_000L)
        val safeDuration = requestedDurationMs.coerceIn(300L, (maxEndMs - safeStart).coerceAtLeast(300L))
        val safeEnd = (safeStart + safeDuration).coerceIn(minEndMs, maxEndMs)
        return SafeEffectBounds(
            startMs = safeStart,
            endMs = safeEnd,
            durationMs = (safeEnd - safeStart).coerceAtLeast(300L),
            maxStartMs = maxStartMs,
            minEndMs = minEndMs,
            maxEndMs = maxEndMs
        )
    }

    fun resolveTrimBounds(
        originalDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long
    ): SafeTrimBounds {
        val safeMaxDur = originalDurationMs.coerceAtLeast(1000L)
        val maxStartLimit = (safeMaxDur - 300L).coerceAtLeast(100L)
        val safeEnd = trimEndMs.coerceIn(300L, safeMaxDur)
        val maxStartAllowed = (safeEnd - 300L).coerceIn(100L, maxStartLimit)
        val safeStart = trimStartMs.coerceIn(0L, (safeEnd - 300L).coerceAtLeast(0L))
        val minEndAllowed = (safeStart + 300L).coerceIn(300L, (safeMaxDur - 100L).coerceAtLeast(300L))
        return SafeTrimBounds(
            startMs = safeStart,
            endMs = safeEnd,
            maxDurationMs = safeMaxDur,
            maxStartMs = maxStartAllowed,
            minEndMs = minEndAllowed
        )
    }

    fun resolveSourceSplitPoint(
        trimStartMs: Long,
        trimEndMs: Long,
        localOffsetMs: Long,
        speed: Float,
        minSegmentMs: Long = 200L
    ): Long? {
        val minSplit = trimStartMs + minSegmentMs
        val maxSplit = trimEndMs - minSegmentMs
        if (maxSplit <= minSplit) return null
        val rawSplit = trimStartMs + (localOffsetMs * speed).toLong()
        return rawSplit.coerceIn(minSplit, maxSplit)
    }

    fun resolveTimelineLayout(
        totalDurationMs: Long,
        zoom: Float,
        maxWidthDp: Float = 40_000f,
        minWidthDp: Float = 360f
    ): TimelineLayoutMetrics {
        val safeTotalMs = totalDurationMs.coerceAtLeast(6_000L)
        val safeZoom = zoom.coerceIn(0.25f, 4.0f)
        val requestedPxPerSec = 56f * safeZoom
        val requestedPxPerMs = requestedPxPerSec / 1000f
        val rawWidthDp = safeTotalMs * requestedPxPerMs

        val effectivePxPerMs = if (rawWidthDp > maxWidthDp) {
            maxWidthDp / safeTotalMs.toFloat()
        } else {
            requestedPxPerMs
        }
        val effectivePxPerSec = effectivePxPerMs * 1000f
        val clampedWidthDp = rawWidthDp.coerceIn(minWidthDp, maxWidthDp)
        val maxSeconds = (safeTotalMs / 1000L).toInt().coerceAtLeast(1)

        val candidates = listOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 1200)
        val labelStepSec = candidates.firstOrNull { step ->
            step * effectivePxPerSec >= 48f && (maxSeconds / step) <= 180
        } ?: ((maxSeconds / 180).coerceAtLeast(600))

        val tickStepSec = candidates.firstOrNull { step ->
            step * effectivePxPerSec >= 8f && (maxSeconds / step) <= 600
        } ?: ((maxSeconds / 600).coerceAtLeast(120))

        return TimelineLayoutMetrics(
            totalMs = safeTotalMs,
            widthDp = clampedWidthDp,
            pxPerMs = effectivePxPerMs,
            pxPerSec = effectivePxPerSec,
            tickStepSec = tickStepSec,
            labelStepSec = labelStepSec,
            maxSeconds = maxSeconds
        )
    }
}

data class TimelineLayoutMetrics(
    val totalMs: Long,
    val widthDp: Float,
    val pxPerMs: Float,
    val pxPerSec: Float,
    val tickStepSec: Int,
    val labelStepSec: Int,
    val maxSeconds: Int
)
