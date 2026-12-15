package com.example.engine.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs

/**
 * Hardware-accelerated Reverse-GOP OpenGL ES 2.0 pipeline for segment reversal.
 * Decodes each GOP overlapping [trimStartUs..trimEndUs] forward into a bounded FBO texture ring
 * and re-encodes frames in reverse presentation order, preventing keyframe freeze on split clips.
 */
internal object GlReversePipeline {

    private const val FBO_POOL_SIZE = 48

    private val QUAD_COORDS = floatArrayOf(
        // X, Y, U, V
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )

    private const val OES_VERTEX_SHADER = """
        uniform mat4 uMvpMatrix;
        uniform mat4 uTexMatrix;
        attribute vec4 aPosition;
        attribute vec4 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = uMvpMatrix * aPosition;
            vTexCoord = (uTexMatrix * aTexCoord).xy;
        }
    """

    private const val OES_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 vTexCoord;
        uniform samplerExternalOES uTexture;
        void main() {
            gl_FragColor = texture2D(uTexture, vTexCoord);
        }
    """

    private const val COPY_VERTEX_SHADER = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = aTexCoord;
        }
    """

    private const val COPY_FRAGMENT_SHADER = """
        precision mediump float;
        varying vec2 vTexCoord;
        uniform sampler2D uTexture;
        void main() {
            gl_FragColor = texture2D(uTexture, vTexCoord);
        }
    """

    fun reverseVideoSegment(
        context: Context,
        sourceUri: String,
        trimStartMs: Long,
        trimEndMs: Long,
        encWidth: Int,
        encHeight: Int,
        rotationDegrees: Int,
        outFile: File
    ): Boolean {
        val trimStartUs = trimStartMs.coerceAtLeast(0L) * 1000L
        val trimEndUs = trimEndMs.coerceAtLeast(trimStartMs + 200L) * 1000L

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var encoderInputSurface: Surface? = null
        var decoderSurface: Surface? = null
        var surfaceTexture: android.graphics.SurfaceTexture? = null
        var handlerThread: HandlerThread? = null

        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var encEglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var muxerStarted = false

        try {
            val uri = Uri.parse(sourceUri)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                extractor.setDataSource(uri.path!!)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var videoTrack = -1
            var srcFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrack = i
                    srcFormat = fmt
                    break
                }
            }
            if (videoTrack < 0 || srcFormat == null) return false
            val srcMime = srcFormat.getString(MediaFormat.KEY_MIME) ?: return false
            extractor.selectTrack(videoTrack)

            val estFps = if (srcFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                runCatching { srcFormat.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                    ?: runCatching { srcFormat.getFloat(MediaFormat.KEY_FRAME_RATE).toInt() }.getOrDefault(30)
            } else 30
            val safeEstFps = estFps.coerceIn(15, 60)

            // Collect keyframe PTS values to bracket GOP intervals
            val syncPtsList = mutableListOf<Long>()
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var maxSeenPtsUs = 0L
            while (true) {
                val pts = extractor.sampleTime
                if (pts < 0L) break
                val flags = extractor.sampleFlags
                if ((flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    syncPtsList.add(pts)
                }
                if (pts > maxSeenPtsUs) maxSeenPtsUs = pts
                // Stop scanning once past trimEndUs + next keyframe
                if (pts > trimEndUs + 250_000L && syncPtsList.any { it > trimEndUs }) break
                if (!extractor.advance()) break
            }

            val sortedSyncs = syncPtsList.distinct().sorted().ifEmpty { listOf(0L) }
            val gopIntervals = buildList {
                for (i in sortedSyncs.indices) {
                    val gStart = sortedSyncs[i]
                    val gEnd = if (i + 1 < sortedSyncs.size) sortedSyncs[i + 1] - 1L else maxOf(trimEndUs, maxSeenPtsUs)
                    if (gStart <= trimEndUs && gEnd >= trimStartUs) {
                        add(gStart to gEnd)
                    }
                }
                if (isEmpty()) {
                    add(0L to maxOf(trimEndUs, maxSeenPtsUs))
                }
            }

            // Initialize EGL context + offscreen pbuffer + H.264 encoder input surface
            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encWidth, encHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (encWidth * encHeight * 6).coerceIn(1_800_000, 7_000_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, safeEstFps.coerceIn(15, 30))
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoderInputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

            val configAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142 /* EGL_RECORDABLE_ANDROID */, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) || configs[0] == null) {
                return false
            }
            val eglConfig = configs[0]!!

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return false

            val pbAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbAttribs, 0)
            val encWinAttribs = intArrayOf(EGL14.EGL_NONE)
            encEglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, encoderInputSurface, encWinAttribs, 0)
            if (pbufferSurface == EGL14.EGL_NO_SURFACE || encEglSurface == EGL14.EGL_NO_SURFACE) return false

            EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)

            // Allocate GL programs, quad buffer, external OES texture, and FBO pool
            val oesProgram = createProgram(OES_VERTEX_SHADER, OES_FRAGMENT_SHADER)
            val copyProgram = createProgram(COPY_VERTEX_SHADER, COPY_FRAGMENT_SHADER)
            val quadBuffer = createQuadBuffer()

            val oesTexIds = IntArray(1)
            GLES20.glGenTextures(1, oesTexIds, 0)
            val oesTexId = oesTexIds[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val fboIds = IntArray(FBO_POOL_SIZE)
            val fboTexIds = IntArray(FBO_POOL_SIZE)
            GLES20.glGenFramebuffers(FBO_POOL_SIZE, fboIds, 0)
            GLES20.glGenTextures(FBO_POOL_SIZE, fboTexIds, 0)
            for (i in 0 until FBO_POOL_SIZE) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexIds[i])
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    encWidth, encHeight, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
                )
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboIds[i])
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER,
                    GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D,
                    fboTexIds[i],
                    0
                )
            }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

            // Set up SurfaceTexture with background HandlerThread for frame-available sync
            handlerThread = HandlerThread("RayGlReverseSync").apply { start() }
            val frameLock = Object()
            var frameAvailable = false
            surfaceTexture = android.graphics.SurfaceTexture(oesTexId).apply {
                setOnFrameAvailableListener(
                    {
                        synchronized(frameLock) {
                            frameAvailable = true
                            frameLock.notifyAll()
                        }
                    },
                    Handler(handlerThread.looper)
                )
            }
            decoderSurface = Surface(surfaceTexture)

            decoder = MediaCodec.createDecoderByType(srcMime)
            decoder.configure(srcFormat, decoderSurface, null, 0)
            decoder.start()

            val stMatrix = FloatArray(16)
            val mvpMatrix = FloatArray(16)
            val windowDurUs = ((FBO_POOL_SIZE - 8).toDouble() / safeEstFps * 1_000_000.0)
                .toLong()
                .coerceIn(400_000L, 1_300_000L)

            val encInfo = MediaCodec.BufferInfo()
            val decInfo = MediaCodec.BufferInfo()
            var videoTrackIdx = -1
            var totalWrittenFrames = 0
            var outPtsUs = 0L
            var lastSrcPtsUs = -1L
            var lowestEmittedPtsUs = Long.MAX_VALUE

            val capturedPts = LongArray(FBO_POOL_SIZE)

            // Process GOPs in reverse order (last GOP -> first GOP)
            for (gIdx in gopIntervals.lastIndex downTo 0) {
                val (gopStartUs, gopEndUs) = gopIntervals[gIdx]
                val clipStart = maxOf(gopStartUs, trimStartUs)
                val clipEnd = minOf(gopEndUs, trimEndUs, lowestEmittedPtsUs - 1L)
                if (clipEnd < clipStart) continue

                var winEnd = clipEnd
                while (winEnd >= clipStart) {
                    val winStart = maxOf(clipStart, winEnd - windowDurUs)
                    val captureStopUs = minOf(winEnd, lowestEmittedPtsUs - 1L)
                    if (captureStopUs < winStart) {
                        winEnd = winStart - 1L
                        continue
                    }

                    EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)
                    decoder.flush()
                    synchronized(frameLock) { frameAvailable = false }
                    extractor.seekTo(gopStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

                    var capturedCount = 0
                    var inputDone = false
                    var outputDone = false
                    var stallCount = 0

                    while (!outputDone && capturedCount < FBO_POOL_SIZE) {
                        if (!inputDone) {
                            val inIdx = decoder.dequeueInputBuffer(5_000L)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)!!
                                val size = extractor.readSampleData(inBuf, 0)
                                val pts = extractor.sampleTime
                                if (size < 0 || pts > captureStopUs + 150_000L) {
                                    decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(inIdx, 0, size, pts, extractor.sampleFlags)
                                    if (!extractor.advance()) {
                                        inputDone = true
                                    }
                                }
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000L)
                        when {
                            outIdx >= 0 -> {
                                stallCount = 0
                                val pts = decInfo.presentationTimeUs
                                val shouldRender = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) == 0 &&
                                    decInfo.size >= 0 &&
                                    pts in winStart..captureStopUs
                                synchronized(frameLock) { frameAvailable = false }
                                decoder.releaseOutputBuffer(outIdx, shouldRender)

                                if (shouldRender) {
                                    val gotFrame = synchronized(frameLock) {
                                        if (!frameAvailable) frameLock.wait(400L)
                                        val ok = frameAvailable
                                        frameAvailable = false
                                        ok
                                    }
                                    if (gotFrame) {
                                        surfaceTexture.updateTexImage()
                                        surfaceTexture.getTransformMatrix(stMatrix)
                                        computeRotationMatrixIfNeeded(mvpMatrix, rotationDegrees, stMatrix)
                                        drawOesToFbo(
                                            oesProgram = oesProgram,
                                            quadBuffer = quadBuffer,
                                            oesTexId = oesTexId,
                                            fboId = fboIds[capturedCount],
                                            width = encWidth,
                                            height = encHeight,
                                            mvpMatrix = mvpMatrix,
                                            stMatrix = stMatrix
                                        )
                                        capturedPts[capturedCount] = pts
                                        capturedCount++
                                    }
                                }
                                if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                    pts > captureStopUs + 60_000L
                                ) {
                                    outputDone = true
                                }
                            }
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                stallCount++
                                if (inputDone && stallCount > 40) outputDone = true
                            }
                            else -> Unit
                        }
                    }

                    if (capturedCount > 0) {
                        EGL14.eglMakeCurrent(eglDisplay, encEglSurface, encEglSurface, eglContext)
                        var minWindowPts = Long.MAX_VALUE
                        for (k in capturedCount - 1 downTo 0) {
                            val srcPts = capturedPts[k]
                            if (srcPts < minWindowPts) minWindowPts = srcPts

                            if (lastSrcPtsUs >= 0L) {
                                val delta = (lastSrcPtsUs - srcPts).coerceIn(8_000L, 120_000L)
                                outPtsUs += delta
                            }
                            lastSrcPtsUs = srcPts

                            drawFboToSurface(
                                copyProgram = copyProgram,
                                quadBuffer = quadBuffer,
                                texId = fboTexIds[k],
                                width = encWidth,
                                height = encHeight
                            )
                            EGLExt.eglPresentationTimeANDROID(eglDisplay, encEglSurface, outPtsUs * 1000L)
                            EGL14.eglSwapBuffers(eglDisplay, encEglSurface)
                            totalWrittenFrames++

                            val drainState = drainEncoderWithNativePts(
                                encoder = encoder,
                                muxer = muxer,
                                info = encInfo,
                                startedInitial = muxerStarted,
                                trackInitial = videoTrackIdx,
                                endOfStream = false
                            )
                            muxerStarted = drainState.first
                            videoTrackIdx = drainState.second
                        }
                        if (minWindowPts < lowestEmittedPtsUs) {
                            lowestEmittedPtsUs = minWindowPts
                        }
                    }

                    if (winStart == clipStart) break
                    winEnd = winStart - 1L
                }
            }

            if (totalWrittenFrames < 2) {
                return false
            }

            encoder.signalEndOfInputStream()
            val finalState = drainEncoderWithNativePts(
                encoder = encoder,
                muxer = muxer,
                info = encInfo,
                startedInitial = muxerStarted,
                trackInitial = videoTrackIdx,
                endOfStream = true
            )
            muxerStarted = finalState.first

            GLES20.glDeleteFramebuffers(FBO_POOL_SIZE, fboIds, 0)
            GLES20.glDeleteTextures(FBO_POOL_SIZE, fboTexIds, 0)
            GLES20.glDeleteTextures(1, oesTexIds, 0)
            GLES20.glDeleteProgram(oesProgram)
            GLES20.glDeleteProgram(copyProgram)

            return muxerStarted && outFile.exists() && outFile.length() > 1024L
        } catch (t: Throwable) {
            android.util.Log.w("RayGlReverse", "GL reverse failed, will use fallback", t)
            return false
        } finally {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { extractor.release() }
            runCatching { decoderSurface?.release() }
            runCatching { surfaceTexture?.release() }
            runCatching { handlerThread?.quitSafely() }
            runCatching {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (encEglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, encEglSurface)
                    if (pbufferSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
                    if (encoderInputSurface != null) encoderInputSurface.release()
                    if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                    EGL14.eglReleaseThread()
                    EGL14.eglTerminate(eglDisplay)
                }
            }
        }
    }

    private fun computeRotationMatrixIfNeeded(
        mvpOut: FloatArray,
        containerRotationDeg: Int,
        stMatrix: FloatArray
    ) {
        Matrix.setIdentityM(mvpOut, 0)
        // If decoder + SurfaceTexture already baked 90/270 orientation into stMatrix, axis terms swap
        val stHasSwap = abs(stMatrix[0]) < 0.15f && abs(stMatrix[1]) > 0.5f
        val normRot = ((containerRotationDeg % 360) + 360) % 360
        if (!stHasSwap && (normRot == 90 || normRot == 270)) {
            Matrix.rotateM(mvpOut, 0, -normRot.toFloat(), 0f, 0f, 1f)
        }
    }

    private fun drawOesToFbo(
        oesProgram: Int,
        quadBuffer: FloatBuffer,
        oesTexId: Int,
        fboId: Int,
        width: Int,
        height: Int,
        mvpMatrix: FloatArray,
        stMatrix: FloatArray
    ) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(oesProgram)
        val posLoc = GLES20.glGetAttribLocation(oesProgram, "aPosition")
        val texLoc = GLES20.glGetAttribLocation(oesProgram, "aTexCoord")
        val mvpLoc = GLES20.glGetUniformLocation(oesProgram, "uMvpMatrix")
        val texMatLoc = GLES20.glGetUniformLocation(oesProgram, "uTexMatrix")

        quadBuffer.position(0)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        GLES20.glEnableVertexAttribArray(posLoc)

        quadBuffer.position(2)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        GLES20.glEnableVertexAttribArray(texLoc)

        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(texMatLoc, 1, false, stMatrix, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun drawFboToSurface(
        copyProgram: Int,
        quadBuffer: FloatBuffer,
        texId: Int,
        width: Int,
        height: Int
    ) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(copyProgram)

        val posLoc = GLES20.glGetAttribLocation(copyProgram, "aPosition")
        val texLoc = GLES20.glGetAttribLocation(copyProgram, "aTexCoord")

        quadBuffer.position(0)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        GLES20.glEnableVertexAttribArray(posLoc)

        quadBuffer.position(2)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)
        GLES20.glEnableVertexAttribArray(texLoc)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drainEncoderWithNativePts(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        startedInitial: Boolean,
        trackInitial: Int,
        endOfStream: Boolean
    ): Pair<Boolean, Int> {
        var started = startedInitial
        var trackIdx = trackInitial
        val timeoutUs = if (endOfStream) 10_000L else 1_500L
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
                        muxer.writeSampleData(trackIdx, outBuf, info)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
        return started to trackIdx
    }

    private fun createQuadBuffer(): FloatBuffer {
        return ByteBuffer.allocateDirect(QUAD_COORDS.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(QUAD_COORDS)
                position(0)
            }
    }

    private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("GL link error: $log")
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("GL compile error: $log")
        }
        return shader
    }
}
