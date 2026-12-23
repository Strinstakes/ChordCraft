package com.chordcraft.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.datastore.UserSettings
import com.chordcraft.app.domain.model.AnalysisSpeedMode
import com.chordcraft.app.domain.model.GuitarTuning
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    fun setDefaultCapo(capo: Int) {
        viewModelScope.launch { prefsRepo.setDefaultCapo(capo) }
    }

    fun setDefaultTuning(tuning: GuitarTuning) {
        viewModelScope.launch { prefsRepo.setDefaultTuning(tuning) }
    }

    fun setLeftHanded(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setLeftHanded(enabled) }
    }

    fun setUseFlats(useFlats: Boolean) {
        viewModelScope.launch { prefsRepo.setUseFlats(useFlats) }
    }

    fun setAnalysisSpeedMode(mode: AnalysisSpeedMode) {
        viewModelScope.launch { prefsRepo.setAnalysisSpeedMode(mode) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { prefsRepo.setDefaultPlaybackSpeed(speed) }
    }
}
