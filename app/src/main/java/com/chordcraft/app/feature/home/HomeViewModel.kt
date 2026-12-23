package com.chordcraft.app.feature.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.datastore.UserSettings
import com.chordcraft.app.data.repository.SongRepository
import com.chordcraft.app.domain.model.AnalysisStage
import com.chordcraft.app.domain.model.SongAnalysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val songRepository: SongRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    val songs: StateFlow<List<SongAnalysis>> = songRepository.observeAllSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _analysisStage = MutableStateFlow<AnalysisStage>(AnalysisStage.Idle)
    val analysisStage: StateFlow<AnalysisStage> = _analysisStage.asStateFlow()

    private val _openPlayerEvents = MutableSharedFlow<String>()
    val openPlayerEvents = _openPlayerEvents.asSharedFlow()

    private var activeJob: Job? = null

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissTutorialHint() {
        viewModelScope.launch {
            prefsRepo.setTutorialHintDismissed(true)
        }
    }

    fun importLocalAudio(uri: Uri) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val mode = prefsRepo.settingsFlow.first().analysisSpeedMode
            songRepository.analyzeLocalUri(uri, mode).collect { stage ->
                _analysisStage.value = stage
                if (stage is AnalysisStage.Completed) {
                    _openPlayerEvents.emit(stage.songId)
                }
            }
        }
    }

    fun tryBuiltInDemo() {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val mode = prefsRepo.settingsFlow.first().analysisSpeedMode
            songRepository.generateAndAnalyzeDemoSong(mode).collect { stage ->
                _analysisStage.value = stage
                if (stage is AnalysisStage.Completed) {
                    _openPlayerEvents.emit(stage.songId)
                }
            }
        }
    }

    fun cancelAnalysis() {
        activeJob?.cancel()
        activeJob = null
        _analysisStage.value = AnalysisStage.Idle
    }

    fun dismissAnalysisBanner() {
        _analysisStage.value = AnalysisStage.Idle
    }

    fun deleteSong(songId: String) {
        viewModelScope.launch {
            songRepository.deleteSong(songId)
        }
    }
}
