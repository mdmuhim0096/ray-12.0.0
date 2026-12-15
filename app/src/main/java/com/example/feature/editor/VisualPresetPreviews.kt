package com.example.feature.editor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.FilterSettings
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.LayerAnimationSettings
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.engine.video.VideoEffectProcessor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@Composable
fun VisualEffectTile(
    preset: VideoEffectPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "fx_${preset.name}")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fx_phase"
    )

    VisualPresetCardFrame(
        label = preset.label,
        isViral = preset.isViral,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "effect_tile_${preset.name}",
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cardW = size.width
            val cardH = size.height
            if (cardW <= 2f || cardH <= 2f) return@Canvas
            // Base mini frame backdrop
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF1A2238), Color(0xFF28314E))
                )
            )

            fun drawSubjectFrame(
                tx: Float = 0f,
                ty: Float = 0f,
                sc: Float = 1f,
                rot: Float = 0f,
                alphaMult: Float = 1f
            ) {
                translate(tx, ty) {
                    rotate(rot, pivot = center) {
                        scale(sc, sc, pivot = center) {
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF38BDF8).copy(alpha = 0.85f * alphaMult),
                                        Color(0xFF818CF8).copy(alpha = 0.85f * alphaMult)
                                    )
                                ),
                                topLeft = Offset(cardW * 0.22f, cardH * 0.2f),
                                size = Size(cardW * 0.56f, cardH * 0.6f),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                            drawCircle(
                                color = Color(0xFFFDE047).copy(alpha = 0.9f * alphaMult),
                                radius = cardW * 0.09f,
                                center = Offset(cardW * 0.62f, cardH * 0.36f)
                            )
                        }
                    }
                }
            }

            when (preset) {
                VideoEffectPreset.NONE -> {
                    drawSubjectFrame()
                    drawLine(
                        color = Color(0xFF94A3B8),
                        start = Offset(cardW * 0.24f, cardH * 0.76f),
                        end = Offset(cardW * 0.76f, cardH * 0.24f),
                        strokeWidth = 3f
                    )
                }
                VideoEffectPreset.VELOCITY_PULSE -> {
                    val spike = (1f - ((phase * 2f) % 1f)).pow(3)
                    drawSubjectFrame(sc = 0.92f + spike * 0.28f)
                    drawRoundRect(
                        color = Color(0xFF22D3EE).copy(alpha = 0.35f * spike),
                        topLeft = Offset(4f, 4f),
                        size = Size((cardW - 8f).coerceAtLeast(1f), (cardH - 8f).coerceAtLeast(1f)),
                        style = Stroke(width = 3f)
                    )
                }
                VideoEffectPreset.PENDULUM_SWING -> {
                    val deg = sin(phase * 2f * PI).toFloat() * 14f
                    drawSubjectFrame(rot = deg, sc = 1.05f)
                }
                VideoEffectPreset.CAMERA_BOUNCE -> {
                    val yOff = -abs(sin(phase * 2f * PI)).toFloat() * cardH * 0.14f
                    drawSubjectFrame(ty = yOff)
                }
                VideoEffectPreset.HALO_BLUR -> {
                    drawSubjectFrame(sc = 0.94f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.7f)),
                            center = center,
                            radius = (cardW * 0.58f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.ZOOM_BLUR -> {
                    val s = 0.9f + sin(phase * PI).toFloat() * 0.3f
                    drawSubjectFrame(sc = s, alphaMult = 0.55f)
                    drawSubjectFrame(sc = s * 1.15f, alphaMult = 0.4f)
                }
                VideoEffectPreset.CHROMATIC -> {
                    drawSubjectFrame(tx = -4f, alphaMult = 0.55f)
                    drawRect(Color(0xFF00FFFF).copy(alpha = 0.25f), topLeft = Offset(-3f, 0f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.25f), topLeft = Offset(3f, 0f))
                    drawSubjectFrame(tx = 3f, alphaMult = 0.75f)
                }
                VideoEffectPreset.STROBE_FLASH -> {
                    drawSubjectFrame()
                    val on = ((phase * 6f).toInt() % 2) == 0
                    if (on) drawRect(Color.White.copy(alpha = 0.55f))
                }
                VideoEffectPreset.RETRO_DV -> {
                    drawSubjectFrame()
                    for (i in 0..5) {
                        val y = (i / 6f + phase * 0.2f) % 1f * cardH
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, y), Offset(cardW, y), 1.5f)
                    }
                    drawCircle(Color(0xFFFF4444), radius = 4f, center = Offset(cardW * 0.16f, cardH * 0.2f))
                }
                VideoEffectPreset.NEON_AURA -> {
                    drawSubjectFrame()
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF22D3EE), Color(0xFFEC4899))
                        ),
                        topLeft = Offset(3f, 3f),
                        size = Size((cardW - 6f).coerceAtLeast(1f), (cardH - 6f).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(width = 4.5f)
                    )
                }
                VideoEffectPreset.DREAMY -> {
                    drawSubjectFrame()
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFE0B2).copy(alpha = 0.65f), Color.Transparent),
                            center = center,
                            radius = (cardW * 0.62f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.SCAN_PULSE -> {
                    drawSubjectFrame()
                    val scanY = phase * cardH
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7))),
                        start = Offset(0f, scanY),
                        end = Offset(cardW, scanY),
                        strokeWidth = 5f
                    )
                }
                VideoEffectPreset.GLITCH -> {
                    drawSubjectFrame()
                    val bandY = ((sin(phase * 12f) * 0.5f + 0.5f) * cardH)
                    drawRect(Color(0xFF22D3EE).copy(alpha = 0.65f), Offset(0f, bandY), Size(cardW, 6f))
                    drawRect(Color(0xFFFF5A6E).copy(alpha = 0.55f), Offset(4f, (bandY + 11f) % cardH), Size(cardW, 5f))
                }
                VideoEffectPreset.VHS -> {
                    drawSubjectFrame()
                    for (i in 0..7) {
                        val y = (i / 8f + phase * 0.25f) % 1f * cardH
                        drawLine(Color.White.copy(alpha = 0.24f), Offset(0f, y), Offset(cardW, y), 1.5f)
                    }
                    drawRect(Color(0x33FF0055))
                }
                VideoEffectPreset.SHAKE -> {
                    val x = sin(phase * 24f) * 4.5f
                    val y = cos(phase * 19f) * 3.5f
                    drawSubjectFrame(tx = x, ty = y)
                }
                VideoEffectPreset.LIGHT_LEAK -> {
                    drawSubjectFrame()
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF6B35).copy(alpha = 0.78f), Color(0xFFFFBE0B).copy(alpha = 0.35f), Color.Transparent),
                            start = Offset.Zero,
                            end = Offset(cardW, cardH)
                        )
                    )
                }
                VideoEffectPreset.BLUR, VideoEffectPreset.GAUSSIAN_BLUR, VideoEffectPreset.MOTION_BLUR -> {
                    val shift = if (preset == VideoEffectPreset.MOTION_BLUR) 4f else 2f
                    drawSubjectFrame(tx = -shift, alphaMult = 0.45f)
                    drawSubjectFrame(tx = shift, alphaMult = 0.45f)
                    drawRect(Color.White.copy(alpha = 0.18f))
                }
                VideoEffectPreset.FILM_GRAIN -> {
                    drawSubjectFrame()
                    for (i in 0..18) {
                        val gx = ((i * 37 + (phase * 10).toInt() * 11) % 100) / 100f * cardW
                        val gy = ((i * 53 + (phase * 10).toInt() * 17) % 100) / 100f * cardH
                        drawCircle(Color.White.copy(alpha = 0.55f), 1.5f, Offset(gx, gy))
                    }
                }
                VideoEffectPreset.GLOW -> {
                    drawSubjectFrame()
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
                            center = center,
                            radius = (cardW * 0.6f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.FADE -> {
                    drawSubjectFrame(alphaMult = 1f - phase * 0.75f)
                }
                VideoEffectPreset.RGB_SPLIT -> {
                    drawRect(Color(0xFF00FFFF).copy(alpha = 0.3f), topLeft = Offset(-4f, 0f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.3f), topLeft = Offset(4f, 0f))
                    drawSubjectFrame(alphaMult = 0.8f)
                }
                VideoEffectPreset.PIXELATE -> {
                    val step = (cardW / 5f).coerceAtLeast(2f)
                    for (ix in 0..4) {
                        for (iy in 0..3) {
                            val shade = if ((ix + iy) % 2 == 0) Color(0xFF38BDF8) else Color(0xFF6366F1)
                            drawRect(shade.copy(alpha = 0.65f), Offset(ix * step, iy * step), Size((step - 1f).coerceAtLeast(1f), (step - 1f).coerceAtLeast(1f)))
                        }
                    }
                }
                VideoEffectPreset.ZOOM -> {
                    val z = 0.85f + sin(phase * PI).toFloat() * 0.35f
                    drawSubjectFrame(sc = z)
                }
                VideoEffectPreset.FLASH -> {
                    drawSubjectFrame()
                    val a = abs(sin(phase * 2f * PI)).toFloat() * 0.75f
                    drawRect(Color.White.copy(alpha = a))
                }
            }
        }
    }
}

@Composable
fun VisualTransitionTile(
    preset: TransitionPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "tr_${preset.name}")
    val p by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tr_phase"
    )
    val motion = remember(preset, p) {
        TransitionMotionEvaluator.evaluateMotionAtProgress(preset, p)
    }
    val overlay = remember(preset, p) {
        TransitionMotionEvaluator.resolveOverlayEffect(preset, p)
    }

    VisualPresetCardFrame(
        label = preset.label,
        isViral = preset.isViral,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "transition_tile_${preset.name}",
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas

            if (preset == TransitionPreset.NONE) {
                drawRect(Color(0xFF0EA5E9), size = Size(w * 0.5f, h))
                drawRect(Color(0xFFF43F5E), topLeft = Offset(w * 0.5f, 0f), size = Size(w * 0.5f, h))
                drawLine(Color.White, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), 2.5f)
                return@Canvas
            }

            // Incoming clip B (coral/amber)
            drawRect(
                brush = Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFF59E0B)))
            )

            // Outgoing clip A driven by real TransitionMotionEvaluator transform
            val scX = motion.scaleX.coerceIn(0.08f, 2.2f)
            val scY = motion.scaleY.coerceIn(0.08f, 2.2f)
            translate(motion.txNorm * w * 0.65f, motion.tyNorm * h * 0.65f) {
                rotate(motion.rotationDeg, pivot = center) {
                    scale(scX, scY, pivot = center) {
                        drawRect(
                            brush = Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF4F46E5))),
                            alpha = motion.alphaMult.coerceIn(0f, 1f)
                        )
                    }
                }
            }

            // Optical / Wipe Overlay Layer
            val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
            when (overlay.style) {
                TransitionOverlayStyle.BLACK_CURTAIN -> {
                    drawRect(Color.Black.copy(alpha = 0.9f * pulse))
                }
                TransitionOverlayStyle.WHITE_FLASH -> {
                    drawRect(Color.White.copy(alpha = 0.92f * pulse))
                }
                TransitionOverlayStyle.COLOR_WASH -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7))),
                        alpha = 0.78f * pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF8228).copy(alpha = pulse * 0.9f),
                                Color(0xFFFFD25A).copy(alpha = pulse * 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                }
                TransitionOverlayStyle.LENS_FLARE -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color(0xFFFDE047), Color.Transparent),
                            center = Offset(w * (0.25f + p * 0.5f), h * 0.4f),
                            radius = (w * 0.45f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.FILM_BURN -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFF6B35), Color(0xFFDC2626), Color.Transparent),
                            center = Offset(w * (1f - p * 0.5f), h * 0.45f),
                            radius = (w * 0.6f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_SWEEP -> {
                    val sx = -w * 0.3f + p * w * 1.6f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * pulse), Color.Transparent),
                            startX = sx - 14f,
                            endX = sx + 14f
                        )
                    )
                }
                TransitionOverlayStyle.GLITCH_RGB -> {
                    drawRect(Color(0xFF22D3EE).copy(alpha = 0.65f * pulse), Offset(0f, h * 0.22f), Size(w, 6f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.65f * pulse), Offset(0f, h * 0.64f), Size(w, 6f))
                }
                TransitionOverlayStyle.VHS_NOISE -> {
                    for (i in 0..4) {
                        val y = ((i / 5f + p * 0.5f) % 1f) * h
                        drawLine(Color.White.copy(alpha = 0.45f * pulse), Offset(0f, y), Offset(w, y), 1.5f)
                    }
                }
                TransitionOverlayStyle.PIXEL_SORT -> {
                    for (i in 0..4) {
                        val px = w * (i / 5f)
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.7f * pulse), Offset(px, 0f), Size(w * 0.14f, h * (0.3f + 0.5f * p)))
                    }
                }
                TransitionOverlayStyle.NEON_GLOW -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFEC4899))),
                        style = Stroke(width = 5f * pulse)
                    )
                }
                TransitionOverlayStyle.WIPE_HORIZONTAL -> {
                    drawRect(Color(0xFF06B6D4), Offset.Zero, Size(w * (1f - p), h))
                }
                TransitionOverlayStyle.WIPE_VERTICAL -> {
                    drawRect(Color(0xFF06B6D4), Offset.Zero, Size(w, h * (1f - p)))
                }
                TransitionOverlayStyle.WIPE_DIAGONAL -> {
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w * (1f - p * 0.9f), 0f)
                        lineTo(0f, h * (1f - p * 0.9f))
                        close()
                    }
                    drawPath(path, Color(0xFF06B6D4))
                }
                TransitionOverlayStyle.WIPE_CIRCULAR -> {
                    drawCircle(Color(0xFF06B6D4), radius = w * 0.65f * (1f - p))
                }
                TransitionOverlayStyle.WIPE_SPLIT_V -> {
                    val half = w * 0.5f * (1f - p)
                    drawRect(Color(0xFF06B6D4), Offset.Zero, Size(half, h))
                    drawRect(Color(0xFF4F46E5), Offset(w - half, 0f), Size(half, h))
                }
                TransitionOverlayStyle.WIPE_SPLIT_H -> {
                    val half = h * 0.5f * (1f - p)
                    drawRect(Color(0xFF06B6D4), Offset.Zero, Size(w, half))
                    drawRect(Color(0xFF4F46E5), Offset(0f, h - half), Size(w, half))
                }
                TransitionOverlayStyle.SHUTTER_BLADES -> {
                    val bh = h / 4f
                    for (i in 0..3) {
                        drawRect(Color.Black, Offset(0f, i * bh), Size(w, bh * p))
                    }
                }
                TransitionOverlayStyle.LIQUID_WAVE -> {
                    drawCircle(Color(0xFF22D3EE).copy(alpha = 0.55f * pulse), radius = w * 0.45f * p, style = Stroke(width = 3f))
                }
                TransitionOverlayStyle.FILM_REEL_STRIP -> {
                    drawRect(Color.Black, Offset.Zero, Size(5f, h))
                    drawRect(Color.Black, Offset(w - 5f, 0f), Size(5f, h))
                }
                TransitionOverlayStyle.RADIAL_TUNNEL -> {
                    for (i in 1..3) {
                        drawCircle(
                            Color(0xFF22D3EE).copy(alpha = 0.6f * pulse),
                            radius = w * 0.14f * i * (0.4f + p),
                            style = Stroke(width = 2f)
                        )
                    }
                }
                TransitionOverlayStyle.CUBE_FOLD -> {
                    drawRect(Color.Black.copy(alpha = 0.45f * pulse), Offset(w * (1f - p), 0f), Size(w * p, h))
                }
                TransitionOverlayStyle.NONE -> Unit
            }

            if (motion.flashLift > 0.02f) {
                drawRect(Color.White.copy(alpha = motion.flashLift.coerceIn(0f, 1f)))
            }
        }
    }
}

enum class AnimPreviewCategory { IN, OUT, COMBO }

@Composable
fun VisualAnimationTile(
    label: String,
    isViral: Boolean,
    isSelected: Boolean,
    settings: LayerAnimationSettings,
    category: AnimPreviewCategory,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "anim_$testTag")
    val p by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "anim_phase"
    )

    val evalDuration = 1200L
    val localMs = when (category) {
        AnimPreviewCategory.IN -> (p * settings.inDurationMs.coerceIn(300L, 1200L)).toLong()
        AnimPreviewCategory.OUT -> {
            val outD = settings.outDurationMs.coerceIn(300L, 1200L)
            (evalDuration - outD + (p * outD).toLong()).coerceIn(0L, evalDuration)
        }
        AnimPreviewCategory.COMBO -> (p * evalDuration).toLong()
    }
    val tr = MotionAnimationEvaluator.evaluateLayerAnimation(
        settings = settings,
        localTimeMs = localMs,
        totalDurationMs = evalDuration
    )

    VisualPresetCardFrame(
        label = label,
        isViral = isViral,
        isSelected = isSelected,
        onClick = onClick,
        testTag = testTag,
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            drawRect(Color(0xFF141A29))
            val isNone = settings.inPreset == InAnimationPreset.NONE &&
                settings.outPreset == OutAnimationPreset.NONE &&
                settings.comboPreset == ComboAnimationPreset.NONE

            translate(tr.txNorm * w * 0.35f, tr.tyNorm * h * 0.35f) {
                rotate(tr.rotationDeg, pivot = center) {
                    scale(tr.scaleX.coerceIn(0.2f, 1.8f), tr.scaleY.coerceIn(0.2f, 1.8f), pivot = center) {
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF22D3EE), Color(0xFF818CF8))
                            ),
                            topLeft = Offset(w * 0.25f, h * 0.25f),
                            size = Size(w * 0.5f, h * 0.5f),
                            cornerRadius = CornerRadius(6f, 6f),
                            alpha = tr.alphaMult.coerceIn(0.08f, 1f)
                        )
                    }
                }
            }
            if (isNone) {
                drawLine(
                    color = Color(0xFF94A3B8),
                    start = Offset(w * 0.28f, h * 0.72f),
                    end = Offset(w * 0.72f, h * 0.28f),
                    strokeWidth = 2.5f
                )
            }
            if (tr.flashLift > 0.02f) {
                drawRect(Color.White.copy(alpha = tr.flashLift))
            }
        }
    }
}

@Composable
fun VisualTextAnimationTile(
    preset: TextAnimationType,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "txt_anim_${preset.name}")
    val p by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "txt_phase"
    )

    VisualPresetCardFrame(
        label = preset.label,
        isViral = preset.isViral,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "text_anim_tile_${preset.name}",
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF141A29)),
            contentAlignment = Alignment.Center
        ) {
            val (tx, ty, sc, rot, alpha) = when (preset) {
                TextAnimationType.NONE -> listOf(0f, 0f, 1f, 0f, 1f)
                TextAnimationType.POP_UP -> {
                    val back = 1f + 2.7f * ((p - 1f).pow(3)) + 1.7f * ((p - 1f).pow(2))
                    listOf(0f, 0f, (0.35f + 0.65f * back), 0f, (p * 2f).coerceIn(0f, 1f))
                }
                TextAnimationType.FLICKER_HOOK -> {
                    val a = if (((p * 8).toInt() % 2) == 0 || p > 0.75f) 1f else 0.15f
                    listOf(0f, 0f, 1f, 0f, a)
                }
                TextAnimationType.KARAOKE_POP -> listOf(0f, 0f, 1f + sin(p * PI).toFloat() * 0.2f, 0f, 1f)
                TextAnimationType.OUTLINE_GLOW -> listOf(0f, 0f, 1f + sin(p * 2f * PI).toFloat() * 0.12f, 0f, 1f)
                TextAnimationType.PENDULUM -> listOf(0f, 0f, 1f, sin(p * 2f * PI).toFloat() * 14f, 1f)
                TextAnimationType.WAVE -> listOf(0f, sin(p * 2f * PI).toFloat() * 7f, 1f, 0f, 1f)
                TextAnimationType.SPRING_DROP -> listOf(0f, -(1f - p) * (1f - p) * 14f, 1f, 0f, (p * 2f).coerceIn(0f, 1f))
                TextAnimationType.FADE_IN -> listOf(0f, 0f, 1f, 0f, p)
                TextAnimationType.FADE_OUT -> listOf(0f, 0f, 1f, 0f, 1f - p)
                TextAnimationType.SLIDE_IN -> listOf(0f, (1f - p) * 12f, 1f, 0f, p)
                TextAnimationType.SLIDE_OUT -> listOf(0f, -p * 12f, 1f, 0f, 1f - p)
                TextAnimationType.ZOOM_IN -> listOf(0f, 0f, 0.4f + 0.6f * p, 0f, 1f)
                TextAnimationType.ZOOM_OUT -> listOf(0f, 0f, 1.3f - 0.6f * p, 0f, 1f - p * 0.5f)
                TextAnimationType.BOUNCE -> listOf(0f, -abs(sin(p * PI * 2)).toFloat() * 8f, 1f, 0f, 1f)
                TextAnimationType.TYPEWRITER -> listOf(0f, 0f, 1f, 0f, 1f)
            }
            val displayTxt = when (preset) {
                TextAnimationType.TYPEWRITER -> "Aa".take((1 + (p * 2).toInt()).coerceAtMost(2))
                TextAnimationType.KARAOKE_POP -> if (p < 0.5f) "Hi" else "Hi!"
                else -> "Aa"
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.minDimension <= 2f) return@Canvas
                if (preset == TextAnimationType.OUTLINE_GLOW) {
                    val glowR = (size.minDimension * 0.48f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF22D3EE).copy(alpha = 0.45f), Color.Transparent),
                            center = center,
                            radius = glowR
                        ),
                        radius = glowR,
                        center = center
                    )
                }
            }
            Text(
                text = displayTxt,
                color = if (preset == TextAnimationType.OUTLINE_GLOW) Color(0xFF22D3EE) else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .graphicsLayer {
                        translationX = tx
                        translationY = ty
                        scaleX = sc
                        scaleY = sc
                        rotationZ = rot
                        this.alpha = alpha
                    }
            )
        }
    }
}

@Composable
fun VisualFilterTile(
    preset: VideoFilterPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val matrix = remember(preset) {
        VideoEffectProcessor.buildComposeColorMatrix(
            filter = FilterSettings(preset = preset, intensity = 1f),
            adjustments = AdjustmentSettings(),
            chromaKey = com.example.domain.model.ChromaKeySettings(),
            includeChromaFallbackMatrix = false
        )
    }
    VisualPresetCardFrame(
        label = preset.label,
        isViral = false,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "filter_tile_${preset.name}",
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0EA5E9), Color(0xFFEC4899), Color(0xFFF59E0B))
                ),
                colorFilter = ColorFilter.colorMatrix(matrix)
            )
            drawCircle(
                color = Color(0xFFFDE047),
                radius = h * 0.22f,
                center = Offset(w * 0.68f, h * 0.34f),
                colorFilter = ColorFilter.colorMatrix(matrix)
            )
            drawPath(
                path = Path().apply {
                    moveTo(0f, h)
                    lineTo(w * 0.38f, h * 0.45f)
                    lineTo(w * 0.72f, h)
                    close()
                },
                color = Color(0xFF1E293B),
                colorFilter = ColorFilter.colorMatrix(matrix)
            )
            if (preset == VideoFilterPreset.NONE) {
                drawLine(Color.White, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.76f, h * 0.24f), 2.5f)
            }
        }
    }
}

@Composable
internal fun VisualPresetCardFrame(
    label: String,
    isViral: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    previewContent: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(70.dp))
            .clip(RoundedCornerShape(10.dp))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(testTag)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Surface(
            modifier = if (fillWidth) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.45f)
            } else {
                Modifier.size(width = 64.dp, height = 44.dp)
            },
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                previewContent()
                if (isViral) {
                    Text(
                        text = "HOT",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFE11D48))
                            .padding(horizontal = 3.dp, vertical = 0.5.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

enum class LayerAnimTab(val label: String) {
    IN("In"),
    OUT("Out"),
    COMBO("Combo"),
    TEXT_FX("Text FX")
}

@Composable
fun LayerAnimationControlsPanel(
    settings: LayerAnimationSettings,
    maxDurationMs: Long,
    onUpdate: (LayerAnimationSettings) -> Unit,
    onPreviewPhase: (String) -> Unit,
    wordFxContent: (@Composable () -> Unit)? = null,
    testTagPrefix: String = "layer_anim",
    useGrid: Boolean = true
) {
    val tabs = if (wordFxContent != null) {
        listOf(LayerAnimTab.IN, LayerAnimTab.OUT, LayerAnimTab.COMBO, LayerAnimTab.TEXT_FX)
    } else {
        listOf(LayerAnimTab.IN, LayerAnimTab.OUT, LayerAnimTab.COMBO)
    }
    var activeTab by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            when {
                settings.comboPreset != ComboAnimationPreset.NONE -> LayerAnimTab.COMBO
                settings.outPreset != OutAnimationPreset.NONE && settings.inPreset == InAnimationPreset.NONE -> LayerAnimTab.OUT
                else -> LayerAnimTab.IN
            }
        )
    }
    val safeMaxDur = maxDurationMs.coerceIn(300L, 2500L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(tabs.size) { i ->
                    val tab = tabs[i]
                    androidx.compose.material3.FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("${testTagPrefix}_tab_${tab.name}")
                    )
                }
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = {
                    val phase = when (activeTab) {
                        LayerAnimTab.OUT -> "OUT"
                        LayerAnimTab.COMBO -> "COMBO"
                        else -> "IN"
                    }
                    onPreviewPhase(phase)
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("${testTagPrefix}_preview_button")
            ) {
                Text("Preview", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
            }
        }

        when (activeTab) {
            LayerAnimTab.IN -> {
                if (useGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 280.dp)
                    ) {
                        items(InAnimationPreset.entries, key = { it.name }) { preset ->
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.inPreset == preset,
                                settings = LayerAnimationSettings(
                                    inPreset = preset,
                                    inDurationMs = settings.inDurationMs
                                ),
                                category = AnimPreviewCategory.IN,
                                testTag = "${testTagPrefix}_in_${preset.name}",
                                fillWidth = true,
                                onClick = {
                                    onUpdate(settings.copy(inPreset = preset))
                                    if (preset != InAnimationPreset.NONE) onPreviewPhase("IN")
                                }
                            )
                        }
                    }
                } else {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(InAnimationPreset.entries.size) { index ->
                            val preset = InAnimationPreset.entries[index]
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.inPreset == preset,
                                settings = LayerAnimationSettings(
                                    inPreset = preset,
                                    inDurationMs = settings.inDurationMs
                                ),
                                category = AnimPreviewCategory.IN,
                                testTag = "${testTagPrefix}_in_${preset.name}",
                                onClick = {
                                    onUpdate(settings.copy(inPreset = preset))
                                    if (preset != InAnimationPreset.NONE) onPreviewPhase("IN")
                                }
                            )
                        }
                    }
                }
                if (settings.inPreset != InAnimationPreset.NONE) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "In ${String.format(java.util.Locale.US, "%.1fs", settings.inDurationMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        androidx.compose.material3.Slider(
                            value = settings.inDurationMs.coerceIn(200L, safeMaxDur).toFloat(),
                            onValueChange = { d -> onUpdate(settings.copy(inDurationMs = d.toLong())) },
                            valueRange = 200f..safeMaxDur.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_in_duration_slider")
                        )
                    }
                }
            }

            LayerAnimTab.OUT -> {
                if (useGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 280.dp)
                    ) {
                        items(OutAnimationPreset.entries, key = { it.name }) { preset ->
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.outPreset == preset,
                                settings = LayerAnimationSettings(
                                    outPreset = preset,
                                    outDurationMs = settings.outDurationMs
                                ),
                                category = AnimPreviewCategory.OUT,
                                testTag = "${testTagPrefix}_out_${preset.name}",
                                fillWidth = true,
                                onClick = {
                                    onUpdate(settings.copy(outPreset = preset))
                                    if (preset != OutAnimationPreset.NONE) onPreviewPhase("OUT")
                                }
                            )
                        }
                    }
                } else {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(OutAnimationPreset.entries.size) { index ->
                            val preset = OutAnimationPreset.entries[index]
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.outPreset == preset,
                                settings = LayerAnimationSettings(
                                    outPreset = preset,
                                    outDurationMs = settings.outDurationMs
                                ),
                                category = AnimPreviewCategory.OUT,
                                testTag = "${testTagPrefix}_out_${preset.name}",
                                onClick = {
                                    onUpdate(settings.copy(outPreset = preset))
                                    if (preset != OutAnimationPreset.NONE) onPreviewPhase("OUT")
                                }
                            )
                        }
                    }
                }
                if (settings.outPreset != OutAnimationPreset.NONE) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Out ${String.format(java.util.Locale.US, "%.1fs", settings.outDurationMs / 1000f)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        androidx.compose.material3.Slider(
                            value = settings.outDurationMs.coerceIn(200L, safeMaxDur).toFloat(),
                            onValueChange = { d -> onUpdate(settings.copy(outDurationMs = d.toLong())) },
                            valueRange = 200f..safeMaxDur.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_out_duration_slider")
                        )
                    }
                }
            }

            LayerAnimTab.COMBO -> {
                if (useGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 280.dp)
                    ) {
                        items(ComboAnimationPreset.entries, key = { it.name }) { preset ->
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.comboPreset == preset,
                                settings = LayerAnimationSettings(
                                    comboPreset = preset,
                                    comboSpeed = settings.comboSpeed
                                ),
                                category = AnimPreviewCategory.COMBO,
                                testTag = "${testTagPrefix}_combo_${preset.name}",
                                fillWidth = true,
                                onClick = {
                                    onUpdate(settings.copy(comboPreset = preset))
                                    if (preset != ComboAnimationPreset.NONE) onPreviewPhase("COMBO")
                                }
                            )
                        }
                    }
                } else {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ComboAnimationPreset.entries.size) { index ->
                            val preset = ComboAnimationPreset.entries[index]
                            VisualAnimationTile(
                                label = preset.label,
                                isViral = preset.isViral,
                                isSelected = settings.comboPreset == preset,
                                settings = LayerAnimationSettings(
                                    comboPreset = preset,
                                    comboSpeed = settings.comboSpeed
                                ),
                                category = AnimPreviewCategory.COMBO,
                                testTag = "${testTagPrefix}_combo_${preset.name}",
                                onClick = {
                                    onUpdate(settings.copy(comboPreset = preset))
                                    if (preset != ComboAnimationPreset.NONE) onPreviewPhase("COMBO")
                                }
                            )
                        }
                    }
                }
                if (settings.comboPreset != ComboAnimationPreset.NONE) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Speed ${String.format(java.util.Locale.US, "%.1fx", settings.comboSpeed)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        androidx.compose.material3.Slider(
                            value = settings.comboSpeed.coerceIn(0.5f, 2.0f),
                            onValueChange = { sp -> onUpdate(settings.copy(comboSpeed = sp)) },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_combo_speed_slider")
                        )
                    }
                }
            }

            LayerAnimTab.TEXT_FX -> {
                wordFxContent?.invoke()
            }
        }
    }
}
