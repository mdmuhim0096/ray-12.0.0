package com.example.engine.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.TimelineProjectData
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Decodes, resamples, time-stretches, applies volume/fades, and mixes all audible
 * primary video tracks and secondary music/SFX/voiceover tracks into a single uniform
 * 44,100 Hz 16-bit Stereo WAV file. Feeding one uniform audio track to Media3 Transformer
 * eliminates AudioGraph/AudioMixer sample-rate and channel-count mismatch errors across
 * heterogeneous MP3/AAC/WAV/image-slideshow timelines.
 */
object TimelineAudioMixRenderer {

    private const val TARGET_SAMPLE_RATE = 44_100
    private const val TARGET_CHANNELS = 2
    private const val CHUNK_FRAMES = 44_100 * 4 // 4 seconds (~1.4 MB per mix chunk)

    private data class MixTrackSegment(
        val pcmFile: File,
        val pcmFrameCount: Long,
        val timelineStartMs: Long,
        val durationMs: Long,
        val volume: Float,
        val fadeInMs: Long,
        val fadeOutMs: Long,
        val loopSource: Boolean
    )

    fun renderMixedAudioWav(
        context: Context,
        timeline: TimelineProjectData,
        outputDurationMs: Long
    ): File? {
        if (outputDurationMs <= 0L) return null

        val tempDir = File(context.cacheDir, "audio_mix_${System.currentTimeMillis()}").apply { mkdirs() }
        val segments = mutableListOf<MixTrackSegment>()

        try {
            // 1. Primary video clip audio tracks
            timeline.clipStartOffsets().forEachIndexed { idx, (clip, startMs) ->
                if (!clip.isMuted &&
                    clip.volume > 0.01f &&
                    clip.mediaType == MediaType.VIDEO &&
                    !clip.isFrozen
                ) {
                    val pcmFile = File(tempDir, "vid_$idx.pcm")
                    val playbackRate = (clip.speed.coerceIn(0.25f, 4f) * clip.voiceEffect.pitch)
                        .coerceIn(0.25f, 4f)
                    val reversedFile = clip.reversedFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 512L }
                    val effectiveUri = if (clip.isReversed && reversedFile != null) {
                        Uri.fromFile(reversedFile).toString()
                    } else clip.sourceUri
                    val segTrimStart = if (clip.isReversed && reversedFile != null) 0L else clip.trimStartMs.coerceAtLeast(0L)
                    val segTrimEnd = if (clip.isReversed && reversedFile != null) {
                        (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(200L)
                    } else clip.trimEndMs.coerceAtLeast(segTrimStart + 200L)

                    val frames = decodeToUniformStereoPcm(
                        context = context,
                        uriString = effectiveUri,
                        trimStartMs = segTrimStart,
                        trimEndMs = segTrimEnd,
                        rateMultiplier = playbackRate,
                        outPcmFile = pcmFile
                    )
                    if (frames > 0L) {
                        segments.add(
                            MixTrackSegment(
                                pcmFile = pcmFile,
                                pcmFrameCount = frames,
                                timelineStartMs = startMs,
                                durationMs = clip.effectiveDurationMs,
                                volume = clip.volume,
                                fadeInMs = 0L,
                                fadeOutMs = 0L,
                                loopSource = false
                            )
                        )
                    }
                }
            }

            // 2. Secondary audio clips (Music, Extracted Audio, SFX, Voiceover)
            timeline.audioClips.forEachIndexed { idx, audio ->
                if (!audio.isMuted && audio.volume > 0.01f) {
                    val pcmFile = File(tempDir, "aud_$idx.pcm")
                    val rate = (audio.voiceEffect.speedMultiplier * audio.voiceEffect.pitch)
                        .coerceIn(0.25f, 4f)
                    val frames = decodeToUniformStereoPcm(
                        context = context,
                        uriString = audio.sourceUri,
                        trimStartMs = audio.trimStartMs.coerceAtLeast(0L),
                        trimEndMs = audio.trimEndMs.coerceAtLeast(audio.trimStartMs + 200L),
                        rateMultiplier = rate,
                        outPcmFile = pcmFile
                    )
                    if (frames > 0L) {
                        segments.add(
                            MixTrackSegment(
                                pcmFile = pcmFile,
                                pcmFrameCount = frames,
                                timelineStartMs = audio.startTimeMs,
                                durationMs = audio.effectiveDurationMs,
                                volume = audio.volume,
                                fadeInMs = audio.fadeInMs,
                                fadeOutMs = audio.fadeOutMs,
                                loopSource = audio.effectiveDurationMs > audio.sourceTrimDurationMs
                            )
                        )
                    }
                }
            }

            if (segments.isEmpty()) {
                return null
            }

            val totalFrames = ((outputDurationMs * TARGET_SAMPLE_RATE) / 1000L).coerceAtLeast(1L)
            val outDir = File(context.cacheDir, "audio_mix_out").apply { mkdirs() }
            val outWav = File(outDir, "mix_${System.currentTimeMillis()}.wav")

            mixSegmentsToWav(segments, totalFrames, outWav)
            return outWav
        } catch (_: Throwable) {
            return null
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun mixSegmentsToWav(
        segments: List<MixTrackSegment>,
        totalFrames: Long,
        outWav: File
    ) {
        val totalDataBytes = totalFrames * TARGET_CHANNELS * 2L
        val rafTracks = segments.map { seg ->
            seg to RandomAccessFile(seg.pcmFile, "r")
        }

        try {
            FileOutputStream(outWav).use { rawFos ->
                val bos = BufferedOutputStream(rawFos, 64 * 1024)
                bos.write(buildWavHeader(totalDataBytes))

                val mixFloat = FloatArray(CHUNK_FRAMES * TARGET_CHANNELS)
                val outBytes = ByteArray(CHUNK_FRAMES * TARGET_CHANNELS * 2)
                val readBuf = ByteArray(CHUNK_FRAMES * TARGET_CHANNELS * 2)

                var frameCursor = 0L
                while (frameCursor < totalFrames) {
                    val chunkFrames = minOf(CHUNK_FRAMES.toLong(), totalFrames - frameCursor).toInt()
                    val chunkSamples = chunkFrames * TARGET_CHANNELS
                    java.util.Arrays.fill(mixFloat, 0, chunkSamples, 0f)

                    val chunkStartFrame = frameCursor
                    val chunkEndFrame = frameCursor + chunkFrames

                    for ((seg, raf) in rafTracks) {
                        val segStartFrame = (seg.timelineStartMs * TARGET_SAMPLE_RATE) / 1000L
                        val segDurFrames = ((seg.durationMs * TARGET_SAMPLE_RATE) / 1000L).coerceAtLeast(1L)
                        val segEndFrame = segStartFrame + segDurFrames

                        val overlapStart = maxOf(chunkStartFrame, segStartFrame)
                        val overlapEnd = minOf(chunkEndFrame, segEndFrame)
                        if (overlapStart >= overlapEnd) continue

                        val localStartFrame = overlapStart - segStartFrame
                        val overlapFrames = (overlapEnd - overlapStart).toInt()

                        if (!seg.loopSource && localStartFrame >= seg.pcmFrameCount) continue

                        var writtenFromSeg = 0
                        while (writtenFromSeg < overlapFrames) {
                            val curLocalFrame = localStartFrame + writtenFromSeg
                            val srcFrame = if (seg.loopSource) {
                                curLocalFrame % seg.pcmFrameCount
                            } else {
                                if (curLocalFrame >= seg.pcmFrameCount) break
                                curLocalFrame
                            }
                            val framesUntilSrcEnd = (seg.pcmFrameCount - srcFrame).toInt()
                            val toReadFrames = minOf(overlapFrames - writtenFromSeg, framesUntilSrcEnd)
                            if (toReadFrames <= 0) break

                            raf.seek(srcFrame * TARGET_CHANNELS * 2L)
                            val bytesToRead = toReadFrames * TARGET_CHANNELS * 2
                            raf.readFully(readBuf, 0, bytesToRead)

                            val bb = ByteBuffer.wrap(readBuf, 0, bytesToRead).order(ByteOrder.LITTLE_ENDIAN)
                            val outBaseFrame = (overlapStart - chunkStartFrame).toInt() + writtenFromSeg

                            for (f in 0 until toReadFrames) {
                                val timelineLocalMs = ((curLocalFrame + f) * 1000L) / TARGET_SAMPLE_RATE
                                val env = computeEnvelope(timelineLocalMs, seg.durationMs, seg.fadeInMs, seg.fadeOutMs)
                                val gain = (seg.volume * env).coerceIn(0f, 1.8f)

                                val l = bb.getShort().toFloat() * gain
                                val r = bb.getShort().toFloat() * gain
                                val outIdx = (outBaseFrame + f) * 2
                                mixFloat[outIdx] += l
                                mixFloat[outIdx + 1] += r
                            }

                            writtenFromSeg += toReadFrames
                        }
                    }

                    val outBb = ByteBuffer.wrap(outBytes, 0, chunkSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (s in 0 until chunkSamples) {
                        val clamped = mixFloat[s].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        outBb.putShort(clamped.toShort())
                    }
                    bos.write(outBytes, 0, chunkSamples * 2)
                    frameCursor += chunkFrames
                }
                bos.flush()
            }
        } finally {
            rafTracks.forEach { (_, raf) -> runCatching { raf.close() } }
        }
    }

    private fun computeEnvelope(localMs: Long, durationMs: Long, fadeInMs: Long, fadeOutMs: Long): Float {
        var mult = 1f
        if (fadeInMs > 0L && localMs < fadeInMs) {
            mult *= (localMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L && durationMs > 0L) {
            val remaining = (durationMs - localMs).coerceAtLeast(0L)
            if (remaining < fadeOutMs) {
                mult *= (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        return mult
    }

    private fun buildWavHeader(dataSizeBytes: Long): ByteArray {
        val totalAudioLen = dataSizeBytes.coerceAtMost(Int.MAX_VALUE.toLong() - 44L).toInt()
        val byteRate = TARGET_SAMPLE_RATE * TARGET_CHANNELS * 2
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + totalAudioLen)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(TARGET_CHANNELS.toShort())
            putInt(TARGET_SAMPLE_RATE)
            putInt(byteRate)
            putShort((TARGET_CHANNELS * 2).toShort())
            putShort(16)
            put("data".toByteArray())
            putInt(totalAudioLen)
        }.array()
    }

    private fun decodeToUniformStereoPcm(
        context: Context,
        uriString: String,
        trimStartMs: Long,
        trimEndMs: Long,
        rateMultiplier: Float,
        outPcmFile: File
    ): Long {
        val uri = Uri.parse(uriString)
        val filePath = if (uri.scheme == "file") uri.path else null
        if (filePath != null && filePath.endsWith(".wav", ignoreCase = true)) {
            val wavResult = runCatching {
                decodeWavToUniformStereoPcm(File(filePath), trimStartMs, trimEndMs, rateMultiplier, outPcmFile)
            }.getOrNull()
            if (wavResult != null && wavResult > 0L) return wavResult
        }

        return decodeWithMediaCodec(
            context = context,
            uri = uri,
            filePath = filePath,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            rateMultiplier = rateMultiplier,
            outPcmFile = outPcmFile
        )
    }

    private fun decodeWavToUniformStereoPcm(
        file: File,
        trimStartMs: Long,
        trimEndMs: Long,
        rateMultiplier: Float,
        outPcmFile: File
    ): Long {
        if (!file.exists() || file.length() < 44L) return 0L
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { dis ->
            val riff = ByteArray(4)
            dis.readFully(riff)
            if (String(riff) != "RIFF") return 0L
            dis.readInt() // file size
            val wave = ByteArray(4)
            dis.readFully(wave)
            if (String(wave) != "WAVE") return 0L

            var sampleRate = 44100
            var channels = 1
            var bitsPerSample = 16
            var dataBytesRemaining = 0L

            while (true) {
                val chunkIdBytes = ByteArray(4)
                if (dis.read(chunkIdBytes) < 4) break
                val chunkId = String(chunkIdBytes)
                val sizeBytes = ByteArray(4)
                dis.readFully(sizeBytes)
                val chunkSize = ByteBuffer.wrap(sizeBytes).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL

                when (chunkId) {
                    "fmt " -> {
                        val fmtBuf = ByteArray(chunkSize.toInt().coerceAtLeast(16))
                        dis.readFully(fmtBuf)
                        val bb = ByteBuffer.wrap(fmtBuf).order(ByteOrder.LITTLE_ENDIAN)
                        bb.short // audioFormat
                        channels = bb.short.toInt().coerceIn(1, 2)
                        sampleRate = bb.int.coerceAtLeast(8000)
                        bb.int // byteRate
                        bb.short // blockAlign
                        bitsPerSample = bb.short.toInt()
                    }
                    "data" -> {
                        dataBytesRemaining = chunkSize
                        break
                    }
                    else -> {
                        var skipped = 0L
                        while (skipped < chunkSize) {
                            val step = dis.skip(chunkSize - skipped)
                            if (step <= 0L) break
                            skipped += step
                        }
                    }
                }
            }

            if (dataBytesRemaining <= 0L || bitsPerSample != 16) return 0L
            val bytesPerFrame = channels * 2
            val totalInputFrames = (dataBytesRemaining / bytesPerFrame).toInt().coerceAtLeast(1)
            val startFrame = ((trimStartMs * sampleRate) / 1000L).toInt().coerceIn(0, totalInputFrames - 1)
            val endFrame = ((trimEndMs * sampleRate) / 1000L).toInt().coerceIn(startFrame + 1, totalInputFrames)
            val skipBytes = startFrame.toLong() * bytesPerFrame
            var skipped = 0L
            while (skipped < skipBytes) {
                val s = dis.skip(skipBytes - skipped)
                if (s <= 0L) break
                skipped += s
            }

            val framesToRead = endFrame - startFrame
            val raw = ByteArray(framesToRead * bytesPerFrame)
            dis.readFully(raw)
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            val srcSamples = ShortArray(framesToRead * channels) { bb.short }

            return resampleStereoToFile(
                srcSamples = srcSamples,
                srcFrames = framesToRead,
                srcSampleRate = sampleRate,
                srcChannels = channels,
                rateMultiplier = rateMultiplier,
                outPcmFile = outPcmFile,
                append = false
            )
        }
    }

    private fun decodeWithMediaCodec(
        context: Context,
        uri: Uri,
        filePath: String?,
        trimStartMs: Long,
        trimEndMs: Long,
        rateMultiplier: Float,
        outPcmFile: File
    ): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var writtenFrames = 0L

        try {
            if (filePath != null && File(filePath).exists()) {
                extractor.setDataSource(filePath)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return 0L

            extractor.selectTrack(audioTrackIndex)
            if (trimStartMs > 0L) {
                extractor.seekTo(trimStartMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return 0L
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            var currentSampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var currentChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2
            var currentEncoding = AudioFormat.ENCODING_PCM_16BIT

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val trimStartUs = trimStartMs * 1000L
            val trimEndUs = trimEndMs * 1000L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                val pastTrim = pts > trimEndUs + 250_000L
                                val flags = if (pastTrim) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, flags)
                                if (pastTrim) {
                                    inputDone = true
                                } else {
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            currentSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            currentChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            currentEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        if (info.size > 0 && info.presentationTimeUs in trimStartUs..trimEndUs) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val chCount = currentChannels.coerceAtLeast(1)
                                val srcShorts: ShortArray
                                val srcFrames: Int

                                if (currentEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                    val floatBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                                    val count = floatBuf.remaining()
                                    srcShorts = ShortArray(count) {
                                        (floatBuf.get().coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
                                    }
                                    srcFrames = count / chCount
                                } else {
                                    val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    val count = shortBuf.remaining()
                                    srcShorts = ShortArray(count)
                                    shortBuf.get(srcShorts)
                                    srcFrames = count / chCount
                                }

                                if (srcFrames > 0) {
                                    writtenFrames += resampleStereoToFile(
                                        srcSamples = srcShorts,
                                        srcFrames = srcFrames,
                                        srcSampleRate = currentSampleRate,
                                        srcChannels = chCount,
                                        rateMultiplier = rateMultiplier,
                                        outPcmFile = outPcmFile,
                                        append = writtenFrames > 0L
                                    )
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || info.presentationTimeUs > trimEndUs) {
                            outputDone = true
                        }
                    }
                }
            }
            return writtenFrames
        } catch (_: Throwable) {
            return writtenFrames
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resampleStereoToFile(
        srcSamples: ShortArray,
        srcFrames: Int,
        srcSampleRate: Int,
        srcChannels: Int,
        rateMultiplier: Float,
        outPcmFile: File,
        append: Boolean
    ): Long {
        if (srcFrames <= 0) return 0L
        val step = (srcSampleRate.toDouble() * rateMultiplier.toDouble()) / TARGET_SAMPLE_RATE.toDouble()
        val outFrames = ((srcFrames / step).toInt()).coerceAtLeast(1)
        val outBytes = ByteArray(outFrames * TARGET_CHANNELS * 2)
        val bb = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until outFrames) {
            val pos = i * step
            val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = (pos - idx0).toFloat()

            val l0 = srcSamples[idx0 * srcChannels].toFloat()
            val l1 = srcSamples[idx1 * srcChannels].toFloat()
            val l = (l0 + (l1 - l0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

            val rCh = if (srcChannels > 1) 1 else 0
            val r0 = srcSamples[idx0 * srcChannels + rCh].toFloat()
            val r1 = srcSamples[idx1 * srcChannels + rCh].toFloat()
            val r = (r0 + (r1 - r0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

            bb.putShort(l)
            bb.putShort(r)
        }

        FileOutputStream(outPcmFile, append).use { fos ->
            fos.write(outBytes)
        }
        return outFrames.toLong()
    }
}
