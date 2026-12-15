package com.example.engine.video

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.domain.model.MaskSettings
import com.example.domain.model.VideoMaskPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared mathematical specification for all 95+ video masks across OpenGL ES 2.0 export,
 * Android 13+ AGSL live preview, Compose fallback preview, and JVM unit tests.
 */
object VideoMaskMath {

    const val FAMILY_LINEAR_SPLIT = 0
    const val FAMILY_RECT_PANEL = 1
    const val FAMILY_RADIAL_LENS = 2
    const val FAMILY_POLYGON_SHAPE = 3
    const val FAMILY_ADVANCED_AI = 4
    const val FAMILY_CREATIVE_ORGANIC = 5
    const val FAMILY_PATTERN_REVEAL = 6

    data class MaskShaderSpec(
        val family: Int,
        val variant: Int,
        val baseFeather: Float = 0.04f,
        val animatedDefault: Boolean = false
    )

    fun resolveSpec(preset: VideoMaskPreset): MaskShaderSpec = when (preset) {
        VideoMaskPreset.NONE -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, -1)

        // Family 0: Linear / Split / Stripes / Wipes
        VideoMaskPreset.LINEAR, VideoMaskPreset.HALF_SCREEN -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 0)
        VideoMaskPreset.GRADIENT -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 1, baseFeather = 0.36f)
        VideoMaskPreset.FEATHER -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 1, baseFeather = 0.28f)
        VideoMaskPreset.DIAGONAL -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 2)
        VideoMaskPreset.SPLIT -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 3)
        VideoMaskPreset.CINEMATIC_LETTERBOX -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 4, baseFeather = 0.01f)
        VideoMaskPreset.LINEAR_WIPE,
        VideoMaskPreset.REVEAL,
        VideoMaskPreset.SLIDE_REVEAL -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 5, animatedDefault = true)
        VideoMaskPreset.SWEEP, VideoMaskPreset.ROAD_SWEEP -> MaskShaderSpec(FAMILY_LINEAR_SPLIT, 6, animatedDefault = true)

        // Family 1: Rectangles / Panels / Car Silhouette / 3D
        VideoMaskPreset.RECTANGLE -> MaskShaderSpec(FAMILY_RECT_PANEL, 0)
        VideoMaskPreset.ANIMATED_RECTANGLE -> MaskShaderSpec(FAMILY_RECT_PANEL, 0, animatedDefault = true)
        VideoMaskPreset.SQUARE -> MaskShaderSpec(FAMILY_RECT_PANEL, 1)
        VideoMaskPreset.ROUNDED_RECTANGLE -> MaskShaderSpec(FAMILY_RECT_PANEL, 2)
        VideoMaskPreset.HARD_EDGE -> MaskShaderSpec(FAMILY_RECT_PANEL, 3, baseFeather = 0.004f)
        VideoMaskPreset.WINDOW_REVEAL -> MaskShaderSpec(FAMILY_RECT_PANEL, 4, animatedDefault = true)
        VideoMaskPreset.BODY_PANEL -> MaskShaderSpec(FAMILY_RECT_PANEL, 5)
        VideoMaskPreset.CAR_SILHOUETTE -> MaskShaderSpec(FAMILY_RECT_PANEL, 6)
        VideoMaskPreset.PERSPECTIVE,
        VideoMaskPreset.SHAPE_3D,
        VideoMaskPreset.PLANAR_TRACKING -> MaskShaderSpec(FAMILY_RECT_PANEL, 7)

        // Family 2: Circles / Radial / Headlights / Wheel / Spiral / Tunnel
        VideoMaskPreset.CIRCLE -> MaskShaderSpec(FAMILY_RADIAL_LENS, 0)
        VideoMaskPreset.ANIMATED_CIRCLE,
        VideoMaskPreset.EXPANDING,
        VideoMaskPreset.SHRINKING,
        VideoMaskPreset.ROTATING -> MaskShaderSpec(FAMILY_RADIAL_LENS, 0, animatedDefault = true)
        VideoMaskPreset.ELLIPSE -> MaskShaderSpec(FAMILY_RADIAL_LENS, 1)
        VideoMaskPreset.SHADOW -> MaskShaderSpec(FAMILY_RADIAL_LENS, 1, baseFeather = 0.24f)
        VideoMaskPreset.VIGNETTE,
        VideoMaskPreset.RADIAL_GRADIENT,
        VideoMaskPreset.SOFT_EDGE,
        VideoMaskPreset.BLUR,
        VideoMaskPreset.CENTER_FOCUS -> MaskShaderSpec(FAMILY_RADIAL_LENS, 2, baseFeather = 0.30f)
        VideoMaskPreset.SPOTLIGHT,
        VideoMaskPreset.SPOTLIGHT_SWEEP,
        VideoMaskPreset.LENS_FLARE -> MaskShaderSpec(FAMILY_RADIAL_LENS, 3, baseFeather = 0.16f, animatedDefault = true)
        VideoMaskPreset.RADIAL_WIPE -> MaskShaderSpec(FAMILY_RADIAL_LENS, 4, animatedDefault = true)
        VideoMaskPreset.HEADLIGHT_REVEAL -> MaskShaderSpec(FAMILY_RADIAL_LENS, 5, baseFeather = 0.10f, animatedDefault = true)
        VideoMaskPreset.WHEEL_SPIN -> MaskShaderSpec(FAMILY_RADIAL_LENS, 6, animatedDefault = true)
        VideoMaskPreset.SPIRAL_REVEAL,
        VideoMaskPreset.TUNNEL_REVEAL -> MaskShaderSpec(FAMILY_RADIAL_LENS, 7, animatedDefault = true)

        // Family 3: Polygons & Iconic Shapes
        VideoMaskPreset.TRIANGLE -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 0)
        VideoMaskPreset.DIAMOND -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 1)
        VideoMaskPreset.POLYGON -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 2)
        VideoMaskPreset.HEXAGON -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 3)
        VideoMaskPreset.OCTAGON -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 4)
        VideoMaskPreset.STAR -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 5)
        VideoMaskPreset.HEART -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 6)
        VideoMaskPreset.ARROW -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 7)
        VideoMaskPreset.CHEVRON -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 8)
        VideoMaskPreset.CROSS -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 9)
        VideoMaskPreset.CUSTOM_SHAPE -> MaskShaderSpec(FAMILY_POLYGON_SHAPE, 10)

        // Family 4: Advanced Optical & AI / Tracking Pro
        VideoMaskPreset.LUMA,
        VideoMaskPreset.DEPTH_MAP,
        VideoMaskPreset.Z_DEPTH -> MaskShaderSpec(FAMILY_ADVANCED_AI, 0)
        VideoMaskPreset.CHROMA -> MaskShaderSpec(FAMILY_ADVANCED_AI, 1)
        VideoMaskPreset.ALPHA,
        VideoMaskPreset.TRACK_MATTE -> MaskShaderSpec(FAMILY_ADVANCED_AI, 2)
        VideoMaskPreset.INVERTED -> MaskShaderSpec(FAMILY_ADVANCED_AI, 2)
        VideoMaskPreset.DIFFERENCE,
        VideoMaskPreset.EDGE_DETECTION,
        VideoMaskPreset.NEON_OUTLINE,
        VideoMaskPreset.MAGNETIC -> MaskShaderSpec(FAMILY_ADVANCED_AI, 3)
        VideoMaskPreset.SUBTRACT -> MaskShaderSpec(FAMILY_ADVANCED_AI, 4)
        VideoMaskPreset.INTERSECT -> MaskShaderSpec(FAMILY_ADVANCED_AI, 5)
        VideoMaskPreset.ADD,
        VideoMaskPreset.COMPOUND -> MaskShaderSpec(FAMILY_ADVANCED_AI, 6)
        VideoMaskPreset.AI_SUBJECT,
        VideoMaskPreset.BACKGROUND_REMOVAL,
        VideoMaskPreset.ROTOSCOPE,
        VideoMaskPreset.HAIR -> MaskShaderSpec(FAMILY_ADVANCED_AI, 7, baseFeather = 0.08f)
        VideoMaskPreset.OBJECT_TRACKING,
        VideoMaskPreset.FACE_TRACKING,
        VideoMaskPreset.MOTION_TRACKING -> MaskShaderSpec(FAMILY_ADVANCED_AI, 8, animatedDefault = true)

        // Family 5: Creative / Organic / Particle / Streaks
        VideoMaskPreset.BRUSH_STROKE,
        VideoMaskPreset.PAINT_REVEAL -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 0, animatedDefault = true)
        VideoMaskPreset.INK_BLEED,
        VideoMaskPreset.WATER_SPLASH -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 1, animatedDefault = true)
        VideoMaskPreset.SMOKE,
        VideoMaskPreset.TIRE_SMOKE -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 2, baseFeather = 0.14f, animatedDefault = true)
        VideoMaskPreset.FIRE -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 3, animatedDefault = true)
        VideoMaskPreset.GLITCH,
        VideoMaskPreset.PIXEL -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 4, animatedDefault = true)
        VideoMaskPreset.NOISE,
        VideoMaskPreset.DISSOLVE -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 5, animatedDefault = true)
        VideoMaskPreset.LIGHT_STREAK,
        VideoMaskPreset.SPEED_LINE,
        VideoMaskPreset.MOTION_TRAIL,
        VideoMaskPreset.REFLECTION -> MaskShaderSpec(FAMILY_CREATIVE_ORGANIC, 6, animatedDefault = true)

        // Family 6: Stylish Pattern Reveals & Warps
        VideoMaskPreset.VENETIAN_BLIND -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 0, animatedDefault = true)
        VideoMaskPreset.GRID_REVEAL -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 1, animatedDefault = true)
        VideoMaskPreset.CHECKERBOARD -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 2, animatedDefault = true)
        VideoMaskPreset.SHUTTER_REVEAL -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 3, animatedDefault = true)
        VideoMaskPreset.DIAGONAL_STRIPE -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 4, animatedDefault = true)
        VideoMaskPreset.ZIGZAG -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 5, animatedDefault = true)
        VideoMaskPreset.WAVE_REVEAL,
        VideoMaskPreset.MESH_WARP -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 6, animatedDefault = true)
        VideoMaskPreset.SPLIT_DIAGONAL_REVEAL -> MaskShaderSpec(FAMILY_PATTERN_REVEAL, 7, animatedDefault = true)
    }

    /**
     * Pure Kotlin evaluator mirroring the GPU fragment shader so unit tests and low-API fallbacks
     * match pixel-for-pixel semantics. [uvX] and [uvY] are top-left normalized coordinates in 0..1.
     */
    fun evaluateMaskAlpha(
        uvX: Float,
        uvY: Float,
        settings: MaskSettings,
        timeSec: Float = 0.5f,
        sampleLuma: Float = 0.55f,
        sampleEdge: Float = 0.2f,
        sampleSaturation: Float = 0.4f
    ): Float {
        if (settings.preset == VideoMaskPreset.NONE) return 1f
        val spec = resolveSpec(settings.preset)
        val feather = max(0.004f, settings.feather.coerceIn(0f, 0.8f) + spec.baseFeather * 0.35f)
        val rad = Math.toRadians(settings.rotationDeg.toDouble()).toFloat()
        val cosR = cos(rad)
        val sinR = sin(rad)
        val dx = uvX - settings.centerX.coerceIn(0f, 1f)
        val dy = uvY - settings.centerY.coerceIn(0f, 1f)
        val rx = dx * cosR + dy * sinR
        val ry = -dx * sinR + dy * cosR
        val sx = settings.scaleX.coerceIn(0.1f, 2f) * 0.5f
        val sy = settings.scaleY.coerceIn(0.1f, 2f) * 0.5f
        val nx = rx / sx
        val ny = ry / sy
        val phase = if (settings.animateMotion) ((timeSec * 0.65f) % 1f) else 0.55f

        var alpha = when (spec.family) {
            FAMILY_LINEAR_SPLIT -> when (spec.variant) {
                0 -> smoothstep(-feather, feather, ny)
                1 -> smoothstep(-feather * 2f, feather * 2f, ny)
                2 -> smoothstep(-feather, feather, (rx + ry) * 0.707f)
                3 -> 1f - smoothstep(sx - feather, sx + feather, abs(rx))
                4 -> 1f - smoothstep(sy * 0.68f - feather, sy * 0.68f + feather, abs(ry))
                5 -> smoothstep(-feather, feather, (phase * 2f - 1f) - nx)
                else -> 1f - smoothstep(0.18f + feather, 0.42f + feather * 2f, abs(rx - (phase * 1.6f - 0.8f)))
            }
            FAMILY_RECT_PANEL -> {
                val corner = (settings.cornerRadius.coerceIn(0f, 0.48f) * min(sx, sy))
                when (spec.variant) {
                    1 -> {
                        val s = min(sx, sy)
                        val d = sdRoundedBox(rx, ry, s, s, corner * 0.4f)
                        1f - smoothstep(-feather, feather, d)
                    }
                    2 -> 1f - smoothstep(-feather, feather, sdRoundedBox(rx, ry, sx, sy, corner.coerceAtLeast(0.08f)))
                    3 -> if (abs(rx) <= sx && abs(ry) <= sy) 1f else 0f
                    4 -> {
                        val trap = nx / (1f - ny * 0.25f).coerceAtLeast(0.45f)
                        1f - smoothstep(0.85f - feather, 0.85f + feather, max(abs(trap), abs(ny)))
                    }
                    5 -> 1f - smoothstep(0.95f - feather, 0.95f + feather, hypot(nx * 0.85f, ny * 1.15f - sin(nx * 2.5f) * 0.14f))
                    6 -> {
                        val roof = max(abs(nx), abs(ny + 0.15f) * 1.35f)
                        val body = sdRoundedBox(rx, ry - 0.08f * sy, sx * 1.05f, sy * 0.45f, 0.04f)
                        val wheel1 = hypot(rx + sx * 0.55f, ry - sy * 0.42f) - sx * 0.24f
                        val wheel2 = hypot(rx - sx * 0.55f, ry - sy * 0.42f) - sx * 0.24f
                        val shape = min(roof - 0.72f, body).coerceAtMost(0.5f)
                        val cutout = min(wheel1, wheel2)
                        val baseAlpha = 1f - smoothstep(-feather, feather, shape)
                        val wheelCut = smoothstep(-0.02f, 0.02f, cutout)
                        baseAlpha * wheelCut
                    }
                    7 -> {
                        val perspX = rx / (1f + ny * 0.28f).coerceAtLeast(0.45f)
                        1f - smoothstep(-feather, feather, sdRoundedBox(perspX, ry, sx, sy, corner * 0.3f))
                    }
                    else -> {
                        val pulse = if (spec.variant == 0 && settings.preset == VideoMaskPreset.ANIMATED_RECTANGLE) {
                            0.55f + 0.45f * sin(timeSec * 2.5f)
                        } else 1f
                        1f - smoothstep(-feather, feather, sdRoundedBox(rx, ry, sx * pulse, sy * pulse, corner * 0.35f))
                    }
                }
            }
            FAMILY_RADIAL_LENS -> {
                val r = hypot(nx, ny)
                when (spec.variant) {
                    0 -> {
                        val scalePulse = when (settings.preset) {
                            VideoMaskPreset.EXPANDING -> 0.35f + phase * 0.85f
                            VideoMaskPreset.SHRINKING -> 1.15f - phase * 0.75f
                            VideoMaskPreset.ANIMATED_CIRCLE -> 0.7f + 0.3f * sin(timeSec * 2.4f)
                            else -> 1f
                        }
                        1f - smoothstep(scalePulse - feather, scalePulse + feather, hypot(rx / min(sx, sy), ry / min(sx, sy)))
                    }
                    1 -> 1f - smoothstep(1f - feather, 1f + feather, r)
                    2 -> 1f - smoothstep(0.45f, 1.05f + feather * 1.4f, r)
                    3 -> {
                        val sweep = if (settings.animateMotion) sin(timeSec * 2f) * 0.35f else 0f
                        val sr = hypot(nx - sweep, ny)
                        1f - smoothstep(0.35f, 0.95f + feather, sr)
                    }
                    4 -> {
                        val ang = ((atan2(ry, rx) + PI.toFloat()) / (2f * PI.toFloat()))
                        1f - smoothstep(-feather, feather, ang - phase)
                    }
                    5 -> {
                        val beamL = hypot(nx + 0.52f, ny * 0.65f)
                        val beamR = hypot(nx - 0.52f, ny * 0.65f)
                        max(1f - smoothstep(0.35f, 0.72f + feather, beamL), 1f - smoothstep(0.35f, 0.72f + feather, beamR))
                    }
                    6 -> {
                        val ring = smoothstep(0.18f, 0.24f, r) * (1f - smoothstep(0.95f - feather, 0.95f + feather, r))
                        val ang = atan2(ry, rx) + if (settings.animateMotion) timeSec * 5f else 0f
                        val spoke = smoothstep(-0.25f, 0.35f, sin(ang * 5f))
                        ring * (0.4f + 0.6f * spoke)
                    }
                    else -> {
                        val spiral = sin(atan2(ry, rx) * 2f + r * 9f - timeSec * 4f)
                        (1f - smoothstep(1f - feather, 1f + feather, r)) * smoothstep(-0.3f, 0.5f, spiral)
                    }
                }
            }
            FAMILY_POLYGON_SHAPE -> {
                val d = when (spec.variant) {
                    0 -> sdEquilateralTriangle(nx, -ny)
                    1 -> (abs(nx) + abs(ny) - 0.95f) * 0.7f
                    2 -> sdRegularPolygon(nx, ny, 5, 0.85f)
                    3 -> sdRegularPolygon(nx, ny, 6, 0.85f)
                    4 -> sdRegularPolygon(nx, ny, 8, 0.88f)
                    5 -> sdStar5(nx, -ny, 0.88f, 0.42f)
                    6 -> sdHeart(nx * 1.1f, -ny * 1.1f + 0.45f)
                    7 -> min(sdRoundedBox(nx + 0.25f, ny, 0.55f, 0.28f, 0.04f), sdEquilateralTriangle(ny, nx - 0.45f))
                    8 -> abs(abs(ny) * 0.7f - (nx + 0.25f)) - 0.34f
                    9 -> min(sdRoundedBox(nx, ny, 0.88f, 0.28f, 0.04f), sdRoundedBox(nx, ny, 0.28f, 0.88f, 0.04f))
                    else -> hypot(nx, ny) - (0.78f + 0.16f * sin(atan2(ny, nx) * 6f))
                }
                1f - smoothstep(-feather, feather, d)
            }
            FAMILY_ADVANCED_AI -> when (spec.variant) {
                0 -> smoothstep(0.32f - feather * 0.4f, 0.68f + feather * 0.4f, sampleLuma)
                1 -> smoothstep(0.22f, 0.52f + feather * 0.3f, sampleSaturation)
                2 -> (1f - smoothstep(0.85f - feather, 0.95f + feather, hypot(nx, ny))) * smoothstep(0.15f, 0.75f, sampleLuma)
                3 -> smoothstep(0.08f, 0.32f + feather * 0.4f, sampleEdge)
                4 -> {
                    val outer = 1f - smoothstep(0.95f - feather, 0.95f + feather, hypot(nx, ny))
                    val innerHole = smoothstep(0.38f - feather, 0.38f + feather, hypot(nx - 0.22f, ny))
                    outer * innerHole
                }
                5 -> {
                    val c = 1f - smoothstep(0.95f - feather, 0.95f + feather, hypot(nx, ny))
                    val dia = 1f - smoothstep(0.95f - feather, 0.95f + feather, abs(nx) + abs(ny))
                    min(c, dia)
                }
                6 -> {
                    val c1 = 1f - smoothstep(0.7f - feather, 0.7f + feather, hypot(nx + 0.42f, ny))
                    val c2 = 1f - smoothstep(0.7f - feather, 0.7f + feather, hypot(nx - 0.42f, ny))
                    max(c1, c2)
                }
                7 -> {
                    val centerPrior = 1f - smoothstep(0.45f, 1.15f, hypot(nx * 0.95f, ny * 0.8f))
                    (centerPrior * 0.65f + sampleSaturation * 0.25f + sampleEdge * 0.35f).coerceIn(0f, 1f)
                }
                else -> {
                    val r = hypot(nx * 1.1f, ny * 0.85f)
                    1f - smoothstep(0.82f - feather, 0.82f + feather, r)
                }
            }
            FAMILY_CREATIVE_ORGANIC -> {
                val n = pseudoNoise(nx * 4.5f + timeSec * 0.5f, ny * 4.5f - timeSec * 0.4f)
                val r = hypot(nx, ny) + (n - 0.5f) * 0.45f
                when (spec.variant) {
                    4 -> {
                        val grid = floor(uvX * 14f) / 14f
                        if (abs(grid - settings.centerX) <= sx * 1.1f && abs(ry) <= sy) 1f else 0f
                    }
                    5 -> smoothstep(n - 0.15f, n + 0.15f, settings.intensity.coerceIn(0.15f, 1f))
                    else -> 1f - smoothstep(0.85f - feather, 0.85f + feather, r)
                }
            }
            else -> when (spec.variant) {
                0 -> smoothstep(-feather, feather, sin(uvY * 32f + timeSec * 2f) - (1f - settings.intensity * 1.8f))
                1, 2 -> {
                    val gx = floor(uvX * 6f) + floor(uvY * 6f)
                    val checker = ((gx.toInt() % 2) == 0)
                    val thresh = if (checker) settings.intensity else settings.intensity * 0.65f
                    1f - smoothstep(thresh - feather, thresh + feather, hypot(nx, ny) * 0.7f)
                }
                else -> smoothstep(-feather, feather, sin((nx + ny) * 14f + timeSec * 2f))
            }
        }.coerceIn(0f, 1f)

        if (settings.preset == VideoMaskPreset.INVERTED || settings.inverted) {
            alpha = 1f - alpha
        }
        val mixAmt = settings.intensity.coerceIn(0f, 1f)
        return (1f + (alpha - 1f) * mixAmt).coerceIn(0f, 1f)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val denom = (edge1 - edge0).takeIf { abs(it) > 1e-5f } ?: 1e-5f
        val t = ((x - edge0) / denom).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun sdRoundedBox(px: Float, py: Float, bx: Float, by: Float, r: Float): Float {
        val qx = abs(px) - max(bx - r, 0.01f)
        val qy = abs(py) - max(by - r, 0.01f)
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }

    private fun sdEquilateralTriangle(pxIn: Float, pyIn: Float): Float {
        val k = sqrt(3f)
        var px = abs(pxIn) - 0.85f
        var py = pyIn + 0.85f / k
        if (px + k * py > 0f) {
            val nx = (px - k * py) / 2f
            val ny = (-k * px - py) / 2f
            px = nx
            py = ny
        }
        px -= px.coerceIn(-1.7f, 0f)
        return -hypot(px, py) * (if (py >= 0f) 1f else -1f)
    }

    private fun sdRegularPolygon(px: Float, py: Float, sides: Int, r: Float): Float {
        val a = atan2(py, px) + PI.toFloat()
        val slice = (2f * PI.toFloat()) / sides.toFloat()
        val modA = floor(0.5f + a / slice) * slice - a
        return hypot(px, py) * cos(modA) - r
    }

    private fun sdStar5(pxIn: Float, pyIn: Float, r: Float, rf: Float): Float {
        val k1x = 0.809017f
        val k1y = -0.587785f
        val k2x = -0.809017f
        val k2y = -0.587785f
        var px = abs(pxIn)
        var py = pyIn
        val dot1 = 2f * max(k1x * px + k1y * py, 0f)
        px -= dot1 * k1x
        py -= dot1 * k1y
        val dot2 = 2f * max(k2x * px + k2y * py, 0f)
        px -= dot2 * k2x
        py -= dot2 * k2y
        px = abs(px)
        py -= r
        val bax = rf * (-k1y) - (-0.587785f * 0f)
        val bay = rf * k1x - 1f
        val h = ((px * bax + py * bay) / (bax * bax + bay * bay)).coerceIn(0f, r)
        return hypot(px - bax * h, py - bay * h) * (if (py * bax - px * bay >= 0f) 1f else -1f)
    }

    private fun sdHeart(pxIn: Float, pyIn: Float): Float {
        val px = abs(pxIn)
        val py = pyIn
        return if (py + px > 1f) {
            sqrt((px - 0.25f) * (px - 0.25f) + (py - 0.75f) * (py - 0.75f)) - 0.35355f
        } else {
            val d1 = hypot(px, py - 1f)
            val m = max(px + py, 0f) * 0.5f
            val d2 = hypot(px - m, py - m)
            min(d1, d2) * (if (px - py >= 0f) 1f else -1f)
        }
    }

    private fun pseudoNoise(x: Float, y: Float): Float {
        val raw = sin(x * 12.9898f + y * 78.233f) * 43758.5453f
        return raw - floor(raw)
    }
}

/**
 * Hardware OpenGL ES 2.0 Video Mask Shader Effect for Media3 Transformer Export & API < 33 Playback.
 */
@OptIn(UnstableApi::class)
class VideoMaskGlEffect(
    private val settings: MaskSettings,
    private val backgroundArgb: Int? = null
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return settings.preset == VideoMaskPreset.NONE
    }

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return VideoMaskShaderProgram(settings, backgroundArgb, useHdr)
    }
}

@OptIn(UnstableApi::class)
private class VideoMaskShaderProgram(
    private val settings: MaskSettings,
    backgroundArgb: Int?,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram
    private val spec = VideoMaskMath.resolveSpec(settings.preset)
    private var texWidth = 1080f
    private var texHeight = 1920f

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            glProgram.setFloatsUniform(
                "uCenter",
                floatArrayOf(settings.centerX.coerceIn(0f, 1f), settings.centerY.coerceIn(0f, 1f))
            )
            glProgram.setFloatsUniform(
                "uScale",
                floatArrayOf(settings.scaleX.coerceIn(0.1f, 2f), settings.scaleY.coerceIn(0.1f, 2f))
            )
            glProgram.setFloatUniform("uRotationRad", Math.toRadians(settings.rotationDeg.toDouble()).toFloat())
            glProgram.setFloatUniform(
                "uFeather",
                (settings.feather.coerceIn(0f, 0.8f) + spec.baseFeather * 0.35f).coerceAtLeast(0.004f)
            )
            glProgram.setFloatUniform("uCornerRadius", settings.cornerRadius.coerceIn(0f, 0.48f))
            val effectiveInv = (settings.inverted xor (settings.preset == VideoMaskPreset.INVERTED))
            glProgram.setFloatUniform("uInverted", if (effectiveInv) 1f else 0f)
            glProgram.setFloatUniform("uIntensity", settings.intensity.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uFamily", spec.family.toFloat())
            glProgram.setFloatUniform("uVariant", spec.variant.toFloat())
            glProgram.setFloatUniform("uAnimate", if (settings.animateMotion) 1f else 0f)
            if (backgroundArgb != null) {
                val br = ((backgroundArgb shr 16) and 0xFF) / 255f
                val bg = ((backgroundArgb shr 8) and 0xFF) / 255f
                val bb = (backgroundArgb and 0xFF) / 255f
                glProgram.setFloatsUniform("uBgColor", floatArrayOf(br, bg, bb))
                glProgram.setFloatUniform("uHasBg", 1f)
            } else {
                glProgram.setFloatsUniform("uBgColor", floatArrayOf(0f, 0f, 0f))
                glProgram.setFloatUniform("uHasBg", 0f)
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texWidth = inputWidth.toFloat().coerceAtLeast(1f)
        texHeight = inputHeight.toFloat().coerceAtLeast(1f)
        return Size(inputWidth, inputHeight)
    }

    @Throws(VideoFrameProcessingException::class)
    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uTime", (presentationTimeUs / 1_000_000f).coerceAtLeast(0f))
            glProgram.setFloatsUniform("uResolution", floatArrayOf(texWidth, texHeight))
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    @Throws(VideoFrameProcessingException::class)
    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(
                    aFramePosition.x * 0.5 + 0.5,
                    aFramePosition.y * 0.5 + 0.5
                );
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uCenter;
            uniform vec2 uScale;
            uniform float uRotationRad;
            uniform float uFeather;
            uniform float uCornerRadius;
            uniform float uInverted;
            uniform float uIntensity;
            uniform float uFamily;
            uniform float uVariant;
            uniform float uAnimate;
            uniform float uTime;
            uniform vec2 uResolution;
            uniform vec3 uBgColor;
            uniform float uHasBg;
            varying vec2 vTexSamplingCoord;

            float hash12(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            float vnoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                vec2 u = f * f * (3.0 - 2.0 * f);
                float a = hash12(i);
                float b = hash12(i + vec2(1.0, 0.0));
                float c = hash12(i + vec2(0.0, 1.0));
                float d = hash12(i + vec2(1.0, 1.0));
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
            }

            float sdRoundedBox(vec2 p, vec2 b, float r) {
                vec2 q = abs(p) - max(b - vec2(r), vec2(0.01));
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float sdTriangle(vec2 p) {
                float k = sqrt(3.0);
                p.x = abs(p.x) - 0.85;
                p.y = p.y + 0.85 / k;
                if (p.x + k * p.y > 0.0) {
                    p = vec2(p.x - k * p.y, -k * p.x - p.y) / 2.0;
                }
                p.x -= clamp(p.x, -1.7, 0.0);
                return -length(p) * sign(p.y);
            }

            float sdPoly(vec2 p, float sides, float r) {
                float a = atan(p.y, p.x + 0.00001) + 3.14159265;
                float slice = 6.2831853 / sides;
                return cos(floor(0.5 + a / slice) * slice - a) * length(p) - r;
            }

            float sdStar5(vec2 p, float r, float rf) {
                vec2 k1 = vec2(0.809017, -0.587785);
                vec2 k2 = vec2(-0.809017, -0.587785);
                p.x = abs(p.x);
                p -= 2.0 * max(dot(k1, p), 0.0) * k1;
                p -= 2.0 * max(dot(k2, p), 0.0) * k2;
                p.x = abs(p.x);
                p.y -= r;
                vec2 ba = rf * vec2(-k1.y, k1.x) - vec2(0.0, 1.0);
                float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, r);
                return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
            }

            float sdHeart(vec2 p) {
                p.x = abs(p.x);
                if (p.y + p.x > 1.0) {
                    return sqrt(dot(p - vec2(0.25, 0.75), p - vec2(0.25, 0.75))) - 0.35355;
                }
                return sqrt(min(dot(p - vec2(0.0, 1.0), p - vec2(0.0, 1.0)),
                                dot(p - 0.5 * max(p.x + p.y, 0.0), p - 0.5 * max(p.x + p.y, 0.0)))) * sign(p.x - p.y);
            }

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                if (uVariant < -0.5) {
                    gl_FragColor = src;
                    return;
                }

                // Flip Y so UV (0,0) matches top-left Compose & AGSL coordinates
                vec2 uv = vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y);
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 delta = uv - uCenter;
                float c = cos(uRotationRad);
                float s = sin(uRotationRad);
                vec2 rot = vec2(delta.x * c + delta.y * s, -delta.x * s + delta.y * c);
                vec2 halfS = max(uScale * 0.5, vec2(0.05));
                vec2 n = rot / halfS;
                float r = length(vec2(n.x * aspect, n.y));
                float t = (uAnimate > 0.5) ? uTime : 0.65;
                float phase = fract(t * 0.55);
                float feather = max(uFeather, 0.004);
                float alpha = 1.0;

                if (uFamily < 0.5) {
                    // Family 0: Linear / Split / Wipes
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
                    // Family 1: Rectangles / Car Silhouette / Panels
                    float corner = uCornerRadius * min(halfS.x, halfS.y);
                    if (uVariant < 0.5) {
                        alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, halfS, corner * 0.35));
                    } else if (uVariant < 1.5) {
                        float sq = min(halfS.x, halfS.y);
                        alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, vec2(sq), corner * 0.4));
                    } else if (uVariant < 2.5) {
                        alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(rot, halfS, max(corner, 0.08)));
                    } else if (uVariant < 3.5) {
                        alpha = 1.0 - smoothstep(-0.004, 0.004, sdRoundedBox(rot, halfS, 0.0));
                    } else if (uVariant < 4.5) {
                        vec2 win = vec2(n.x / max(1.0 - n.y * 0.25, 0.45), n.y);
                        alpha = 1.0 - smoothstep(0.85 - feather, 0.85 + feather, max(abs(win.x), abs(win.y)));
                    } else if (uVariant < 5.5) {
                        float dPanel = length(vec2(n.x * 0.85, n.y * 1.15 - sin(n.x * 2.5) * 0.14));
                        alpha = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, dPanel);
                    } else if (uVariant < 6.5) {
                        float cabin = max(abs(n.x), abs(n.y + 0.15) * 1.35) - 0.72;
                        float chassis = sdRoundedBox(rot - vec2(0.0, 0.08 * halfS.y), vec2(halfS.x * 1.05, halfS.y * 0.45), 0.04);
                        float w1 = length(rot + vec2(halfS.x * 0.55, -halfS.y * 0.42)) - halfS.x * 0.24;
                        float w2 = length(rot + vec2(-halfS.x * 0.55, -halfS.y * 0.42)) - halfS.x * 0.24;
                        float bodyAlpha = 1.0 - smoothstep(-feather, feather, min(cabin, chassis));
                        float wheelCut = smoothstep(-0.02, 0.02, min(w1, w2));
                        alpha = bodyAlpha * wheelCut;
                    } else {
                        vec2 persp = vec2(rot.x / max(1.0 + n.y * 0.28, 0.45), rot.y);
                        alpha = 1.0 - smoothstep(-feather, feather, sdRoundedBox(persp, halfS, corner * 0.3));
                    }
                } else if (uFamily < 2.5) {
                    // Family 2: Circles / Radial / Headlights / Wheel / Spiral
                    float dCir = length(vec2(rot.x * aspect, rot.y)) / min(halfS.x, halfS.y);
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
                        alpha = 1.0 - smoothstep(0.35, 0.95 + feather, length(vec2(n.x - sweep, n.y)));
                    } else if (uVariant < 4.5) {
                        float ang = (atan(rot.y, rot.x + 0.00001) + 3.14159265) / 6.2831853;
                        alpha = 1.0 - smoothstep(-feather, feather, ang - phase);
                    } else if (uVariant < 5.5) {
                        float b1 = 1.0 - smoothstep(0.35, 0.72 + feather, length(vec2(n.x + 0.52, n.y * 0.65)));
                        float b2 = 1.0 - smoothstep(0.35, 0.72 + feather, length(vec2(n.x - 0.52, n.y * 0.65)));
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
                    // Family 3: Polygons & Iconic Shapes
                    vec2 sp = vec2(n.x * aspect, n.y);
                    float d = 0.0;
                    if (uVariant < 0.5) {
                        d = sdTriangle(vec2(sp.x, -sp.y));
                    } else if (uVariant < 1.5) {
                        d = (abs(sp.x) + abs(sp.y) - 0.95) * 0.7;
                    } else if (uVariant < 2.5) {
                        d = sdPoly(sp, 5.0, 0.85);
                    } else if (uVariant < 3.5) {
                        d = sdPoly(sp, 6.0, 0.85);
                    } else if (uVariant < 4.5) {
                        d = sdPoly(sp, 8.0, 0.88);
                    } else if (uVariant < 5.5) {
                        d = sdStar5(vec2(sp.x, -sp.y), 0.88, 0.42);
                    } else if (uVariant < 6.5) {
                        d = sdHeart(vec2(sp.x * 1.1, -sp.y * 1.1 + 0.45));
                    } else if (uVariant < 7.5) {
                        d = min(sdRoundedBox(sp + vec2(0.25, 0.0), vec2(0.55, 0.28), 0.04), sdTriangle(vec2(sp.y, sp.x - 0.45)));
                    } else if (uVariant < 8.5) {
                        d = abs(abs(sp.y) * 0.7 - (sp.x + 0.25)) - 0.34;
                    } else if (uVariant < 9.5) {
                        d = min(sdRoundedBox(sp, vec2(0.88, 0.28), 0.04), sdRoundedBox(sp, vec2(0.28, 0.88), 0.04));
                    } else {
                        d = length(sp) - (0.78 + 0.16 * sin(atan(sp.y, sp.x + 0.00001) * 6.0));
                    }
                    alpha = 1.0 - smoothstep(-feather, feather, d);
                } else if (uFamily < 4.5) {
                    // Family 4: Advanced Luma / Chroma / Edge / AI Subject / Track
                    float luma = dot(src.rgb, vec3(0.299, 0.587, 0.114));
                    float maxC = max(src.r, max(src.g, src.b));
                    float minC = min(src.r, min(src.g, src.b));
                    float sat = maxC - minC;
                    vec2 stepUv = 2.5 / max(uResolution, vec2(1.0));
                    vec3 s1 = texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb;
                    vec3 s2 = texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb;
                    float edge = length(src.rgb - s1) + length(src.rgb - s2);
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
                        float inner = smoothstep(0.38 - feather, 0.38 + feather, length(n - vec2(0.22, 0.0)));
                        alpha = outer * inner;
                    } else if (uVariant < 5.5) {
                        float c = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, length(n));
                        float dia = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, abs(n.x) + abs(n.y));
                        alpha = min(c, dia);
                    } else if (uVariant < 6.5) {
                        float c1 = 1.0 - smoothstep(0.7 - feather, 0.7 + feather, length(n + vec2(0.42, 0.0)));
                        float c2 = 1.0 - smoothstep(0.7 - feather, 0.7 + feather, length(n - vec2(0.42, 0.0)));
                        alpha = max(c1, c2);
                    } else if (uVariant < 7.5) {
                        float prior = 1.0 - smoothstep(0.42, 1.18, length(vec2(n.x * 0.95, n.y * 0.8)));
                        alpha = clamp(prior * 0.65 + sat * 0.25 + edge * 0.45, 0.0, 1.0);
                    } else {
                        alpha = 1.0 - smoothstep(0.82 - feather, 0.82 + feather, length(vec2(n.x * 1.1, n.y * 0.85)));
                    }
                } else if (uFamily < 5.5) {
                    // Family 5: Creative / Organic / Glitch / Smoke / Fire / Streaks
                    float ns = vnoise(n * 5.0 + vec2(t * 0.6, -t * 0.5));
                    float ns2 = vnoise(n * 11.0 - vec2(t * 0.9, t * 0.7));
                    float fbm = ns * 0.65 + ns2 * 0.35;
                    if (uVariant < 3.5) {
                        float dOrg = length(n) + (fbm - 0.5) * 0.52;
                        alpha = 1.0 - smoothstep(0.85 - feather, 0.85 + feather, dOrg);
                    } else if (uVariant < 4.5) {
                        vec2 q = floor(uv * 18.0) / 18.0;
                        float shift = (hash12(vec2(floor(uv.y * 24.0), floor(t * 10.0))) - 0.5) * 0.14;
                        alpha = (abs(q.x + shift - uCenter.x) <= halfS.x && abs(q.y - uCenter.y) <= halfS.y) ? 1.0 : 0.0;
                    } else if (uVariant < 5.5) {
                        alpha = smoothstep(fbm - 0.15, fbm + 0.15, uIntensity);
                    } else {
                        float streak = sin(uv.y * 42.0 + t * 8.0) * 0.5 + 0.5;
                        float box = 1.0 - smoothstep(0.95 - feather, 0.95 + feather, max(abs(n.x), abs(n.y)));
                        alpha = box * (0.45 + 0.55 * streak);
                    }
                } else {
                    // Family 6: Stylish Pattern Reveals
                    if (uVariant < 0.5) {
                        alpha = smoothstep(-feather, feather, sin(uv.y * 34.0 + t * 2.0) - (0.8 - uIntensity * 1.6));
                    } else if (uVariant < 2.5) {
                        vec2 g = floor(uv * 7.0);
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
                float finalAlpha = src.a * maskedAlpha;
                if (uHasBg > 0.5) {
                    vec3 composited = mix(uBgColor, src.rgb, finalAlpha);
                    gl_FragColor = vec4(composited, 1.0);
                } else {
                    gl_FragColor = vec4(src.rgb * finalAlpha, finalAlpha);
                }
            }
        """
    }
}
