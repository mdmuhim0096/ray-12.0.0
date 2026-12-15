package com.example.engine.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Applies clip volume gain along with smooth fade-in and fade-out envelopes
 * to 16-bit PCM audio frames during Media3 Transformer export.
 */
@OptIn(UnstableApi::class)
class GainFadeAudioProcessor(
    private val volume: Float,
    private val clipDurationMs: Long,
    private val fadeInMs: Long,
    private val fadeOutMs: Long
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val out = replaceOutputBuffer(remaining)

        while (inputBuffer.remaining() >= 2) {
            val sampleIndex = processedFrames
            val currentMs = (sampleIndex * 1000L) / sampleRate
            val env = computeEnvelope(currentMs)
            val gain = (volume * env).coerceIn(0f, 1.8f)

            for (ch in 0 until channels) {
                if (inputBuffer.remaining() < 2) break
                val raw = inputBuffer.getShort().toInt()
                val scaled = (raw * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(scaled.toShort())
            }
            processedFrames++
        }
        // Copy any trailing byte if uneven
        while (inputBuffer.hasRemaining()) {
            out.put(inputBuffer.get())
        }
        out.flip()
    }

    private fun computeEnvelope(currentMs: Long): Float {
        var mult = 1f
        if (fadeInMs > 0L && currentMs < fadeInMs) {
            mult *= (currentMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L && clipDurationMs > 0L) {
            val remaining = (clipDurationMs - currentMs).coerceAtLeast(0L)
            if (remaining < fadeOutMs) {
                mult *= (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        return mult
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }
}
