package com.chordcraft.app.feature.online

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.network.OnlineAudioRepository
import com.chordcraft.app.data.repository.SongRepository
import com.chordcraft.app.domain.model.AnalysisStage
import com.chordcraft.app.domain.model.PublicSongItem
import com.chordcraft.app.domain.model.SongSourceType
import com.chordcraft.app.domain.model.SourceValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnlineUiState(
    val searchQuery: String = "acoustic guitar",
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val results: List<PublicSongItem> = emptyList(),
    val selectedItem: PublicSongItem? = null,
    val isLoadingTracks: Boolean = false,
    val itemTracks: List<Pair<String, String>> = emptyList(),
    val directUrlInput: String = "",
    val isValidatingUrl: Boolean = false,
    val urlValidation: SourceValidation? = null,
    val analysisStage: AnalysisStage = AnalysisStage.Idle
)

@HiltViewModel
class OnlineViewModel @Inject constructor(
    private val onlineRepo: OnlineAudioRepository,
    private val songRepo: SongRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnlineUiState())
    val uiState: StateFlow<OnlineUiState> = _uiState.asStateFlow()

    private val _openPlayerEvents = MutableSharedFlow<String>()
    val openPlayerEvents = _openPlayerEvents.asSharedFlow()

    private var analyzeJob: Job? = null

    init {
        searchPublicSongs("acoustic guitar")
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun searchPublicSongs(queryOverride: String? = null) {
        val q = (queryOverride ?: _uiState.value.searchQuery).trim()
        _uiState.update { it.copy(searchQuery = q, isSearching = true, searchError = null) }
        viewModelScope.launch {
            onlineRepo.searchPublicSongs(q)
                .onSuccess { items ->
                    _uiState.update { it.copy(isSearching = false, results = items) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchError = err.localizedMessage ?: "Search failed. Check internet connection."
                        )
                    }
                }
        }
    }

    fun selectArchiveItem(item: PublicSongItem) {
        _uiState.update {
            it.copy(selectedItem = item, isLoadingTracks = true, itemTracks = emptyList())
        }
        viewModelScope.launch {
            onlineRepo.resolveArchiveAudioTracks(item.id)
                .onSuccess { tracks ->
                    _uiState.update { it.copy(isLoadingTracks = false, itemTracks = tracks) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingTracks = false, itemTracks = emptyList()) }
                }
        }
    }

    fun clearSelectedItem() {
        _uiState.update { it.copy(selectedItem = null, itemTracks = emptyList()) }
    }

    fun updateDirectUrl(url: String) {
        _uiState.update { it.copy(directUrlInput = url, urlValidation = null) }
    }

    fun validateDirectUrl() {
        val url = _uiState.value.directUrlInput
        _uiState.update { it.copy(isValidatingUrl = true, urlValidation = null) }
        viewModelScope.launch {
            val validation = onlineRepo.validateAudioUrl(url)
            _uiState.update { it.copy(isValidatingUrl = false, urlValidation = validation) }
        }
    }

    fun analyzeOnlineTrack(
        url: String,
        title: String,
        artist: String,
        sourceType: SongSourceType
    ) {
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            val mode = prefsRepo.settingsFlow.first().analysisSpeedMode
            songRepo.analyzeOnlineUrl(
                url = url,
                title = title,
                artist = artist,
                sourceType = sourceType,
                speedMode = mode
            ).collect { stage ->
                _uiState.update { it.copy(analysisStage = stage) }
                if (stage is AnalysisStage.Completed) {
                    _uiState.update { it.copy(selectedItem = null, analysisStage = AnalysisStage.Idle) }
                    _openPlayerEvents.emit(stage.songId)
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(analysisStage = AnalysisStage.Idle) }
    }
}
