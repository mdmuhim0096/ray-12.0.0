package com.example.engine.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.domain.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Generates a reversed local MP4 file for a trimmed [VideoClipItem] using
 * MediaMetadataRetriever + MediaCodec (H.264) + MediaMuxer, plus reversed AAC audio when present.
 */
object VideoReverser {

    suspend fun reverseClipSegment(
        context: Context,
        clip: VideoClipItem,
        fps: Int = 24
    ): File? = withContext(Dispatchers.IO) {
        val trimStartMs = clip.trimStartMs.coerceAtLeast(0L)
        val trimEndMs = clip.trimEndMs.coerceAtLeast(trimStartMs + 250L)
        val segDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(250L)

        val dir = File(context.filesDir, "reversed").apply { mkdirs() }
        val key = "${clip.id}_${trimStartMs}_${trimEndMs}_${clip.sourceUri.hashCode()}"
        val finalOut = File(dir, "rev2_$key.mp4")
        if (finalOut.exists() && finalOut.length() > 1024L) {
            return@withContext finalOut
        }

        val tempVideo = File(dir, "tmp_v_$key.mp4")
        val tempAudio = File(dir, "tmp_a_$key.m4a")
        tempVideo.delete()
        tempAudio.delete()
        finalOut.delete()

        val retriever = MediaMetadataRetriever()
        try {
            val uri = Uri.parse(clip.sourceUri)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }

            val rotationDeg = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val firstSample = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    trimEndMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    720,
                    720
                )
            } else {
                retriever.getFrameAtTime(trimEndMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: retriever.getFrameAtTime(trimStartMs * 1000L)

            val rawW = firstSample?.width
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: 720
            val rawH = firstSample?.height
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: 1280
            firstSample?.recycle()

            val (encW, encH) = fitEvenDimensions(rawW, rawH, maxLongEdge = 720)
            val safeFps = fps.coerceIn(15, 24)
            val frameStepMs = 1000.0 / safeFps
            val totalFrames = ((segDurationMs / 1000.0) * safeFps).toInt().coerceIn(6, 720)

            var encodedVideo = GlReversePipeline.reverseVideoSegment(
                context = context,
                sourceUri = clip.sourceUri,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                encWidth = encW,
                encHeight = encH,
                rotationDegrees = rotationDeg,
                outFile = tempVideo
            )
            if (!encodedVideo || !tempVideo.exists() || tempVideo.length() <= 1024L) {
                tempVideo.delete()
                encodedVideo = encodeReversedVideoFrames(
                    retriever = retriever,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    frameCount = totalFrames,
                    frameStepMs = frameStepMs,
                    fps = safeFps,
                    width = encW,
                    height = encH,
                    outFile = tempVideo
                )
            }
            if (!encodedVideo || !tempVideo.exists() || tempVideo.length() == 0L) {
                return@withContext null
            }

            val hasAudio = encodeReversedAudioIfPresent(
                context = context,
                sourceUri = clip.sourceUri,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                outFile = tempAudio
            )

            if (hasAudio && tempAudio.exists() && tempAudio.length() > 256L) {
                if (!muxVideoAndAudio(tempVideo, tempAudio, finalOut)) {
                    tempVideo.copyTo(finalOut, overwrite = true)
                }
            } else {
                tempVideo.copyTo(finalOut, overwrite = true)
            }

            if (finalOut.exists() && finalOut.length() > 512L) finalOut else null
        } catch (_: Throwable) {
            finalOut.delete()
            null
        } finally {
            runCatching { retriever.release() }
            tempVideo.delete()
            tempAudio.delete()
        }
    }

    suspend fun extractFrameFile(
        context: Context,
        sourceUri: String,
        timestampMs: Long,
        targetName: String
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "freeze").apply { mkdirs() }
        val outFile = File(dir, "$targetName.jpg")
        val retriever = MediaMetadataRetriever()
        try {
            val uri = Uri.parse(sourceUri)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val bmp = retriever.getFrameAtTime(
                timestampMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: retriever.getFrameAtTime(timestampMs.coerceAtLeast(0L) * 1000L)
                ?: return@withContext null
            outFile.outputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bmp.recycle()
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun fitEvenDimensions(srcW: Int, srcH: Int, maxLongEdge: Int): Pair<Int, Int> {
        val w = srcW.coerceAtLeast(16)
        val h = srcH.coerceAtLeast(16)
        val scale = if (maxOf(w, h) > maxLongEdge) maxLongEdge.toFloat() / maxOf(w, h).toFloat() else 1f
        val ew = (((w * scale).toInt() / 2) * 2).coerceAtLeast(64)
        val eh = (((h * scale).toInt() / 2) * 2).coerceAtLeast(64)
        return ew to eh
    }

    private fun encodeReversedVideoFrames(
        retriever: MediaMetadataRetriever,
        trimStartMs: Long,
        trimEndMs: Long,
        frameCount: Int,
        frameStepMs: Double,
        fps: Int,
        width: Int,
        height: Int,
        outFile: File
    ): Boolean {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 5).coerceIn(1_500_000, 6_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false
        var videoTrackIdx = -1

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val info = MediaCodec.BufferInfo()
            val dstRect = Rect(0, 0, width, height)
            var lastGoodBitmap: Bitmap? = null
            val frameCounter = intArrayOf(0)

            for (i in 0 until frameCount) {
                val srcMs = (trimEndMs - i * frameStepMs).toLong().coerceIn(trimStartMs, trimEndMs)
                val tsUs = srcMs * 1000L
                val frameBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        tsUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        width,
                        height
                    ) ?: retriever.getScaledFrameAtTime(
                        tsUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        width,
                        height
                    )
                } else {
                    retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }

                if (frameBmp != null) {
                    lastGoodBitmap?.recycle()
                    lastGoodBitmap = frameBmp
                }
                val toDraw = lastGoodBitmap
                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    if (toDraw != null) {
                        val srcRect = Rect(0, 0, toDraw.width, toDraw.height)
                        canvas.drawBitmap(toDraw, srcRect, dstRect, null)
                    } else {
                        canvas.drawColor(android.graphics.Color.BLACK)
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                val pair = drainVideoEncoder(encoder, muxer, info, muxerStarted, videoTrackIdx, false, fps, frameCounter)
                muxerStarted = pair.first
                videoTrackIdx = pair.second
            }

            lastGoodBitmap?.recycle()
            encoder.signalEndOfInputStream()
            val pair = drainVideoEncoder(encoder, muxer, info, muxerStarted, videoTrackIdx, true, fps, frameCounter)
            muxerStarted = pair.first
            return muxerStarted
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { inputSurface?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }
    }

    private fun drainVideoEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        startedInitial: Boolean,
        trackInitial: Int,
        endOfStream: Boolean,
        fps: Int,
        frameCounter: IntArray
    ): Pair<Boolean, Int> {
        var started = startedInitial
        var trackIdx = trackInitial
        val timeoutUs = if (endOfStream) 10_000L else 2_000L
        val writeInfo = MediaCodec.BufferInfo()
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(info, timeoutUs)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!started) {
                        trackIdx = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        started = true
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && started) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val ptsUs = (frameCounter[0].toLong() * 1_000_000L) / fps.coerceAtLeast(1)
                        frameCounter[0] += 1
                        writeInfo.set(info.offset, info.size, ptsUs, info.flags)
                        muxer.writeSampleData(trackIdx, outBuf, writeInfo)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
        return started to trackIdx
    }

    private fun encodeReversedAudioIfPresent(
        context: Context,
        sourceUri: String,
        trimStartMs: Long,
        trimEndMs: Long,
        outFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val uri = Uri.parse(sourceUri)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                extractor.setDataSource(uri.path!!)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrack = -1
            var srcFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    srcFormat = fmt
                    break
                }
            }
            if (audioTrack < 0 || srcFormat == null) return false

            val sampleRate = if (srcFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channels = if (srcFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2
            val mime = srcFormat.getString(MediaFormat.KEY_MIME) ?: return false

            extractor.selectTrack(audioTrack)
            extractor.seekTo((trimStartMs * 1000L).coerceAtLeast(0L), MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(srcFormat, null, null, 0)
            decoder.start()

            val decodedSamples = ArrayList<Short>(sampleRate * channels * 4)
            val info = MediaCodec.BufferInfo()
            var isFloat = false
            var sawEos = false
            val trimStartUs = trimStartMs * 1000L
            val trimEndUs = trimEndMs * 1000L
            val maxSamples = sampleRate * channels * 45

            while (!sawEos && decodedSamples.size < maxSamples) {
                val inIdx = decoder.dequeueInputBuffer(5_000L)
                if (inIdx >= 0) {
                    val inBuf = decoder.getInputBuffer(inIdx)!!
                    val size = extractor.readSampleData(inBuf, 0)
                    val pts = extractor.sampleTime
                    if (size < 0 || pts > trimEndUs) {
                        decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sawEos = true
                    } else {
                        decoder.queueInputBuffer(inIdx, 0, size, pts, 0)
                        extractor.advance()
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    isFloat = outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (outIdx >= 0) {
                    val outBuf = decoder.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && info.presentationTimeUs >= trimStartUs) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        if (isFloat) {
                            while (outBuf.remaining() >= 4 && decodedSamples.size < maxSamples) {
                                decodedSamples.add((outBuf.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                            }
                        } else {
                            while (outBuf.remaining() >= 2 && decodedSamples.size < maxSamples) {
                                decodedSamples.add(outBuf.short)
                            }
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }

            if (decodedSamples.size < channels * 64) return false

            // Reverse audio sample frames (preserve channel order per frame)
            val totalFrames = decodedSamples.size / channels
            val reversedBytes = ByteArray(totalFrames * channels * 2)
            val bb = ByteBuffer.wrap(reversedBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (frame in totalFrames - 1 downTo 0) {
                val base = frame * channels
                for (ch in 0 until channels) {
                    bb.putShort(decodedSamples[base + ch])
                }
            }

            // Encode reversed PCM into AAC M4A
            val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIdx = -1
            var bytePos = 0
            var inputDone = false
            var encodedFrames = 0L
            val encInfo = MediaCodec.BufferInfo()

            while (true) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = reversedBytes.size - bytePos
                        if (remaining <= 0) {
                            encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val chunk = minOf(remaining, inBuf.capacity())
                            inBuf.put(reversedBytes, bytePos, chunk)
                            val ptsUs = (encodedFrames * 1_000_000L) / sampleRate
                            encoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                            bytePos += chunk
                            encodedFrames += chunk / (channels * 2)
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(encInfo, 5_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        trackIdx = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                } else if (outIdx >= 0) {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && encInfo.size > 0 && muxerStarted) {
                        outBuf.position(encInfo.offset)
                        outBuf.limit(encInfo.offset + encInfo.size)
                        muxer.writeSampleData(trackIdx, outBuf, encInfo)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            return muxerStarted
        } catch (_: Throwable) {
            return false
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun muxVideoAndAudio(videoFile: File, audioFile: File, finalOut: File): Boolean {
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        var muxer: MediaMuxer? = null
        var started = false
        return try {
            vExt.setDataSource(videoFile.absolutePath)
            aExt.setDataSource(audioFile.absolutePath)
            val vFmt = vExt.getTrackFormat(0)
            val aFmt = aExt.getTrackFormat(0)
            vExt.selectTrack(0)
            aExt.selectTrack(0)

            muxer = MediaMuxer(finalOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vTrack = muxer.addTrack(vFmt)
            val aTrack = muxer.addTrack(aFmt)
            muxer.start()
            started = true

            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0
                info.size = vExt.readSampleData(buf, 0)
                if (info.size < 0) break
                info.presentationTimeUs = vExt.sampleTime
                info.flags = vExt.sampleFlags
                muxer.writeSampleData(vTrack, buf, info)
                vExt.advance()
            }
            while (true) {
                info.offset = 0
                info.size = aExt.readSampleData(buf, 0)
                if (info.size < 0) break
                info.presentationTimeUs = aExt.sampleTime
                info.flags = aExt.sampleFlags
                muxer.writeSampleData(aTrack, buf, info)
                aExt.advance()
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { if (started) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { vExt.release() }
            runCatching { aExt.release() }
        }
    }
}
