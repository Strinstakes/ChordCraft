package com.chordcraft.app.feature.guide

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chordcraft.app.core.guitar.GuitarChordDiagram
import com.chordcraft.app.domain.model.GuitarTuning

@Composable
fun GuitarGuideScreen(
    viewModel: GuitarGuideViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Guitar Guide",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Start from zero or level up with barre chords, capo theory, and alternate tunings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = state.track == GuideTrack.BASICS,
                    onClick = { viewModel.selectTrack(GuideTrack.BASICS) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Basics")
                }
                SegmentedButton(
                    selected = state.track == GuideTrack.ADVANCED,
                    onClick = { viewModel.selectTrack(GuideTrack.ADVANCED) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Advanced")
                }
            }
        }

        if (state.track == GuideTrack.BASICS) {
            item { BasicsIntroSection() }
            item {
                InteractiveStringsCard(
                    activeStringIndex = state.activeStringIndex,
                    onTapString = viewModel::playOpenString
                )
            }
            item { HowToPlayNormallyCard() }
            item { ReadingDiagramsCard() }
            item {
                ChordExamplesRowCard(
                    title = "First 8 Essential Chords (Tap to Hear)",
                    subtitle = "Master Em, Am, C, G, and D first — they unlock thousands of songs.",
                    voicings = state.beginnerChords,
                    leftHanded = state.leftHanded,
                    onTapChord = viewModel::playChord
                )
            }
            item { StrummingPatternsCard() }
        } else {
            item {
                ChordExamplesRowCard(
                    title = "Barre & Extended Chords (Tap to Hear)",
                    subtitle = "Movable E/A barre shapes plus 7th, sus, and add9 color voicings.",
                    voicings = state.advancedChords,
                    leftHanded = state.leftHanded,
                    onTapChord = viewModel::playChord
                )
            }
            item { CagedAndBarreCard() }
            item { CapoAndTranspositionCard() }
            item { AlternateTuningsCard() }
            item { ProDynamicsAndEarCard() }
        }
    }
}

@Composable
private fun BasicsIntroSection() {
    GuideCard(
        title = "1. What Is a Guitar & How It Makes Chords",
        icon = Icons.Rounded.MusicNote
    ) {
        Text(
            text = "A standard guitar has 6 strings tuned from thickest/lowest pitch (6th string) to thinnest/highest pitch (1st string). Each metal strip along the neck is a fret — pressing a string just behind a fret raises its pitch by 1 semitone.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "When you strum 3 or more matching notes together, you play a chord. ChordCraft listens to any song, finds the chords over time, and shows you exact finger shapes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InteractiveStringsCard(
    activeStringIndex: Int?,
    onTapString: (Int) -> Unit
) {
    val stringDetails = listOf(
        Triple("6", "E", "Low E (Thickest)"),
        Triple("5", "A", "A String"),
        Triple("4", "D", "D String"),
        Triple("3", "G", "G String"),
        Triple("2", "B", "B String"),
        Triple("1", "e", "High e (Thinnest)")
    )

    GuideCard(
        title = "2. The 6 Open Strings (Tap to Hear)",
        icon = Icons.AutoMirrored.Rounded.VolumeUp
    ) {
        Text(
            text = "Remember Standard Tuning (6 → 1): \"Eddie Ate Dynamite, Good Bye Eddie\"",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            stringDetails.forEachIndexed { idx, (num, note, desc) ->
                val isPlaying = activeStringIndex == idx
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isPlaying) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.clickable { onTapString(idx) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Str $num",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = note,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = desc.substringBefore(" ("),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HowToPlayNormallyCard() {
    GuideCard(
        title = "3. How to Play Guitar Normally (Posture & Fretting)",
        icon = Icons.Rounded.CheckCircle
    ) {
        BulletStep(
            "Hold comfortably",
            "Rest the guitar body on your right thigh (for right-handed players), keep your back relaxed, and angle the neck slightly upward."
        )
        BulletStep(
            "Thumb behind the neck",
            "Place your fretting thumb behind the middle of the neck (not wrapped over the top initially) so your fingers can arch cleanly."
        )
        BulletStep(
            "Press right behind the fret wire",
            "Use the very tips of your fingers just behind the metal fret (toward the body). Pressing directly on the wire causes mute thuds; pressing too far back causes buzz."
        )
        BulletStep(
            "Arch your knuckles",
            "Keep finger joints curved so you don't accidentally touch and mute the open strings underneath. Pluck each string one-by-one to check every note rings clearly."
        )
        BulletStep(
            "Relaxed strumming wrist",
            "Hold the pick lightly between thumb and side of index finger. Strum smoothly from the wrist/forearm over the soundhole or pickups."
        )
    }
}

@Composable
private fun ReadingDiagramsCard() {
    GuideCard(
        title = "4. How to Read ChordCraft Diagrams",
        icon = Icons.Rounded.School
    ) {
        BulletStep("Vertical lines", "The 6 strings from Low E (left) to High e (right). Toggle Left-Handed mode in Settings to mirror.")
        BulletStep("Thick top bar / 3fr", "Thick bar = Fret 0 (the nut). A label like \"3fr\" shows where the diagram starts higher up the neck.")
        BulletStep("O and X above the nut", "O = play that string open. X = skip/mute that string while strumming.")
        BulletStep("Dots & numbers (1–4)", "1 = Index, 2 = Middle, 3 = Ring, 4 = Pinky. Amber dot marks the chord's bass/root note.")
    }
}

@Composable
private fun ChordExamplesRowCard(
    title: String,
    subtitle: String,
    voicings: List<com.chordcraft.app.domain.model.GuitarVoicing>,
    leftHanded: Boolean,
    onTapChord: (com.chordcraft.app.domain.model.GuitarVoicing) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                voicings.forEach { voicing ->
                    GuitarChordDiagram(
                        voicing = voicing,
                        leftHanded = leftHanded,
                        diagramWidth = 148.dp,
                        diagramHeight = 162.dp,
                        onTapDiagram = { onTapChord(voicing) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StrummingPatternsCard() {
    GuideCard(
        title = "5. Basic Strumming & First Song Practice",
        icon = Icons.Rounded.MusicNote
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Pattern A — Steady 4-Beat (Best for switching chords)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("↓     ↓     ↓     ↓     (Count: 1   2   3   4)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("Pattern B — Classic Folk / Pop Strum", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("↓   ↓ ↑   ↑ ↓ ↑   (Count: 1  2 &  & 4 &)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }

        BulletStep(
            "Keep your strumming hand moving",
            "Even on beats you don't hit the strings, keep a steady down-up pendulum motion — it locks your rhythm in."
        )
        BulletStep(
            "Practice at 0.75x speed",
            "Open the Demo Song (G → D → Em → C) on the Home tab, drop Speed to 0.75x, and use A–B Loop over two tricky chords until transitions feel automatic."
        )
    }
}

@Composable
private fun CagedAndBarreCard() {
    GuideCard(
        title = "1. Barre Chords & the CAGED Neck Map",
        icon = Icons.Rounded.AutoAwesome
    ) {
        BulletStep(
            "E-Shape & A-Shape Movable Barres",
            "Take an open E major shape and slide it up while barring with finger 1: Fret 1 = F, Fret 3 = G, Fret 5 = A. Do the same with an open Am shape on the 5th string: Fret 2 = Bm, Fret 3 = Cm."
        )
        BulletStep(
            "Rolling finger 1 slightly",
            "Don't press with the soft flat pad of your index finger — roll it slightly onto its bony outer edge toward the nut for effortless clean barres."
        )
        BulletStep(
            "CAGED Triad Connection",
            "Every chord exists in 5 overlapping shapes up the fretboard (C–A–G–E–D). ChordCraft ranks voicings by fret distance from your previous chord to minimize big hand jumps."
        )
    }
}

@Composable
private fun CapoAndTranspositionCard() {
    GuideCard(
        title = "2. Capo Strategy & Key Transposition",
        icon = Icons.Rounded.Tune
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Sounding Pitch = Guitar Shape + Capo Fret", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                Text("Example: Song plays A – E – F#m – D → Put Capo on Fret 2 and play easy open shapes: G – D – Em – C!", style = MaterialTheme.typography.bodySmall)
            }
        }
        BulletStep(
            "Live Capo Remapping in ChordCraft",
            "Inside the Synced Player, bump Capo up or down until the diagrams switch into comfortable open cowboy chords while still matching the original audio recording."
        )
        BulletStep(
            "Transposition for Vocals",
            "Use Transpose (-11 to +11 semitones) when practicing acoustic covers in a key tailored to your voice."
        )
    }
}

@Composable
private fun AlternateTuningsCard() {
    GuideCard(
        title = "3. Alternate Tunings Reference",
        icon = Icons.Rounded.Tune
    ) {
        GuitarTuning.entries.forEach { tuning ->
            val noteHint = when (tuning) {
                GuitarTuning.STANDARD -> "All-around benchmark for pop, rock, jazz, and country."
                GuitarTuning.DROP_D -> "Lower 6th string E → D for 1-finger power chords and heavy riffs."
                GuitarTuning.HALF_STEP_DOWN -> "Classic rock/blues warmth, easier string bends, lower vocal key."
                GuitarTuning.OPEN_G -> "Strums a G major chord open — iconic for blues, slide, and Rolling Stones riffs."
                GuitarTuning.DADGAD -> "Modal suspended drone tuning ideal for Celtic, acoustic fingerstyle, and ambient grooves."
            }
            BulletStep(tuning.displayName, noteHint)
        }
    }
}

@Composable
private fun ProDynamicsAndEarCard() {
    GuideCard(
        title = "4. Fingerstyle, Dynamics & Ear Verification",
        icon = Icons.Rounded.MusicNote
    ) {
        BulletStep(
            "Thumb Independence (Travis Picking)",
            "Assign your thumb (p) to bass strings 6–4 and index/middle/ring (i, m, a) to strings 3–1. Alternating the bass note builds rich accompaniment without a band."
        )
        BulletStep(
            "Palm Muting & Accent Control",
            "Rest the side of your picking palm lightly on the bridge saddles for tight percussive verses, then lift for wide-open chorus strums."
        )
        BulletStep(
            "Using Confidence & Alternatives",
            "Dense mixes with vocals or distortion can blur 7th or slash chords. Long-press any chord pill in the Player timeline to inspect top-3 DSP candidates and refine voicings by ear."
        )
    }
}

@Composable
private fun GuideCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun BulletStep(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "• $heading",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}
