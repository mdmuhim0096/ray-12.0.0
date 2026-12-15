package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.MediaType
import com.example.data.media.MediaStorageManager
import com.example.engine.media.DownloadOutputFormat
import com.example.engine.media.DownloadProgressState
import com.example.engine.media.MediaDownloadEngine
import com.example.engine.media.MediaUrlResolver
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaDownloadEngineTest {

    @Test
    fun `normalizeUrlInput extracts url from share text`() {
        val raw = "Watch this clip: https://cdn.example.com/videos/demo.mp4?token=123."
        val normalized = MediaUrlResolver.normalizeUrlInput(raw)
        assertEquals("https://cdn.example.com/videos/demo.mp4?token=123", normalized)
        assertNull(MediaUrlResolver.normalizeUrlInput("not a link"))
        assertEquals("https://www.example.com/clip.mp4", MediaUrlResolver.normalizeUrlInput("www.example.com/clip.mp4"))
    }

    @Test
    fun `detectRestrictedPlatform flags social platforms and allows direct hosts`() {
        assertEquals("YouTube", MediaUrlResolver.detectRestrictedPlatform("https://www.youtube.com/watch?v=abc"))
        assertEquals("YouTube", MediaUrlResolver.detectRestrictedPlatform("https://youtu.be/abc"))
        assertEquals("Instagram", MediaUrlResolver.detectRestrictedPlatform("https://www.instagram.com/reel/abc/"))
        assertEquals("Facebook", MediaUrlResolver.detectRestrictedPlatform("https://fb.watch/xyz"))
        assertEquals("TikTok", MediaUrlResolver.detectRestrictedPlatform("https://vm.tiktok.com/abc/"))
        assertEquals("X (Twitter)", MediaUrlResolver.detectRestrictedPlatform("https://x.com/user/status/123"))
        assertNull(MediaUrlResolver.detectRestrictedPlatform("https://cdn.my-video-host.com/video.mp4"))
    }

    @Test
    fun `extractMediaUrlFromHtml resolves opengraph and relative source tags`() {
        val html = """
            <html>
              <head>
                <meta property="og:video:secure_url" content="/media/hero_clip.mp4?quality=hd&amp;v=2" />
                <meta property="og:audio" content="/media/soundtrack.m4a" />
              </head>
              <body>
                <video controls><source src="/fallback.mp4" type="video/mp4" /></video>
              </body>
            </html>
        """.trimIndent()

        val videoUrl = MediaUrlResolver.extractMediaUrlFromHtml(
            html = html,
            baseUrl = "https://studio.example.com/posts/42",
            preferAudio = false
        )
        assertEquals("https://studio.example.com/media/hero_clip.mp4?quality=hd&v=2", videoUrl)

        val audioUrl = MediaUrlResolver.extractMediaUrlFromHtml(
            html = html,
            baseUrl = "https://studio.example.com/posts/42",
            preferAudio = true
        )
        assertEquals("https://studio.example.com/media/soundtrack.m4a", audioUrl)
    }

    @Test
    fun `inferFileMetadata respects content disposition and sanitizes names`() {
        val meta = MediaUrlResolver.inferFileMetadata(
            url = "https://example.com/download?id=99",
            contentType = "audio/mp4; charset=utf-8",
            contentDisposition = """attachment; filename="Summer:Track*01.m4a"""",
            customTitle = null
        )
        assertEquals("m4a", meta.extension)
        assertEquals(MediaType.AUDIO, meta.mediaType)
        assertEquals("Summer_Track_01", meta.fileNameBase)
    }

    @Test
    fun `downloadFromUrl blocks restricted platform cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = MediaStorageManager(context)
        val engine = MediaDownloadEngine(context, storage)

        val result = engine.downloadFromUrl(
            rawUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            outputFormat = DownloadOutputFormat.VIDEO,
            customTitle = null,
            saveToFileManager = false
        )

        assertNull(result)
        val state = engine.progressState.value
        assertTrue(state is DownloadProgressState.PolicyBlocked)
        assertEquals("YouTube", (state as DownloadProgressState.PolicyBlocked).platformName)
    }

    @Test
    fun `downloadFromUrl streams html embedded audio and persists item`() = runBlocking {
        val wavHeaderPlusData = ByteArray(1024) { idx -> (idx % 127).toByte() }.apply {
            "RIFF".toByteArray().copyInto(this, 0)
            "WAVE".toByteArray().copyInto(this, 8)
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/page") { ex ->
            val html = """<html><body><audio src="/files/sample_track.wav"></audio></body></html>""".toByteArray()
            ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            ex.sendResponseHeaders(200, html.size.toLong())
            ex.responseBody.use { it.write(html) }
        }
        server.createContext("/files/sample_track.wav") { ex ->
            ex.responseHeaders.add("Content-Type", "audio/wav")
            ex.sendResponseHeaders(200, wavHeaderPlusData.size.toLong())
            ex.responseBody.use { it.write(wavHeaderPlusData) }
        }
        server.start()

        try {
            val port = server.address.port
            val context = ApplicationProvider.getApplicationContext<Context>()
            val storage = MediaStorageManager(context)
            val engine = MediaDownloadEngine(context, storage)

            val downloaded = engine.downloadFromUrl(
                rawUrl = "http://127.0.0.1:$port/page",
                outputFormat = DownloadOutputFormat.AUDIO_ONLY,
                customTitle = "Studio Test Beat",
                saveToFileManager = false
            )

            assertNotNull(downloaded)
            assertEquals("Studio Test Beat", downloaded!!.title)
            assertEquals(MediaType.AUDIO, downloaded.mediaType)
            assertTrue(File(downloaded.localFilePath).exists())
            assertEquals(1024L, downloaded.fileSizeBytes)

            // Verify persisted across fresh engine instance
            val reloadedEngine = MediaDownloadEngine(context, storage)
            assertTrue(reloadedEngine.downloadedItems.value.any { it.id == downloaded.id })

            engine.deleteItem(downloaded.id)
        } finally {
            server.stop(0)
        }
    }
}
