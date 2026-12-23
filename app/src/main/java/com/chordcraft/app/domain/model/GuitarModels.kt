package com.chordcraft.app.domain.model

enum class GuitarTuning(
    val id: String,
    val displayName: String,
    /** MIDI note numbers from low string (6) to high string (1). */
    val openMidiNotes: List<Int>,
    val stringLabels: List<String>
) {
    STANDARD(
        id = "standard",
        displayName = "Standard (E A D G B E)",
        openMidiNotes = listOf(40, 45, 50, 55, 59, 64),
        stringLabels = listOf("E", "A", "D", "G", "B", "e")
    ),
    DROP_D(
        id = "drop_d",
        displayName = "Drop D (D A D G B E)",
        openMidiNotes = listOf(38, 45, 50, 55, 59, 64),
        stringLabels = listOf("D", "A", "D", "G", "B", "e")
    ),
    HALF_STEP_DOWN(
        id = "half_step_down",
        displayName = "Eb Standard (Eb Ab Db Gb Bb Eb)",
        openMidiNotes = listOf(39, 44, 49, 54, 58, 63),
        stringLabels = listOf("Eb", "Ab", "Db", "Gb", "Bb", "eb")
    ),
    OPEN_G(
        id = "open_g",
        displayName = "Open G (D G D G B D)",
        openMidiNotes = listOf(38, 43, 50, 55, 59, 62),
        stringLabels = listOf("D", "G", "D", "G", "B", "d")
    ),
    DADGAD(
        id = "dadgad",
        displayName = "DADGAD (D A D G A D)",
        openMidiNotes = listOf(38, 45, 50, 55, 57, 62),
        stringLabels = listOf("D", "A", "D", "G", "A", "d")
    );

    companion object {
        fun fromId(id: String): GuitarTuning =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class VoicingDifficulty(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Barre / Advanced")
}

data class BarreSpan(
    val fret: Int,
    val fromStringIndex: Int, // 0 = lowest string (6th)
    val toStringIndex: Int    // 5 = highest string (1st)
)

data class GuitarVoicing(
    val chordSymbol: String,
    /** Fret per string from low E (index 0) to high e (index 5). -1 = muted, 0 = open, >0 = fret. */
    val frets: List<Int>,
    /** Finger per string (0 = open/muted, 1 = index, 2 = middle, 3 = ring, 4 = pinky). */
    val fingers: List<Int>,
    val baseFret: Int,
    val capo: Int = 0,
    val barre: BarreSpan? = null,
    val difficulty: VoicingDifficulty = VoicingDifficulty.BEGINNER,
    val score: Float = 0f,
    val tuning: GuitarTuning = GuitarTuning.STANDARD
) {
    /** Sounding MIDI notes (incorporating capo) for audio preview synthesis. */
    fun soundingMidiNotes(): List<Int> = frets.mapIndexedNotNull { idx, fret ->
        if (fret < 0) null else tuning.openMidiNotes[idx] + fret + capo
    }
}

data class PlayerGuitarConfig(
    val capo: Int = 0,
    val transposeSemitones: Int = 0,
    val tuning: GuitarTuning = GuitarTuning.STANDARD,
    val leftHanded: Boolean = false,
    val useFlats: Boolean = false,
    val playbackSpeed: Float = 1.0f
)
