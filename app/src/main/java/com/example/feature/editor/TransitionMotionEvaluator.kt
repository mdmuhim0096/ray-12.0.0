package com.example.feature.editor

import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class TransitionOverlayStyle {
    NONE,
    BLACK_CURTAIN,
    WHITE_FLASH,
    COLOR_WASH,
    LIGHT_LEAK,
    LENS_FLARE,
    FILM_BURN,
    LIGHT_SWEEP,
    GLITCH_RGB,
    VHS_NOISE,
    PIXEL_SORT,
    NEON_GLOW,
    WIPE_HORIZONTAL,
    WIPE_VERTICAL,
    WIPE_DIAGONAL,
    WIPE_CIRCULAR,
    WIPE_SPLIT_V,
    WIPE_SPLIT_H,
    SHUTTER_BLADES,
    LIQUID_WAVE,
    FILM_REEL_STRIP,
    RADIAL_TUNNEL,
    CUBE_FOLD
}

data class TransitionOverlayEffect(
    val style: TransitionOverlayStyle = TransitionOverlayStyle.NONE,
    val progress: Float = 0f,
    val accentArgb: Long = 0xFF22D3EEL
)

/**
 * Evaluates frame-accurate camera motion and optical overlay parameters for all 130+ transitions,
 * shared across live Compose Preview, preset thumbnail tiles, and Media3 Export.
 */
object TransitionMotionEvaluator {

    fun evaluateMotion(
        transition: TransitionSettings,
        clipDurationMs: Long,
        localTimeMs: Long
    ): MotionAnimationEvaluator.MotionTransform {
        if (transition.preset == TransitionPreset.NONE) return MotionAnimationEvaluator.MotionTransform()
        val remaining = clipDurationMs - localTimeMs
        if (remaining > transition.durationMs || remaining < 0L) return MotionAnimationEvaluator.MotionTransform()
        val p = (1f - (remaining.toFloat() / transition.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
        return evaluateMotionAtProgress(transition.preset, p)
    }

    fun evaluateMotionAtProgress(
        preset: TransitionPreset,
        rawProgress: Float
    ): MotionAnimationEvaluator.MotionTransform {
        val p = rawProgress.coerceIn(0f, 1f)
        val easeIn = p * p * p
        val easeOut = 1f - (1f - p).pow(3)
        val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val inv = 1f - easeIn

        return when (preset) {
            TransitionPreset.NONE -> MotionAnimationEvaluator.MotionTransform()

            // Smooth fades & dissolves
            TransitionPreset.FADE,
            TransitionPreset.CROSS_DISSOLVE,
            TransitionPreset.CINEMATIC_FADE,
            TransitionPreset.DIP_TO_BLACK,
            TransitionPreset.FADE_THROUGH_COLOR,
            TransitionPreset.LUMA_FADE -> MotionAnimationEvaluator.MotionTransform(
                alphaMult = (1f - easeIn).coerceIn(0f, 1f)
            )

            TransitionPreset.FILM_GRAIN_DISSOLVE -> MotionAnimationEvaluator.MotionTransform(
                blurSigma = pulse * 3f,
                alphaMult = (1f - easeIn).coerceIn(0f, 1f)
            )

            TransitionPreset.BLUR,
            TransitionPreset.BLUR_DISSOLVE,
            TransitionPreset.RACK_FOCUS,
            TransitionPreset.FOCUS_PULL,
            TransitionPreset.PULL_FOCUS,
            TransitionPreset.TILT_SHIFT -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + pulse * 0.06f,
                scaleY = 1f + pulse * 0.06f,
                blurSigma = p * 18f,
                alphaMult = (1f - p * 0.85f).coerceIn(0f, 1f)
            )

            // Pans, Whips & Swipes
            TransitionPreset.SLIDE_LEFT,
            TransitionPreset.SWIPE_LEFT -> MotionAnimationEvaluator.MotionTransform(
                txNorm = -easeIn * 1.25f
            )

            TransitionPreset.SLIDE_RIGHT,
            TransitionPreset.SWIPE_RIGHT -> MotionAnimationEvaluator.MotionTransform(
                txNorm = easeIn * 1.25f
            )

            TransitionPreset.SLIDE_UP -> MotionAnimationEvaluator.MotionTransform(tyNorm = -easeIn * 1.25f)
            TransitionPreset.SLIDE_DOWN -> MotionAnimationEvaluator.MotionTransform(tyNorm = easeIn * 1.25f)

            TransitionPreset.WHIP_PAN,
            TransitionPreset.WHIP_PAN_LEFT,
            TransitionPreset.FAST_PAN,
            TransitionPreset.SWIPE_BLUR -> MotionAnimationEvaluator.MotionTransform(
                txNorm = -easeIn * 1.4f,
                scaleX = 1f + pulse * 0.25f,
                blurSigma = pulse * 16f,
                alphaMult = (1f - p * 0.45f).coerceIn(0f, 1f)
            )

            TransitionPreset.WHIP_PAN_RIGHT -> MotionAnimationEvaluator.MotionTransform(
                txNorm = easeIn * 1.4f,
                scaleX = 1f + pulse * 0.25f,
                blurSigma = pulse * 16f,
                alphaMult = (1f - p * 0.45f).coerceIn(0f, 1f)
            )

            TransitionPreset.DIRECTIONAL_BLUR,
            TransitionPreset.MOTION_BLUR,
            TransitionPreset.SPEED_BLUR -> MotionAnimationEvaluator.MotionTransform(
                txNorm = easeIn * 0.45f,
                scaleX = 1f + pulse * 0.16f,
                blurSigma = pulse * 18f,
                alphaMult = inv
            )

            // Zoom family
            TransitionPreset.ZOOM_IN,
            TransitionPreset.CAMERA_PUSH,
            TransitionPreset.DOLLY_IN -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + easeIn * 1.1f,
                scaleY = 1f + easeIn * 1.1f,
                alphaMult = inv
            )

            TransitionPreset.PULL_IN,
            TransitionPreset.CROSS_ZOOM,
            TransitionPreset.SEAMLESS_ZOOM,
            TransitionPreset.DEPTH_ZOOM,
            TransitionPreset.LENS_ZOOM,
            TransitionPreset.DIRECTIONAL_ZOOM -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + easeIn * 1.35f,
                scaleY = 1f + easeIn * 1.35f,
                blurSigma = pulse * 12f,
                alphaMult = inv
            )

            TransitionPreset.HYPER_ZOOM,
            TransitionPreset.MEGA_ZOOM,
            TransitionPreset.INFINITE_ZOOM,
            TransitionPreset.TUNNEL_ZOOM,
            TransitionPreset.WARP_ZOOM -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + p.pow(2.4f) * 2.4f,
                scaleY = 1f + p.pow(2.4f) * 2.4f,
                rotationDeg = if (preset == TransitionPreset.TUNNEL_ZOOM) easeIn * 35f else 0f,
                blurSigma = p * 16f,
                alphaMult = (1f - p.pow(1.6f)).coerceIn(0f, 1f)
            )

            TransitionPreset.SNAP_ZOOM,
            TransitionPreset.CRASH_ZOOM -> {
                val snap = easeOut
                MotionAnimationEvaluator.MotionTransform(
                    scaleX = 1f + snap * 1.45f,
                    scaleY = 1f + snap * 1.45f,
                    flashLift = pulse * 0.25f,
                    alphaMult = (1f - easeIn).coerceIn(0f, 1f)
                )
            }

            TransitionPreset.ZOOM_OUT,
            TransitionPreset.CAMERA_PULL,
            TransitionPreset.DOLLY_OUT,
            TransitionPreset.PULL_OUT -> {
                val s = (1f - easeIn * 0.8f).coerceAtLeast(0.08f)
                MotionAnimationEvaluator.MotionTransform(
                    scaleX = s,
                    scaleY = s,
                    blurSigma = if (preset == TransitionPreset.PULL_OUT) p * 11f else 0f,
                    alphaMult = inv
                )
            }

            TransitionPreset.DOLLY_ZOOM -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + p * 0.85f,
                scaleY = (1f - p * 0.15f).coerceAtLeast(0.75f),
                blurSigma = pulse * 8f,
                alphaMult = inv
            )

            TransitionPreset.RADIAL_BLUR,
            TransitionPreset.RADIAL_ZOOM -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + p * 0.7f,
                scaleY = 1f + p * 0.7f,
                rotationDeg = pulse * 18f,
                blurSigma = pulse * 17f,
                alphaMult = inv
            )

            // Spin & Roll
            TransitionPreset.SPIN -> MotionAnimationEvaluator.MotionTransform(
                rotationDeg = easeIn * 360f,
                alphaMult = inv
            )

            TransitionPreset.SPIN_BLUR,
            TransitionPreset.SWIRL_SPIN -> MotionAnimationEvaluator.MotionTransform(
                rotationDeg = easeIn * 260f,
                scaleX = 1f + pulse * 0.45f,
                scaleY = 1f + pulse * 0.45f,
                blurSigma = pulse * 14f,
                alphaMult = inv
            )

            TransitionPreset.WHIP_ZOOM,
            TransitionPreset.ZOOM_WHIP -> MotionAnimationEvaluator.MotionTransform(
                txNorm = easeIn * 0.55f,
                rotationDeg = easeIn * 24f,
                scaleX = 1f + easeIn * 1.3f,
                scaleY = 1f + easeIn * 1.3f,
                blurSigma = pulse * 14f,
                alphaMult = inv
            )

            TransitionPreset.CAMERA_ROLL -> MotionAnimationEvaluator.MotionTransform(
                rotationDeg = easeIn * 75f,
                scaleX = 1f + pulse * 0.3f,
                scaleY = 1f + pulse * 0.3f,
                alphaMult = inv
            )

            // Flash & Light optics
            TransitionPreset.FLASH,
            TransitionPreset.WHITE_FLASH,
            TransitionPreset.DIP_TO_WHITE,
            TransitionPreset.FLASH_FRAME -> MotionAnimationEvaluator.MotionTransform(
                flashLift = (sin(p * PI).toFloat() * 0.95f).coerceIn(0f, 1f),
                alphaMult = (1f - easeIn * 0.85f).coerceIn(0f, 1f)
            )

            TransitionPreset.BLACK_FLASH -> MotionAnimationEvaluator.MotionTransform(
                alphaMult = if (p > 0.35f && p < 0.75f) 0.05f else (1f - easeIn).coerceIn(0f, 1f)
            )

            TransitionPreset.FLASH_ZOOM,
            TransitionPreset.STROBE_ZOOM -> {
                val strobe = if (preset == TransitionPreset.STROBE_ZOOM && ((p * 8f).toInt() % 2 == 0)) 0.85f else pulse * 0.85f
                MotionAnimationEvaluator.MotionTransform(
                    scaleX = 1f + easeIn * 1.1f,
                    scaleY = 1f + easeIn * 1.1f,
                    flashLift = strobe,
                    alphaMult = inv
                )
            }

            TransitionPreset.STROBE_FLASH,
            TransitionPreset.EXPOSURE_FLICKER -> {
                val flicker = if (((p * 10f).toInt() % 2) == 0) 0.78f else 0.12f
                MotionAnimationEvaluator.MotionTransform(
                    flashLift = flicker * pulse,
                    alphaMult = (1f - p * 0.7f).coerceIn(0f, 1f)
                )
            }

            TransitionPreset.NEON_FLASH,
            TransitionPreset.RGB_FLASH -> MotionAnimationEvaluator.MotionTransform(
                flashLift = pulse * 0.65f,
                scaleX = 1f + pulse * 0.14f,
                scaleY = 1f + pulse * 0.14f,
                alphaMult = inv
            )

            TransitionPreset.LIGHT_LEAK,
            TransitionPreset.LIGHT_LEAK_CUT,
            TransitionPreset.LENS_FLARE,
            TransitionPreset.CINEMATIC_LIGHT_SWEEP,
            TransitionPreset.LIGHT_STREAK,
            TransitionPreset.FILM_BURN,
            TransitionPreset.BURNOUT -> MotionAnimationEvaluator.MotionTransform(
                flashLift = pulse * 0.45f,
                blurSigma = if (preset == TransitionPreset.FILM_BURN || preset == TransitionPreset.BURNOUT) pulse * 6f else 0f,
                alphaMult = inv
            )

            // Glitch & RGB
            TransitionPreset.GLITCH_CUT,
            TransitionPreset.RGB_GLITCH,
            TransitionPreset.RGB_SPLIT,
            TransitionPreset.CHROMATIC_ABERRATION,
            TransitionPreset.GLITCH_DISTORTION,
            TransitionPreset.DIGITAL_NOISE,
            TransitionPreset.VHS_GLITCH,
            TransitionPreset.PIXEL_SORTING -> MotionAnimationEvaluator.MotionTransform(
                txNorm = sin(p * 42f) * 0.06f * pulse,
                scaleX = 1f + sin(p * 24f) * 0.07f * pulse,
                alphaMult = inv
            )

            TransitionPreset.GLITCH_SHAKE,
            TransitionPreset.GLITCH_WARP -> MotionAnimationEvaluator.MotionTransform(
                txNorm = sin(p * 48f) * 0.1f,
                tyNorm = cos(p * 37f) * 0.07f,
                scaleX = 1f + pulse * 0.25f,
                scaleY = 1f - pulse * 0.08f,
                alphaMult = inv
            )

            // Wipes & Splits
            TransitionPreset.WIPE,
            TransitionPreset.MASK_WIPE,
            TransitionPreset.OBJECT_WIPE,
            TransitionPreset.HORIZONTAL_WIPE,
            TransitionPreset.LUMA_WIPE,
            TransitionPreset.GRADIENT_WIPE -> MotionAnimationEvaluator.MotionTransform(
                txNorm = -easeIn * 0.35f,
                alphaMult = (1f - easeIn * 0.6f).coerceIn(0f, 1f)
            )

            TransitionPreset.VERTICAL_WIPE -> MotionAnimationEvaluator.MotionTransform(
                tyNorm = -easeIn * 0.35f,
                alphaMult = (1f - easeIn * 0.6f).coerceIn(0f, 1f)
            )

            TransitionPreset.DIAGONAL_WIPE,
            TransitionPreset.CIRCULAR_WIPE,
            TransitionPreset.IRIS_WIPE,
            TransitionPreset.SHUTTER -> MotionAnimationEvaluator.MotionTransform(
                scaleX = (1f - easeIn * 0.25f).coerceAtLeast(0.4f),
                scaleY = (1f - easeIn * 0.25f).coerceAtLeast(0.4f),
                alphaMult = inv
            )

            TransitionPreset.SPLIT_VERTICAL,
            TransitionPreset.SPLIT_HORIZONTAL,
            TransitionPreset.SPLIT_SCREEN -> MotionAnimationEvaluator.MotionTransform(
                scaleX = if (preset == TransitionPreset.SPLIT_VERTICAL || preset == TransitionPreset.SPLIT_SCREEN) 1f + easeIn * 0.25f else 1f,
                scaleY = if (preset == TransitionPreset.SPLIT_HORIZONTAL) 1f + easeIn * 0.25f else 1f,
                alphaMult = inv
            )

            // 3D & Warp
            TransitionPreset.CUBE_3D_ROTATION,
            TransitionPreset.CUBE_SPIN,
            TransitionPreset.HORIZONTAL_SPIN -> {
                val foreshorten = abs(cos(p * PI * 0.5)).toFloat().coerceAtLeast(0.08f)
                MotionAnimationEvaluator.MotionTransform(
                    txNorm = -easeIn * 0.45f,
                    scaleX = foreshorten,
                    alphaMult = (1f - p * 0.55f).coerceIn(0f, 1f)
                )
            }

            TransitionPreset.VERTICAL_SPIN -> {
                val foreshorten = abs(cos(p * PI * 0.5)).toFloat().coerceAtLeast(0.08f)
                MotionAnimationEvaluator.MotionTransform(
                    tyNorm = -easeIn * 0.45f,
                    scaleY = foreshorten,
                    alphaMult = (1f - p * 0.55f).coerceIn(0f, 1f)
                )
            }

            TransitionPreset.FLIP_3D -> {
                val fold = abs(cos(p * PI * 0.5)).toFloat().coerceAtLeast(0.05f)
                MotionAnimationEvaluator.MotionTransform(
                    scaleX = fold,
                    scaleY = 1f + pulse * 0.12f,
                    alphaMult = inv
                )
            }

            TransitionPreset.PAGE_TURN,
            TransitionPreset.PERSPECTIVE_WARP -> MotionAnimationEvaluator.MotionTransform(
                txNorm = -easeIn * 0.5f,
                scaleX = (1f - easeIn * 0.5f).coerceAtLeast(0.2f),
                rotationDeg = -pulse * 8f,
                alphaMult = inv
            )

            TransitionPreset.CAMERA_ORBIT,
            TransitionPreset.PARALLAX -> MotionAnimationEvaluator.MotionTransform(
                txNorm = sin(p * PI).toFloat() * 0.35f,
                rotationDeg = sin(p * PI).toFloat() * 14f,
                scaleX = 1f + pulse * 0.28f,
                scaleY = 1f + pulse * 0.28f,
                blurSigma = pulse * 6f,
                alphaMult = inv
            )

            TransitionPreset.TWIRL -> MotionAnimationEvaluator.MotionTransform(
                rotationDeg = easeIn * 180f,
                scaleX = 1f + pulse * 0.35f,
                scaleY = (1f - pulse * 0.25f).coerceAtLeast(0.5f),
                blurSigma = pulse * 9f,
                alphaMult = inv
            )

            TransitionPreset.DISPLACEMENT,
            TransitionPreset.RIPPLE,
            TransitionPreset.WAVE_DISTORTION,
            TransitionPreset.LIQUID_DISTORTION,
            TransitionPreset.LIQUID_WIPE -> MotionAnimationEvaluator.MotionTransform(
                txNorm = sin(p * 14f) * 0.05f,
                tyNorm = cos(p * 11f) * 0.04f,
                scaleX = 1f + sin(p * 12f) * 0.12f,
                scaleY = 1f + cos(p * 12f) * 0.12f,
                blurSigma = pulse * 7f,
                alphaMult = inv
            )

            // Beat, Velocity & Time
            TransitionPreset.VELOCITY,
            TransitionPreset.SMOOTH_VELOCITY,
            TransitionPreset.SPEED_RAMP,
            TransitionPreset.OPTICAL_FLOW -> {
                val kick = p.pow(3)
                MotionAnimationEvaluator.MotionTransform(
                    scaleX = 1f + kick * 0.9f,
                    scaleY = 1f + kick * 0.9f,
                    blurSigma = pulse * 10f,
                    alphaMult = inv
                )
            }

            TransitionPreset.VELOCITY_BLUR -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + p.pow(2.5f) * 1.1f,
                scaleY = 1f + p.pow(2.5f) * 1.1f,
                blurSigma = 4f + p * 16f,
                alphaMult = inv
            )

            TransitionPreset.MATCH_CUT -> MotionAnimationEvaluator.MotionTransform(
                scaleX = 1f + pulse * 0.2f,
                scaleY = 1f + pulse * 0.2f,
                alphaMult = (1f - p.pow(2.5f)).coerceIn(0f, 1f)
            )

            TransitionPreset.IMPACT,
            TransitionPreset.BEAT_DROP,
            TransitionPreset.BASS_IMPACT -> {
                val burst = (1f - p).pow(2)
                MotionAnimationEvaluator.MotionTransform(
                    txNorm = sin(p * 42f) * 0.07f * burst,
                    tyNorm = cos(p * 33f) * 0.06f * burst,
                    scaleX = 1f + burst * 0.35f,
                    scaleY = 1f + burst * 0.35f,
                    flashLift = burst * 0.45f,
                    alphaMult = inv
                )
            }

            TransitionPreset.SHAKE,
            TransitionPreset.SHAKE_CUT,
            TransitionPreset.BEAT_SHAKE,
            TransitionPreset.EXTREME_SHAKE,
            TransitionPreset.WHIP_SHAKE,
            TransitionPreset.CAMERA_SHAKE_ZOOM,
            TransitionPreset.HANDHELD_CAMERA,
            TransitionPreset.FLASH_SHAKE -> {
                val amp = when (preset) {
                    TransitionPreset.EXTREME_SHAKE -> 0.15f
                    TransitionPreset.HANDHELD_CAMERA -> 0.035f
                    else -> 0.095f
                }
                val freq = if (preset == TransitionPreset.HANDHELD_CAMERA) 16f else 48f
                MotionAnimationEvaluator.MotionTransform(
                    txNorm = sin(p * freq) * amp,
                    tyNorm = cos(p * freq * 0.8f) * amp * 0.8f,
                    scaleX = 1f + if (preset == TransitionPreset.CAMERA_SHAKE_ZOOM) easeIn * 0.9f else pulse * 0.22f,
                    scaleY = 1f + if (preset == TransitionPreset.CAMERA_SHAKE_ZOOM) easeIn * 0.9f else pulse * 0.22f,
                    flashLift = if (preset == TransitionPreset.FLASH_SHAKE) pulse * 0.7f else 0f,
                    alphaMult = inv
                )
            }

            TransitionPreset.STUTTER,
            TransitionPreset.FRAME_SKIP -> {
                val step = ((p * 6f).toInt() % 2) == 0
                MotionAnimationEvaluator.MotionTransform(
                    txNorm = if (step) 0.05f else -0.05f,
                    scaleX = if (step) 1.08f else 0.98f,
                    scaleY = if (step) 1.08f else 0.98f,
                    alphaMult = if (step) 0.95f else 0.45f
                )
            }

            TransitionPreset.FREEZE_FRAME -> MotionAnimationEvaluator.MotionTransform(
                flashLift = if (p < 0.2f) (1f - p * 5f) * 0.55f else 0f,
                alphaMult = (1f - easeIn * 0.75f).coerceIn(0f, 1f)
            )

            TransitionPreset.MOTION_TRAIL,
            TransitionPreset.ECHO_EFFECT,
            TransitionPreset.GHOSTING -> MotionAnimationEvaluator.MotionTransform(
                txNorm = easeIn * 0.18f,
                scaleX = 1f + p * 0.24f,
                scaleY = 1f + p * 0.24f,
                blurSigma = pulse * 8f,
                alphaMult = (1f - p * 0.78f).coerceIn(0f, 1f)
            )

            TransitionPreset.FILM_REEL -> MotionAnimationEvaluator.MotionTransform(
                tyNorm = -easeIn * 1.15f,
                alphaMult = (1f - p * 0.5f).coerceIn(0f, 1f)
            )
        }
    }

    fun resolveOverlayEffect(
        preset: TransitionPreset,
        rawProgress: Float
    ): TransitionOverlayEffect {
        val p = rawProgress.coerceIn(0f, 1f)
        val style = when (preset) {
            TransitionPreset.DIP_TO_BLACK,
            TransitionPreset.BLACK_FLASH,
            TransitionPreset.CINEMATIC_FADE -> TransitionOverlayStyle.BLACK_CURTAIN

            TransitionPreset.WHITE_FLASH,
            TransitionPreset.DIP_TO_WHITE,
            TransitionPreset.FLASH,
            TransitionPreset.FLASH_FRAME,
            TransitionPreset.FLASH_ZOOM,
            TransitionPreset.STROBE_FLASH,
            TransitionPreset.STROBE_ZOOM,
            TransitionPreset.EXPOSURE_FLICKER,
            TransitionPreset.FLASH_SHAKE -> TransitionOverlayStyle.WHITE_FLASH

            TransitionPreset.FADE_THROUGH_COLOR -> TransitionOverlayStyle.COLOR_WASH
            TransitionPreset.LIGHT_LEAK,
            TransitionPreset.LIGHT_LEAK_CUT -> TransitionOverlayStyle.LIGHT_LEAK

            TransitionPreset.LENS_FLARE -> TransitionOverlayStyle.LENS_FLARE
            TransitionPreset.FILM_BURN,
            TransitionPreset.BURNOUT -> TransitionOverlayStyle.FILM_BURN

            TransitionPreset.CINEMATIC_LIGHT_SWEEP,
            TransitionPreset.LIGHT_STREAK -> TransitionOverlayStyle.LIGHT_SWEEP

            TransitionPreset.GLITCH_CUT,
            TransitionPreset.RGB_GLITCH,
            TransitionPreset.GLITCH_SHAKE,
            TransitionPreset.GLITCH_WARP,
            TransitionPreset.GLITCH_DISTORTION,
            TransitionPreset.RGB_SPLIT,
            TransitionPreset.CHROMATIC_ABERRATION,
            TransitionPreset.RGB_FLASH -> TransitionOverlayStyle.GLITCH_RGB

            TransitionPreset.VHS_GLITCH,
            TransitionPreset.DIGITAL_NOISE,
            TransitionPreset.FILM_GRAIN_DISSOLVE -> TransitionOverlayStyle.VHS_NOISE

            TransitionPreset.PIXEL_SORTING -> TransitionOverlayStyle.PIXEL_SORT
            TransitionPreset.NEON_FLASH -> TransitionOverlayStyle.NEON_GLOW

            TransitionPreset.WIPE,
            TransitionPreset.MASK_WIPE,
            TransitionPreset.OBJECT_WIPE,
            TransitionPreset.HORIZONTAL_WIPE,
            TransitionPreset.GRADIENT_WIPE,
            TransitionPreset.LUMA_WIPE -> TransitionOverlayStyle.WIPE_HORIZONTAL

            TransitionPreset.VERTICAL_WIPE -> TransitionOverlayStyle.WIPE_VERTICAL
            TransitionPreset.DIAGONAL_WIPE -> TransitionOverlayStyle.WIPE_DIAGONAL
            TransitionPreset.CIRCULAR_WIPE,
            TransitionPreset.IRIS_WIPE -> TransitionOverlayStyle.WIPE_CIRCULAR

            TransitionPreset.SPLIT_VERTICAL,
            TransitionPreset.SPLIT_SCREEN -> TransitionOverlayStyle.WIPE_SPLIT_V
            TransitionPreset.SPLIT_HORIZONTAL -> TransitionOverlayStyle.WIPE_SPLIT_H
            TransitionPreset.SHUTTER -> TransitionOverlayStyle.SHUTTER_BLADES

            TransitionPreset.LIQUID_WIPE,
            TransitionPreset.LIQUID_DISTORTION,
            TransitionPreset.WAVE_DISTORTION,
            TransitionPreset.RIPPLE,
            TransitionPreset.DISPLACEMENT,
            TransitionPreset.TWIRL -> TransitionOverlayStyle.LIQUID_WAVE

            TransitionPreset.FILM_REEL -> TransitionOverlayStyle.FILM_REEL_STRIP
            TransitionPreset.TUNNEL_ZOOM,
            TransitionPreset.INFINITE_ZOOM,
            TransitionPreset.WARP_ZOOM -> TransitionOverlayStyle.RADIAL_TUNNEL

            TransitionPreset.CUBE_3D_ROTATION,
            TransitionPreset.CUBE_SPIN,
            TransitionPreset.FLIP_3D,
            TransitionPreset.PAGE_TURN,
            TransitionPreset.PERSPECTIVE_WARP -> TransitionOverlayStyle.CUBE_FOLD

            else -> TransitionOverlayStyle.NONE
        }
        return TransitionOverlayEffect(style = style, progress = p)
    }
}
