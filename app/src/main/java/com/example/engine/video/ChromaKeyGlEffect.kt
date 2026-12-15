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
import com.example.domain.model.ChromaKeySettings
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure math utilities shared by ChromaKey shaders (GLSL & AGSL) and unit tests.
 */
object ChromaKeyMath {

    data class KeyEvaluation(
        val alpha: Float,
        val r: Float,
        val g: Float,
        val b: Float
    )

    fun evaluatePixel(
        r: Float,
        g: Float,
        b: Float,
        keyColorArgb: Long,
        intensity: Float,
        shadow: Float
    ): KeyEvaluation {
        val safeIntensity = intensity.coerceIn(0f, 1f)
        if (safeIntensity <= 0.005f) {
            return KeyEvaluation(1f, r, g, b)
        }
        val safeShadow = shadow.coerceIn(0f, 1f)
        val argb = keyColorArgb.toInt()
        val kr = ((argb shr 16) and 0xFF) / 255f
        val kg = ((argb shr 8) and 0xFF) / 255f
        val kb = (argb and 0xFF) / 255f

        val pixY = 0.299f * r + 0.587f * g + 0.114f * b
        val pixCb = -0.168736f * r - 0.331264f * g + 0.5f * b
        val pixCr = 0.5f * r - 0.418688f * g - 0.081312f * b

        val keyY = 0.299f * kr + 0.587f * kg + 0.114f * kb
        val keyCb = -0.168736f * kr - 0.331264f * kg + 0.5f * kb
        val keyCr = 0.5f * kr - 0.418688f * kg - 0.081312f * kb

        val keyChroma = sqrt(keyCb * keyCb + keyCr * keyCr)
        val chromaStrength = (keyChroma / 0.12f).coerceIn(0f, 1f)

        // Blend raw chroma delta with brightness-normalized chroma delta as Shadow increases
        val rawCbDiff = pixCb - keyCb
        val rawCrDiff = pixCr - keyCr
        val rawChromaDist = sqrt(rawCbDiff * rawCbDiff + rawCrDiff * rawCrDiff)

        val pixNormDenom = (pixY + 0.14f).coerceAtLeast(0.14f)
        val keyNormDenom = (keyY + 0.14f).coerceAtLeast(0.14f)
        val normCbDiff = (pixCb / pixNormDenom) - (keyCb / keyNormDenom)
        val normCrDiff = (pixCr / pixNormDenom) - (keyCr / keyNormDenom)
        val normChromaDist = sqrt(normCbDiff * normCbDiff + normCrDiff * normCrDiff) * 0.55f

        val chromaDist = rawChromaDist + (normChromaDist - rawChromaDist) * (0.25f + 0.65f * safeShadow)

        val lumaDiff = abs(pixY - keyY)
        val lumaWeightChroma = 0.28f + (0.04f - 0.28f) * safeShadow
        val lumaWeight = 0.85f + (lumaWeightChroma - 0.85f) * chromaStrength

        val dist = sqrt(chromaDist * chromaDist + (lumaDiff * lumaWeight) * (lumaDiff * lumaWeight))

        val threshold = 0.015f + safeIntensity * 0.48f
        val feather = 0.03f + safeShadow * 0.22f
        val t = ((dist - threshold) / feather).coerceIn(0f, 1f)
        val alpha = t * t * (3f - 2f * t)

        // Edge & hue spill suppression
        val spillZone = ((dist - threshold) / (feather * 1.8f + 0.08f)).coerceIn(0f, 1f)
        val spillSmooth = spillZone * spillZone * (3f - 2f * spillZone)
        val spillFactor = (1f - spillSmooth) * (safeIntensity * 1.35f).coerceIn(0f, 1f) * chromaStrength * 0.72f
        val outR = r + (pixY - r) * spillFactor
        val outG = g + (pixY - g) * spillFactor
        val outB = b + (pixY - b) * spillFactor

        return KeyEvaluation(
            alpha = alpha,
            r = outR.coerceIn(0f, 1f),
            g = outG.coerceIn(0f, 1f),
            b = outB.coerceIn(0f, 1f)
        )
    }
}

/**
 * Real pixel-level YCbCr Chroma Key shader effect for Media3 playback (API < 33) and Transformer export.
 * When [backgroundArgb] is non-null (export), keyed background pixels composite cleanly onto [backgroundArgb].
 * When [backgroundArgb] is null (preview), keyed pixels output premultiplied transparent alpha.
 */
@OptIn(UnstableApi::class)
class ChromaKeyGlEffect(
    private val settings: ChromaKeySettings,
    private val backgroundArgb: Int? = null
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !settings.enabled || settings.tolerance <= 0.005f
    }

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ChromaKeyShaderProgram(settings, backgroundArgb, useHdr)
    }
}

@OptIn(UnstableApi::class)
private class ChromaKeyShaderProgram(
    settings: ChromaKeySettings,
    backgroundArgb: Int?,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            val argb = settings.keyColorArgb.toInt()
            val kr = ((argb shr 16) and 0xFF) / 255f
            val kg = ((argb shr 8) and 0xFF) / 255f
            val kb = (argb and 0xFF) / 255f

            glProgram.setFloatsUniform("uKeyColor", floatArrayOf(kr, kg, kb))
            glProgram.setFloatUniform("uIntensity", settings.tolerance.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uShadow", settings.softness.coerceIn(0f, 1f))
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
        return Size(inputWidth, inputHeight)
    }

    @Throws(VideoFrameProcessingException::class)
    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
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
            uniform vec3 uKeyColor;
            uniform float uIntensity;
            uniform float uShadow;
            uniform vec3 uBgColor;
            uniform float uHasBg;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                if (uIntensity <= 0.005) {
                    gl_FragColor = src;
                    return;
                }

                float pixY = 0.299 * src.r + 0.587 * src.g + 0.114 * src.b;
                vec2 pixCbCr = vec2(
                    -0.168736 * src.r - 0.331264 * src.g + 0.500000 * src.b,
                     0.500000 * src.r - 0.418688 * src.g - 0.081312 * src.b
                );

                float keyY = 0.299 * uKeyColor.r + 0.587 * uKeyColor.g + 0.114 * uKeyColor.b;
                vec2 keyCbCr = vec2(
                    -0.168736 * uKeyColor.r - 0.331264 * uKeyColor.g + 0.500000 * uKeyColor.b,
                     0.500000 * uKeyColor.r - 0.418688 * uKeyColor.g - 0.081312 * uKeyColor.b
                );

                float keyChroma = length(keyCbCr);
                float chromaStrength = clamp(keyChroma / 0.12, 0.0, 1.0);

                float rawChromaDist = length(pixCbCr - keyCbCr);
                vec2 pixNormCbCr = pixCbCr / max(pixY + 0.14, 0.14);
                vec2 keyNormCbCr = keyCbCr / max(keyY + 0.14, 0.14);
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
                vec3 despilled = mix(src.rgb, vec3(pixY), spillFactor);

                float finalAlpha = src.a * alpha;
                if (uHasBg > 0.5) {
                    vec3 composited = mix(uBgColor, despilled, finalAlpha);
                    gl_FragColor = vec4(composited, 1.0);
                } else {
                    gl_FragColor = vec4(despilled * finalAlpha, finalAlpha);
                }
            }
        """
    }
}
