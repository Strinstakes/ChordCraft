package com.chordcraft.app

import com.chordcraft.app.core.guitar.GuitarVoicingEngine
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.DetectedChord
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.PitchClass
import com.chordcraft.app.feature.player.PlayerViewModel
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GuitarVoicingEngineTest {

    private val engine = GuitarVoicingEngine()

    @Test
    fun capoTransformsConcertAChordToGShape() {
        // Concert A (index 9) with Capo 2 => physical G shape (index 7)
        val voicings = engine.getVoicingsForChord(
            concertRootIndex = PitchClass.A.index,
            quality = ChordQuality.MAJOR,
            capo = 2,
            tuning = GuitarTuning.STANDARD
        )
        assertThat(voicings).isNotEmpty()
        val top = voicings.first()
        assertThat(top.chordSymbol).isEqualTo("G")
        assertThat(top.capo).isEqualTo(2)
        // Sounding MIDI notes must contain A (9), C# (1), E (4)
        val soundingPcs = top.soundingMidiNotes().map { it % 12 }.toSet()
        assertThat(soundingPcs).containsExactly(PitchClass.A.index, PitchClass.C_SHARP.index, PitchClass.E.index)
    }

    @Test
    fun algorithmicSolverGeneratesPlayableDropDAndDadgadVoicings() {
        val dropD = engine.getVoicingsForChord(
            concertRootIndex = PitchClass.D.index,
            quality = ChordQuality.MAJOR,
            tuning = GuitarTuning.DROP_D
        )
        assertThat(dropD).isNotEmpty()
        assertThat(dropD.first().frets.first()).isEqualTo(0) // Low D open string

        val dadgad = engine.getVoicingsForChord(
            concertRootIndex = PitchClass.D.index,
            quality = ChordQuality.SUS4,
            tuning = GuitarTuning.DADGAD
        )
        assertThat(dadgad).isNotEmpty()
    }

    @Test
    fun binarySearchFindsActiveChordQuickly() {
        val chords = listOf(
            DetectedChord("1", 0L, 2000L, PitchClass.G.index, ChordQuality.MAJOR, confidence = 0.9f),
            DetectedChord("2", 2000L, 4000L, PitchClass.D.index, ChordQuality.MAJOR, confidence = 0.9f),
            DetectedChord("3", 4000L, 6500L, PitchClass.E.index, ChordQuality.MINOR, confidence = 0.9f)
        )
        assertThat(PlayerViewModel.findChordIndexBinary(500L, chords)).isEqualTo(0)
        assertThat(PlayerViewModel.findChordIndexBinary(2000L, chords)).isEqualTo(1)
        assertThat(PlayerViewModel.findChordIndexBinary(5999L, chords)).isEqualTo(2)
    }

    @Test
    fun pitchClassTransposeWrapsAroundOctaveCleanly() {
        assertThat(PitchClass.G.transpose(2)).isEqualTo(PitchClass.A)
        assertThat(PitchClass.B.transpose(1)).isEqualTo(PitchClass.C)
        assertThat(PitchClass.C.transpose(-1)).isEqualTo(PitchClass.B)
        assertThat(PitchClass.A_SHARP.displayName(useFlats = true)).isEqualTo("Bb")
    }
}
