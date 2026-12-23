package com.chordcraft.app.core.guitar

import com.chordcraft.app.domain.model.BarreSpan
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.DetectedChord
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.GuitarVoicing
import com.chordcraft.app.domain.model.PitchClass
import com.chordcraft.app.domain.model.PlayerGuitarConfig
import com.chordcraft.app.domain.model.SongAnalysis
import com.chordcraft.app.domain.model.VoicingDifficulty
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Generates and ranks playable 6-string guitar voicings for any chord, tuning, and capo position.
 * Combines curated ergonomic cowboy/barre shapes (for Standard tuning) with a constraint-based
 * algorithmic MIDI fretboard solver for arbitrary chords and alternate tunings.
 */
@Singleton
class GuitarVoicingEngine @Inject constructor() {

    private data class CuratedShape(
        val rootIndex: Int,
        val quality: ChordQuality,
        val frets: List<Int>,
        val fingers: List<Int>,
        val barre: BarreSpan? = null,
        val difficulty: VoicingDifficulty = VoicingDifficulty.BEGINNER
    )

    private val curatedStandardShapes: List<CuratedShape> = listOf(
        // Major open & common barre shapes
        CuratedShape(0, ChordQuality.MAJOR, listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0)), // C
        CuratedShape(2, ChordQuality.MAJOR, listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2)), // D
        CuratedShape(4, ChordQuality.MAJOR, listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0)), // E
        CuratedShape(5, ChordQuality.MAJOR, listOf(1, 3, 3, 2, 1, 1), listOf(1, 3, 4, 2, 1, 1), BarreSpan(1, 0, 5), VoicingDifficulty.ADVANCED), // F
        CuratedShape(5, ChordQuality.MAJOR, listOf(-1, -1, 3, 2, 1, 1), listOf(0, 0, 3, 2, 1, 1), BarreSpan(1, 4, 5), VoicingDifficulty.INTERMEDIATE), // F easy
        CuratedShape(7, ChordQuality.MAJOR, listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3)), // G
        CuratedShape(9, ChordQuality.MAJOR, listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0)), // A
        CuratedShape(10, ChordQuality.MAJOR, listOf(-1, 1, 3, 3, 3, 1), listOf(0, 1, 2, 3, 4, 1), BarreSpan(1, 1, 5), VoicingDifficulty.ADVANCED), // Bb
        CuratedShape(11, ChordQuality.MAJOR, listOf(-1, 2, 4, 4, 4, 2), listOf(0, 1, 2, 3, 4, 1), BarreSpan(2, 1, 5), VoicingDifficulty.ADVANCED), // B

        // Minor open & barre
        CuratedShape(9, ChordQuality.MINOR, listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0)), // Am
        CuratedShape(2, ChordQuality.MINOR, listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1)), // Dm
        CuratedShape(4, ChordQuality.MINOR, listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0)), // Em
        CuratedShape(6, ChordQuality.MINOR, listOf(2, 4, 4, 2, 2, 2), listOf(1, 3, 4, 1, 1, 1), BarreSpan(2, 0, 5), VoicingDifficulty.ADVANCED), // F#m
        CuratedShape(11, ChordQuality.MINOR, listOf(-1, 2, 4, 4, 3, 2), listOf(0, 1, 3, 4, 2, 1), BarreSpan(2, 1, 5), VoicingDifficulty.ADVANCED), // Bm
        CuratedShape(1, ChordQuality.MINOR, listOf(-1, 4, 6, 6, 5, 4), listOf(0, 1, 3, 4, 2, 1), BarreSpan(4, 1, 5), VoicingDifficulty.ADVANCED), // C#m

        // 7ths
        CuratedShape(0, ChordQuality.DOMINANT7, listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0), difficulty = VoicingDifficulty.INTERMEDIATE), // C7
        CuratedShape(2, ChordQuality.DOMINANT7, listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3)), // D7
        CuratedShape(4, ChordQuality.DOMINANT7, listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0)), // E7
        CuratedShape(7, ChordQuality.DOMINANT7, listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1)), // G7
        CuratedShape(9, ChordQuality.DOMINANT7, listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0)), // A7
        CuratedShape(11, ChordQuality.DOMINANT7, listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4), difficulty = VoicingDifficulty.INTERMEDIATE), // B7

        // Maj7 & Min7
        CuratedShape(0, ChordQuality.MAJOR7, listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0)), // Cmaj7
        CuratedShape(5, ChordQuality.MAJOR7, listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0)), // Fmaj7
        CuratedShape(7, ChordQuality.MAJOR7, listOf(3, 2, 0, 0, 0, 2), listOf(3, 2, 0, 0, 0, 1)), // Gmaj7
        CuratedShape(9, ChordQuality.MINOR7, listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0)), // Am7
        CuratedShape(2, ChordQuality.MINOR7, listOf(-1, -1, 0, 2, 1, 1), listOf(0, 0, 0, 2, 1, 1), BarreSpan(1, 4, 5), VoicingDifficulty.INTERMEDIATE), // Dm7
        CuratedShape(4, ChordQuality.MINOR7, listOf(0, 2, 0, 0, 0, 0), listOf(0, 2, 0, 0, 0, 0)), // Em7

        // Sus & Add9
        CuratedShape(2, ChordQuality.SUS2, listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0)), // Dsus2
        CuratedShape(2, ChordQuality.SUS4, listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 2, 3)), // Dsus4
        CuratedShape(9, ChordQuality.SUS2, listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 1, 2, 0, 0)), // Asus2
        CuratedShape(9, ChordQuality.SUS4, listOf(-1, 0, 2, 2, 3, 0), listOf(0, 0, 1, 2, 3, 0)), // Asus4
        CuratedShape(4, ChordQuality.SUS4, listOf(0, 2, 2, 2, 0, 0), listOf(0, 1, 2, 3, 0, 0)), // Esus4
        CuratedShape(0, ChordQuality.ADD9, listOf(-1, 3, 2, 0, 3, 0), listOf(0, 2, 1, 0, 3, 0)) // Cadd9
    )

    /**
     * Resolves the playable [GuitarVoicing]s for a concert chord given transpose, capo, and tuning.
     * Note: [capo] shifts the concert pitch down to determine the physical guitar shape.
     */
    fun getVoicingsForChord(
        concertRootIndex: Int,
        quality: ChordQuality,
        capo: Int = 0,
        tuning: GuitarTuning = GuitarTuning.STANDARD,
        useFlats: Boolean = false,
        previousVoicing: GuitarVoicing? = null,
        maxResults: Int = 4
    ): List<GuitarVoicing> {
        if (quality == ChordQuality.UNKNOWN) return emptyList()

        // Physical shape root relative to capo
        val shapeRoot = ((concertRootIndex - capo) % 12 + 12) % 12
        val shapeSymbol = PitchClass.fromIndex(shapeRoot).displayName(useFlats) + quality.symbolSuffix

        val results = mutableListOf<GuitarVoicing>()

        if (tuning == GuitarTuning.STANDARD) {
            curatedStandardShapes
                .filter { it.rootIndex == shapeRoot && it.quality == quality }
                .forEach { shape ->
                    val nonZero = shape.frets.filter { it > 0 }
                    val minFret = nonZero.minOrNull() ?: 1
                    val baseFret = if ((nonZero.maxOrNull() ?: 0) <= 5) 1 else minFret
                    results.add(
                        GuitarVoicing(
                            chordSymbol = shapeSymbol,
                            frets = shape.frets,
                            fingers = shape.fingers,
                            baseFret = baseFret,
                            capo = capo,
                            barre = shape.barre,
                            difficulty = shape.difficulty,
                            score = scoreVoicing(shape.frets, shapeRoot, tuning, previousVoicing) - 1.5f,
                            tuning = tuning
                        )
                    )
                }
        }

        // Add algorithmically generated voicings for any tuning/chord
        val generated = generatePlayableVoicings(
            shapeRootIndex = shapeRoot,
            quality = quality,
            shapeSymbol = shapeSymbol,
            capo = capo,
            tuning = tuning,
            previousVoicing = previousVoicing
        )
        for (g in generated) {
            if (results.none { it.frets == g.frets }) {
                results.add(g)
            }
        }

        return results.sortedBy { it.score }.take(maxResults)
    }

    private fun generatePlayableVoicings(
        shapeRootIndex: Int,
        quality: ChordQuality,
        shapeSymbol: String,
        capo: Int,
        tuning: GuitarTuning,
        previousVoicing: GuitarVoicing?
    ): List<GuitarVoicing> {
        val targetIntervals = quality.intervals
        if (targetIntervals.isEmpty()) return emptyList()

        val targetPitchClasses = targetIntervals.map { (shapeRootIndex + it) % 12 }.toSet()
        val essentialPitchClasses = when {
            targetIntervals.size <= 3 -> targetPitchClasses
            else -> setOf(
                shapeRootIndex,
                (shapeRootIndex + targetIntervals[1]) % 12,
                (shapeRootIndex + targetIntervals.last()) % 12
            )
        }

        // Valid frets per string (-1 = muted, 0..10 = played)
        val validFretsPerString = Array(6) { stringIdx ->
            val openMidi = tuning.openMidiNotes[stringIdx]
            val list = mutableListOf(-1)
            for (fret in 0..10) {
                val pc = (openMidi + fret) % 12
                if (pc in targetPitchClasses) list.add(fret)
            }
            list
        }

        val candidates = mutableListOf<GuitarVoicing>()
        val currentFrets = IntArray(6) { -1 }

        fun search(stringIdx: Int, minNonZero: Int, maxNonZero: Int, mutedCount: Int) {
            if (candidates.size >= 40) return
            if (stringIdx == 6) {
                val playedCount = currentFrets.count { it >= 0 }
                if (playedCount < 4) return

                // Lowest sounding string should ideally be root (or 5th/3rd fallback)
                val lowestIdx = currentFrets.indexOfFirst { it >= 0 }
                if (lowestIdx < 0) return
                val lowestPc = (tuning.openMidiNotes[lowestIdx] + currentFrets[lowestIdx]) % 12
                if (lowestPc != shapeRootIndex) return

                // Check essential pitch classes covered
                val coveredPcs = mutableSetOf<Int>()
                for (s in 0 until 6) {
                    if (currentFrets[s] >= 0) {
                        coveredPcs.add((tuning.openMidiNotes[s] + currentFrets[s]) % 12)
                    }
                }
                if (!coveredPcs.containsAll(essentialPitchClasses)) return

                // Avoid muted middle string sandwiched by played strings
                var seenPlayed = false
                var seenGapAfterPlayed = false
                for (s in 0 until 6) {
                    if (currentFrets[s] >= 0) {
                        if (seenGapAfterPlayed) return
                        seenPlayed = true
                    } else if (seenPlayed) {
                        seenGapAfterPlayed = true
                    }
                }

                val fretsList = currentFrets.toList()
                val (fingers, barre, difficulty) = assignFingersAndBarre(fretsList)
                // Ensure at most 4 distinct fingers used
                if (fingers.maxOrNull() ?: 0 > 4) return

                val nonZero = fretsList.filter { it > 0 }
                val baseFret = if ((nonZero.maxOrNull() ?: 0) <= 5) 1 else (nonZero.minOrNull() ?: 1)

                candidates.add(
                    GuitarVoicing(
                        chordSymbol = shapeSymbol,
                        frets = fretsList,
                        fingers = fingers,
                        baseFret = baseFret,
                        capo = capo,
                        barre = barre,
                        difficulty = difficulty,
                        score = scoreVoicing(fretsList, shapeRootIndex, tuning, previousVoicing),
                        tuning = tuning
                    )
                )
                return
            }

            for (fret in validFretsPerString[stringIdx]) {
                if (fret == -1) {
                    if (mutedCount >= 2 || stringIdx >= 3) continue // avoid muting treble strings
                    currentFrets[stringIdx] = -1
                    search(stringIdx + 1, minNonZero, maxNonZero, mutedCount + 1)
                } else if (fret == 0) {
                    currentFrets[stringIdx] = 0
                    search(stringIdx + 1, minNonZero, maxNonZero, mutedCount)
                } else {
                    val newMin = if (minNonZero == Int.MAX_VALUE) fret else min(minNonZero, fret)
                    val newMax = if (maxNonZero == Int.MIN_VALUE) fret else max(maxNonZero, fret)
                    if (newMax - newMin > 3) continue
                    currentFrets[stringIdx] = fret
                    search(stringIdx + 1, newMin, newMax, mutedCount)
                }
            }
        }

        search(0, Int.MAX_VALUE, Int.MIN_VALUE, 0)
        return candidates.sortedBy { it.score }.take(6)
    }

    private fun assignFingersAndBarre(frets: List<Int>): Triple<List<Int>, BarreSpan?, VoicingDifficulty> {
        val nonZero = frets.filter { it > 0 }
        if (nonZero.isEmpty()) {
            return Triple(List(6) { 0 }, null, VoicingDifficulty.BEGINNER)
        }
        val minFret = nonZero.min()
        val countAtMin = frets.count { it == minFret }
        val distinctFretted = nonZero.size

        var barre: BarreSpan? = null
        val fingers = IntArray(6) { 0 }

        if (distinctFretted > 4 && countAtMin >= 2) {
            val fromIdx = frets.indexOfFirst { it == minFret }
            val toIdx = frets.indexOfLast { it == minFret }
            barre = BarreSpan(minFret, fromIdx, toIdx)
            var nextFinger = 2
            val sortedPositions = frets.withIndex()
                .filter { it.value > minFret }
                .sortedWith(compareBy({ it.value }, { it.index }))
            for (s in 0 until 6) {
                if (frets[s] == minFret) fingers[s] = 1
            }
            for ((s, _) in sortedPositions) {
                fingers[s] = nextFinger.coerceAtMost(5)
                nextFinger++
            }
            return Triple(fingers.toList(), barre, VoicingDifficulty.ADVANCED)
        } else {
            var nextFinger = 1
            val sortedPositions = frets.withIndex()
                .filter { it.value > 0 }
                .sortedWith(compareBy({ it.value }, { it.index }))
            for ((s, _) in sortedPositions) {
                fingers[s] = nextFinger.coerceAtMost(5)
                nextFinger++
            }
            val span = nonZero.max() - minFret
            val diff = if (span <= 2 && distinctFretted <= 3) {
                VoicingDifficulty.BEGINNER
            } else {
                VoicingDifficulty.INTERMEDIATE
            }
            return Triple(fingers.toList(), null, diff)
        }
    }

    private fun scoreVoicing(
        frets: List<Int>,
        shapeRootIndex: Int,
        tuning: GuitarTuning,
        previousVoicing: GuitarVoicing?
    ): Float {
        val nonZero = frets.filter { it > 0 }
        val span = if (nonZero.isEmpty()) 0 else (nonZero.max() - nonZero.min())
        val minFret = nonZero.minOrNull() ?: 0
        val openCount = frets.count { it == 0 }
        val mutedCount = frets.count { it == -1 }

        val lowestIdx = frets.indexOfFirst { it >= 0 }
        val rootInBassBonus = if (lowestIdx >= 0 && (tuning.openMidiNotes[lowestIdx] + frets[lowestIdx]) % 12 == shapeRootIndex) {
            -1.2f
        } else {
            1.2f
        }

        val transitionPenalty = if (previousVoicing != null) {
            val prevCenter = previousVoicing.frets.filter { it > 0 }.average().takeIf { !it.isNaN() } ?: 1.0
            val currCenter = nonZero.average().takeIf { !it.isNaN() } ?: 1.0
            (abs(prevCenter - currCenter) * 0.35).toFloat()
        } else {
            0f
        }

        return (span * 0.9f) +
            (minFret * 0.45f) +
            (mutedCount * 0.55f) -
            (openCount * 0.45f) +
            rootInBassBonus +
            transitionPenalty
    }

    fun exportChordSheet(analysis: SongAnalysis, config: PlayerGuitarConfig): String {
        val sb = StringBuilder()
        sb.appendLine("# ${analysis.title} — ${analysis.artist}")
        analysis.tempoBpm?.let { sb.append("Tempo: ${it.toInt()} BPM  ") }
        analysis.musicalKey?.let { sb.append("Key: $it  ") }
        sb.appendLine()
        sb.appendLine("Tuning: ${config.tuning.displayName} | Capo: ${config.capo} | Transpose: ${config.transposeSemitones} st")
        sb.appendLine("--------------------------------------------------")

        analysis.chords.forEach { chord ->
            val sounding = chord.transposed(config.transposeSemitones)
            val concertSym = sounding.symbol(config.useFlats)
            val voicing = getVoicingsForChord(
                concertRootIndex = sounding.rootIndex,
                quality = sounding.quality,
                capo = config.capo,
                tuning = config.tuning,
                useFlats = config.useFlats
            ).firstOrNull()

            val shapeLabel = if (config.capo > 0 && voicing != null) {
                " [Play ${voicing.chordSymbol}]"
            } else {
                ""
            }
            val fretsLabel = voicing?.frets?.joinToString(" ") { if (it < 0) "x" else it.toString() } ?: ""
            sb.appendLine(
                "${formatTimestamp(chord.startMs)} - ${formatTimestamp(chord.endMs)} | " +
                    String.format("%-8s", concertSym) +
                    "$shapeLabel  ($fretsLabel)"
            )
        }
        return sb.toString()
    }

    private fun formatTimestamp(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format("%02d:%02d", min, sec)
    }
}
