package com.example.app

import android.app.Application
import android.content.Context
import com.example.data.local.db.CutFrameDatabase
import com.example.data.media.MediaStorageManager
import com.example.data.preferences.UserPreferencesDataStore
import com.example.data.repository.PreferencesRepositoryImpl
import com.example.data.repository.ProjectRepositoryImpl
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.ProjectRepository
import com.example.domain.usecase.CreateProjectUseCase
import com.example.domain.usecase.DeleteProjectUseCase
import com.example.domain.usecase.DuplicateProjectUseCase
import com.example.domain.usecase.ObserveProjectsUseCase
import com.example.domain.usecase.RenameProjectUseCase
import com.example.engine.audio.SoundEffectGenerator
import com.example.engine.media.MediaDownloadEngine
import com.example.engine.rendering.Media3ExportEngine

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val database: CutFrameDatabase by lazy {
        CutFrameDatabase.getInstance(appContext)
    }

    private val preferencesDataStore: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext)
    }

    val mediaStorageManager: MediaStorageManager by lazy {
        MediaStorageManager(appContext)
    }

    val mediaDownloadEngine: MediaDownloadEngine by lazy {
        MediaDownloadEngine(appContext, mediaStorageManager)
    }

    val soundEffectGenerator: SoundEffectGenerator by lazy {
        SoundEffectGenerator(appContext)
    }

    val media3ExportEngine: Media3ExportEngine by lazy {
        Media3ExportEngine(appContext)
    }

    val projectRepository: ProjectRepository by lazy {
        ProjectRepositoryImpl(database.projectDao())
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepositoryImpl(preferencesDataStore)
    }

    val observeProjectsUseCase: ObserveProjectsUseCase by lazy {
        ObserveProjectsUseCase(projectRepository)
    }

    val createProjectUseCase: CreateProjectUseCase by lazy {
        CreateProjectUseCase(projectRepository)
    }

    val renameProjectUseCase: RenameProjectUseCase by lazy {
        RenameProjectUseCase(projectRepository)
    }

    val duplicateProjectUseCase: DuplicateProjectUseCase by lazy {
        DuplicateProjectUseCase(projectRepository)
    }

    val deleteProjectUseCase: DeleteProjectUseCase by lazy {
        DeleteProjectUseCase(projectRepository)
    }
}

class CutFrameApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
