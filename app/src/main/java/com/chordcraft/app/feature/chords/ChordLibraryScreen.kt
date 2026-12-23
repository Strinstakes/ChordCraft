package com.chordcraft.app.feature.chords

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.PitchClass

@Composable
fun ChordLibraryScreen(
    viewModel: ChordLibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Chord Library",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap any diagram to hear it strummed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(onClick = { viewModel.setCapo(state.capo - 1) }, label = { Text("-") })
                Text(
                    text = "Capo ${state.capo}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                AssistChip(onClick = { viewModel.setCapo(state.capo + 1) }, label = { Text("+") })
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PitchClass.entries.forEach { pc ->
                FilterChip(
                    selected = state.selectedRoot == pc.index,
                    onClick = { viewModel.selectRoot(pc.index) },
                    label = { Text(pc.displayName(state.useFlats)) }
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChordQuality.entries.filter { it != ChordQuality.UNKNOWN }.forEach { q ->
                FilterChip(
                    selected = state.selectedQuality == q,
                    onClick = { viewModel.selectQuality(q) },
                    label = { Text(q.displayLabel) }
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GuitarTuning.entries.forEach { t ->
                FilterChip(
                    selected = state.tuning == t,
                    onClick = { viewModel.setTuning(t) },
                    label = { Text(t.displayName.substringBefore(" (")) }
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(state.voicings) { voicing ->
                GuitarChordDiagram(
                    voicing = voicing,
                    leftHanded = state.leftHanded,
                    diagramWidth = 150.dp,
                    diagramHeight = 164.dp,
                    onTapDiagram = { viewModel.playVoicing(voicing) }
                )
            }
        }
    }
}
