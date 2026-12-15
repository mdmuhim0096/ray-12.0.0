package com.example.feature.editor

import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.EffectSettings
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.LayerAnimationSettings
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoEffectPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Unified frame-accurate motion & optical evaluator shared by both
 * real-time Compose Preview (EditorPreviewStage) and Media3 Export (VideoEffectProcessor).
 */
object MotionAnimationEvaluator {

    data class MotionTransform(
        val txNorm: Float = 0f,
        val tyNorm: Float = 0f,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
        val rotationDeg: Float = 0f,
        val alphaMult: Float = 1f,
        val flashLift: Float = 0f,
        val blurSigma: Float = 0f
    )

    fun evaluateLayerAnimation(
        settings: LayerAnimationSettings,
        localTimeMs: Long,
        totalDurationMs: Long
    ): MotionTransform {
        val safeTotal = totalDurationMs.coerceAtLeast(250L)
        val clampedTime = localTimeMs.coerceIn(0L, safeTotal)

        var tx = 0f
        var ty = 0f
        var sx = 1f
        var sy = 1f
        var rot = 0f
        var alpha = 1f
        var flash = 0f
        var blur = 0f

        // 1. IN ANIMATION (Initial segment: 0 .. inDurationMs)
        if (settings.inPreset != InAnimationPreset.NONE) {
            val inDur = settings.inDurationMs.coerceIn(150L, safeTotal)
            if (clampedTime < inDur) {
                val rawP = (clampedTime.toFloat() / inDur.toFloat()).coerceIn(0f, 1f)
                val ease = easeOutCubic(rawP)
                val back = easeOutBack(rawP)
                when (settings.inPreset) {
                    InAnimationPreset.NONE -> Unit
                    InAnimationPreset.FADE_IN -> alpha *= ease
                    InAnimationPreset.POP_UP -> {
                        val s = 0.25f + 0.75f * back
                        sx *= s; sy *= s
                        alpha *= (rawP * 2.2f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.FLICKER_HOOK -> {
                        val strobe = if (((clampedTime / 55L) % 2L) == 0L) 1f else 0.15f
                        alpha *= if (rawP > 0.85f) 1f else strobe
                        val s = 1f + (1f - ease) * 0.12f
                        sx *= s; sy *= s
                    }
                    InAnimationPreset.BOUNCE_IN -> {
                        val bounce = bounceOut(rawP)
                        ty -= (1f - bounce) * 0.45f
                        sx *= (0.8f + 0.2f * bounce)
                        sy *= (1.15f - 0.15f * bounce)
                        alpha *= (rawP * 3f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SWING_TOP -> {
                        rot += (1f - easeOutBack(rawP)) * -22f
                        ty -= (1f - ease) * 0.35f
                        alpha *= (rawP * 2f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SWING_BOTTOM -> {
                        rot += (1f - easeOutBack(rawP)) * 22f
                        ty += (1f - ease) * 0.35f
                        alpha *= (rawP * 2f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SHAKE_IN -> {
                        val decay = 1f - rawP
                        tx += sin(rawP * 34f) * 0.09f * decay
                        ty += cos(rawP * 27f) * 0.06f * decay
                        val s = 1f + decay * 0.22f
                        sx *= s; sy *= s
                    }
                    InAnimationPreset.ZOOM_IN -> {
                        val s = 0.35f + 0.65f * ease
                        sx *= s; sy *= s
                        alpha *= ease
                    }
                    InAnimationPreset.ZOOM_OUT -> {
                        val s = 1.65f - 0.65f * ease
                        sx *= s; sy *= s
                        alpha *= ease
                    }
                    InAnimationPreset.MINI_ZOOM -> {
                        val s = 0.85f + 0.15f * ease
                        sx *= s; sy *= s
                    }
                    InAnimationPreset.SLIDE_LEFT -> {
                        tx += (1f - ease) * 1.1f
                        alpha *= (rawP * 2.5f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SLIDE_RIGHT -> {
                        tx -= (1f - ease) * 1.1f
                        alpha *= (rawP * 2.5f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SLIDE_UP -> {
                        ty += (1f - ease) * 1.0f
                        alpha *= (rawP * 2.5f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SLIDE_DOWN -> {
                        ty -= (1f - ease) * 1.0f
                        alpha *= (rawP * 2.5f).coerceIn(0f, 1f)
                    }
                    InAnimationPreset.SPIN_IN -> {
                        rot -= (1f - ease) * 360f
                        val s = 0.3f + 0.7f * ease
                        sx *= s; sy *= s
                        alpha *= ease
                    }
                }
            }
        }

        // 2. COMBO ANIMATION (Continuous across whole clip/layer)
        if (settings.comboPreset != ComboAnimationPreset.NONE) {
            val spd = settings.comboSpeed.coerceIn(0.5f, 2.0f)
            val tSec = (clampedTime / 1000f) * spd
            val overallP = (clampedTime.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
            when (settings.comboPreset) {
                ComboAnimationPreset.NONE -> Unit
                ComboAnimationPreset.PENDULUM_1 -> {
                    rot += sin(tSec * 2.6f) * 7f
                    sx *= 1.10f; sy *= 1.10f
                }
                ComboAnimationPreset.PENDULUM_2 -> {
                    rot += sin(tSec * 4.4f) * 11f
                    tx += sin(tSec * 2.2f) * 0.04f
                    sx *= 1.15f; sy *= 1.15f
                }
                ComboAnimationPreset.BOUNCE_1 -> {
                    val b = abs(sin(tSec * 5.0f))
                    ty -= b * 0.10f
                    sx *= (1f + (1f - b) * 0.05f)
                    sy *= (1f + b * 0.06f)
                }
                ComboAnimationPreset.PULSE_BEAT -> {
                    val beatPhase = (tSec * 2.0f) % 1f
                    val spike = (1f - beatPhase).pow(3)
                    val s = 1f + spike * 0.18f
                    sx *= s; sy *= s
                }
                ComboAnimationPreset.WHIRL_FLOAT -> {
                    tx += sin(tSec * 1.9f) * 0.06f
                    ty += cos(tSec * 2.3f) * 0.05f
                    rot += sin(tSec * 1.6f) * 4.5f
                    sx *= 1.12f; sy *= 1.12f
                }
                ComboAnimationPreset.DISTORT_LEFT -> {
                    val whip = (1f - easeOutCubic((overallP * 3f).coerceIn(0f, 1f)))
                    tx += whip * 0.45f
                    rot -= whip * 14f + sin(tSec * 3f) * 3f
                    sx *= (1.08f + whip * 0.16f); sy *= 1.08f
                }
                ComboAnimationPreset.DISTORT_RIGHT -> {
                    val whip = (1f - easeOutCubic((overallP * 3f).coerceIn(0f, 1f)))
                    tx -= whip * 0.45f
                    rot += whip * 14f + sin(tSec * 3f) * 3f
                    sx *= (1.08f + whip * 0.16f); sy *= 1.08f
                }
                ComboAnimationPreset.SPIN_SLIP -> {
                    val midSpin = easeInOutCubic(((overallP - 0.15f) / 0.7f).coerceIn(0f, 1f))
                    rot += midSpin * 360f
                    val zoom = 1f + sin(overallP * PI).toFloat() * 0.25f
                    sx *= zoom; sy *= zoom
                }
                ComboAnimationPreset.FLICKER_PULSE -> {
                    val beat = (tSec * 3.0f) % 1f
                    val spike = (1f - beat).pow(2)
                    sx *= (1f + spike * 0.14f); sy *= (1f + spike * 0.14f)
                    if (beat < 0.14f) {
                        flash += 0.28f
                        alpha *= 0.85f
                    }
                }
                ComboAnimationPreset.ZOOM_1 -> {
                    val s = 1f + overallP * 0.24f
                    sx *= s; sy *= s
                }
                ComboAnimationPreset.ZOOM_2 -> {
                    val s = 1.24f - overallP * 0.24f
                    sx *= s; sy *= s
                }
                ComboAnimationPreset.SLIDE_WAVE -> {
                    tx += sin(tSec * 2.5f) * 0.10f
                    sx *= 1.12f; sy *= 1.12f
                }
                ComboAnimationPreset.WOBBLE -> {
                    rot += sin(tSec * 6.5f) * 4f
                    ty += cos(tSec * 5.2f) * 0.03f
                    sx *= 1.08f; sy *= 1.08f
                }
            }
        }

        // 3. OUT ANIMATION (Ending segment: totalDurationMs - outDurationMs .. totalDurationMs)
        if (settings.outPreset != OutAnimationPreset.NONE) {
            val outDur = settings.outDurationMs.coerceIn(150L, safeTotal)
            val remaining = safeTotal - clampedTime
            if (remaining <= outDur) {
                val rawP = (1f - (remaining.toFloat() / outDur.toFloat())).coerceIn(0f, 1f)
                val ease = easeInCubic(rawP)
                when (settings.outPreset) {
                    OutAnimationPreset.NONE -> Unit
                    OutAnimationPreset.FADE_OUT -> alpha *= (1f - ease)
                    OutAnimationPreset.SHRINK_DROP -> {
                        val s = (1f - ease * 0.85f).coerceAtLeast(0.05f)
                        sx *= s; sy *= s
                        ty += ease * 0.4f
                        alpha *= (1f - rawP * 0.9f)
                    }
                    OutAnimationPreset.BLUR_OUT -> {
                        blur += rawP * 16f
                        val s = 1f + ease * 0.2f
                        sx *= s; sy *= s
                        alpha *= (1f - ease * 0.85f)
                    }
                    OutAnimationPreset.FLASH_OUT -> {
                        flash += rawP * 0.85f
                        alpha *= (1f - ease)
                    }
                    OutAnimationPreset.SWING_OUT -> {
                        rot += ease * 24f
                        tx += ease * 0.8f
                        alpha *= (1f - ease)
                    }
                    OutAnimationPreset.ZOOM_OUT -> {
                        val s = (1f - ease * 0.78f).coerceAtLeast(0.05f)
                        sx *= s; sy *= s
                        alpha *= (1f - ease)
                    }
                    OutAnimationPreset.ZOOM_IN -> {
                        val s = 1f + ease * 0.95f
                        sx *= s; sy *= s
                        alpha *= (1f - ease)
                    }
                    OutAnimationPreset.SLIDE_LEFT -> {
                        tx -= ease * 1.15f
                        alpha *= (1f - ease * 0.6f)
                    }
                    OutAnimationPreset.SLIDE_RIGHT -> {
                        tx += ease * 1.15f
                        alpha *= (1f - ease * 0.6f)
                    }
                    OutAnimationPreset.SLIDE_UP -> {
                        ty -= ease * 1.15f
                        alpha *= (1f - ease * 0.6f)
                    }
                    OutAnimationPreset.SLIDE_DOWN -> {
                        ty += ease * 1.15f
                        alpha *= (1f - ease * 0.6f)
                    }
                    OutAnimationPreset.SPIN_OUT -> {
                        rot += ease * 360f
                        val s = (1f - ease * 0.7f).coerceAtLeast(0.05f)
                        sx *= s; sy *= s
                        alpha *= (1f - ease)
                    }
                }
            }
        }

        return MotionTransform(
            txNorm = tx,
            tyNorm = ty,
            scaleX = sx.coerceIn(0.05f, 4f),
            scaleY = sy.coerceIn(0.05f, 4f),
            rotationDeg = rot,
            alphaMult = alpha.coerceIn(0f, 1f),
            flashLift = flash.coerceIn(0f, 1f),
            blurSigma = blur.coerceIn(0f, 24f)
        )
    }

    fun evaluateTransitionOut(
        transition: TransitionSettings,
        clipDurationMs: Long,
        localTimeMs: Long
    ): MotionTransform = TransitionMotionEvaluator.evaluateMotion(
        transition = transition,
        clipDurationMs = clipDurationMs,
        localTimeMs = localTimeMs
    )

    fun evaluateVideoEffectMotion(
        effect: EffectSettings,
        localTimeMs: Long
    ): MotionTransform {
        if (effect.preset == VideoEffectPreset.NONE) return MotionTransform()
        if (localTimeMs < effect.startOffsetMs || localTimeMs > effect.startOffsetMs + effect.durationMs) {
            return MotionTransform()
        }
        val tSec = (localTimeMs - effect.startOffsetMs) / 1000f
        val durF = effect.durationMs.toFloat().coerceAtLeast(1f)
        val p = ((localTimeMs - effect.startOffsetMs) / durF).coerceIn(0f, 1f)
        val amt = effect.intensity.coerceIn(0.05f, 1f)

        return when (effect.preset) {
            VideoEffectPreset.SHAKE -> MotionTransform(
                txNorm = sin(tSec * 48f) * 0.045f * amt,
                tyNorm = sin(tSec * 37f) * 0.032f * amt
            )
            VideoEffectPreset.ZOOM -> {
                val z = 1f + sin(tSec * 3.14f) * 0.28f * amt
                MotionTransform(scaleX = z, scaleY = z)
            }
            VideoEffectPreset.VELOCITY_PULSE -> {
                val beat = (tSec * 2.2f) % 1f
                val spike = (1f - beat).pow(3)
                val z = 1f + spike * 0.24f * amt
                MotionTransform(
                    scaleX = z,
                    scaleY = z,
                    blurSigma = spike * 6f * amt
                )
            }
            VideoEffectPreset.PENDULUM_SWING -> MotionTransform(
                rotationDeg = sin(tSec * 2.8f) * 9f * amt,
                scaleX = 1f + 0.14f * amt,
                scaleY = 1f + 0.14f * amt
            )
            VideoEffectPreset.CAMERA_BOUNCE -> MotionTransform(
                tyNorm = -abs(sin(tSec * 5.2f)) * 0.08f * amt,
                scaleX = 1f + 0.1f * amt,
                scaleY = 1f + 0.1f * amt
            )
            VideoEffectPreset.ZOOM_BLUR -> {
                val z = 1f + sin(p * PI).toFloat() * 0.3f * amt
                MotionTransform(
                    scaleX = z,
                    scaleY = z,
                    blurSigma = 4f + sin(p * PI).toFloat() * 12f * amt
                )
            }
            VideoEffectPreset.HALO_BLUR -> MotionTransform(
                blurSigma = 5f + 10f * amt
            )
            VideoEffectPreset.BLUR -> MotionTransform(blurSigma = 3f + 12f * amt)
            VideoEffectPreset.GAUSSIAN_BLUR -> MotionTransform(blurSigma = 5f + 18f * amt)
            VideoEffectPreset.MOTION_BLUR -> MotionTransform(blurSigma = 3f + 9f * amt)
            VideoEffectPreset.FADE -> MotionTransform(
                alphaMult = (1f - (1f - p) * amt).coerceIn(0f, 1f)
            )
            VideoEffectPreset.FLASH -> MotionTransform(
                flashLift = abs(sin(tSec * PI * 4)).toFloat() * 0.55f * amt
            )
            VideoEffectPreset.STROBE_FLASH -> {
                val strobe = if (((localTimeMs / 70L) % 2L) == 0L) 0.55f * amt else 0f
                MotionTransform(flashLift = strobe)
            }
            else -> MotionTransform()
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * c
    }

    private fun easeInOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3) / 2f
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t.coerceIn(0f, 1f) - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    private fun bounceOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> {
                val x2 = x - 1.5f / d1
                n1 * x2 * x2 + 0.75f
            }
            x < 2.5f / d1 -> {
                val x2 = x - 2.25f / d1
                n1 * x2 * x2 + 0.9375f
            }
            else -> {
                val x2 = x - 2.625f / d1
                n1 * x2 * x2 + 0.984375f
            }
        }
    }
}
