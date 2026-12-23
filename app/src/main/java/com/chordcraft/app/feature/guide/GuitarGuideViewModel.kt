package com.chordcraft.app.feature.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.audio.GuitarSynthesizer
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.guitar.GuitarVoicingEngine
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.GuitarVoicing
import com.chordcraft.app.domain.model.PitchClass
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class GuideTrack {
    BASICS,
    ADVANCED
}

data class GuitarGuideUiState(
    val track: GuideTrack = GuideTrack.BASICS,
    val leftHanded: Boolean = false,
    val useFlats: Boolean = false,
    val activeStringIndex: Int? = null,
    val beginnerChords: List<GuitarVoicing> = emptyList(),
    val advancedChords: List<GuitarVoicing> = emptyList()
)

@HiltViewModel
class GuitarGuideViewModel @Inject constructor(
    private val voicingEngine: GuitarVoicingEngine,
    private val guitarSynthesizer: GuitarSynthesizer,
    prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val _track = MutableStateFlow(GuideTrack.BASICS)
    private val _activeStringIndex = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<GuitarGuideUiState> = combine(
        _track,
        _activeStringIndex,
        prefsRepo.settingsFlow
    ) { track, activeString, prefs ->
        val basicsSpecs = listOf(
            PitchClass.E to ChordQuality.MINOR,
            PitchClass.A to ChordQuality.MINOR,
            PitchClass.C to ChordQuality.MAJOR,
            PitchClass.G to ChordQuality.MAJOR,
            PitchClass.D to ChordQuality.MAJOR,
            PitchClass.E to ChordQuality.MAJOR,
            PitchClass.A to ChordQuality.MAJOR,
            PitchClass.D to ChordQuality.MINOR
        )
        val advSpecs = listOf(
            PitchClass.F to ChordQuality.MAJOR,       // E-shape Barre
            PitchClass.B to ChordQuality.MINOR,       // A-shape Barre
            PitchClass.G to ChordQuality.MAJOR7,      // Jazz / indie color
            PitchClass.A to ChordQuality.MINOR7,      // Soul / pop color
            PitchClass.D to ChordQuality.SUS4,        // Tension & release
            PitchClass.C to ChordQuality.ADD9         // Modern acoustic pop
        )

        val beginnerVoicings = basicsSpecs.mapNotNull { (root, q) ->
            voicingEngine.getVoicingsForChord(
                concertRootIndex = root.index,
                quality = q,
                tuning = GuitarTuning.STANDARD,
                useFlats = prefs.useFlats,
                maxResults = 1
            ).firstOrNull()
        }

        val advancedVoicings = advSpecs.mapNotNull { (root, q) ->
            voicingEngine.getVoicingsForChord(
                concertRootIndex = root.index,
                quality = q,
                tuning = GuitarTuning.STANDARD,
                useFlats = prefs.useFlats,
                maxResults = 1
            ).firstOrNull()
        }

        GuitarGuideUiState(
            track = track,
            leftHanded = prefs.leftHanded,
            useFlats = prefs.useFlats,
            activeStringIndex = activeString,
            beginnerChords = beginnerVoicings,
            advancedChords = advancedVoicings
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GuitarGuideUiState())

    fun selectTrack(track: GuideTrack) {
        _track.value = track
    }

    fun playOpenString(stringIndex: Int) {
        val midi = GuitarTuning.STANDARD.openMidiNotes.getOrNull(stringIndex) ?: return
        _activeStringIndex.value = stringIndex
        viewModelScope.launch {
            guitarSynthesizer.playMidiNotes(listOf(midi), durationSec = 1.4f)
            if (_activeStringIndex.value == stringIndex) {
                _activeStringIndex.value = null
            }
        }
    }

    fun playChord(voicing: GuitarVoicing) {
        viewModelScope.launch {
            guitarSynthesizer.playVoicing(voicing)
        }
    }
}
