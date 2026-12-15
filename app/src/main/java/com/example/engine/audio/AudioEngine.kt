package com.example.engine.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.util.IdGenerator
import com.example.domain.model.AudioClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class SoundEffectPreset(val label: String, val durationMs: Long) {
    WHOOSH("Whoosh", 650L),
    POP("Pop", 240L),
    DING("Spark Ding", 700L),
    BASS_DROP("Bass Drop", 900L),
    CLICK("Shutter Click", 180L),
    SWOOSH("Fast Swoosh", 480L)
}

class VoiceoverRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): Boolean {
        return runCatching {
            val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file

            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            startTimeMs = System.currentTimeMillis()
            true
        }.getOrDefault(false)
    }

    fun stopRecording(): Pair<File, Long>? {
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(300L)
        val file = outputFile
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        outputFile = null
        return if (file != null && file.exists() && file.length() > 0L) {
            file to elapsed
        } else {
            null
        }
    }

    fun cancelRecording() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class SoundEffectGenerator(private val context: Context) {
    suspend fun getOrCreateSoundEffect(preset: SoundEffectPreset): Pair<Uri, List<Float>> =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "sfx").apply { mkdirs() }
            val file = File(dir, "sfx_${preset.name.lowercase()}.wav")
            if (!file.exists() || file.length() == 0L) {
                generateWav(file, preset)
            }
            val peaks = buildPeaks(preset)
            Uri.fromFile(file) to peaks
        }

    private fun generateWav(file: File, preset: SoundEffectPreset) {
        val sampleRate = 44100
        val totalSamples = ((preset.durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(1024)
        val pcm = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val norm = i.toDouble() / totalSamples
            val sample = when (preset) {
                SoundEffectPreset.WHOOSH -> {
                    val env = sin(PI * norm)
                    val sweep = sin(2.0 * PI * (180.0 + 950.0 * sin(PI * norm)) * t)
                    val noise = ((Math.random() * 2.0 - 1.0) * 0.55)
                    (sweep * 0.35 + noise) * env
                }
                SoundEffectPreset.POP -> {
                    val env = exp(-norm * 8.0)
                    val freq = 260.0 + 480.0 * (1.0 - norm)
                    sin(2.0 * PI * freq * t) * env
                }
                SoundEffectPreset.DING -> {
                    val env = exp(-norm * 4.5)
                    (sin(2.0 * PI * 1046.5 * t) * 0.6 + sin(2.0 * PI * 1568.0 * t) * 0.4) * env
                }
                SoundEffectPreset.BASS_DROP -> {
                    val env = exp(-norm * 2.8)
                    val freq = 140.0 * exp(-norm * 1.9) + 36.0
                    sin(2.0 * PI * freq * t) * env
                }
                SoundEffectPreset.CLICK -> {
                    val env = exp(-norm * 16.0)
                    (sin(2.0 * PI * 1800.0 * t) + (Math.random() * 2.0 - 1.0) * 0.4) * env
                }
                SoundEffectPreset.SWOOSH -> {
                    val env = sin(PI * norm) * exp(-norm * 1.5)
                    val freq = 220.0 + 1300.0 * norm
                    (sin(2.0 * PI * freq * t) * 0.4 + (Math.random() * 2.0 - 1.0) * 0.45) * env
                }
            }
            pcm[i] = (sample.coerceIn(-1.0, 1.0) * 26000.0).toInt().toShort()
        }

        writeWavFile(file, pcm, sampleRate)
    }

    private fun buildPeaks(preset: SoundEffectPreset): List<Float> = List(28) { idx ->
        val n = idx / 27f
        when (preset) {
            SoundEffectPreset.WHOOSH, SoundEffectPreset.SWOOSH -> sin(PI * n).toFloat().coerceIn(0.15f, 1f)
            SoundEffectPreset.POP, SoundEffectPreset.CLICK -> exp(-n * 5f).coerceIn(0.12f, 1f)
            SoundEffectPreset.DING, SoundEffectPreset.BASS_DROP -> exp(-n * 2.6f).coerceIn(0.15f, 1f)
        }
    }

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            val buf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { buf.putShort(it) }
            out.write(buf.array())
        }
    }

    fun createSilenceFile(durationMs: Long): File? {
        if (durationMs <= 50L) return null
        val dir = File(context.cacheDir, "silence").apply { mkdirs() }
        val file = File(dir, "sil_${durationMs}.wav")
        if (file.exists() && file.length() > 44L) return file
        val sampleRate = 44100
        val totalSamples = ((durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(512)
        val pcm = ShortArray(totalSamples)
        writeWavFile(file, pcm, sampleRate)
        return file
    }
}

object AudioExtractor {
    suspend fun extractAudioFromVideo(
        context: Context,
        videoUriString: String,
        displayName: String
    ): Pair<Uri, Long>? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "extracted_audio").apply { mkdirs() }
        val outFile = File(dir, "ext_${IdGenerator.newId()}.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            val uri = Uri.parse(videoUriString)
            if (uri.scheme == "file" && uri.path != null) {
                extractor.setDataSource(uri.path!!)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrack < 0 || audioFormat == null) return@withContext null

            val durationMs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else 3000L

            extractor.selectTrack(audioTrack)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(muxTrack, buffer, info)
                extractor.advance()
            }
            Uri.fromFile(outFile) to durationMs
        } catch (_: Exception) {
            outFile.delete()
            null
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }
}

/**
 * Synchronizes multi-track AudioClipItems with the primary video playhead.
 */
class AudioTrackMixer(private val context: Context) {
    private val players = mutableMapOf<String, ExoPlayer>()
    private val playerSpecs = mutableMapOf<String, Triple<Long, Long, Boolean>>()
    private val failedClipIds = mutableSetOf<String>()

    fun syncClips(clips: List<AudioClipItem>, playheadMs: Long, isPlaying: Boolean) {
        val activeIds = clips.map { it.id }.toSet()
        // Release removed players
        runCatching {
            val toRemove = players.keys.filter { it !in activeIds }
            toRemove.forEach { id ->
                runCatching { players.remove(id)?.release() }
                playerSpecs.remove(id)
                failedClipIds.remove(id)
            }
        }

        clips.forEach { clip ->
            runCatching {
                if (clip.sourceUri.isBlank()) return@runCatching
                val shouldLoop = clip.effectiveDurationMs > clip.sourceTrimDurationMs
                val safeStart = clip.trimStartMs.coerceAtLeast(0L)
                val safeEnd = clip.trimEndMs.coerceAtLeast(safeStart + 200L)
                val spec = Triple(safeStart, safeEnd, shouldLoop)
                val existingSpec = playerSpecs[clip.id]

                if (clip.id in failedClipIds && existingSpec == spec) {
                    return@runCatching
                }
                failedClipIds.remove(clip.id)

                val player = players.getOrPut(clip.id) {
                    ExoPlayer.Builder(context.applicationContext).build().apply {
                        addListener(object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                android.util.Log.e(
                                    "AudioTrackMixer",
                                    "Audio track ${clip.id} failed (${error.errorCodeName})",
                                    error
                                )
                                failedClipIds.add(clip.id)
                            }
                        })
                        setMediaItem(
                            MediaItem.Builder()
                                .setUri(Uri.parse(clip.sourceUri))
                                .setClippingConfiguration(
                                    MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(safeStart)
                                        .setEndPositionMs(safeEnd)
                                        .build()
                                )
                                .build()
                        )
                        repeatMode = if (shouldLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        prepare()
                    }
                }

                if (existingSpec != null && existingSpec != spec) {
                    player.repeatMode = if (shouldLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    if (existingSpec.first != spec.first || existingSpec.second != spec.second) {
                        player.setMediaItem(
                            MediaItem.Builder()
                                .setUri(Uri.parse(clip.sourceUri))
                                .setClippingConfiguration(
                                    MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(safeStart)
                                        .setEndPositionMs(safeEnd)
                                        .build()
                                )
                                .build()
                        )
                        player.prepare()
                    }
                }
                playerSpecs[clip.id] = spec

                val clipStart = clip.startTimeMs
                val clipEnd = clip.startTimeMs + clip.effectiveDurationMs
                val inRange = playheadMs in clipStart until clipEnd

                if (inRange) {
                    val rawLocal = (playheadMs - clipStart).coerceAtLeast(0L)
                    val fadeMultiplier = computeFadeMultiplier(clip, rawLocal)
                    player.volume = if (clip.isMuted) 0f else (clip.volume * fadeMultiplier).coerceIn(0f, 1.5f)
                    player.playbackParameters = PlaybackParameters(
                        clip.voiceEffect.speedMultiplier.coerceIn(0.25f, 4f),
                        clip.voiceEffect.pitch.coerceIn(0.25f, 4f)
                    )
                    val sourceSpan = clip.sourceTrimDurationMs.coerceAtLeast(200L)
                    val targetSourcePos = if (shouldLoop) rawLocal % sourceSpan else rawLocal.coerceAtMost(sourceSpan)
                    if (kotlin.math.abs(player.currentPosition - targetSourcePos) > 220L) {
                        player.seekTo(targetSourcePos)
                    }
                    if (isPlaying && !player.isPlaying) {
                        player.play()
                    } else if (!isPlaying && player.isPlaying) {
                        player.pause()
                    }
                } else {
                    if (player.isPlaying) player.pause()
                }
            }
        }
    }

    private fun computeFadeMultiplier(clip: AudioClipItem, localOffsetMs: Long): Float {
        var mult = 1f
        if (clip.fadeInMs > 0L && localOffsetMs < clip.fadeInMs) {
            mult *= (localOffsetMs.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = (clip.effectiveDurationMs - localOffsetMs).coerceAtLeast(0L)
        if (clip.fadeOutMs > 0L && remaining < clip.fadeOutMs) {
            mult *= (remaining.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f)
        }
        return mult
    }

    fun release() {
        players.values.forEach { p -> runCatching { p.release() } }
        players.clear()
        playerSpecs.clear()
        failedClipIds.clear()
    }
}
