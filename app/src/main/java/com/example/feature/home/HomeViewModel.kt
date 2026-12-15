package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AspectRatioPreset
import com.example.core.model.ProjectSortOrder
import com.example.core.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.domain.model.VideoProject
import com.example.domain.repository.PreferencesRepository
import com.example.domain.usecase.CreateProjectUseCase
import com.example.domain.usecase.DeleteProjectUseCase
import com.example.domain.usecase.DuplicateProjectUseCase
import com.example.domain.usecase.ObserveProjectsUseCase
import com.example.domain.usecase.RenameProjectUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeDialogState {
    data object Hidden : HomeDialogState
    data class CreateProject(
        val initialAspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16
    ) : HomeDialogState

    data class RenameProject(val project: VideoProject) : HomeDialogState
    data class DeleteProject(val project: VideoProject) : HomeDialogState
}

data class HomeUiState(
    val projects: List<VideoProject> = emptyList(),
    val searchQuery: String = "",
    val sortOrder: ProjectSortOrder = ProjectSortOrder.MODIFIED_DESC,
    val preferences: UserPreferences = UserPreferences(),
    val dialogState: HomeDialogState = HomeDialogState.Hidden,
    val isLoading: Boolean = true
)

sealed interface HomeEvent {
    data class OpenEditor(val projectId: String) : HomeEvent
    data class ShowMessage(val message: String) : HomeEvent
}

class HomeViewModel(
    private val observeProjectsUseCase: ObserveProjectsUseCase,
    private val createProjectUseCase: CreateProjectUseCase,
    private val renameProjectUseCase: RenameProjectUseCase,
    private val duplicateProjectUseCase: DuplicateProjectUseCase,
    private val deleteProjectUseCase: DeleteProjectUseCase,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val dialogState = MutableStateFlow<HomeDialogState>(HomeDialogState.Hidden)

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filteredProjects = combine(
        searchQuery,
        preferencesRepository.userPreferences
    ) { query, prefs ->
        query to prefs.projectSortOrder
    }.flatMapLatest { (query, sortOrder) ->
        observeProjectsUseCase(query = query, sortOrder = sortOrder)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        filteredProjects,
        searchQuery,
        preferencesRepository.userPreferences,
        dialogState
    ) { projects, query, prefs, dialog ->
        HomeUiState(
            projects = projects,
            searchQuery = query,
            sortOrder = prefs.projectSortOrder,
            preferences = prefs,
            dialogState = dialog,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onSortOrderSelected(sortOrder: ProjectSortOrder) {
        viewModelScope.launch {
            preferencesRepository.setProjectSortOrder(sortOrder)
        }
    }

    fun onToggleThemeQuick() {
        viewModelScope.launch {
            val current = uiState.value.preferences.themeMode
            val next = if (current == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
            preferencesRepository.setThemeMode(next)
        }
    }

    fun showCreateDialog(aspectRatio: AspectRatioPreset = uiState.value.preferences.defaultAspectRatio) {
        dialogState.value = HomeDialogState.CreateProject(aspectRatio)
    }

    fun showRenameDialog(project: VideoProject) {
        dialogState.value = HomeDialogState.RenameProject(project)
    }

    fun showDeleteDialog(project: VideoProject) {
        dialogState.value = HomeDialogState.DeleteProject(project)
    }

    fun dismissDialog() {
        dialogState.value = HomeDialogState.Hidden
    }

    fun createProject(name: String, aspectRatio: AspectRatioPreset) {
        viewModelScope.launch {
            dialogState.value = HomeDialogState.Hidden
            val project = createProjectUseCase(name = name, aspectRatio = aspectRatio)
            _events.emit(HomeEvent.OpenEditor(project.id))
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            dialogState.value = HomeDialogState.Hidden
            renameProjectUseCase(projectId, newName)
            _events.emit(HomeEvent.ShowMessage("Project renamed"))
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val duplicated = duplicateProjectUseCase(projectId)
            if (duplicated != null) {
                _events.emit(HomeEvent.ShowMessage("Duplicated \"${duplicated.name}\""))
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            dialogState.value = HomeDialogState.Hidden
            deleteProjectUseCase(projectId)
            _events.emit(HomeEvent.ShowMessage("Project deleted"))
        }
    }

    class Factory(
        private val observeProjectsUseCase: ObserveProjectsUseCase,
        private val createProjectUseCase: CreateProjectUseCase,
        private val renameProjectUseCase: RenameProjectUseCase,
        private val duplicateProjectUseCase: DuplicateProjectUseCase,
        private val deleteProjectUseCase: DeleteProjectUseCase,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                observeProjectsUseCase = observeProjectsUseCase,
                createProjectUseCase = createProjectUseCase,
                renameProjectUseCase = renameProjectUseCase,
                duplicateProjectUseCase = duplicateProjectUseCase,
                deleteProjectUseCase = deleteProjectUseCase,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
