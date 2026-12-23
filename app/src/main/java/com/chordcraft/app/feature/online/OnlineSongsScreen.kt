package com.chordcraft.app.feature.online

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ExperimentalMaterial3Api
import com.chordcraft.app.domain.model.AnalysisStage
import com.chordcraft.app.domain.model.PublicSongItem
import com.chordcraft.app.domain.model.SongSourceType
import com.chordcraft.app.domain.model.SourceValidation
import com.chordcraft.app.feature.home.AnalysisStageCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSongsScreen(
    onOpenPlayer: (String) -> Unit,
    viewModel: OnlineViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.openPlayerEvents.collect { songId ->
            onOpenPlayer(songId)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Public Song Search") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Direct Audio URL") }
            )
        }

        if (state.analysisStage !is AnalysisStage.Idle) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                AnalysisStageCard(
                    stage = state.analysisStage,
                    onCancel = viewModel::dismissError,
                    onDismiss = viewModel::dismissError
                )
            }
        }

        if (selectedTab == 0) {
            PublicArchiveSearchContent(
                state = state,
                onQueryChange = viewModel::updateSearchQuery,
                onSearch = { viewModel.searchPublicSongs() },
                onChipQuery = { viewModel.searchPublicSongs(it) },
                onSelectItem = viewModel::selectArchiveItem
            )
        } else {
            DirectUrlContent(
                state = state,
                onUrlChange = viewModel::updateDirectUrl,
                onValidate = viewModel::validateDirectUrl,
                onAnalyze = { url ->
                    viewModel.analyzeOnlineTrack(
                        url = url,
                        title = url.substringAfterLast('/').substringBeforeLast('.'),
                        artist = "Direct Public URL",
                        sourceType = SongSourceType.ONLINE_URL
                    )
                }
            )
        }
    }

    val selected = state.selectedItem
    if (selected != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearSelectedItem,
            title = {
                Text(
                    text = selected.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${selected.artist} · ${selected.license}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    when {
                        state.isLoadingTracks -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Loading playable audio tracks...")
                            }
                        }
                        state.itemTracks.isEmpty() -> {
                            Text("No direct MP3/OGG/WAV audio files found in this item.")
                        }
                        else -> {
                            Text(
                                text = "Select a track to download & analyze:",
                                style = MaterialTheme.typography.labelMedium
                            )
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(state.itemTracks) { (label, url) ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.analyzeOnlineTrack(
                                                    url = url,
                                                    title = label.substringBeforeLast('.'),
                                                    artist = selected.artist,
                                                    sourceType = SongSourceType.INTERNET_ARCHIVE
                                                )
                                            },
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearSelectedItem) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun PublicArchiveSearchContent(
    state: OnlineUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onChipQuery: (String) -> Unit,
    onSelectItem: (PublicSongItem) -> Unit
) {
    val genres = listOf("Acoustic Guitar", "Folk", "Blues", "Classical Guitar", "Jazz", "Rock")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                label = { Text("Search Internet Archive Public Audio") },
                singleLine = true,
                trailingIcon = {
                    TextButton(onClick = onSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                genres.forEach { genre ->
                    FilterChip(
                        selected = state.searchQuery.equals(genre, ignoreCase = true),
                        onClick = { onChipQuery(genre) },
                        label = { Text(genre) }
                    )
                }
            }
        }

        if (state.isSearching) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (state.searchError != null) {
            item {
                Text(
                    text = state.searchError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            items(state.results, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectItem(item) },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.artist} · ${item.license}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.description.isNotBlank()) {
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectUrlContent(
    state: OnlineUiState,
    onUrlChange: (String) -> Unit,
    onValidate: () -> Unit,
    onAnalyze: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Paste a direct HTTPS link to a permitted public audio file (.mp3, .wav, .ogg, .m4a, .flac).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = state.directUrlInput,
            onValueChange = onUrlChange,
            label = { Text("Public Audio URL") },
            placeholder = { Text("https://example.org/track.mp3") },
            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = onValidate,
            enabled = state.directUrlInput.isNotBlank() && !state.isValidatingUrl,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isValidatingUrl) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Checking URL permissions & format...")
            } else {
                Text("Validate Audio Source")
            }
        }

        state.urlValidation?.let { validation ->
            SourceValidationCard(
                validation = validation,
                onAnalyze = { onAnalyze(validation.url) }
            )
        }
    }
}

@Composable
private fun SourceValidationCard(
    validation: SourceValidation,
    onAnalyze: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Source Validation (${validation.providerName})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            ValidationRow("Audio source recognized", validation.supported)
            ValidationRow("Playback permitted", validation.canPlay)
            ValidationRow("On-device chord analysis permitted", validation.canAnalyze)
            ValidationRow("Temporary local cache permitted", validation.canCacheTemporarily)

            Text(
                text = validation.reason,
                style = MaterialTheme.typography.bodySmall,
                color = if (validation.canAnalyze) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )

            if (validation.canAnalyze) {
                Button(
                    onClick = onAnalyze,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Download & Extract Guitar Chords")
                }
            }
        }
    }
}

@Composable
private fun ValidationRow(label: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall)
    }
}
