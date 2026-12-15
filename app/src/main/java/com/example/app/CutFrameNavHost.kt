package com.example.app

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.model.MediaType
import com.example.feature.downloads.MediaDownloadScreen
import com.example.feature.downloads.MediaDownloadViewModel
import com.example.feature.editor.EditorScreen
import com.example.feature.editor.EditorViewModel
import com.example.feature.export.ExportScreen
import com.example.feature.export.ExportViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.media.MediaImportScreen
import com.example.feature.media.MediaImportViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel

sealed interface PendingSharePayload {
    data class SharedTextUrl(val url: String) : PendingSharePayload
    data class SharedMediaUri(val uri: Uri, val mediaType: MediaType) : PendingSharePayload
}

@Composable
fun CutFrameNavHost(
    container: AppContainer,
    pendingShare: PendingSharePayload? = null,
    onConsumePendingShare: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    LaunchedEffect(pendingShare) {
        when (pendingShare) {
            is PendingSharePayload.SharedTextUrl -> {
                navController.navigate(
                    MediaDownloadRoute(
                        projectId = null,
                        initialUrl = pendingShare.url
                    )
                ) {
                    launchSingleTop = true
                }
                onConsumePendingShare()
            }
            is PendingSharePayload.SharedMediaUri -> {
                navController.navigate(MediaImportRoute(projectId = null)) {
                    launchSingleTop = true
                }
                // MediaImportScreen or handled below via MediaDownload/Import
            }
            null -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = HomeRoute
    ) {
        composable<HomeRoute> {
            val viewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(
                    observeProjectsUseCase = container.observeProjectsUseCase,
                    createProjectUseCase = container.createProjectUseCase,
                    renameProjectUseCase = container.renameProjectUseCase,
                    duplicateProjectUseCase = container.duplicateProjectUseCase,
                    deleteProjectUseCase = container.deleteProjectUseCase,
                    preferencesRepository = container.preferencesRepository
                )
            )
            HomeScreen(
                viewModel = viewModel,
                onOpenEditor = { projectId ->
                    navController.navigate(EditorRoute(projectId))
                },
                onOpenMediaImport = {
                    navController.navigate(MediaImportRoute(projectId = null))
                },
                onOpenDownloader = {
                    navController.navigate(MediaDownloadRoute(projectId = null))
                },
                onOpenSettings = {
                    navController.navigate(SettingsRoute)
                }
            )
        }

        composable<MediaImportRoute> { backStackEntry ->
            val route: MediaImportRoute = backStackEntry.toRoute()
            val viewModel: MediaImportViewModel = viewModel(
                factory = MediaImportViewModel.Factory(
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    mediaStorageManager = container.mediaStorageManager
                )
            )
            LaunchedEffect(pendingShare) {
                if (pendingShare is PendingSharePayload.SharedMediaUri) {
                    viewModel.importUris(listOf(pendingShare.uri), pendingShare.mediaType)
                    onConsumePendingShare()
                }
            }
            MediaImportScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onOpenEditor = { returnedProjectId ->
                    val poppedToExisting = route.projectId == returnedProjectId &&
                        navController.popBackStack(EditorRoute(returnedProjectId), inclusive = false)
                    if (!poppedToExisting) {
                        navController.navigate(EditorRoute(returnedProjectId)) {
                            popUpTo<HomeRoute>()
                            launchSingleTop = true
                        }
                    }
                },
                onOpenDownloader = {
                    navController.navigate(MediaDownloadRoute(projectId = route.projectId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<MediaDownloadRoute> { backStackEntry ->
            val route: MediaDownloadRoute = backStackEntry.toRoute()
            val viewModel: MediaDownloadViewModel = viewModel(
                factory = MediaDownloadViewModel.Factory(
                    projectId = route.projectId,
                    initialUrl = route.initialUrl,
                    mediaDownloadEngine = container.mediaDownloadEngine,
                    mediaStorageManager = container.mediaStorageManager,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository
                )
            )
            MediaDownloadScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onOpenEditor = { returnedProjectId ->
                    val poppedToExisting = route.projectId == returnedProjectId &&
                        navController.popBackStack(EditorRoute(returnedProjectId), inclusive = false)
                    if (!poppedToExisting) {
                        navController.navigate(EditorRoute(returnedProjectId)) {
                            popUpTo<HomeRoute>()
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable<EditorRoute> { backStackEntry ->
            val route: EditorRoute = backStackEntry.toRoute()
            val viewModel: EditorViewModel = viewModel(
                factory = EditorViewModel.Factory(
                    appContext = container.appContext,
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    mediaStorageManager = container.mediaStorageManager,
                    soundEffectGenerator = container.soundEffectGenerator
                )
            )
            EditorScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onAddMedia = { projectId ->
                    navController.navigate(MediaImportRoute(projectId = projectId))
                },
                onOpenExport = { projectId ->
                    navController.navigate(ExportRoute(projectId = projectId))
                }
            )
        }

        composable<ExportRoute> { backStackEntry ->
            val route: ExportRoute = backStackEntry.toRoute()
            val viewModel: ExportViewModel = viewModel(
                factory = ExportViewModel.Factory(
                    appContext = container.appContext,
                    projectId = route.projectId,
                    projectRepository = container.projectRepository,
                    preferencesRepository = container.preferencesRepository,
                    exportEngine = container.media3ExportEngine
                )
            )
            ExportScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<SettingsRoute> {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    preferencesRepository = container.preferencesRepository
                )
            )
            SettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
