package com.example.feature.mask

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.domain.model.VideoMaskPreset
import com.example.engine.video.VideoMaskMath
import com.example.feature.editor.VisualPresetCardFrame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VisualMaskTile(
    preset: VideoMaskPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "mask_${preset.name}")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mask_phase"
    )
    val spec = VideoMaskMath.resolveSpec(preset)

    VisualPresetCardFrame(
        label = preset.label,
        isViral = preset.isPro,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "mask_tile_${preset.name}",
        fillWidth = fillWidth,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas
            val cx = w * 0.5f
            val cy = h * 0.5f
            val maskGrad = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFF6366F1)))
            val strokeDashed = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3f)))

            // Checker backdrop representing masked-out transparency
            drawRect(Color(0xFF0F172A))

            if (preset == VideoMaskPreset.NONE) {
                drawRect(maskGrad, alpha = 0.7f)
                drawLine(Color.White, Offset(w * 0.25f, h * 0.75f), Offset(w * 0.75f, h * 0.25f), 2.5f)
                return@Canvas
            }

            when (spec.family) {
                VideoMaskMath.FAMILY_LINEAR_SPLIT -> when (spec.variant) {
                    0 -> drawRect(maskGrad, Offset(0f, cy), Size(w, cy))
                    1 -> drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF22D3EE))))
                    2 -> {
                        val path = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(0f, h); close() }
                        drawPath(path, maskGrad)
                    }
                    3 -> drawRect(maskGrad, Offset(w * 0.28f, 0f), Size(w * 0.44f, h))
                    4 -> drawRect(maskGrad, Offset(0f, h * 0.22f), Size(w, h * 0.56f))
                    5 -> drawRect(maskGrad, Offset.Zero, Size(w * (0.2f + phase * 0.75f), h))
                    else -> {
                        val sx = w * phase
                        drawRect(maskGrad, Offset((sx - 10f).coerceAtLeast(0f), 0f), Size(20f, h))
                    }
                }
                VideoMaskMath.FAMILY_RECT_PANEL -> when (spec.variant) {
                    1 -> drawRoundRect(maskGrad, Offset(cx - h * 0.34f, cy - h * 0.34f), Size(h * 0.68f, h * 0.68f), CornerRadius(4f, 4f))
                    2 -> drawRoundRect(maskGrad, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), CornerRadius(14f, 14f))
                    4, 7 -> {
                        val p = Path().apply {
                            moveTo(w * 0.22f, h * 0.2f); lineTo(w * 0.78f, h * 0.2f)
                            lineTo(w * 0.88f, h * 0.82f); lineTo(w * 0.12f, h * 0.82f); close()
                        }
                        drawPath(p, maskGrad)
                    }
                    6 -> {
                        val car = Path().apply {
                            moveTo(w * 0.14f, h * 0.7f); lineTo(w * 0.22f, h * 0.44f)
                            lineTo(w * 0.4f, h * 0.28f); lineTo(w * 0.68f, h * 0.28f)
                            lineTo(w * 0.84f, h * 0.48f); lineTo(w * 0.88f, h * 0.7f); close()
                        }
                        drawPath(car, maskGrad)
                        drawCircle(Color(0xFF0F172A), radius = h * 0.13f, center = Offset(w * 0.3f, h * 0.72f))
                        drawCircle(Color(0xFF0F172A), radius = h * 0.13f, center = Offset(w * 0.72f, h * 0.72f))
                    }
                    else -> drawRect(maskGrad, Offset(w * 0.18f, h * 0.2f), Size(w * 0.64f, h * 0.6f))
                }
                VideoMaskMath.FAMILY_RADIAL_LENS -> when (spec.variant) {
                    2 -> drawRect(
                        Brush.radialGradient(
                            listOf(Color(0xFF22D3EE), Color.Transparent),
                            center = center,
                            radius = (w * 0.55f).coerceAtLeast(1f)
                        )
                    )
                    3 -> {
                        val sx = w * (0.3f + sin(phase * 2f * PI).toFloat() * 0.22f)
                        drawCircle(
                            Brush.radialGradient(
                                listOf(Color.White, Color(0xFF22D3EE), Color.Transparent),
                                center = Offset(sx, cy),
                                radius = (w * 0.36f).coerceAtLeast(1f)
                            )
                        )
                    }
                    4 -> drawArc(maskGrad, startAngle = -90f, sweepAngle = 360f * phase, useCenter = true, topLeft = Offset(cx - h * 0.36f, cy - h * 0.36f), size = Size(h * 0.72f, h * 0.72f))
                    5 -> {
                        val spotRadius = (w * 0.25f).coerceAtLeast(1f)
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE047), Color.Transparent), Offset(w * 0.32f, cy), spotRadius))
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE047), Color.Transparent), Offset(w * 0.68f, cy), spotRadius))
                    }
                    6 -> {
                        rotate(phase * 360f, pivot = center) {
                            drawCircle(maskGrad, radius = h * 0.36f, style = Stroke(width = 4f))
                            for (i in 0..4) {
                                val a = (i * 72f) * (PI / 180f).toFloat()
                                drawLine(Color(0xFF22D3EE), center, Offset(cx + cos(a) * h * 0.36f, cy + sin(a) * h * 0.36f), 2.5f)
                            }
                        }
                    }
                    7 -> {
                        for (i in 1..3) {
                            drawCircle(Color(0xFF22D3EE), radius = h * 0.12f * i * (0.7f + 0.3f * phase), style = Stroke(width = 2f))
                        }
                    }
                    else -> {
                        val rScale = if (preset == VideoMaskPreset.EXPANDING || preset == VideoMaskPreset.ANIMATED_CIRCLE) {
                            0.2f + phase * 0.22f
                        } else 0.36f
                        drawCircle(maskGrad, radius = h * rScale)
                    }
                }
                VideoMaskMath.FAMILY_POLYGON_SHAPE -> when (spec.variant) {
                    0 -> {
                        val p = Path().apply { moveTo(cx, h * 0.16f); lineTo(w * 0.8f, h * 0.82f); lineTo(w * 0.2f, h * 0.82f); close() }
                        drawPath(p, maskGrad)
                    }
                    1 -> {
                        val p = Path().apply { moveTo(cx, h * 0.14f); lineTo(w * 0.78f, cy); lineTo(cx, h * 0.86f); lineTo(w * 0.22f, cy); close() }
                        drawPath(p, maskGrad)
                    }
                    5 -> {
                        val p = Path()
                        for (i in 0 until 10) {
                            val r = if (i % 2 == 0) h * 0.4f else h * 0.18f
                            val a = -PI / 2.0 + i * PI / 5.0
                            val px = cx + cos(a).toFloat() * r
                            val py = cy + sin(a).toFloat() * r
                            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                        }
                        p.close()
                        drawPath(p, maskGrad)
                    }
                    6 -> {
                        val p = Path().apply {
                            moveTo(cx, h * 0.8f)
                            cubicTo(w * 0.1f, h * 0.55f, w * 0.18f, h * 0.16f, cx, h * 0.36f)
                            cubicTo(w * 0.82f, h * 0.16f, w * 0.9f, h * 0.55f, cx, h * 0.8f)
                        }
                        drawPath(p, Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFEC4899))))
                    }
                    9 -> {
                        drawRect(maskGrad, Offset(cx - 5f, h * 0.18f), Size(10f, h * 0.64f))
                        drawRect(maskGrad, Offset(w * 0.28f, cy - 5f), Size(w * 0.44f, 10f))
                    }
                    else -> {
                        val sides = when (spec.variant) {
                            2 -> 5
                            3 -> 6
                            else -> 8
                        }
                        val p = Path()
                        for (i in 0 until sides) {
                            val a = -PI / 2.0 + i * 2.0 * PI / sides
                            val px = cx + cos(a).toFloat() * h * 0.36f
                            val py = cy + sin(a).toFloat() * h * 0.36f
                            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                        }
                        p.close()
                        drawPath(p, maskGrad)
                    }
                }
                VideoMaskMath.FAMILY_ADVANCED_AI -> when (spec.variant) {
                    3 -> drawCircle(Color(0xFF22D3EE), radius = h * 0.34f, style = Stroke(width = 3f))
                    4 -> {
                        drawCircle(maskGrad, radius = h * 0.36f)
                        drawCircle(Color(0xFF0F172A), radius = h * 0.18f, center = Offset(cx + 6f, cy))
                    }
                    6 -> {
                        drawCircle(maskGrad, radius = h * 0.28f, center = Offset(cx - 7f, cy))
                        drawCircle(maskGrad, radius = h * 0.28f, center = Offset(cx + 7f, cy))
                    }
                    7 -> {
                        // Subject silhouette + AI lock outline
                        drawCircle(maskGrad, radius = h * 0.16f, center = Offset(cx, h * 0.34f))
                        drawRoundRect(maskGrad, Offset(cx - w * 0.18f, h * 0.5f), Size(w * 0.36f, h * 0.38f), CornerRadius(10f, 10f))
                        drawRoundRect(Color(0xFF22D3EE), Offset(w * 0.18f, h * 0.14f), Size(w * 0.64f, h * 0.74f), style = strokeDashed)
                    }
                    8 -> {
                        drawCircle(Color(0xFF22D3EE), radius = h * 0.3f, style = strokeDashed)
                        drawLine(Color.White, Offset(cx - 6f, cy), Offset(cx + 6f, cy), 2f)
                        drawLine(Color.White, Offset(cx, cy - 6f), Offset(cx, cy + 6f), 2f)
                    }
                    else -> drawRect(Brush.horizontalGradient(listOf(Color.Black, Color(0xFF22D3EE), Color.White)))
                }
                VideoMaskMath.FAMILY_CREATIVE_ORGANIC -> {
                    val col = if (spec.variant == 3) Color(0xFFFF6B35) else Color(0xFF22D3EE)
                    drawCircle(col.copy(alpha = 0.85f), radius = h * 0.34f)
                    drawCircle(col.copy(alpha = 0.55f), radius = h * 0.22f, center = Offset(cx + sin(phase * 6f) * 6f, cy - 5f))
                }
                else -> {
                    for (i in 0..3) {
                        val y = h * (i / 4f + 0.05f)
                        drawRect(maskGrad, Offset(0f, y), Size(w, h * 0.13f * (0.4f + 0.6f * phase)))
                    }
                }
            }
        }
    }
}
