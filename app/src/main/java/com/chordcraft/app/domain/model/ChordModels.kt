package com.chordcraft.app.domain.model

import kotlinx.serialization.Serializable

enum class PitchClass(
    val index: Int,
    val sharpName: String,
    val flatName: String
) {
    C(0, "C", "C"),
    C_SHARP(1, "C#", "Db"),
    D(2, "D", "D"),
    D_SHARP(3, "D#", "Eb"),
    E(4, "E", "E"),
    F(5, "F", "F"),
    F_SHARP(6, "F#", "Gb"),
    G(7, "G", "G"),
    G_SHARP(8, "G#", "Ab"),
    A(9, "A", "A"),
    A_SHARP(10, "A#", "Bb"),
    B(11, "B", "B");

    fun displayName(useFlats: Boolean = false): String =
        if (useFlats) flatName else sharpName

    fun transpose(semitones: Int): PitchClass {
        val shifted = ((index + semitones) % 12 + 12) % 12
        return entries[shifted]
    }

    companion object {
        fun fromIndex(index: Int): PitchClass {
            val norm = ((index % 12) + 12) % 12
            return entries[norm]
        }

        fun fromName(name: String): PitchClass? {
            val clean = name.trim()
            return entries.firstOrNull {
                it.sharpName.equals(clean, ignoreCase = true) ||
                    it.flatName.equals(clean, ignoreCase = true)
            }
        }
    }
}

@Serializable
enum class ChordQuality(
    val symbolSuffix: String,
    val displayLabel: String,
    val intervals: List<Int>
) {
    MAJOR("", "Major", listOf(0, 4, 7)),
    MINOR("m", "Minor", listOf(0, 3, 7)),
    DOMINANT7("7", "Dominant 7th", listOf(0, 4, 7, 10)),
    MAJOR7("maj7", "Major 7th", listOf(0, 4, 7, 11)),
    MINOR7("m7", "Minor 7th", listOf(0, 3, 7, 10)),
    SUS2("sus2", "Suspended 2nd", listOf(0, 2, 7)),
    SUS4("sus4", "Suspended 4th", listOf(0, 5, 7)),
    DIMINISHED("dim", "Diminished", listOf(0, 3, 6)),
    AUGMENTED("aug", "Augmented", listOf(0, 4, 8)),
    POWER5("5", "Power 5th", listOf(0, 7)),
    ADD9("add9", "Add 9", listOf(0, 2, 4, 7)),
    UNKNOWN("?", "Unknown", emptyList());

    fun pitchClassesForRoot(root: PitchClass): Set<Int> =
        intervals.map { (root.index + it) % 12 }.toSet()
}

@Serializable
data class ChordCandidate(
    val rootIndex: Int,
    val quality: ChordQuality,
    val confidence: Float
) {
    fun symbol(useFlats: Boolean = false): String {
        if (quality == ChordQuality.UNKNOWN) return "N.C."
        return PitchClass.fromIndex(rootIndex).displayName(useFlats) + quality.symbolSuffix
    }
}

@Serializable
data class DetectedChord(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val rootIndex: Int,
    val quality: ChordQuality,
    val bassIndex: Int? = null,
    val confidence: Float,
    val alternatives: List<ChordCandidate> = emptyList(),
    val isUserCorrected: Boolean = false
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)

    fun rootPitchClass(): PitchClass = PitchClass.fromIndex(rootIndex)

    fun symbol(useFlats: Boolean = false, transposeSemitones: Int = 0): String {
        if (quality == ChordQuality.UNKNOWN) return "N.C."
        val root = PitchClass.fromIndex(rootIndex).transpose(transposeSemitones)
        val base = root.displayName(useFlats) + quality.symbolSuffix
        val bass = bassIndex?.let {
            val transposedBass = PitchClass.fromIndex(it).transpose(transposeSemitones)
            if (transposedBass != root) "/${transposedBass.displayName(useFlats)}" else ""
        }.orEmpty()
        return base + bass
    }

    fun transposed(semitones: Int): DetectedChord {
        if (semitones == 0 || quality == ChordQuality.UNKNOWN) return this
        return copy(
            rootIndex = PitchClass.fromIndex(rootIndex).transpose(semitones).index,
            bassIndex = bassIndex?.let { PitchClass.fromIndex(it).transpose(semitones).index },
            alternatives = alternatives.map {
                it.copy(rootIndex = PitchClass.fromIndex(it.rootIndex).transpose(semitones).index)
            }
        )
    }
}

enum class AnalysisSpeedMode(val label: String, val hopSize: Int) {
    FAST("Fast (Low Battery)", 2048),
    BALANCED("Balanced", 1024),
    HIGH_ACCURACY("High Accuracy", 512)
}

enum class SongSourceType {
    LOCAL_FILE,
    ONLINE_URL,
    INTERNET_ARCHIVE,
    BUILTIN_DEMO
}

@Serializable
data class SongAnalysis(
    val id: String,
    val title: String,
    val artist: String,
    val sourceUri: String,
    val cachedAudioPath: String?,
    val sourceType: SongSourceType,
    val durationMs: Long,
    val sampleRate: Int,
    val tempoBpm: Float?,
    val musicalKey: String?,
    val chords: List<DetectedChord>,
    val waveformPeaks: List<Float>,
    val beatsMs: List<Long>,
    val analysisVersion: Int = 1,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastPositionMs: Long = 0L
)
