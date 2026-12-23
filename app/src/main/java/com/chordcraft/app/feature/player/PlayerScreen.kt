package com.chordcraft.app.feature.player

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chordcraft.app.core.guitar.GuitarChordDiagram
import com.chordcraft.app.domain.model.ChordQuality
import com.chordcraft.app.domain.model.DetectedChord
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.PitchClass
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val song = state.song
    val context = LocalContext.current
    val timelineListState = rememberLazyListState()

    // Auto-scroll chord timeline to keep current chord visible
    LaunchedEffect(state.currentChordIndex) {
        if (state.currentChordIndex >= 0) {
            timelineListState.animateScrollToItem(
                index = (state.currentChordIndex - 1).coerceAtLeast(0)
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = song?.title ?: "Loading...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (song != null) {
                            val subtitle = listOfNotNull(
                                song.musicalKey,
                                song.tempoBpm?.let { "${it.toInt()} BPM" },
                                state.config.tuning.displayName.substringBefore(" ")
                            ).joinToString(" · ")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val sheet = viewModel.buildExportText() ?: return@IconButton
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${song?.title ?: "Song"} - Guitar Chords")
                                putExtra(Intent.EXTRA_TEXT, sheet)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Guitar Chord Sheet"))
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Export Chord Sheet")
                    }
                }
            )
        }
    ) { padding ->
        if (song == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Loading song analysis...")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active Chord + Fretboard Diagram Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeChord = state.currentChord
                    val chordSymbol = activeChord?.symbol(state.config.useFlats) ?: "—"
                    val activeVoicing = state.activeVoicing

                    val isOnBeat = state.playback.isPlaying && isNearBeat(state.playback.positionMs, song.beatsMs)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(
                                            color = if (isOnBeat) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                )
                                Text(
                                    text = "NOW PLAYING CHORD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedContent(
                                targetState = chordSymbol,
                                label = "active_chord_anim"
                            ) { sym ->
                                Text(
                                    text = sym,
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (activeChord != null) {
                                val confPct = (activeChord.confidence * 100).roundToInt()
                                val capoNote = if (state.config.capo > 0 && activeVoicing != null) {
                                    "Play ${activeVoicing.chordSymbol} shape · "
                                } else ""
                                Text(
                                    text = "$capoNote$confPct% conf." + if (activeChord.isUserCorrected) " (Edited)" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (confPct >= 75) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    }
                                )
                            }
                        }

                        // Next chord preview chip
                        state.nextChord?.let { next ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "NEXT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = next.symbol(state.config.useFlats),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }

                    if (activeVoicing != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.cycleVoicing(-1) },
                                enabled = state.currentVoicings.size > 1
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous voicing")
                            }

                            GuitarChordDiagram(
                                voicing = activeVoicing,
                                leftHanded = state.config.leftHanded,
                                onTapDiagram = viewModel::previewActiveVoicing
                            )

                            IconButton(
                                onClick = { viewModel.cycleVoicing(1) },
                                enabled = state.currentVoicings.size > 1
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next voicing")
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = viewModel::previewActiveVoicing,
                                label = { Text("Tap diagram to strum") },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            )
                            if (activeChord != null) {
                                AssistChip(
                                    onClick = { viewModel.openChordEditor(activeChord) },
                                    label = { Text("Fix Chord") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Waveform Scrubber
            WaveformSeekBar(
                peaks = song.waveformPeaks,
                positionMs = state.playback.positionMs,
                durationMs = song.durationMs.coerceAtLeast(state.playback.durationMs),
                loopStartMs = state.playback.loopStartMs,
                loopEndMs = state.playback.loopEndMs,
                onSeek = viewModel::seekTo
            )

            // Time labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(state.playback.positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatTime(song.durationMs.coerceAtLeast(state.playback.durationMs)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Transport Controls + A-B Loop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.seekBy(-5000L) }) {
                    Icon(Icons.Rounded.Replay5, contentDescription = "Back 5s")
                }

                FilledIconButton(
                    onClick = viewModel::togglePlayPause,
                    modifier = Modifier.size(58.dp)
                ) {
                    Icon(
                        imageVector = if (state.playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.playback.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }

                IconButton(onClick = { viewModel.seekBy(5000L) }) {
                    Icon(Icons.Rounded.Forward5, contentDescription = "Forward 5s")
                }
            }

            // Scrollable Synchronized Chord Timeline
            Text(
                text = "Chord Progression Timeline (tap to jump, long-press or tap edit to fix)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(
                state = timelineListState,
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(song.chords, key = { _, c -> c.id }) { index, rawChord ->
                    val isActive = index == state.currentChordIndex
                    val displayChord = rawChord.transposed(state.config.transposeSemitones)
                    val symbol = displayChord.symbol(state.config.useFlats)
                    val shapeSymbol = if (state.config.capo > 0) {
                        val shapePc = PitchClass.fromIndex(displayChord.rootIndex - state.config.capo)
                        if (displayChord.quality != ChordQuality.UNKNOWN) {
                            "${shapePc.displayName(state.config.useFlats)}${displayChord.quality.symbolSuffix}"
                        } else ""
                    } else ""

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .then(
                                if (isActive) {
                                    Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.shapes.medium
                                    )
                                } else Modifier
                            )
                            .pointerInput(rawChord.id) {
                                detectTapGestures(
                                    onTap = { viewModel.seekTo(rawChord.startMs) },
                                    onLongPress = { viewModel.openChordEditor(rawChord) }
                                )
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = symbol,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (shapeSymbol.isNotEmpty() && shapeSymbol != symbol) {
                                Text(
                                    text = "($shapeSymbol)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Text(
                                text = formatTime(rawChord.startMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Guitar Practice Controls: Speed, A-B Loop, Capo, Transpose, Tuning
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Guitar & Practice Controls",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    // Playback Speed
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Speed:", style = MaterialTheme.typography.labelMedium)
                        listOf(0.5f, 0.75f, 0.9f, 1.0f, 1.25f).forEach { spd ->
                            FilterChip(
                                selected = state.config.playbackSpeed == spd,
                                onClick = { viewModel.setPlaybackSpeed(spd) },
                                label = { Text("${spd}x") }
                            )
                        }
                    }

                    // A-B Practice Loop
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Loop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        AssistChip(
                            onClick = viewModel::setLoopStartToCurrent,
                            label = {
                                Text(
                                    state.playback.loopStartMs?.let { "A: ${formatTime(it)}" } ?: "Set A"
                                )
                            }
                        )
                        AssistChip(
                            onClick = viewModel::setLoopEndToCurrent,
                            label = {
                                Text(
                                    state.playback.loopEndMs?.let { "B: ${formatTime(it)}" } ?: "Set B"
                                )
                            }
                        )
                        if (state.playback.loopStartMs != null || state.playback.loopEndMs != null) {
                            TextButton(onClick = viewModel::clearLoop) {
                                Text("Clear")
                            }
                        }
                    }

                    // Capo Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Capo: Fret ${state.config.capo}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = { viewModel.setCapo(state.config.capo - 1) },
                                label = { Text("-") }
                            )
                            AssistChip(
                                onClick = { viewModel.setCapo(state.config.capo + 1) },
                                label = { Text("+") }
                            )
                        }
                    }

                    // Transposition Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tr = state.config.transposeSemitones
                        Text(
                            text = "Transpose: ${if (tr > 0) "+$tr" else "$tr"} semitones",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = { viewModel.setTranspose(tr - 1) },
                                label = { Text("-1") }
                            )
                            AssistChip(
                                onClick = { viewModel.setTranspose(0) },
                                label = { Text("0") }
                            )
                            AssistChip(
                                onClick = { viewModel.setTranspose(tr + 1) },
                                label = { Text("+1") }
                            )
                        }
                    }

                    // Tuning Selector
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tuning:", style = MaterialTheme.typography.labelMedium)
                        GuitarTuning.entries.forEach { tuning ->
                            FilterChip(
                                selected = state.config.tuning == tuning,
                                onClick = { viewModel.setTuning(tuning) },
                                label = { Text(tuning.displayName.substringBefore(" (")) }
                            )
                        }
                    }
                }
            }
        }
    }

    state.editingChord?.let { editing ->
        ChordCorrectionDialog(
            chord = editing,
            useFlats = state.config.useFlats,
            onDismiss = viewModel::closeChordEditor,
            onConfirm = { newRoot, newQuality ->
                viewModel.saveChordCorrection(editing.id, newRoot, newQuality, null)
            }
        )
    }
}

@Composable
private fun WaveformSeekBar(
    peaks: List<Float>,
    positionMs: Long,
    durationMs: Long,
    loopStartMs: Long?,
    loopEndMs: Long?,
    onSeek: (Long) -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val loopColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
    val bars = if (peaks.isEmpty()) List(80) { 0.4f } else peaks

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L && size.width > 0) {
                        val frac = (offset.x / size.width).coerceIn(0f, 1f)
                        onSeek((frac * durationMs).toLong())
                    }
                }
            }
    ) {
        val progressFrac = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

        if (durationMs > 0L && loopStartMs != null && loopEndMs != null && loopEndMs > loopStartMs) {
            val x1 = (loopStartMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
            val x2 = (loopEndMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
            drawRect(
                color = loopColor,
                topLeft = Offset(x1, 0f),
                size = Size((x2 - x1).coerceAtLeast(2f), size.height)
            )
        }

        val barWidth = size.width / bars.size
        val gap = (barWidth * 0.28f).coerceAtLeast(1f)
        val drawWidth = (barWidth - gap).coerceAtLeast(1.5f)
        val midY = size.height / 2f

        bars.forEachIndexed { idx, amp ->
            val barFrac = idx.toFloat() / bars.size
            val barHeight = (amp.coerceIn(0.08f, 1f) * size.height * 0.88f)
            val x = idx * barWidth
            drawRoundRect(
                color = if (barFrac <= progressFrac) activeColor else inactiveColor,
                topLeft = Offset(x, midY - barHeight / 2f),
                size = Size(drawWidth, barHeight),
                cornerRadius = CornerRadius(drawWidth / 2f, drawWidth / 2f)
            )
        }

        val playheadX = progressFrac * size.width
        drawLine(
            color = Color.White,
            start = Offset(playheadX, 0f),
            end = Offset(playheadX, size.height),
            strokeWidth = 2.dp.toPx()
        )
    }
}

@Composable
private fun ChordCorrectionDialog(
    chord: DetectedChord,
    useFlats: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, ChordQuality) -> Unit
) {
    var selectedRoot by remember(chord.id) { mutableIntStateOf(chord.rootIndex) }
    var selectedQuality by remember(chord.id) { mutableStateOf(chord.quality) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Correct Chord (${formatTime(chord.startMs)})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (chord.alternatives.isNotEmpty()) {
                    Text("Top DSP Candidates:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chord.alternatives.forEach { alt ->
                            AssistChip(
                                onClick = {
                                    selectedRoot = alt.rootIndex
                                    selectedQuality = alt.quality
                                },
                                label = { Text("${alt.symbol(useFlats)} (${(alt.confidence * 100).toInt()}%)") }
                            )
                        }
                    }
                }

                Text("Root Note:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PitchClass.entries.forEach { pc ->
                        FilterChip(
                            selected = selectedRoot == pc.index,
                            onClick = { selectedRoot = pc.index },
                            label = { Text(pc.displayName(useFlats)) }
                        )
                    }
                }

                Text("Chord Quality:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChordQuality.entries.filter { it != ChordQuality.UNKNOWN }.forEach { q ->
                        FilterChip(
                            selected = selectedQuality == q,
                            onClick = { selectedQuality = q },
                            label = { Text(q.displayLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedRoot, selectedQuality) }) {
                Text("Save Chord")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}

private fun isNearBeat(positionMs: Long, beatsMs: List<Long>): Boolean {
    if (beatsMs.isEmpty()) return false
    var lo = 0
    var hi = beatsMs.lastIndex
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val b = beatsMs[mid]
        if (kotlin.math.abs(b - positionMs) <= 95L) return true
        if (b < positionMs) lo = mid + 1 else hi = mid - 1
    }
    return false
}
