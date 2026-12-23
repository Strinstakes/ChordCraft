package com.chordcraft.app.feature.player

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chordcraft.app.core.audio.GuitarSynthesizer
import com.chordcraft.app.core.datastore.UserPreferencesRepository
import com.chordcraft.app.core.guitar.GuitarVoicingEngine
import com.chordcraft.app.core.player.ChordPlaybackController
import com.chordcraft.app.core.player.PlaybackState
import com.chordcraft.app.data.repository.SongRepository
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.DetectedChord
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.GuitarVoicing
import com.chordcraft.app.domain.model.PlayerGuitarConfig
import com.chordcraft.app.domain.model.SongAnalysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class PlayerUiState(
    val song: SongAnalysis? = null,
    val playback: PlaybackState = PlaybackState(),
    val config: PlayerGuitarConfig = PlayerGuitarConfig(),
    val currentChordIndex: Int = -1,
    val currentChord: DetectedChord? = null,
    val nextChord: DetectedChord? = null,
    val currentVoicings: List<GuitarVoicing> = emptyList(),
    val selectedVoicingIndex: Int = 0,
    val nextVoicing: GuitarVoicing? = null,
    val editingChord: DetectedChord? = null
) {
    val activeVoicing: GuitarVoicing?
        get() = currentVoicings.getOrNull(selectedVoicingIndex.coerceIn(0, (currentVoicings.size - 1).coerceAtLeast(0)))
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val songRepository: SongRepository,
    private val playbackController: ChordPlaybackController,
    private val voicingEngine: GuitarVoicingEngine,
    private val guitarSynthesizer: GuitarSynthesizer,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val songId: String = checkNotNull(savedStateHandle["songId"])

    private val _config = MutableStateFlow(PlayerGuitarConfig())
    private val _selectedVoicingIndex = MutableStateFlow(0)
    private val _editingChord = MutableStateFlow<DetectedChord?>(null)
    private var lastLoadedUri: String? = null
    private var lastChordId: String? = null

    val uiState: StateFlow<PlayerUiState> = combine(
        songRepository.observeSong(songId),
        playbackController.state,
        _config,
        _selectedVoicingIndex,
        _editingChord
    ) { song, playback, config, voicingIdx, editingChord ->
        if (song == null) {
            return@combine PlayerUiState(playback = playback, config = config)
        }

        val chords = song.chords
        val activeIdx = findChordIndexBinary(playback.positionMs, chords)
        val rawCurrent = chords.getOrNull(activeIdx)
        val rawNext = chords.getOrNull(activeIdx + 1)

        if (rawCurrent?.id != lastChordId) {
            lastChordId = rawCurrent?.id
            _selectedVoicingIndex.value = 0
        }

        val currentTransposed = rawCurrent?.transposed(config.transposeSemitones)
        val nextTransposed = rawNext?.transposed(config.transposeSemitones)

        val currentVoicings = if (currentTransposed != null) {
            voicingEngine.getVoicingsForChord(
                concertRootIndex = currentTransposed.rootIndex,
                quality = currentTransposed.quality,
                capo = config.capo,
                tuning = config.tuning,
                useFlats = config.useFlats
            )
        } else {
            emptyList()
        }

        val nextVoicing = if (nextTransposed != null) {
            voicingEngine.getVoicingsForChord(
                concertRootIndex = nextTransposed.rootIndex,
                quality = nextTransposed.quality,
                capo = config.capo,
                tuning = config.tuning,
                useFlats = config.useFlats,
                previousVoicing = currentVoicings.getOrNull(voicingIdx.coerceIn(0, (currentVoicings.size - 1).coerceAtLeast(0)))
            ).firstOrNull()
        } else {
            null
        }

        PlayerUiState(
            song = song,
            playback = playback,
            config = config,
            currentChordIndex = activeIdx,
            currentChord = currentTransposed,
            nextChord = nextTransposed,
            currentVoicings = currentVoicings,
            selectedVoicingIndex = voicingIdx,
            nextVoicing = nextVoicing,
            editingChord = editingChord
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerUiState())

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.settingsFlow.first()
            _config.value = PlayerGuitarConfig(
                capo = prefs.defaultCapo,
                tuning = prefs.defaultTuning,
                leftHanded = prefs.leftHanded,
                useFlats = prefs.useFlats,
                playbackSpeed = prefs.defaultPlaybackSpeed
            )
            playbackController.setPlaybackSpeed(prefs.defaultPlaybackSpeed)

            val song = songRepository.getSong(songId) ?: return@launch
            val playableUri = resolvePlayableUri(song)
            if (playableUri != lastLoadedUri) {
                lastLoadedUri = playableUri
                playbackController.load(playableUri, startPositionMs = song.lastPositionMs, autoPlay = false)
            }
        }
    }

    private fun resolvePlayableUri(song: SongAnalysis): String {
        val cached = song.cachedAudioPath?.let { File(it) }
        return if (cached != null && cached.exists()) {
            Uri.fromFile(cached).toString()
        } else {
            song.sourceUri
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun seekTo(ms: Long) = playbackController.seekTo(ms)

    fun seekBy(deltaMs: Long) = playbackController.seekBy(deltaMs)

    fun setPlaybackSpeed(speed: Float) {
        playbackController.setPlaybackSpeed(speed)
        _config.update { it.copy(playbackSpeed = speed) }
    }

    fun setCapo(capo: Int) {
        _config.update { it.copy(capo = capo.coerceIn(0, 12)) }
        _selectedVoicingIndex.value = 0
    }

    fun setTranspose(semitones: Int) {
        _config.update { it.copy(transposeSemitones = semitones.coerceIn(-11, 11)) }
        _selectedVoicingIndex.value = 0
    }

    fun setTuning(tuning: GuitarTuning) {
        _config.update { it.copy(tuning = tuning) }
        _selectedVoicingIndex.value = 0
    }

    fun toggleLeftHanded() {
        _config.update { it.copy(leftHanded = !it.leftHanded) }
    }

    fun toggleUseFlats() {
        _config.update { it.copy(useFlats = !it.useFlats) }
    }

    fun cycleVoicing(delta: Int) {
        val size = uiState.value.currentVoicings.size
        if (size <= 1) return
        _selectedVoicingIndex.update { ((it + delta) % size + size) % size }
    }

    fun previewActiveVoicing() {
        val voicing = uiState.value.activeVoicing ?: return
        viewModelScope.launch {
            guitarSynthesizer.playVoicing(voicing)
        }
    }

    fun setLoopStartToCurrent() {
        val pos = playbackController.state.value.positionMs
        val currentEnd = playbackController.state.value.loopEndMs
        playbackController.setLoopRange(pos, currentEnd)
    }

    fun setLoopEndToCurrent() {
        val pos = playbackController.state.value.positionMs
        val currentStart = playbackController.state.value.loopStartMs ?: 0L
        playbackController.setLoopRange(currentStart, pos)
    }

    fun clearLoop() = playbackController.clearLoop()

    fun openChordEditor(chord: DetectedChord) {
        // Find raw un-transposed chord from song
        val raw = uiState.value.song?.chords?.firstOrNull { it.id == chord.id } ?: chord
        _editingChord.value = raw
    }

    fun closeChordEditor() {
        _editingChord.value = null
    }

    fun saveChordCorrection(
        chordId: String,
        newRootIndex: Int,
        newQuality: ChordQuality,
        newBassIndex: Int?
    ) {
        viewModelScope.launch {
            songRepository.updateChordCorrection(songId, chordId, newRootIndex, newQuality, newBassIndex)
            _editingChord.value = null
        }
    }

    fun buildExportText(): String? {
        val s = uiState.value.song ?: return null
        return voicingEngine.exportChordSheet(s, uiState.value.config)
    }

    override fun onCleared() {
        super.onCleared()
        val pos = playbackController.state.value.positionMs
        viewModelScope.launch {
            songRepository.updateLastPosition(songId, pos)
        }
        playbackController.pause()
    }

    companion object {
        fun findChordIndexBinary(positionMs: Long, chords: List<DetectedChord>): Int {
            if (chords.isEmpty()) return -1
            var lo = 0
            var hi = chords.lastIndex
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val c = chords[mid]
                when {
                    positionMs < c.startMs -> hi = mid - 1
                    positionMs >= c.endMs -> lo = mid + 1
                    else -> return mid
                }
            }
            return (lo - 1).coerceIn(0, chords.lastIndex)
        }
    }
}
