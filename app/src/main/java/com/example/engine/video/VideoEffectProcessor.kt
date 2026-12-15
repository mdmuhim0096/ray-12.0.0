package com.example.engine.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ColorMatrix
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextureOverlay
import com.example.core.model.AspectRatioPreset
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.CanvasSettings
import com.example.domain.model.ChromaKeySettings
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.FilterSettings
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.MaskSettings
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset
import com.example.feature.editor.KeyframeEvaluator
import com.example.feature.editor.MotionAnimationEvaluator
import com.example.feature.editor.TransitionMotionEvaluator
import com.example.feature.editor.TransitionOverlayStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(UnstableApi::class)
object VideoEffectProcessor {

    fun buildClipVideoEffects(
        clip: VideoClipItem,
        canvas: CanvasSettings,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        overlayEffects: List<Effect> = emptyList(),
        isExport: Boolean = false
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Crop (normalized 0..1 -> Media3 NDC -1..1)
        val c = clip.cropRect
        if (c.left > 0.005f || c.top > 0.005f || c.right < 0.995f || c.bottom < 0.995f) {
            val ndcLeft = (c.left * 2f - 1f).coerceIn(-1f, 0.9f)
            val ndcRight = (c.right * 2f - 1f).coerceIn(ndcLeft + 0.05f, 1f)
            val ndcTop = (1f - c.top * 2f).coerceIn(-0.9f, 1f)
            val ndcBottom = (1f - c.bottom * 2f).coerceIn(-1f, ndcTop - 0.05f)
            effects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        // 2. Scale, Flip & Rotate (static for player or dynamic MatrixTransformation for export)
        val sx = (if (clip.flipHorizontal) -1f else 1f) * clip.scale.coerceIn(0.25f, 3f)
        val sy = (if (clip.flipVertical) -1f else 1f) * clip.scale.coerceIn(0.25f, 3f)
        val hasClipMotionAnim = clip.clipAnimation.inPreset != InAnimationPreset.NONE ||
            clip.clipAnimation.outPreset != OutAnimationPreset.NONE ||
            clip.clipAnimation.comboPreset != ComboAnimationPreset.NONE
        val hasEffectMotion = clip.effect.preset in setOf(
            VideoEffectPreset.SHAKE,
            VideoEffectPreset.ZOOM,
            VideoEffectPreset.VELOCITY_PULSE,
            VideoEffectPreset.PENDULUM_SWING,
            VideoEffectPreset.CAMERA_BOUNCE,
            VideoEffectPreset.ZOOM_BLUR
        )
        val hasAnimatedTransforms = isExport && (
            clip.keyframes.isNotEmpty() ||
                clip.positionX != 0f ||
                clip.positionY != 0f ||
                hasClipMotionAnim ||
                hasEffectMotion ||
                clip.transitionOut.preset != TransitionPreset.NONE
            )

        if (hasAnimatedTransforms) {
            effects.add(buildExportMatrixTransformation(clip))
        } else if (isExport && (sx != 1f || sy != 1f || clip.rotationDegrees != 0f)) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(sx, sy)
                    .setRotationDegrees(-clip.rotationDegrees)
                    .build()
            )
        }

        // 3. Color Matrix (Filters + Adjustments + Fade/Flash transition)
        val rawMatrix = buildAndroidColorMatrixValues(
            filter = clip.filter,
            adj = clip.adjustments,
            chromaKey = clip.chromaKey,
            includeChromaFallbackMatrix = false
        )
        val hasDynamicFade = isExport && (
            clip.transitionOut.preset != TransitionPreset.NONE ||
                clip.effect.preset == VideoEffectPreset.FADE ||
                clip.effect.preset == VideoEffectPreset.FLASH ||
                clip.effect.preset == VideoEffectPreset.STROBE_FLASH ||
                hasClipMotionAnim ||
                clip.keyframes.any { it.property == KeyframeProperty.OPACITY } ||
                clip.opacity < 0.99f
            )

        if (hasDynamicFade) {
            effects.add(DynamicColorMatrixRgbEffect(rawMatrix, clip))
        } else if (!isIdentityColorMatrix(rawMatrix)) {
            effects.add(ColorMatrixRgbEffect(rawMatrix))
        }

        // 3b. Real YCbCr Chroma Key GL Shader
        if (clip.chromaKey.enabled && clip.chromaKey.tolerance > 0.005f) {
            val exportBg = if (isExport) resolveCanvasBackgroundArgb(canvas) else null
            effects.add(ChromaKeyGlEffect(clip.chromaKey, exportBg))
        }

        // 3c. Video Mask GL Shader
        if (clip.mask.preset != VideoMaskPreset.NONE) {
            val exportBg = if (isExport) resolveCanvasBackgroundArgb(canvas) else null
            effects.add(VideoMaskGlEffect(clip.mask, exportBg))
        }

        // 4. Visual Blur Effects
        when (clip.effect.preset) {
            VideoEffectPreset.BLUR -> {
                val sigma = (2f + clip.effect.intensity * 10f).coerceIn(1f, 16f)
                effects.add(GaussianBlur(sigma))
            }
            VideoEffectPreset.GAUSSIAN_BLUR -> {
                val sigma = (4f + clip.effect.intensity * 16f).coerceIn(1f, 22f)
                effects.add(GaussianBlur(sigma))
            }
            VideoEffectPreset.MOTION_BLUR, VideoEffectPreset.HALO_BLUR -> {
                val sigma = (2.5f + clip.effect.intensity * 9f).coerceIn(1f, 14f)
                effects.add(GaussianBlur(sigma))
            }
            VideoEffectPreset.ZOOM_BLUR -> {
                val sigma = (2f + clip.effect.intensity * 7f).coerceIn(1f, 11f)
                effects.add(GaussianBlur(sigma))
            }
            else -> Unit
        }

        // 5. Presentation (Export resolution & fit mode; Compose preview handles canvas aspect/fit)
        if (isExport && targetWidth != null && targetHeight != null) {
            val layout = if (canvas.fitMode == CanvasFitMode.FILL) {
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            } else {
                Presentation.LAYOUT_SCALE_TO_FIT
            }
            effects.add(Presentation.createForWidthAndHeight(targetWidth, targetHeight, layout))
        }

        // 6. Overlays (Text, Stickers, Image Overlays, Vignette, Visual FX)
        effects.addAll(overlayEffects)

        return effects
    }

    private fun buildExportMatrixTransformation(clip: VideoClipItem): MatrixTransformation {
        return MatrixTransformation { presentationTimeUs ->
            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
            val m = Matrix()

            val evalScale = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.SCALE, localMs, clip.scale
            ).coerceIn(0.25f, 3.5f)
            val evalRot = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.ROTATION, localMs, clip.rotationDegrees
            )
            val evalPosX = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.POSITION_X, localMs, clip.positionX
            )
            val evalPosY = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.POSITION_Y, localMs, clip.positionY
            )

            val animMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
                settings = clip.clipAnimation,
                localTimeMs = localMs,
                totalDurationMs = clip.effectiveDurationMs
            )
            val fxMotion = MotionAnimationEvaluator.evaluateVideoEffectMotion(clip.effect, localMs)
            val trMotion = MotionAnimationEvaluator.evaluateTransitionOut(
                transition = clip.transitionOut,
                clipDurationMs = clip.effectiveDurationMs,
                localTimeMs = localMs
            )

            val sx = (if (clip.flipHorizontal) -1f else 1f) * evalScale * animMotion.scaleX * fxMotion.scaleX * trMotion.scaleX
            val sy = (if (clip.flipVertical) -1f else 1f) * evalScale * animMotion.scaleY * fxMotion.scaleY * trMotion.scaleY
            val rot = -(evalRot + animMotion.rotationDeg + fxMotion.rotationDeg + trMotion.rotationDeg)
            val tx = (evalPosX * 0.45f) + animMotion.txNorm + fxMotion.txNorm + trMotion.txNorm
            val ty = -(evalPosY * 0.45f) - animMotion.tyNorm - fxMotion.tyNorm - trMotion.tyNorm

            m.postScale(sx, sy)
            if (rot != 0f) m.postRotate(rot)
            if (tx != 0f || ty != 0f) m.postTranslate(tx, ty)
            m
        }
    }

    fun resolveCanvasBackgroundArgb(canvas: CanvasSettings): Int {
        return when (canvas.backgroundMode) {
            CanvasBackgroundMode.BLACK -> Color.BLACK
            CanvasBackgroundMode.WHITE -> Color.WHITE
            CanvasBackgroundMode.CUSTOM -> canvas.customColorArgb.toInt()
            CanvasBackgroundMode.BLUR -> 0xFF10131C.toInt()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildChromaKeyRenderEffect(chromaKey: ChromaKeySettings): RenderEffect? {
        val tol = chromaKey.tolerance.coerceIn(0f, 1f)
        if (!chromaKey.enabled || tol <= 0.005f) return null
        return runCatching {
            val argb = chromaKey.keyColorArgb.toInt()
            val kr = ((argb shr 16) and 0xFF) / 255f
            val kg = ((argb shr 8) and 0xFF) / 255f
            val kb = (argb and 0xFF) / 255f
            val shader = RuntimeShader(CHROMA_KEY_AGSL).apply {
                setFloatUniform("uKeyColor", kr, kg, kb)
                setFloatUniform("uIntensity", tol)
                setFloatUniform("uShadow", chromaKey.softness.coerceIn(0f, 1f))
            }
            RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun buildMaskRenderEffect(
        mask: MaskSettings,
        timeSec: Float,
        widthPx: Float,
        heightPx: Float
    ): RenderEffect? {
        if (mask.preset == VideoMaskPreset.NONE) return null
        return runCatching {
            val spec = VideoMaskMath.resolveSpec(mask.preset)
            val effectiveInv = mask.inverted xor (mask.preset == VideoMaskPreset.INVERTED)
            val shader = RuntimeShader(VIDEO_MASK_AGSL).apply {
                setFloatUniform("uCenter", mask.centerX.coerceIn(0f, 1f), mask.centerY.coerceIn(0f, 1f))
                setFloatUniform("uScale", mask.scaleX.coerceIn(0.1f, 2f), mask.scaleY.coerceIn(0.1f, 2f))
                setFloatUniform("uRotationRad", Math.toRadians(mask.rotationDeg.toDouble()).toFloat())
                setFloatUniform(
                    "uFeather",
                    (mask.feather.coerceIn(0f, 0.8f) + spec.baseFeather * 0.35f).coerceAtLeast(0.004f)
                )
                setFloatUniform("uCornerRadius", mask.cornerRadius.coerceIn(0f, 0.48f))
                setFloatUniform("uInverted", if (effectiveInv) 1f else 0f)
                setFloatUniform("uIntensity", mask.intensity.coerceIn(0f, 1f))
                setFloatUniform("uFamily", spec.family.toFloat())
                setFloatUniform("uVariant", spec.variant.toFloat())
                setFloatUniform("uAnimate", if (mask.animateMotion) 1f else 0f)
                setFloatUniform("uTime", timeSec.coerceAtLeast(0f))
                setFloatUniform("uResolution", widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
            }
            RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
        }.getOrNull()
    }

    fun buildComposeColorMatrix(
        filter: FilterSettings,
        adjustments: AdjustmentSettings,
        chromaKey: ChromaKeySettings = ChromaKeySettings(),
        includeChromaFallbackMatrix: Boolean = true
    ): ColorMatrix {
        val m = buildAndroidColorMatrixValues(
            filter = filter,
            adj = adjustments,
            chromaKey = chromaKey,
            includeChromaFallbackMatrix = includeChromaFallbackMatrix
        )
        return ColorMatrix(m)
    }

    fun buildAndroidColorMatrixValues(
        filter: FilterSettings,
        adj: AdjustmentSettings,
        chromaKey: ChromaKeySettings = ChromaKeySettings(),
        includeChromaFallbackMatrix: Boolean = true
    ): FloatArray {
        val base = android.graphics.ColorMatrix()

        // Apply filter matrix blended by intensity
        if (filter.preset != VideoFilterPreset.NONE && filter.intensity > 0.01f) {
            val filterArr = filterMatrixFor(filter.preset)
            val blended = FloatArray(20)
            val identity = floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            val t = filter.intensity.coerceIn(0f, 1f)
            for (i in 0 until 20) {
                blended[i] = identity[i] + (filterArr[i] - identity[i]) * t
            }
            base.postConcat(android.graphics.ColorMatrix(blended))
        }

        // Saturation (-1..1 -> 0..2)
        val sat = (1f + adj.saturation).coerceIn(0f, 2.2f)
        if (sat != 1f) {
            val satMatrix = android.graphics.ColorMatrix().apply { setSaturation(sat) }
            base.postConcat(satMatrix)
        }

        // Contrast + Exposure + Brightness + Highlights/Shadows
        val contrastScale = (1f + adj.contrast * 0.65f).coerceIn(0.3f, 1.9f)
        val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f
        val brightnessOffset = (adj.brightness * 90f) + (adj.exposure * 70f) +
            (adj.highlights * 25f) + (adj.shadows * 25f)

        // Temperature & Tint
        val tempR = adj.temperature * 28f
        val tempB = -adj.temperature * 28f
        val tintG = -adj.tint * 24f
        val tintRB = adj.tint * 12f

        // Fade lifts blacks
        val fadeLift = adj.fade * 42f
        val fadeScale = 1f - adj.fade * 0.18f

        val totalScaleR = contrastScale * fadeScale
        val totalScaleG = contrastScale * fadeScale
        val totalScaleB = contrastScale * fadeScale

        val adjArr = floatArrayOf(
            totalScaleR, 0f, 0f, 0f, contrastTranslate + brightnessOffset + tempR + tintRB + fadeLift,
            0f, totalScaleG, 0f, 0f, contrastTranslate + brightnessOffset + tintG + fadeLift,
            0f, 0f, totalScaleB, 0f, contrastTranslate + brightnessOffset + tempB + tintRB + fadeLift,
            0f, 0f, 0f, 1f, 0f
        )
        base.postConcat(android.graphics.ColorMatrix(adjArr))

        // Chroma Key spill suppression / matte key simulation (legacy fallback only)
        if (includeChromaFallbackMatrix && chromaKey.enabled) {
            base.postConcat(android.graphics.ColorMatrix(chromaKeySpillMatrix(chromaKey)))
        }

        return base.array
    }

    fun chromaKeySpillMatrix(chromaKey: ChromaKeySettings): FloatArray {
        if (!chromaKey.enabled) {
            return floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }
        val argb = chromaKey.keyColorArgb.toInt()
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val strength = chromaKey.tolerance.coerceIn(0.1f, 0.9f)
        return when {
            g > r && g > b -> floatArrayOf(
                1f, 0.15f * strength, 0f, 0f, 0f,
                0f, 1f - 0.85f * strength, 0f, 0f, -20f * strength,
                0f, 0.15f * strength, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            b > r && b > g -> floatArrayOf(
                1f, 0f, 0.15f * strength, 0f, 0f,
                0f, 1f, 0.12f * strength, 0f, 0f,
                0f, 0f, 1f - 0.85f * strength, 0f, -20f * strength,
                0f, 0f, 0f, 1f, 0f
            )
            else -> floatArrayOf(
                1f + 0.12f * strength, 0f, 0f, 0f, 12f * strength,
                0f, 1f + 0.12f * strength, 0f, 0f, 12f * strength,
                0f, 0f, 1f + 0.12f * strength, 0f, 12f * strength,
                0f, 0f, 0f, 1f, 0f
            )
        }
    }

    private fun filterMatrixFor(preset: VideoFilterPreset): FloatArray = when (preset) {
        VideoFilterPreset.NONE -> floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.CINEMATIC -> floatArrayOf(
            1.12f, -0.04f, 0.02f, 0f, -8f,
            0.02f, 1.05f, 0.04f, 0f, -6f,
            -0.02f, 0.05f, 1.15f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.VINTAGE -> floatArrayOf(
            0.95f, 0.12f, 0.05f, 0f, 16f,
            0.05f, 0.92f, 0.05f, 0f, 10f,
            0.02f, 0.08f, 0.72f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.BLACK_AND_WHITE -> floatArrayOf(
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.WARM -> floatArrayOf(
            1.15f, 0f, 0f, 0f, 14f,
            0f, 1.03f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.COOL -> floatArrayOf(
            0.90f, 0f, 0f, 0f, -10f,
            0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, 1.18f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.RETRO -> floatArrayOf(
            1.08f, 0.08f, -0.04f, 0f, 12f,
            0.02f, 0.96f, 0.04f, 0f, 8f,
            -0.05f, 0.12f, 0.85f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.BRIGHT -> floatArrayOf(
            1.10f, 0f, 0f, 0f, 22f,
            0f, 1.10f, 0f, 0f, 22f,
            0f, 0f, 1.10f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.DARK -> floatArrayOf(
            0.85f, 0f, 0f, 0f, -24f,
            0f, 0.85f, 0f, 0f, -24f,
            0f, 0f, 0.88f, 0f, -20f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.NATURAL -> floatArrayOf(
            1.04f, 0.02f, 0f, 0f, 4f,
            0f, 1.05f, 0.02f, 0f, 4f,
            0f, 0.02f, 1.03f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.FILM -> floatArrayOf(
            1.10f, 0.04f, 0f, 0f, -4f,
            0.02f, 1.06f, 0.02f, 0f, -2f,
            0.04f, 0.06f, 0.94f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.SEPIA -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.VIVID -> floatArrayOf(
            1.24f, -0.08f, -0.06f, 0f, -6f,
            -0.06f, 1.24f, -0.08f, 0f, -6f,
            -0.06f, -0.08f, 1.26f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    internal fun isIdentityColorMatrix(arr: FloatArray): Boolean {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        for (i in 0 until 20) {
            if (abs(arr[i] - identity[i]) > 0.005f) return false
        }
        return true
    }

    /**
     * Builds a frame-accurate CanvasOverlay rendering animated text, stickers, image overlays,
     * vignette, and viral visual FX for Media3 Transformer export.
     */
    fun buildExportOverlayEffect(
        context: Context,
        projectData: TimelineProjectData,
        clip: VideoClipItem,
        clipStartMs: Long,
        clipEndMs: Long,
        outputWidth: Int,
        outputHeight: Int
    ): OverlayEffect? {
        val imageBitmapMap = mutableMapOf<String, Bitmap>()
        projectData.imageOverlays.forEach { img ->
            if (!overlaps(img.startTimeMs, img.startTimeMs + img.durationMs, clipStartMs, clipEndMs)) {
                return@forEach
            }
            val path = img.thumbnailPath ?: img.sourceUri
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (path.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } else {
                    BitmapFactory.decodeFile(path.removePrefix("file://"), opts)
                }
                var sample = 1
                val maxDim = maxOf(outputWidth, outputHeight).coerceAtLeast(720)
                while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = if (path.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, decodeOpts)
                    }
                } else {
                    BitmapFactory.decodeFile(path.removePrefix("file://"), decodeOpts)
                }
                if (bmp != null) imageBitmapMap[img.id] = bmp
            }
        }

        val vignetteAmount = clip.adjustments.vignette
        val fx = clip.effect
        val hasOverlayEffectFx = fx.preset in setOf(
            VideoEffectPreset.VHS,
            VideoEffectPreset.GLITCH,
            VideoEffectPreset.FILM_GRAIN,
            VideoEffectPreset.GLOW,
            VideoEffectPreset.LIGHT_LEAK,
            VideoEffectPreset.RGB_SPLIT,
            VideoEffectPreset.CHROMATIC,
            VideoEffectPreset.RETRO_DV,
            VideoEffectPreset.NEON_AURA,
            VideoEffectPreset.DREAMY,
            VideoEffectPreset.SCAN_PULSE,
            VideoEffectPreset.HALO_BLUR,
            VideoEffectPreset.PIXELATE
        )
        val hasTransitionOverlay = TransitionMotionEvaluator.resolveOverlayEffect(
            clip.transitionOut.preset, 0.5f
        ).style != TransitionOverlayStyle.NONE

        val hasAnyVisualOverlay = projectData.textLayers.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            projectData.stickerLayers.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            projectData.imageOverlays.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            vignetteAmount > 0.02f ||
            hasOverlayEffectFx ||
            hasTransitionOverlay

        if (!hasAnyVisualOverlay) {
            imageBitmapMap.values.forEach { it.recycle() }
            return null
        }

        val canvasOverlay = object : CanvasOverlay(/* useInputFrameRate = */ false) {
            override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                val localClipMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
                val globalMs = clipStartMs + localClipMs
                val w = canvas.width.toFloat().coerceAtLeast(1f)
                val h = canvas.height.toFloat().coerceAtLeast(1f)

                // 1. Timed Visual FX overlay
                if (hasOverlayEffectFx && localClipMs in fx.startOffsetMs..(fx.startOffsetMs + fx.durationMs)) {
                    drawExportVisualFx(canvas, fx.preset, fx.intensity, localClipMs - fx.startOffsetMs, w, h)
                }

                // 2. Transition overlays (Split V/H, Glitch Cut, Light Leak Cut)
                if (hasTransitionOverlay) {
                    val tr = clip.transitionOut
                    val remaining = clip.effectiveDurationMs - localClipMs
                    if (remaining in 0L..tr.durationMs) {
                        val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                        drawExportTransitionOverlay(canvas, tr.preset, p, w, h)
                    }
                }

                // 3. Vignette
                if (vignetteAmount > 0.02f) {
                    val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            w / 2f,
                            h / 2f,
                            maxOf(w, h) * 0.72f,
                            intArrayOf(Color.TRANSPARENT, Color.argb((vignetteAmount * 190).toInt().coerceIn(0, 220), 0, 0, 0)),
                            floatArrayOf(0.45f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w, h, vignettePaint)
                }

                // 4. Image Overlays (frame-accurate start/end + In/Out/Combo animation)
                projectData.imageOverlays.forEach { img ->
                    if (globalMs in img.startTimeMs..(img.startTimeMs + img.durationMs)) {
                        val bmp = imageBitmapMap[img.id] ?: return@forEach
                        val imgLocalMs = globalMs - img.startTimeMs
                        val motion = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = img.layerAnimation,
                            localTimeMs = imgLocalMs,
                            totalDurationMs = img.durationMs
                        )
                        canvas.save()
                        val cx = w * (0.5f + img.positionX * 0.4f + motion.txNorm * 0.45f)
                        val cy = h * (0.5f + img.positionY * 0.4f + motion.tyNorm * 0.45f)
                        canvas.translate(cx, cy)
                        canvas.rotate(img.rotationDegrees + motion.rotationDeg)
                        canvas.scale(motion.scaleX, motion.scaleY)
                        val targetW = w * img.scale.coerceIn(0.15f, 1.5f)
                        val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                        val targetH = targetW * aspect
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            alpha = (img.opacity * motion.alphaMult * 255).toInt().coerceIn(0, 255)
                        }
                        canvas.drawBitmap(
                            bmp,
                            null,
                            RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f),
                            paint
                        )
                        canvas.restore()
                    }
                }

                // 5. Stickers (frame-accurate + In/Out/Combo animation)
                projectData.stickerLayers.forEach { sticker ->
                    if (globalMs in sticker.startTimeMs..(sticker.startTimeMs + sticker.durationMs)) {
                        val stLocalMs = globalMs - sticker.startTimeMs
                        val motion = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = sticker.layerAnimation,
                            localTimeMs = stLocalMs,
                            totalDurationMs = sticker.durationMs
                        )
                        canvas.save()
                        val cx = w * (0.5f + sticker.positionX * 0.4f + motion.txNorm * 0.45f)
                        val cy = h * (0.5f + sticker.positionY * 0.4f + motion.tyNorm * 0.45f)
                        canvas.translate(cx, cy)
                        canvas.rotate(sticker.rotationDegrees + motion.rotationDeg)
                        canvas.scale(motion.scaleX, motion.scaleY)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            textSize = (w * 0.14f) * sticker.scale.coerceIn(0.3f, 3f)
                            textAlign = Paint.Align.CENTER
                            alpha = (sticker.opacity * motion.alphaMult * 255).toInt().coerceIn(0, 255)
                        }
                        val fm = paint.fontMetrics
                        val baseline = -(fm.ascent + fm.descent) / 2f
                        canvas.drawText(sticker.emojiOrCode, 0f, baseline, paint)
                        canvas.restore()
                    }
                }

                // 6. Text Overlays (frame-accurate + In/Out/Combo + TextAnimationType)
                projectData.textLayers.forEach { textItem ->
                    if (globalMs in textItem.startTimeMs..(textItem.startTimeMs + textItem.durationMs)) {
                        drawTextLayerToCanvas(
                            canvas = canvas,
                            item = textItem,
                            localTimeMs = globalMs - textItem.startTimeMs,
                            outputWidth = w.toInt(),
                            outputHeight = h.toInt()
                        )
                    }
                }
            }

            override fun release() {
                super.release()
                imageBitmapMap.values.forEach { if (!it.isRecycled) it.recycle() }
                imageBitmapMap.clear()
            }
        }
        return OverlayEffect(listOf<TextureOverlay>(canvasOverlay))
    }

    private fun drawExportVisualFx(
        canvas: Canvas,
        preset: VideoEffectPreset,
        rawIntensity: Float,
        localMs: Long,
        w: Float,
        h: Float
    ) {
        val intensity = rawIntensity.coerceIn(0f, 1f)
        val t = (localMs % 1000L) / 1000f
        when (preset) {
            VideoEffectPreset.LIGHT_LEAK -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w * 0.85f, h * 0.7f,
                        intArrayOf(
                            Color.argb((130 * intensity).toInt(), 255, 107, 53),
                            Color.argb((65 * intensity).toInt(), 255, 190, 11),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            VideoEffectPreset.GLOW, VideoEffectPreset.DREAMY -> {
                val tintColor = if (preset == VideoEffectPreset.DREAMY) {
                    Color.argb((88 * intensity).toInt(), 255, 224, 178)
                } else {
                    Color.argb((80 * intensity).toInt(), 255, 255, 255)
                }
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w / 2f, h / 2f, maxOf(w, h) * 0.65f,
                        intArrayOf(tintColor, Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            VideoEffectPreset.HALO_BLUR -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w / 2f, h / 2f, maxOf(w, h) * 0.65f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((110 * intensity).toInt(), 255, 255, 255)),
                        floatArrayOf(0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, p)
            }
            VideoEffectPreset.VHS, VideoEffectPreset.RETRO_DV -> {
                val linePaint = Paint().apply {
                    color = Color.argb((34 * intensity).toInt(), 255, 255, 255)
                    strokeWidth = 2f
                }
                val step = (h / 32f).coerceAtLeast(8f)
                var y = (t * step) % step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, linePaint)
                    y += step
                }
                if (preset == VideoEffectPreset.RETRO_DV) {
                    val recPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb((200 * intensity).toInt(), 255, 68, 68)
                    }
                    canvas.drawCircle(w * 0.08f, h * 0.08f, 10f, recPaint)
                }
            }
            VideoEffectPreset.GLITCH -> {
                val bandY = ((sin(t * 18f) * 0.5f + 0.5f) * h)
                val cPaint = Paint().apply { color = Color.argb((68 * intensity).toInt(), 34, 211, 238) }
                val rPaint = Paint().apply { color = Color.argb((62 * intensity).toInt(), 255, 90, 110) }
                canvas.drawRect(0f, bandY, w, (bandY + 24f).coerceAtMost(h), cPaint)
                canvas.drawRect(0f, (bandY + h * 0.35f) % h, w, ((bandY + h * 0.35f) % h + 18f).coerceAtMost(h), rPaint)
            }
            VideoEffectPreset.RGB_SPLIT, VideoEffectPreset.CHROMATIC -> {
                val alphaVal = if (preset == VideoEffectPreset.CHROMATIC) (42 * intensity).toInt() else (32 * intensity).toInt()
                val cPaint = Paint().apply { color = Color.argb(alphaVal, 0, 255, 255) }
                val rPaint = Paint().apply { color = Color.argb(alphaVal, 255, 0, 95) }
                canvas.drawRect(0f, 0f, w * 0.96f, h, cPaint)
                canvas.drawRect(w * 0.04f, 0f, w, h, rPaint)
            }
            VideoEffectPreset.NEON_AURA -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 22f * intensity
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(Color.argb(200, 34, 211, 238), Color.argb(200, 236, 72, 153)),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(10f, 10f, w - 10f, h - 10f, p)
            }
            VideoEffectPreset.SCAN_PULSE -> {
                val scanY = t * h
                val p = Paint().apply {
                    shader = android.graphics.LinearGradient(
                        0f, scanY - 30f, 0f, scanY + 30f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((140 * intensity).toInt(), 34, 211, 238), Color.TRANSPARENT),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, (scanY - 30f).coerceAtLeast(0f), w, (scanY + 30f).coerceAtMost(h), p)
            }
            VideoEffectPreset.FILM_GRAIN -> {
                val gPaint = Paint().apply { color = Color.argb((45 * intensity).toInt(), 255, 255, 255) }
                for (i in 0..120) {
                    val gx = ((i * 73 + (localMs / 40L) * 19) % 100) / 100f * w
                    val gy = ((i * 41 + (localMs / 40L) * 37) % 100) / 100f * h
                    canvas.drawCircle(gx, gy, 2.2f, gPaint)
                }
            }
            VideoEffectPreset.PIXELATE -> {
                val pPaint = Paint().apply {
                    color = Color.argb((35 * intensity).toInt(), 0, 0, 0)
                    strokeWidth = 1.5f
                }
                val cell = 24f + 24f * intensity
                var x = 0f
                while (x < w) {
                    canvas.drawLine(x, 0f, x, h, pPaint)
                    x += cell
                }
            }
            else -> Unit
        }
    }

    private fun drawExportTransitionOverlay(
        canvas: Canvas,
        preset: TransitionPreset,
        p: Float,
        w: Float,
        h: Float
    ) {
        val overlay = TransitionMotionEvaluator.resolveOverlayEffect(preset, p)
        if (overlay.style == TransitionOverlayStyle.NONE) return
        val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
        when (overlay.style) {
            TransitionOverlayStyle.BLACK_CURTAIN -> {
                val pnt = Paint().apply { color = Color.argb((240 * pulse).toInt().coerceIn(0, 255), 0, 0, 0) }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.WHITE_FLASH -> {
                val pnt = Paint().apply { color = Color.argb((235 * pulse).toInt().coerceIn(0, 255), 255, 255, 255) }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.COLOR_WASH -> {
                val pnt = Paint().apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(
                            Color.argb((190 * pulse).toInt(), 34, 211, 238),
                            Color.argb((190 * pulse).toInt(), 168, 85, 247)
                        ),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.LIGHT_LEAK -> {
                val pnt = Paint().apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(
                            Color.argb((205 * pulse).toInt(), 255, 130, 40),
                            Color.argb((125 * pulse).toInt(), 255, 210, 90),
                            Color.TRANSPARENT
                        ),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.LENS_FLARE -> {
                val fx = w * (0.25f + p * 0.55f)
                val fy = h * (0.35f + sin(p * PI).toFloat() * 0.15f)
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        fx, fy, maxOf(w, h) * 0.45f,
                        intArrayOf(Color.argb((240 * pulse).toInt(), 255, 255, 255), Color.argb((150 * pulse).toInt(), 253, 224, 71), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.FILM_BURN -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        w * (1f - p * 0.6f), h * 0.4f, maxOf(w, h) * 0.65f,
                        intArrayOf(Color.argb((220 * pulse).toInt(), 255, 100, 20), Color.argb((130 * pulse).toInt(), 220, 38, 38), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.LIGHT_SWEEP -> {
                val sx = -w * 0.3f + p * w * 1.6f
                val pnt = Paint().apply {
                    shader = android.graphics.LinearGradient(
                        sx - w * 0.2f, 0f, sx + w * 0.2f, h * 0.6f,
                        intArrayOf(Color.TRANSPARENT, Color.argb((210 * pulse).toInt(), 255, 255, 255), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.GLITCH_RGB -> {
                val cPaint = Paint().apply { color = Color.argb((150 * pulse).toInt(), 34, 211, 238) }
                val rPaint = Paint().apply { color = Color.argb((150 * pulse).toInt(), 255, 0, 85) }
                canvas.drawRect(0f, h * 0.18f, w, h * 0.32f, cPaint)
                canvas.drawRect(0f, h * 0.58f, w, h * 0.72f, rPaint)
            }
            TransitionOverlayStyle.VHS_NOISE -> {
                val lPaint = Paint().apply { color = Color.argb((90 * pulse).toInt(), 255, 255, 255); strokeWidth = 3f }
                val step = (h / 18f).coerceAtLeast(10f)
                var y = (p * step * 3f) % step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, lPaint)
                    y += step
                }
            }
            TransitionOverlayStyle.PIXEL_SORT -> {
                val bPaint = Paint().apply { color = Color.argb((165 * pulse).toInt(), 56, 189, 248) }
                for (i in 0..7) {
                    val x = w * (i / 8f)
                    val barH = h * (0.3f + 0.5f * sin(p * 6f + i).coerceIn(0f, 1f))
                    canvas.drawRect(x, 0f, x + w * 0.08f, barH, bPaint)
                }
            }
            TransitionOverlayStyle.NEON_GLOW -> {
                val nPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 24f * pulse
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(Color.argb(220, 34, 211, 238), Color.argb(220, 236, 72, 153)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(8f, 8f, w - 8f, h - 8f, nPaint)
            }
            TransitionOverlayStyle.WIPE_HORIZONTAL -> {
                val pnt = Paint().apply { color = Color.BLACK }
                canvas.drawRect(w * (1f - p), 0f, w, h, pnt)
            }
            TransitionOverlayStyle.WIPE_VERTICAL -> {
                val pnt = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, h * (1f - p), w, h, pnt)
            }
            TransitionOverlayStyle.WIPE_DIAGONAL -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
                val path = android.graphics.Path().apply {
                    val cut = (w + h) * p
                    moveTo(w, h)
                    lineTo((w - cut).coerceAtLeast(0f), h)
                    lineTo(w, (h - cut).coerceAtLeast(0f))
                    close()
                }
                canvas.drawPath(path, pnt)
            }
            TransitionOverlayStyle.WIPE_CIRCULAR -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(w, h) * p
                    color = Color.BLACK
                }
                canvas.drawCircle(w * 0.5f, h * 0.5f, maxOf(w, h) * 0.55f, pnt)
            }
            TransitionOverlayStyle.WIPE_SPLIT_V -> {
                val pnt = Paint().apply { color = Color.BLACK }
                val sliceW = w * 0.5f * p
                canvas.drawRect(w * 0.5f - sliceW, 0f, w * 0.5f + sliceW, h, pnt)
            }
            TransitionOverlayStyle.WIPE_SPLIT_H -> {
                val pnt = Paint().apply { color = Color.BLACK }
                val sliceH = h * 0.5f * p
                canvas.drawRect(0f, h * 0.5f - sliceH, w, h * 0.5f + sliceH, pnt)
            }
            TransitionOverlayStyle.SHUTTER_BLADES -> {
                val pnt = Paint().apply { color = Color.BLACK }
                val blades = 5
                val bh = h / blades
                for (i in 0 until blades) {
                    canvas.drawRect(0f, i * bh, w, i * bh + bh * p, pnt)
                }
            }
            TransitionOverlayStyle.LIQUID_WAVE -> {
                val pnt = Paint().apply {
                    shader = android.graphics.LinearGradient(
                        0f, 0f, w, h,
                        intArrayOf(Color.argb((120 * pulse).toInt(), 34, 211, 238), Color.argb((120 * pulse).toInt(), 99, 102, 241)),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h * p, pnt)
            }
            TransitionOverlayStyle.FILM_REEL_STRIP -> {
                val pnt = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, w * 0.08f, h, pnt)
                canvas.drawRect(w * 0.92f, 0f, w, h, pnt)
            }
            TransitionOverlayStyle.RADIAL_TUNNEL -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 6f
                    color = Color.argb((180 * pulse).toInt(), 34, 211, 238)
                }
                for (i in 1..4) {
                    canvas.drawCircle(w * 0.5f, h * 0.5f, (maxOf(w, h) * 0.12f * i) * (0.4f + p), pnt)
                }
            }
            TransitionOverlayStyle.CUBE_FOLD -> {
                val pnt = Paint().apply { color = Color.argb((150 * pulse).toInt(), 0, 0, 0) }
                canvas.drawRect(w * (1f - cos(p * PI * 0.5).toFloat()), 0f, w, h, pnt)
            }
            TransitionOverlayStyle.NONE -> Unit
        }
    }

    private fun drawTextLayerToCanvas(
        canvas: Canvas,
        item: TextOverlayItem,
        localTimeMs: Long,
        outputWidth: Int,
        outputHeight: Int
    ) {
        if (item.text.isBlank()) return
        val scaleFactor = outputWidth / 360f
        val fontStyle = when {
            item.isBold && item.isItalic -> Typeface.BOLD_ITALIC
            item.isBold -> Typeface.BOLD
            item.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseFamily = when (item.fontOption) {
            TextFontOption.SANS -> Typeface.SANS_SERIF
            TextFontOption.SERIF -> Typeface.SERIF
            TextFontOption.MONO -> Typeface.MONOSPACE
            TextFontOption.BOLD_DISPLAY -> Typeface.DEFAULT_BOLD
            TextFontOption.CONDENSED -> Typeface.create("sans-serif-condensed", fontStyle)
        }
        val typeface = Typeface.create(baseFamily, fontStyle)

        val layerMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
            settings = item.layerAnimation,
            localTimeMs = localTimeMs,
            totalDurationMs = item.durationMs
        )
        val animDur = 550f
        val inP = (localTimeMs / animDur).coerceIn(0f, 1f)
        val outP = ((item.durationMs - localTimeMs) / animDur).coerceIn(0f, 1f)
        var legacyAlpha = 1f
        var legacyScale = 1f
        var legacyRot = 0f
        var legacyTyPx = 0f
        var visibleText = item.text

        when (item.animation) {
            TextAnimationType.NONE -> Unit
            TextAnimationType.FADE_IN -> legacyAlpha = inP
            TextAnimationType.FADE_OUT -> legacyAlpha = outP
            TextAnimationType.SLIDE_IN -> { legacyTyPx = (1f - inP) * 40f * scaleFactor; legacyAlpha = inP }
            TextAnimationType.SLIDE_OUT -> { legacyTyPx = -(1f - outP) * 40f * scaleFactor; legacyAlpha = outP }
            TextAnimationType.ZOOM_IN -> legacyScale = 0.4f + 0.6f * inP
            TextAnimationType.ZOOM_OUT -> legacyScale = 0.4f + 0.6f * outP
            TextAnimationType.POP_UP -> {
                val back = 1f + 2.7f * ((inP - 1f) * (inP - 1f) * (inP - 1f)) + 1.7f * ((inP - 1f) * (inP - 1f))
                legacyScale = (0.3f + 0.7f * back).coerceAtLeast(0.2f)
                legacyAlpha = (inP * 2.2f).coerceIn(0f, 1f)
            }
            TextAnimationType.FLICKER_HOOK -> {
                legacyAlpha = if (inP > 0.85f || ((localTimeMs / 60L) % 2L) == 0L) 1f else 0.15f
            }
            TextAnimationType.PENDULUM -> legacyRot = sin(localTimeMs / 1000f * 3.0f) * 7f
            TextAnimationType.WAVE -> legacyTyPx = sin(localTimeMs / 1000f * 4.5f) * 14f * scaleFactor
            TextAnimationType.OUTLINE_GLOW -> {
                legacyScale = 1f + sin(localTimeMs / 1000f * 3f) * 0.06f
            }
            TextAnimationType.KARAOKE_POP -> {
                val words = item.text.split(" ").filter { it.isNotEmpty() }
                if (words.isNotEmpty()) {
                    val wordP = (localTimeMs.toFloat() / item.durationMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val idx = (wordP * words.size).toInt().coerceIn(0, words.lastIndex)
                    visibleText = words.take(idx + 1).joinToString(" ")
                }
            }
            TextAnimationType.SPRING_DROP -> {
                legacyTyPx = -(1f - inP) * (1f - inP) * 65f * scaleFactor
                legacyAlpha = (inP * 2f).coerceIn(0f, 1f)
            }
            TextAnimationType.BOUNCE -> {
                legacyTyPx = -(abs(sin(inP * PI * 2.5)).toFloat() * (1f - inP) * 30f * scaleFactor)
            }
            TextAnimationType.TYPEWRITER -> {
                val count = (item.text.length * inP).toInt().coerceIn(0, item.text.length)
                visibleText = item.text.take(count)
            }
        }
        if (visibleText.isEmpty()) return

        val finalAlpha = (item.opacity * legacyAlpha * layerMotion.alphaMult).coerceIn(0f, 1f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = item.fontSizeSp * scaleFactor * item.scale
            color = item.colorArgb.toInt()
            alpha = (finalAlpha * 255).toInt().coerceIn(0, 255)
            letterSpacing = item.letterSpacing * 0.05f
            if (item.hasShadow || item.animation == TextAnimationType.OUTLINE_GLOW) {
                val shadowColor = if (item.animation == TextAnimationType.OUTLINE_GLOW) {
                    item.colorArgb.toInt()
                } else Color.argb(180, 0, 0, 0)
                setShadowLayer(8f * scaleFactor, 2f * scaleFactor, 3f * scaleFactor, shadowColor)
            }
        }

        val align = when (item.alignment) {
            TextAlignOption.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignOption.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignOption.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val maxLayoutWidth = (outputWidth * 0.85f).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder.obtain(visibleText, 0, visibleText.length, textPaint, maxLayoutWidth)
            .setAlignment(align)
            .setLineSpacing(0f, item.lineHeightMultiplier)
            .build()

        val textWidth = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
        val textHeight = layout.height.toFloat()

        canvas.save()
        val cx = outputWidth * (0.5f + item.positionX * 0.4f + layerMotion.txNorm * 0.45f)
        val cy = outputHeight * (0.5f + item.positionY * 0.4f + layerMotion.tyNorm * 0.45f) + legacyTyPx
        canvas.translate(cx, cy)
        canvas.rotate(item.rotationDegrees + legacyRot + layerMotion.rotationDeg)
        canvas.scale(legacyScale * layerMotion.scaleX, legacyScale * layerMotion.scaleY)

        if (item.backgroundAlpha > 0.02f) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.backgroundColorArgb.toInt()
                alpha = (item.backgroundAlpha * finalAlpha * 255).toInt().coerceIn(0, 255)
            }
            val pad = 12f * scaleFactor
            val rect = RectF(
                -textWidth / 2f - pad,
                -textHeight / 2f - pad * 0.6f,
                textWidth / 2f + pad,
                textHeight / 2f + pad * 0.6f
            )
            canvas.drawRoundRect(rect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
        }

        canvas.translate(-maxLayoutWidth / 2f, -textHeight / 2f)

        if (item.outlineWidth > 0.2f || item.animation == TextAnimationType.OUTLINE_GLOW) {
            val strokeW = maxOf(item.outlineWidth, if (item.animation == TextAnimationType.OUTLINE_GLOW) 2.5f else 0f)
            val strokePaint = TextPaint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW * scaleFactor * 1.6f
                color = if (item.animation == TextAnimationType.OUTLINE_GLOW) 0xFF22D3EE.toInt() else item.outlineColorArgb.toInt()
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder.obtain(
                visibleText,
                0,
                visibleText.length,
                strokePaint,
                maxLayoutWidth
            )
                .setAlignment(align)
                .setLineSpacing(0f, item.lineHeightMultiplier)
                .build()
            strokeLayout.draw(canvas)
        }

        layout.draw(canvas)
        canvas.restore()
    }

    private fun overlaps(startA: Long, endA: Long, startB: Long, endB: Long): Boolean {
        return startA < endB && endA > startB
    }

    private fun toGlMatrix(androidMatrix20: FloatArray, brightnessMult: Float = 1f, flashLift: Float = 0f): FloatArray {
        val m = FloatArray(16)
        m[0] = androidMatrix20[0] * brightnessMult
        m[1] = androidMatrix20[5] * brightnessMult
        m[2] = androidMatrix20[10] * brightnessMult
        m[3] = 0f

        m[4] = androidMatrix20[1] * brightnessMult
        m[5] = androidMatrix20[6] * brightnessMult
        m[6] = androidMatrix20[11] * brightnessMult
        m[7] = 0f

        m[8] = androidMatrix20[2] * brightnessMult
        m[9] = androidMatrix20[7] * brightnessMult
        m[10] = androidMatrix20[12] * brightnessMult
        m[11] = 0f

        m[12] = (androidMatrix20[4] / 255f) * brightnessMult + flashLift
        m[13] = (androidMatrix20[9] / 255f) * brightnessMult + flashLift
        m[14] = (androidMatrix20[14] / 255f) * brightnessMult + flashLift
        m[15] = 1f
        return m
    }

    private class ColorMatrixRgbEffect(androidMatrix20: FloatArray) : RgbMatrix {
        private val glMatrix16 = toGlMatrix(androidMatrix20)

        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = glMatrix16
    }

    private class DynamicColorMatrixRgbEffect(
        private val baseAndroidMatrix20: FloatArray,
        private val clip: VideoClipItem
    ) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
            val animMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
                settings = clip.clipAnimation,
                localTimeMs = localMs,
                totalDurationMs = clip.effectiveDurationMs
            )
            val fxMotion = MotionAnimationEvaluator.evaluateVideoEffectMotion(clip.effect, localMs)
            val trMotion = MotionAnimationEvaluator.evaluateTransitionOut(
                transition = clip.transitionOut,
                clipDurationMs = clip.effectiveDurationMs,
                localTimeMs = localMs
            )

            val mult = (KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.OPACITY, localMs, clip.opacity
            ) * animMotion.alphaMult * fxMotion.alphaMult * trMotion.alphaMult).coerceIn(0f, 1f)

            val flashLift = (animMotion.flashLift + fxMotion.flashLift + trMotion.flashLift).coerceIn(0f, 1f)
            return toGlMatrix(baseAndroidMatrix20, mult, flashLift)
        }
    }

    private const val CHROMA_KEY_AGSL = """
        uniform shader inputShader;
        uniform float3 uKeyColor;
        uniform float uIntensity;
        uniform float uShadow;

        half4 main(float2 fragCoord) {
            half4 src = inputShader.eval(fragCoord);
            if (uIntensity <= 0.005) {
                return src;
            }
            float3 rgb = src.a > 0.001 ? float3(src.rgb) / float(src.a) : float3(0.0);

            float pixY = 0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
            float2 pixCbCr = float2(
                -0.168736 * rgb.r - 0.331264 * rgb.g + 0.500000 * rgb.b,
                 0.500000 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b
            );

            float keyY = 0.299 * uKeyColor.r + 0.587 * uKeyColor.g + 0.114 * uKeyColor.b;
            float2 keyCbCr = float2(
                -0.168736 * uKeyColor.r - 0.331264 * uKeyColor.g + 0.500000 * uKeyColor.b,
                 0.500000 * uKeyColor.r - 0.418688 * uKeyColor.g - 0.081312 * uKeyColor.b
            );

            float keyChroma = length(keyCbCr);
            float chromaStrength = clamp(keyChroma / 0.12, 0.0, 1.0);

            float rawChromaDist = length(pixCbCr - keyCbCr);
            float2 pixNormCbCr = pixCbCr / max(pixY + 0.14, 0.14);
            float2 keyNormCbCr = keyCbCr / max(keyY + 0.14, 0.14);
            float normChromaDist = length(pixNormCbCr - keyNormCbCr) * 0.55;

            float chromaDist = mix(rawChromaDist, normChromaDist, 0.25 + 0.65 * uShadow);
            float lumaDiff = abs(pixY - keyY);
            float lumaWeight = mix(0.85, mix(0.28, 0.04, uShadow), chromaStrength);

            float dist = sqrt(chromaDist * chromaDist + (lumaDiff * lumaWeight) * (lumaDiff * lumaWeight));

            float threshold = 0.015 + uIntensity * 0.48;
            float feather = 0.03 + uShadow * 0.22;
            float alpha = smoothstep(threshold, threshold + feather, dist);

            float spillZone = smoothstep(threshold, threshold + feather * 1.8 + 0.08, dist);
            float spillFactor = (1.0 - spillZone) * clamp(uIntensity * 1.35, 0.0, 1.0) * chromaStrength * 0.72;
            float3 despilled = mix(rgb, float3(pixY), spillFactor);

            float finalAlpha = float(src.a) * alpha;
            return half4(half3(despilled * finalAlpha), half(finalAlpha));
        }
    """

    private const val VIDEO_MASK_AGSL = """
        uniform shader inputShader;
        uniform float2 uCenter;
        uniform float2 uScale;
        uniform float uRotationRad;
        uniform float uFeather;
        uniform float uCornerRadius;
        uniform float uInverted;
        uniform float uIntensity;
        uniform float uFamily;
        uniform float uVariant;
        uniform float uAnimate;
        uniform float uTime;
        uniform float2 uResolution;

        float hash12(float2 p) {
            float3 p3 = fract(float3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        float vnoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = hash12(i);
            float b = hash12(i + float2(1.0, 0.0));
            float c = hash12(i + float2(0.0, 1.0));
            float d = hash12(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - max(b - float2(r), float2(0.01));
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }

        float sdTriangle(float2 p) {
            float k = sqrt(3.0);
            p.x = abs(p.x) - 0.85;
            p.y = p.y + 0.85 / k;
            if (p.x + k * p.y > 0.0) {
                p = float2(p.x - k * p.y, -k * p.x - p.y) / 2.0;
            }
            p.x -= clamp(p.x, -1.7, 0.0);
            return -length(p) * sign(p.y);
        }

        float sdPoly(float2 p, float sides, float r) {
            float a = atan(p.y, p.x + 0.00001) + 3.14159265;
            float slice = 6.2831853 / sides;
            return cos(floor(0.5 + a / slice) * slice - a) * length(p) - r;
        }

        float sdStar5(float2 p, float r, float rf) {
            float2 k1 = float2(0.809017, -0.587785);
            float2 k2 = float2(-0.809017, -0.587785);
            p.x = abs(p.x);
            p -= 2.0 * max(dot(k1, p), 0.0) * k1;
            p -= 2.0 * max(dot(k2, p), 0.0) * k2;
            p.x = abs(p.x);
            p.y -= r;
            float2 ba = rf * float2(-k1.y, k1.x) - float2(0.0, 1.0);
            float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, r);
            return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
        }

        float sdHeart(float2 p) {
            p.x = abs(p.x);
            if (p.y + p.x > 1.0) {
                return sqrt(dot(p - float2(0.25, 0.75), p - float2(0.25, 0.75))) - 0.35355;
            }
            return sqrt(min(dot(p - float2(0.0, 1.0), p - float2(0.0, 1.0)),
                            dot(p - 0.5 * max(p.x + p.y, 0.0), p - 0.5 * max(p.x + p.y, 0.0)))) * sign(p.x - p.y);
        }

        half4 main(float2 fragCoord) {
            half4 src = inputShader.eval(fragCoord);
            if (uVariant < -0.5) {
                return src;
            }
            float3 srcRgb = src.a > 0.001 ? float3(src.rgb) / float(src.a) : float3(0.0);
            float2 uv = clamp(fragCoord / max(uResolution, float2(1.0)), 0.0, 1.0);
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float2 delta = uv - uCenter;
            float c = cos(uRotationRad);
            float s = sin(uRotationRad);
            float2 rot = float2(delta.x * c + delta.y * s, -delta.x * s + delta.y * c);
            float2 halfS = max(uScale * 0.5, float2(0.05));
            float2 n = rot / halfS;
            float t = (uAnimate > 0.5) ? uTime : 0.65;
            float phase = fract(t * 0.55);
            float feather = max(uFeather, 0.004);
            float alpha = 1.0;

            if (uFamily < 0.5) {
                if (uVariant < 0.5) {
                    alpha = smoothstep(-feather, feather, rot.y);
                } else if (uVariant < 1.5) {
                    alpha = smoothstep(-feather * 2.5, feather * 2.5, rot.y);
                } else if (uVariant < 2.5) {
                    alpha = smoothstep(-feather, feather, (rot.x + rot.y) * 0.7071);
                } else if (uVariant < 3.5) {
                    alpha = 1.0 - smoothstep(halfS.x - feather, halfS.x + feather, abs(rot.x));
                } else if (uVariant < 4.5) {
                    alpha = 1.0 - smoothstep(halfS.y * 0.68 - feather, halfS.y * 0.68 + feather, abs(rot.y));
                } else if (uVariant < 5.5) {
                    alpha = smoothstep(-feather, feather, (phase * 2.2 - 1.1) - n.x);
                } else {
                    alpha = 1.0 - smoothstep(0.18 + feather, 0.42 + feather * 2.0, abs(n.x - (phase * 2.2 - 1.1)));
                }
            } else if (uFamily < 1.5) {
                float corner = uCornerRadius * min(halfS.x, halfS.y);
                if (uVariant < 0.5) {
                    alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, halfS, corner * 0.35));
                } else if (uVariant < 1.5) {
                    float sq = min(halfS.x, halfS.y);
                    alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, float2(sq), corner * 0.4));
                } else if (uVariant < 2.5) {
                    alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, halfS, max(corner, 0.08)));
                } else if (uVariant < 3.5) {
                    alpha = 1.0 - smoothstep(-0.004, 0.004, sdRoundedBox(rot, halfS, 0.0));
                } else if (uVariant < 4.5) {
                    float2 win = float2(n.x / max(1.0 - n.y * 0.25, 0.45), n.y);
                    alpha = 1.0 - smoothstep(0.85 - feather, 0.85 + feather, max(abs(win.x), abs(win.y)));
                } else if (uVariant < 5.5) {
                    float dPanel = length(float2(n.x * 0.85, n.y * 1.15 - sin(n.x * 2.5) * 0.14));
                    alpha = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, dPanel);
                } else if (uVariant < 6.5) {
                    float cabin = max(abs(n.x), abs(n.y + 0.15) * 1.35) - 0.72;
                    float chassis = sdRoundedBox(rot - float2(0.0, 0.08 * halfS.y), float2(halfS.x * 1.05, halfS.y * 0.45), 0.04);
                    float w1 = length(rot + float2(halfS.x * 0.55, -halfS.y * 0.42)) - halfS.x * 0.24;
                    float w2 = length(rot + float2(-halfS.x * 0.55, -halfS.y * 0.42)) - halfS.x * 0.24;
                    float bodyAlpha = 1.0 - smoothstep(-feather, feather, min(cabin, chassis));
                    float wheelCut = smoothstep(-0.02, 0.02, min(w1, w2));
                    alpha = bodyAlpha * wheelCut;
                } else {
                    float2 persp = float2(rot.x / max(1.0 + n.y * 0.28, 0.45), rot.y);
                    alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(persp, halfS, corner * 0.3));
                }
            } else if (uFamily < 2.5) {
                float dCir = length(float2(rot.x * aspect, rot.y)) / min(halfS.x, halfS.y);
                float dEll = length(n);
                if (uVariant < 0.5) {
                    float animS = (uAnimate > 0.5) ? (0.7 + 0.3 * sin(t * 2.2)) : 1.0;
                    alpha = 1.0 - smoothstep(animS - feather, animS + feather, dCir);
                } else if (uVariant < 1.5) {
                    alpha = 1.0 - smoothstep(1.0 - feather, 1.0 + feather, dEll);
                } else if (uVariant < 2.5) {
                    alpha = 1.0 - smoothstep(0.45, 1.05 + feather * 1.4, dEll);
                } else if (uVariant < 3.5) {
                    float sweep = (uAnimate > 0.5) ? sin(t * 2.0) * 0.35 : 0.0;
                    alpha = 1.0 - smoothstep(0.35, 0.95 + feather, length(float2(n.x - sweep, n.y)));
                } else if (uVariant < 4.5) {
                    float ang = (atan(rot.y, rot.x + 0.00001) + 3.14159265) / 6.2831853;
                    alpha = 1.0 - smoothstep(-feather, feather, ang - phase);
                } else if (uVariant < 5.5) {
                    float b1 = 1.0 - smoothstep(0.35, 0.72 + feather, length(float2(n.x + 0.52, n.y * 0.65)));
                    float b2 = 1.0 - smoothstep(0.35, 0.72 + feather, length(float2(n.x - 0.52, n.y * 0.65)));
                    alpha = max(b1, b2);
                } else if (uVariant < 6.5) {
                    float ring = smoothstep(0.18, 0.24, dCir) * (1.0 - smoothstep(0.95 - feather, 0.95 + feather, dCir));
                    float ang = atan(rot.y, rot.x + 0.00001) + t * 5.0;
                    float spoke = smoothstep(-0.25, 0.35, sin(ang * 5.0));
                    alpha = ring * (0.4 + 0.6 * spoke);
                } else {
                    float sp = sin(atan(rot.y, rot.x + 0.00001) * 2.0 + dEll * 9.0 - t * 4.0);
                    alpha = (1.0 - smoothstep(1.0 - feather, 1.0 + feather, dEll)) * smoothstep(-0.3, 0.5, sp);
                }
            } else if (uFamily < 3.5) {
                float2 sp = float2(n.x * aspect, n.y);
                float d = 0.0;
                if (uVariant < 0.5) {
                    d = sdTriangle(float2(sp.x, -sp.y));
                } else if (uVariant < 1.5) {
                    d = (abs(sp.x) + abs(sp.y) - 0.95) * 0.7;
                } else if (uVariant < 2.5) {
                    d = sdPoly(sp, 5.0, 0.85);
                } else if (uVariant < 3.5) {
                    d = sdPoly(sp, 6.0, 0.85);
                } else if (uVariant < 4.5) {
                    d = sdPoly(sp, 8.0, 0.88);
                } else if (uVariant < 5.5) {
                    d = sdStar5(float2(sp.x, -sp.y), 0.88, 0.42);
                } else if (uVariant < 6.5) {
                    d = sdHeart(float2(sp.x * 1.1, -sp.y * 1.1 + 0.45));
                } else if (uVariant < 7.5) {
                    d = min(sdRoundedBox(sp + float2(0.25, 0.0), float2(0.55, 0.28), 0.04), sdTriangle(float2(sp.y, sp.x - 0.45)));
                } else if (uVariant < 8.5) {
                    d = abs(abs(sp.y) * 0.7 - (sp.x + 0.25)) - 0.34;
                } else if (uVariant < 9.5) {
                    d = min(sdRoundedBox(sp, float2(0.88, 0.28), 0.04), sdRoundedBox(sp, float2(0.28, 0.88), 0.04));
                } else {
                    d = length(sp) - (0.78 + 0.16 * sin(atan(sp.y, sp.x + 0.00001) * 6.0));
                }
                alpha = 1.0 - smoothstep(-feather, feather, d);
            } else if (uFamily < 4.5) {
                float luma = dot(srcRgb, float3(0.299, 0.587, 0.114));
                float maxC = max(srcRgb.r, max(srcRgb.g, srcRgb.b));
                float minC = min(srcRgb.r, min(srcRgb.g, srcRgb.b));
                float sat = maxC - minC;
                float3 s1 = float3(inputShader.eval(clamp(fragCoord + float2(2.5, 0.0), float2(0.0), uResolution)).rgb);
                float3 s2 = float3(inputShader.eval(clamp(fragCoord + float2(0.0, 2.5), float2(0.0), uResolution)).rgb);
                float edge = length(srcRgb - s1) + length(srcRgb - s2);
                if (uVariant < 0.5) {
                    alpha = smoothstep(0.28 - feather * 0.3, 0.68 + feather * 0.3, luma);
                } else if (uVariant < 1.5) {
                    alpha = smoothstep(0.18, 0.48 + feather * 0.3, sat);
                } else if (uVariant < 2.5) {
                    alpha = (1.0 - smoothstep(0.85 - feather, 0.95 + feather, length(n))) * smoothstep(0.12, 0.75, luma);
                } else if (uVariant < 3.5) {
                    alpha = smoothstep(0.08, 0.34 + feather * 0.4, edge);
                } else if (uVariant < 4.5) {
                    float outer = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, length(n));
                    float inner = smoothstep(0.38 - feather, 0.38 + feather, length(n - float2(0.22, 0.0)));
                    alpha = outer * inner;
                } else if (uVariant < 5.5) {
                    float c1 = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, length(n));
                    float dia = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, abs(n.x) + abs(n.y));
                    alpha = min(c1, dia);
                } else if (uVariant < 6.5) {
                    float c1 = 1.0 - smoothstep(0.7 - feather, 0.7 + feather, length(n + float2(0.42, 0.0)));
                    float c2 = 1.0 - smoothstep(0.7 - feather, 0.7 + feather, length(n - float2(0.42, 0.0)));
                    alpha = max(c1, c2);
                } else if (uVariant < 7.5) {
                    float prior = 1.0 - smoothstep(0.42, 1.18, length(float2(n.x * 0.95, n.y * 0.8)));
                    alpha = clamp(prior * 0.65 + sat * 0.25 + edge * 0.45, 0.0, 1.0);
                } else {
                    alpha = 1.0 - smoothstep(0.82 - feather, 0.82 + feather, length(float2(n.x * 1.1, n.y * 0.85)));
                }
            } else if (uFamily < 5.5) {
                float ns = vnoise(n * 5.0 + float2(t * 0.6, -t * 0.5));
                float ns2 = vnoise(n * 11.0 - float2(t * 0.9, t * 0.7));
                float fbm = ns * 0.65 + ns2 * 0.35;
                if (uVariant < 3.5) {
                    float dOrg = length(n) + (fbm - 0.5) * 0.52;
                    alpha = 1.0 - smoothstep(0.85 - feather, 0.85 + feather, dOrg);
                } else if (uVariant < 4.5) {
                    float2 q = floor(uv * 18.0) / 18.0;
                    float shift = (hash12(float2(floor(uv.y * 24.0), floor(t * 10.0))) - 0.5) * 0.14;
                    alpha = (abs(q.x + shift - uCenter.x) <= halfS.x && abs(q.y - uCenter.y) <= halfS.y) ? 1.0 : 0.0;
                } else if (uVariant < 5.5) {
                    alpha = smoothstep(fbm - 0.15, fbm + 0.15, uIntensity);
                } else {
                    float streak = sin(uv.y * 42.0 + t * 8.0) * 0.5 + 0.5;
                    float box = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, max(abs(n.x), abs(n.y)));
                    alpha = box * (0.45 + 0.55 * streak);
                }
            } else {
                if (uVariant < 0.5) {
                    alpha = smoothstep(-feather, feather, sin(uv.y * 34.0 + t * 2.0) - (0.8 - uIntensity * 1.6));
                } else if (uVariant < 2.5) {
                    float2 g = floor(uv * 7.0);
                    float parity = mod(g.x + g.y, 2.0);
                    float thr = mix(uIntensity, uIntensity * 0.65, parity);
                    alpha = 1.0 - smoothstep(thr - feather, thr + feather, length(n) * 0.7);
                } else if (uVariant < 3.5) {
                    float blade = abs(sin((atan(rot.y, rot.x + 0.00001) + t) * 4.0));
                    alpha = 1.0 - smoothstep(0.65 - feather, 0.95 + feather, length(n) + blade * 0.25);
                } else if (uVariant < 5.5) {
                    float zag = abs(fract(uv.x * 6.0) - 0.5) * 0.2;
                    alpha = smoothstep(-feather, feather, sin((rot.x + rot.y + zag) * 20.0 + t * 3.0));
                } else if (uVariant < 6.5) {
                    float wv = sin(uv.x * 16.0 + t * 4.0) * 0.12;
                    alpha = 1.0 - smoothstep(halfS.y - feather, halfS.y + feather, abs(rot.y + wv));
                } else {
                    alpha = 1.0 - smoothstep(halfS.x - feather, halfS.x + feather, abs((rot.x + rot.y) * 0.7071));
                }
            }

            alpha = clamp(alpha, 0.0, 1.0);
            if (uInverted > 0.5) {
                alpha = 1.0 - alpha;
            }
            float maskedAlpha = mix(1.0, alpha, uIntensity);
            float finalAlpha = float(src.a) * maskedAlpha;
            return half4(half3(srcRgb * finalAlpha), half(finalAlpha));
        }
    """
}
