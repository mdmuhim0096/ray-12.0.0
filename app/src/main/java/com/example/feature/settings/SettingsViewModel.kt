package com.example.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.ResolutionPreset
import com.example.core.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<UserPreferences> = preferencesRepository.userPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultAspectRatio(ratio: AspectRatioPreset) {
        viewModelScope.launch { preferencesRepository.setDefaultAspectRatio(ratio) }
    }

    fun setDefaultResolution(resolution: ResolutionPreset) {
        viewModelScope.launch { preferencesRepository.setDefaultResolution(resolution) }
    }

    fun setDefaultFrameRate(fps: FrameRatePreset) {
        viewModelScope.launch { preferencesRepository.setDefaultFrameRate(fps) }
    }

    fun setAutoSaveEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSaveEnabled(enabled) }
    }

    fun setTimelineSnappingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setTimelineSnappingEnabled(enabled) }
    }

    class Factory(
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferencesRepository) as T
        }
    }
}
