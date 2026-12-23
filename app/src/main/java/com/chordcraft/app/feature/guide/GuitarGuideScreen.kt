package com.chordcraft.app.feature.guide

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chordcraft.app.core.guitar.GuitarChordDiagram
import com.chordcraft.app.domain.model.GuitarTuning
import com.chordcraft.app.domain.model.GuitarVoicing
import com.chordcraft.app.domain.model.PitchClass
import androidx.compose.foundation.gestures.detectTapGestures

@Composable
fun GuitarGuideScreen(
    viewModel: GuitarGuideViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Guitar Visual Guide",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Visual fretboard basics, tuning by ear, and pro techniques.",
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
            item {
                InteractiveFretboardVisualCard(
                    activeStringIndex = state.activeStringIndex,
                    onTapString = viewModel::playOpenString
                )
            }
            item {
                FretPlacementVisualCard()
            }
            item {
                state.beginnerChords.firstOrNull { it.chordSymbol == "C" }?.let { cVoicing ->
                    ChordAnatomyVisualCard(
                        voicing = cVoicing,
                        leftHanded = state.leftHanded,
                        onTapDiagram = { viewModel.playChord(cVoicing) }
                    )
                }
            }
            item {
                ChordDeckCard(
                    title = "Starter Chords",
                    subtitle = "Tap any diagram to hear it strummed",
                    voicings = state.beginnerChords,
                    leftHanded = state.leftHanded,
                    onTapChord = viewModel::playChord
                )
            }
            item {
                VisualStrummingCard()
            }
        } else {
            item {
                MovableBarreVisualCard()
            }
            item {
                InteractiveCapoEquationCard()
            }
            item {
                ChordDeckCard(
                    title = "Barre & Color Chords",
                    subtitle = "Tap to hear movable & extended shapes",
                    voicings = state.advancedChords,
                    leftHanded = state.leftHanded,
                    onTapChord = viewModel::playChord
                )
            }
            item {
                AlternateTuningsVisualCard()
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun InteractiveFretboardVisualCard(
    activeStringIndex: Int?,
    onTapString: (Int) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val stringNames = listOf("e (1)", "B (2)", "G (3)", "D (4)", "A (5)", "E (6)") // top=high e, bottom=low E

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "6 Strings & Open Tuning",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tap any string on the neck to tune by ear",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            // Interactive horizontal fretboard Canvas
            val emerald = MaterialTheme.colorScheme.primary
            val amber = MaterialTheme.colorScheme.tertiary
            val labelCol = MaterialTheme.colorScheme.onSurface

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val topPad = size.height * 0.12f
                            val bottomPad = size.height * 0.12f
                            val usableH = size.height - topPad - bottomPad
                            val row = (((offset.y - topPad) / usableH) * 5f + 0.5f).toInt().coerceIn(0, 5)
                            // Top row = string 5 (high e), bottom row = string 0 (low E)
                            val stringIdx = 5 - row
                            onTapString(stringIdx)
                        }
                    }
            ) {
                // Dark rosewood neck background
                drawRoundRect(
                    color = Color(0xFF1A1F26),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )

                val leftLabelW = 54.dp.toPx()
                val nutX = leftLabelW + 10.dp.toPx()
                val neckW = size.width - nutX - 14.dp.toPx()
                val topPad = size.height * 0.13f
                val bottomPad = size.height * 0.13f
                val usableH = size.height - topPad - bottomPad
                val rowGap = usableH / 5f
                val numFrets = 4
                val fretGap = neckW / numFrets

                // Wood grain tint on fretboard area
                drawRect(
                    color = Color(0xFF231C18),
                    topLeft = Offset(nutX, topPad - 6.dp.toPx()),
                    size = Size(neckW, usableH + 12.dp.toPx())
                )

                // Pearloid inlay dot at fret 3
                drawCircle(
                    color = Color(0xFFCBD5E1).copy(alpha = 0.45f),
                    radius = 5.5.dp.toPx(),
                    center = Offset(nutX + fretGap * 2.5f, size.height / 2f)
                )

                // Nut bar
                drawLine(
                    color = Color(0xFFE2E8F0),
                    start = Offset(nutX, topPad - 6.dp.toPx()),
                    end = Offset(nutX, topPad + usableH + 6.dp.toPx()),
                    strokeWidth = 5.dp.toPx()
                )

                // Fret wires 1..4
                for (f in 1..numFrets) {
                    val x = nutX + f * fretGap
                    drawLine(
                        color = Color(0xFF64748B),
                        start = Offset(x, topPad - 4.dp.toPx()),
                        end = Offset(x, topPad + usableH + 4.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Strings (top = thin high e, bottom = thick low E)
                for (row in 0..5) {
                    val stringIdx = 5 - row
                    val y = topPad + row * rowGap
                    val isActive = activeStringIndex == stringIdx
                    val strokeW = (1.3f + row * 0.42f).dp.toPx()

                    drawLine(
                        color = if (isActive) emerald else Color(0xFFCBD5E1).copy(alpha = 0.75f),
                        start = Offset(nutX - 4.dp.toPx(), y),
                        end = Offset(nutX + neckW, y),
                        strokeWidth = if (isActive) strokeW + 1.5.dp.toPx() else strokeW,
                        cap = StrokeCap.Round
                    )

                    val measured = textMeasurer.measure(
                        text = stringNames[row],
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) amber else labelCol
                        )
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(10.dp.toPx(), y - measured.size.height / 2f)
                    )
                }
            }

            // Clean mnemonic footer pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "6 → 1:  E  ·  A  ·  D  ·  G  ·  B  ·  e   (thickest → thinnest)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun FretPlacementVisualCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Where to Press for Clean Sound",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FretDiagramMiniPanel(
                    modifier = Modifier.weight(1f),
                    isGood = true,
                    title = "Right Behind Fret",
                    subtitle = "Arched tip · Clear ring",
                    accent = Color(0xFF22C55E)
                )
                FretDiagramMiniPanel(
                    modifier = Modifier.weight(1f),
                    isGood = false,
                    title = "Too Far / Flat",
                    subtitle = "Buzzes or mutes",
                    accent = Color(0xFFEF4444)
                )
            }
        }
    }
}

@Composable
private fun FretDiagramMiniPanel(
    modifier: Modifier,
    isGood: Boolean,
    title: String,
    subtitle: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            ) {
                val boardTop = size.height * 0.56f
                val boardH = size.height * 0.36f
                // Fretboard cross-section
                drawRoundRect(
                    color = Color(0xFF2A2420),
                    topLeft = Offset(0f, boardTop),
                    size = Size(size.width, boardH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                // Two fret wires
                val fret1X = size.width * 0.22f
                val fret2X = size.width * 0.78f
                drawCircle(Color(0xFF94A3B8), 4.dp.toPx(), Offset(fret1X, boardTop))
                drawCircle(Color(0xFF94A3B8), 4.dp.toPx(), Offset(fret2X, boardTop))

                // String line above board
                val strY = boardTop - 8.dp.toPx()
                drawLine(
                    color = Color(0xFFE2E8F0),
                    start = Offset(4.dp.toPx(), strY),
                    end = Offset(size.width - 4.dp.toPx(), strY),
                    strokeWidth = 2.dp.toPx()
                )

                // Finger position
                val fingerX = if (isGood) fret2X - 15.dp.toPx() else size.width * 0.34f
                val fingerEndY = if (isGood) boardTop - 4.dp.toPx() else boardTop - 6.dp.toPx()

                // Curved finger arc
                val path = Path().apply {
                    moveTo(fingerX - 18.dp.toPx(), 6.dp.toPx())
                    quadraticTo(fingerX, 4.dp.toPx(), fingerX, fingerEndY)
                }
                drawPath(
                    path = path,
                    color = accent.copy(alpha = 0.85f),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                // Contact highlight
                drawCircle(
                    color = accent,
                    radius = 5.dp.toPx(),
                    center = Offset(fingerX, fingerEndY)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (isGood) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChordAnatomyVisualCard(
    voicing: GuitarVoicing,
    leftHanded: Boolean,
    onTapDiagram: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "How to Read Any Chord Box",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GuitarChordDiagram(
                    voicing = voicing,
                    leftHanded = leftHanded,
                    diagramWidth = 136.dp,
                    diagramHeight = 152.dp,
                    onTapDiagram = onTapDiagram
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LegendBadge(dotColor = Color(0xFFF59E0B), label = "Root / Bass note")
                    LegendBadge(dotColor = Color(0xFF22C55E), label = "1–4 = Finger number")
                    LegendBadge(symbol = "O", symbolColor = Color(0xFF22C55E), label = "Play string open")
                    LegendBadge(symbol = "X", symbolColor = Color(0xFFEF4444), label = "Mute / don't strum")
                }
            }
        }
    }
}

@Composable
private fun LegendBadge(
    dotColor: Color? = null,
    symbol: String? = null,
    symbolColor: Color = Color.White,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(dotColor?.copy(alpha = 0.2f) ?: MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            } else if (symbol != null) {
                Text(
                    text = symbol,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = symbolColor
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ChordDeckCard(
    title: String,
    subtitle: String,
    voicings: List<GuitarVoicing>,
    leftHanded: Boolean,
    onTapChord: (GuitarVoicing) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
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
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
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

@Composable
private fun VisualStrummingCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "Visual Strum Patterns",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Keep your strumming wrist moving steadily on every count.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            StrumPatternRow(
                name = "Beginner 4-Beat",
                slots = listOf("1" to "D", "2" to "D", "3" to "D", "4" to "D")
            )

            StrumPatternRow(
                name = "Classic Pop / Folk",
                slots = listOf(
                    "1" to "D", "&" to "-",
                    "2" to "D", "&" to "U",
                    "3" to "-", "&" to "U",
                    "4" to "D", "&" to "U"
                )
            )
        }
    }
}

@Composable
private fun StrumPatternRow(
    name: String,
    slots: List<Pair<String, String>>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            slots.forEach { (beat, dir) ->
                val isDown = dir == "D"
                val isUp = dir == "U"
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isDown -> MaterialTheme.colorScheme.primaryContainer
                        isUp -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = beat,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        when {
                            isDown -> Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "Down",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            isUp -> Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Up",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            else -> Text(
                                text = "·",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovableBarreVisualCard() {
    val textMeasurer = rememberTextMeasurer()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "CAGED Sliding Barre Shapes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Slide one E-barre shape up the neck to play any chord.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                drawRoundRect(
                    color = Color(0xFF1D1A18),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )
                val padX = 18.dp.toPx()
                val usableW = size.width - padX * 2
                val frets = 6
                val fretW = usableW / frets
                val topY = 24.dp.toPx()
                val botY = size.height - 20.dp.toPx()

                for (f in 0..frets) {
                    val x = padX + f * fretW
                    drawLine(
                        color = if (f == 0) Color(0xFFE2E8F0) else Color(0xFF64748B),
                        start = Offset(x, topY),
                        end = Offset(x, botY),
                        strokeWidth = if (f == 0) 4.dp.toPx() else 1.5.dp.toPx()
                    )
                }

                for (s in 0..5) {
                    val y = topY + (botY - topY) * (s / 5f)
                    drawLine(
                        color = Color(0xFF94A3B8).copy(alpha = 0.6f),
                        start = Offset(padX, y),
                        end = Offset(padX + usableW, y),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                val barres = listOf(
                    Triple(1, "F", Color(0xFF22C55E)),
                    Triple(3, "G", Color(0xFF38BDF8)),
                    Triple(5, "A", Color(0xFFF59E0B))
                )
                barres.forEach { (fret, name, color) ->
                    val cx = padX + (fret - 0.5f) * fretW
                    drawRoundRect(
                        color = color.copy(alpha = 0.85f),
                        topLeft = Offset(cx - 8.dp.toPx(), topY - 4.dp.toPx()),
                        size = Size(16.dp.toPx(), (botY - topY) + 8.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                    val label = textMeasurer.measure(
                        text = "$name (${fret}fr)",
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
                    )
                    drawText(
                        textLayoutResult = label,
                        topLeft = Offset(cx - label.size.width / 2f, 4.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveCapoEquationCard() {
    var capoFret by remember { mutableIntStateOf(2) }
    val shapeRoot = PitchClass.G
    val sounding = shapeRoot.transpose(capoFret)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Interactive Capo Math",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Play open shapes while sounding in any key",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EquationBox(Modifier.weight(1f), "Shape", "G", MaterialTheme.colorScheme.primary)
                Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                EquationBox(Modifier.weight(1f), "Capo", "Fret $capoFret", MaterialTheme.colorScheme.tertiary)
                Text("=", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                EquationBox(Modifier.weight(1f), "Sounds", sounding.displayName(), MaterialTheme.colorScheme.secondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Try Capo Fret:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { capoFret = (capoFret - 1).coerceIn(0, 9) }, label = { Text("-") })
                    AssistChip(onClick = { capoFret = (capoFret + 1).coerceIn(0, 9) }, label = { Text("+") })
                }
            }
        }
    }
}

@Composable
private fun EquationBox(
    modifier: Modifier,
    caption: String,
    value: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

@Composable
private fun AlternateTuningsVisualCard() {
    val standard = GuitarTuning.STANDARD.stringLabels
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Alternate Tunings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            GuitarTuning.entries.forEach { tuning ->
                val tag = when (tuning) {
                    GuitarTuning.STANDARD -> "All genres"
                    GuitarTuning.DROP_D -> "1-finger power chords"
                    GuitarTuning.HALF_STEP_DOWN -> "Warm rock / vocals"
                    GuitarTuning.OPEN_G -> "Blues & slide"
                    GuitarTuning.DADGAD -> "Celtic / acoustic drone"
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tuning.displayName.substringBefore(" ("),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tuning.stringLabels.forEachIndexed { idx, label ->
                                val changed = label != standard[idx]
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (changed) {
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (changed) FontWeight.Bold else FontWeight.Medium,
                                            color = if (changed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
