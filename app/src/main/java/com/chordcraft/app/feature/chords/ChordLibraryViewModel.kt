package com.chordcraft.app.feature.chords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.audio.GuitarSynthesizer
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.guitar.GuitarVoicingEngine
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.GuitarVoicing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChordLibraryUiState(
    val selectedRoot: Int = 0,
    val selectedQuality: ChordQuality = ChordQuality.MAJOR,
    val capo: Int = 0,
    val tuning: GuitarTuning = GuitarTuning.STANDARD,
    val leftHanded: Boolean = false,
    val useFlats: Boolean = false,
    val voicings: List<GuitarVoicing> = emptyList()
)

@HiltViewModel
class ChordLibraryViewModel @Inject constructor(
    private val voicingEngine: GuitarVoicingEngine,
    private val guitarSynthesizer: GuitarSynthesizer,
    prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _root = MutableStateFlow(0)
    private val _quality = MutableStateFlow(ChordQuality.MAJOR)
    private val _capo = MutableStateFlow(0)
    private val _tuning = MutableStateFlow<GuitarTuning?>(null)

    val uiState: StateFlow<ChordLibraryUiState> = combine(
        _root,
        _quality,
        _capo,
        _tuning,
        prefsRepo.settingsFlow
    ) { root, quality, capo, overrideTuning, prefs ->
        val effectiveTuning = overrideTuning ?: prefs.defaultTuning
        val voicings = voicingEngine.getVoicingsForChord(
            concertRootIndex = root,
            quality = quality,
            capo = capo,
            tuning = effectiveTuning,
            useFlats = prefs.useFlats,
            maxResults = 6
        )
        ChordLibraryUiState(
            selectedRoot = root,
            selectedQuality = quality,
            capo = capo,
            tuning = effectiveTuning,
            leftHanded = prefs.leftHanded,
            useFlats = prefs.useFlats,
            voicings = voicings
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChordLibraryUiState())

    fun selectRoot(rootIndex: Int) {
        _root.value = rootIndex
    }

    fun selectQuality(quality: ChordQuality) {
        _quality.value = quality
    }

    fun setCapo(capo: Int) {
        _capo.value = capo.coerceIn(0, 12)
    }

    fun setTuning(tuning: GuitarTuning) {
        _tuning.value = tuning
    }

    fun playVoicing(voicing: GuitarVoicing) {
        viewModelScope.launch {
            guitarSynthesizer.playVoicing(voicing)
        }
    }
}
