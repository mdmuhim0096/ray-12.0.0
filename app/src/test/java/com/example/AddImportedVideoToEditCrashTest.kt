package com.example

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.designsystem.CutFrameTheme
import com.example.core.model.MediaType
import com.example.data.local.db.CutFrameDatabase
import com.example.data.media.MediaStorageManager
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.PreferencesRepositoryImpl
import com.example.data.repository.ProjectRepositoryImpl
import com.example.domain.model.MediaAsset
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.VideoClipItem
import com.example.engine.audio.SoundEffectGenerator
import com.example.engine.media.DownloadedMediaItem
import com.example.engine.media.MediaDownloadEngine
import com.example.engine.video.TimelinePlaybackEngine
import com.example.feature.downloads.MediaDownloadEvent
import com.example.feature.downloads.MediaDownloadViewModel
import com.example.feature.editor.EditorScreen
import com.example.feature.editor.EditorViewModel
import com.example.feature.media.MediaImportEvent
import com.example.feature.media.MediaImportViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddImportedVideoToEditCrashTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `inflate ray_texture_player_view with Theme_CutFrame succeeds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.setTheme(R.style.Theme_CutFrame)
        val view = LayoutInflater.from(context).inflate(R.layout.ray_texture_player_view, null, false)
        assertTrue(view is PlayerView)
    }

    @Test
    fun `compose EditorScreen after adding imported video clip and adding second clip succeeds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.setTheme(R.style.Theme_CutFrame)
        val db = Room.inMemoryDatabaseBuilder(context, CutFrameDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val projectRepo = ProjectRepositoryImpl(db.projectDao())
        val prefsRepo = PreferencesRepositoryImpl(UserPreferencesDataStore(context))
        val storage = MediaStorageManager(context)
        val sfx = SoundEffectGenerator(context)

        val tempVideo = File(context.filesDir, "sample_test_video.mp4").apply {
            writeBytes(ByteArray(2048) { 1 })
        }
        val missingVideo = File(context.filesDir, "deleted_missing_video.mp4").apply { delete() }

        val vm = MediaImportViewModel(
            projectId = null,
            projectRepository = projectRepo,
            preferencesRepository = prefsRepo,
            mediaStorageManager = storage
        )

        var openedId: String? = null
        var lastMessage: String? = null
        runBlocking {
            val collectJob = launch(start = CoroutineStart.UNDISPATCHED) {
                vm.events.collect { event ->
                    when (event) {
                        is MediaImportEvent.OpenEditor -> openedId = event.projectId
                        is MediaImportEvent.ShowMessage -> lastMessage = event.message
                    }
                }
            }
            // Staging a missing file should emit a message instead of crashing or staging bad data
            vm.stageFromLibrary(
                MediaAsset(
                    id = "missing_1",
                    projectId = "old_proj",
                    uriString = Uri.fromFile(missingVideo).toString(),
                    displayName = "deleted.mp4",
                    mediaType = MediaType.VIDEO,
                    mimeType = "video/mp4",
                    durationMillis = 5000L,
                    width = 1920,
                    height = 1080,
                    fileSizeBytes = 1024L,
                    thumbnailPath = null,
                    addedAtMillis = System.currentTimeMillis()
                )
            )
            val msgDeadline = System.currentTimeMillis() + 2000L
            while (lastMessage == null && System.currentTimeMillis() < msgDeadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(15L)
            }
            assertTrue(lastMessage?.contains("no longer available", ignoreCase = true) == true)

            // Valid imported library asset, tapped twice (dedup + double-tap confirm guard)
            val libAsset = MediaAsset(
                id = "lib_1",
                projectId = "old_proj",
                uriString = Uri.fromFile(tempVideo).toString(),
                displayName = "imported_clip.mp4",
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                durationMillis = 8000L,
                width = 1920,
                height = 1080,
                fileSizeBytes = tempVideo.length(),
                thumbnailPath = null,
                addedAtMillis = System.currentTimeMillis()
            )
            vm.stageFromLibrary(libAsset)
            vm.stageFromLibrary(libAsset)
            vm.confirmImportAndOpenEditor()
            vm.confirmImportAndOpenEditor()

            val deadline = System.currentTimeMillis() + 5000L
            while (openedId == null && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(25L)
            }
            collectJob.cancel()
        }
        assertNotNull("Expected OpenEditor event", openedId)

        val editorVm = EditorViewModel(
            appContext = context,
            projectId = openedId!!,
            projectRepository = projectRepo,
            preferencesRepository = prefsRepo,
            mediaStorageManager = storage,
            soundEffectGenerator = sfx
        )

        composeRule.setContent {
            CutFrameTheme {
                EditorScreen(
                    viewModel = editorVm,
                    onNavigateBack = {},
                    onAddMedia = {},
                    onOpenExport = {}
                )
            }
        }
        composeRule.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        assertEquals(1, editorVm.uiState.value.timeline.videoClips.size)

        // Add another imported clip into the already-open project
        val addVm = MediaImportViewModel(
            projectId = openedId,
            projectRepository = projectRepo,
            preferencesRepository = prefsRepo,
            mediaStorageManager = storage
        )
        var addedToExistingId: String? = null
        runBlocking {
            val collectJob = launch(start = CoroutineStart.UNDISPATCHED) {
                addVm.events.collect { event ->
                    if (event is MediaImportEvent.OpenEditor) addedToExistingId = event.projectId
                }
            }
            addVm.stageFromLibrary(
                MediaAsset(
                    id = "lib_2",
                    projectId = "other_proj",
                    uriString = Uri.fromFile(tempVideo).toString(),
                    displayName = "second_clip.mp4",
                    mediaType = MediaType.VIDEO,
                    mimeType = "video/mp4",
                    durationMillis = 4000L,
                    width = 1280,
                    height = 720,
                    fileSizeBytes = tempVideo.length(),
                    thumbnailPath = null,
                    addedAtMillis = System.currentTimeMillis()
                )
            )
            addVm.confirmImportAndOpenEditor()
            val deadline = System.currentTimeMillis() + 5000L
            while (addedToExistingId == null && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(25L)
            }
            collectJob.cancel()
        }
        assertEquals(openedId, addedToExistingId)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()
        assertEquals(2, editorVm.uiState.value.timeline.videoClips.size)
        db.close()
    }

    @Test
    fun `download editInStudio recovers cleanly when route projectId does not exist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CutFrameDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val projectRepo = ProjectRepositoryImpl(db.projectDao())
        val prefsRepo = PreferencesRepositoryImpl(UserPreferencesDataStore(context))
        val storage = MediaStorageManager(context)
        val downloadEngine = MediaDownloadEngine(context, storage)

        val downloadedFile = File(context.filesDir, "downloaded_sample.mp4").apply {
            writeBytes(ByteArray(2048) { 2 })
        }

        val vm = MediaDownloadViewModel(
            projectId = "non_existent_project_id",
            initialUrl = null,
            mediaDownloadEngine = downloadEngine,
            mediaStorageManager = storage,
            projectRepository = projectRepo,
            preferencesRepository = prefsRepo
        )

        var openedId: String? = null
        var errorMsg: String? = null
        runBlocking {
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                vm.events.collect { event ->
                    when (event) {
                        is MediaDownloadEvent.OpenEditor -> openedId = event.projectId
                        is MediaDownloadEvent.ShowMessage -> errorMsg = event.message
                    }
                }
            }
            vm.editInStudio(
                DownloadedMediaItem(
                    id = "dl_1",
                    title = "Downloaded Clip",
                    sourceUrl = "https://example.com/clip.mp4",
                    localFilePath = downloadedFile.absolutePath,
                    localUriString = Uri.fromFile(downloadedFile).toString(),
                    mediaType = MediaType.VIDEO,
                    mimeType = "video/mp4",
                    durationMillis = 5000L,
                    fileSizeBytes = downloadedFile.length(),
                    thumbnailPath = null,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            val deadline = System.currentTimeMillis() + 5000L
            while (openedId == null && errorMsg == null && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(25L)
            }
            job.cancel()
        }
        assertNotNull("Expected OpenEditor fallback instead of FK crash; error=$errorMsg", openedId)
        db.close()
    }

    @Test
    fun `TimelinePlaybackEngine safely handles invalid URIs, out-of-bounds seeks, and released calls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val engine = TimelinePlaybackEngine(context, scope)

        val clip = VideoClipItem(
            id = "clip_bad",
            assetId = "asset_bad",
            sourceUri = "",
            displayName = "bad.mp4",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 5000L,
            trimStartMs = 0L,
            trimEndMs = 5000L
        )
        engine.syncTimeline(TimelineProjectData(videoClips = listOf(clip)))
        engine.seekTo(2500L)
        engine.play()
        engine.stepFrame(true)
        engine.pause()
        engine.release()
        // Calling operations after release must not throw
        engine.seekTo(1000L)
        engine.pause()
        scope.cancel()
    }
}
