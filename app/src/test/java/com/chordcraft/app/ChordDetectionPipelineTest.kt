package com.chordcraft.app

import com.chordcraft.app.core.audio.GuitarSynthesizer
import com.chordcraft.app.core.audio.WavParser
import com.chordcraft.app.core.dsp.ChordRecognizer
import com.chordcraft.app.core.dsp.ChromagramExtractor
import com.chordcraft.app.core.dsp.TempoAndKeyTracker
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.PitchClass
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class ChordDetectionPipelineTest {

    private val synth = GuitarSynthesizer()
    private val chromaExtractor = ChromagramExtractor()
    private val tempoAndKeyTracker = TempoAndKeyTracker()
    private val chordRecognizer = ChordRecognizer()

    @Test
    fun detectsSynthesizedGuitarProgressionAccurately() {
        val sampleRate = GuitarSynthesizer.SAMPLE_RATE
        val chordDurationSec = 2.5f

        val gNotes = listOf(43, 47, 50, 55, 59, 67)
        val dNotes = listOf(50, 57, 62, 66)
        val emNotes = listOf(40, 47, 52, 55, 59, 64)
        val cNotes = listOf(48, 52, 55, 60, 64)

        val segments = listOf(gNotes, dNotes, emNotes, cNotes)
        val totalSamples = (segments.size * chordDurationSec * sampleRate).toInt()
        val audio = FloatArray(totalSamples)

        segments.forEachIndexed { idx, notes ->
            val strum = synth.synthesizeStrum(notes, chordDurationSec, strumDelayMs = 18f)
            val offset = (idx * chordDurationSec * sampleRate).toInt()
            for (i in strum.indices) {
                if (offset + i < audio.size) audio[offset + i] += strum[i]
            }
        }

        val durationMs = (totalSamples * 1000L) / sampleRate
        val chroma = chromaExtractor.extract(audio, sampleRate, hopSize = 1024)
        val tempoAndKey = tempoAndKeyTracker.analyze(chroma, durationMs)
        val detected = chordRecognizer.recognize(chroma, tempoAndKey, durationMs)

        assertThat(detected).isNotEmpty()
        assertThat(chroma.waveformPeaks).isNotEmpty()

        // Check midpoint chord of each 2.5s block matches G, D, Em, C
        val expected = listOf(
            PitchClass.G to ChordQuality.MAJOR,
            PitchClass.D to ChordQuality.MAJOR,
            PitchClass.E to ChordQuality.MINOR,
            PitchClass.C to ChordQuality.MAJOR
        )
        expected.forEachIndexed { idx, (expRoot, expQuality) ->
            val midMs = (idx * 2500L) + 1250L
            val atMid = detected.firstOrNull { midMs in it.startMs..it.endMs }
            assertThat(atMid).isNotNull()
            assertThat(atMid!!.rootIndex).isEqualTo(expRoot.index)
            assertThat(atMid.quality).isEqualTo(expQuality)
        }
    }

    @Test
    fun wavWriteAndParseRoundTripPreservesSamples() {
        val tempFile = File.createTempFile("chordcraft_test_", ".wav")
        tempFile.deleteOnExit()
        val demo = synth.generateDemoSongWav(tempFile)
        val parsed = demo.inputStream().use { WavParser.tryParse(it) }

        assertThat(parsed).isNotNull()
        assertThat(parsed!!.sampleRate).isEqualTo(GuitarSynthesizer.SAMPLE_RATE)
        assertThat(parsed.durationMs).isGreaterThan(15_000L)
        assertThat(parsed.samples.size).isGreaterThan(300_000)
    }

    @Test
    fun analyzesActualBuiltInDemoSongEndToEnd() {
        val tempFile = File.createTempFile("chordcraft_demo_e2e_", ".wav")
        tempFile.deleteOnExit()
        synth.generateDemoSongWav(tempFile)

        val wav = tempFile.inputStream().use { WavParser.tryParse(it) }!!
        val normalized = com.chordcraft.app.core.audio.AudioDecoder.normalizeAndRemoveDc(wav.samples)
        val decoded = com.chordcraft.app.core.audio.DecodedAudio(
            samples = normalized,
            sampleRate = wav.sampleRate,
            durationMs = wav.durationMs,
            originalSampleRate = wav.sampleRate
        )

        val chroma = chromaExtractor.extract(decoded.samples, decoded.sampleRate, hopSize = 1024)
        val tempoAndKey = tempoAndKeyTracker.analyze(chroma, decoded.durationMs)
        val chords = chordRecognizer.recognize(chroma, tempoAndKey, decoded.durationMs)

        val analysis = com.chordcraft.app.domain.model.SongAnalysis(
            id = "demo-e2e",
            title = "Acoustic Demo (G-D-Em-C)",
            artist = "ChordCraft Synth Guitar",
            sourceUri = tempFile.toURI().toString(),
            cachedAudioPath = tempFile.absolutePath,
            sourceType = com.chordcraft.app.domain.model.SongSourceType.BUILTIN_DEMO,
            durationMs = decoded.durationMs,
            sampleRate = decoded.originalSampleRate,
            tempoBpm = tempoAndKey.bpm,
            musicalKey = tempoAndKey.keyLabel,
            chords = chords,
            waveformPeaks = chroma.waveformPeaks,
            beatsMs = tempoAndKey.beatsMs
        )

        val voicingEngine = com.chordcraft.app.core.guitar.GuitarVoicingEngine()
        val sheet = voicingEngine.exportChordSheet(
            analysis,
            com.chordcraft.app.domain.model.PlayerGuitarConfig()
        )
        println("=== DEMO SONG ANALYSIS OUTPUT ===")
        println(sheet)
        println("=== END OUTPUT ===")

        assertThat(chords).isNotEmpty()
        // Demo song has 8 bars of 2.24s each: G, D, Em, C, G, D, C, G
        val expectedBars = listOf(
            PitchClass.G to ChordQuality.MAJOR,
            PitchClass.D to ChordQuality.MAJOR,
            PitchClass.E to ChordQuality.MINOR,
            PitchClass.C to ChordQuality.MAJOR,
            PitchClass.G to ChordQuality.MAJOR,
            PitchClass.D to ChordQuality.MAJOR,
            PitchClass.C to ChordQuality.MAJOR,
            PitchClass.G to ChordQuality.MAJOR
        )
        expectedBars.forEachIndexed { barIdx, (expRoot, expQuality) ->
            val midMs = (barIdx * 2240L) + 1120L
            val atMid = chords.firstOrNull { midMs in it.startMs..it.endMs }
            assertThat(atMid).isNotNull()
            assertThat(atMid!!.rootIndex).isEqualTo(expRoot.index)
            assertThat(atMid.quality).isEqualTo(expQuality)
        }
    }
}
