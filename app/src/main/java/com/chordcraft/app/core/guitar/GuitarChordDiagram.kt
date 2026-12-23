package com.chordcraft.app.core.guitar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordcraft.app.domain.model.GuitarVoicing

@Composable
fun GuitarChordDiagram(
    voicing: GuitarVoicing,
    modifier: Modifier = Modifier,
    diagramWidth: Dp = 172.dp,
    diagramHeight: Dp = 186.dp,
    leftHanded: Boolean = false,
    showFingerNumbers: Boolean = true,
    accentColor: Color = Color(0xFF22C55E),
    rootColor: Color = Color(0xFFF59E0B),
    onTapDiagram: (() -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val stringColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val fretColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val nutColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dotTextColor = Color(0xFF071018)

    val displayedFrets = if (leftHanded) voicing.frets.reversed() else voicing.frets
    val displayedFingers = if (leftHanded) voicing.fingers.reversed() else voicing.fingers

    Surface(
        modifier = modifier
            .then(if (onTapDiagram != null) Modifier.clickable { onTapDiagram() } else Modifier),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = voicing.chordSymbol,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                if (voicing.capo > 0) {
                    Text(
                        text = "Capo ${voicing.capo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = rootColor
                    )
                } else {
                    Text(
                        text = voicing.difficulty.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = labelColor
                    )
                }
            }

            Box(
                modifier = Modifier.size(width = diagramWidth, height = diagramHeight),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val numFrets = 5
                    val numStrings = 6

                    val leftPad = size.width * 0.16f
                    val rightPad = size.width * 0.10f
                    val topPad = size.height * 0.16f
                    val bottomPad = size.height * 0.13f

                    val gridWidth = size.width - leftPad - rightPad
                    val gridHeight = size.height - topPad - bottomPad
                    val stringSpacing = gridWidth / (numStrings - 1)
                    val fretSpacing = gridHeight / numFrets

                    // Draw nut or base fret indicator
                    if (voicing.baseFret == 1) {
                        drawLine(
                            color = nutColor,
                            start = Offset(leftPad, topPad),
                            end = Offset(leftPad + gridWidth, topPad),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Butt
                        )
                    } else {
                        val fretText = "${voicing.baseFret}fr"
                        val measured = textMeasurer.measure(
                            text = fretText,
                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (leftPad - measured.size.width) * 0.45f,
                                y = topPad + fretSpacing * 0.5f - measured.size.height * 0.5f
                            )
                        )
                    }

                    // Draw horizontal frets
                    for (f in 0..numFrets) {
                        val y = topPad + f * fretSpacing
                        drawLine(
                            color = fretColor,
                            start = Offset(leftPad, y),
                            end = Offset(leftPad + gridWidth, y),
                            strokeWidth = 1.4.dp.toPx()
                        )
                    }

                    // Draw vertical strings (slightly thicker on low strings)
                    for (s in 0 until numStrings) {
                        val x = leftPad + s * stringSpacing
                        val rawIdx = if (leftHanded) (5 - s) else s
                        val thickness = (2.2f - rawIdx * 0.2f).dp.toPx()
                        drawLine(
                            color = stringColor,
                            start = Offset(x, topPad),
                            end = Offset(x, topPad + gridHeight),
                            strokeWidth = thickness
                        )
                    }

                    // Draw barre bar if applicable
                    voicing.barre?.let { barre ->
                        val relFret = barre.fret - voicing.baseFret + 1
                        if (relFret in 1..numFrets) {
                            val fromS = if (leftHanded) 5 - barre.toStringIndex else barre.fromStringIndex
                            val toS = if (leftHanded) 5 - barre.fromStringIndex else barre.toStringIndex
                            val x1 = leftPad + fromS * stringSpacing
                            val x2 = leftPad + toS * stringSpacing
                            val y = topPad + (relFret - 0.5f) * fretSpacing
                            val barHeight = fretSpacing * 0.52f
                            drawRoundRect(
                                color = accentColor.copy(alpha = 0.85f),
                                topLeft = Offset(x1 - barHeight * 0.4f, y - barHeight * 0.5f),
                                size = Size((x2 - x1) + barHeight * 0.8f, barHeight),
                                cornerRadius = CornerRadius(barHeight * 0.5f, barHeight * 0.5f)
                            )
                        }
                    }

                    // Determine lowest sounding string for root highlight
                    val lowestSoundingIdx = displayedFrets.indexOfFirst { it >= 0 }

                    // Draw O / X markers & finger dots
                    val dotRadius = minOf(stringSpacing, fretSpacing) * 0.36f
                    for (s in 0 until numStrings) {
                        val x = leftPad + s * stringSpacing
                        val fret = displayedFrets[s]
                        val finger = displayedFingers[s]
                        val isBassRoot = (s == lowestSoundingIdx)

                        when {
                            fret < 0 -> {
                                // Muted X
                                val markerY = topPad * 0.52f
                                val r = dotRadius * 0.55f
                                drawLine(
                                    color = Color(0xFFEF4444),
                                    start = Offset(x - r, markerY - r),
                                    end = Offset(x + r, markerY + r),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = Color(0xFFEF4444),
                                    start = Offset(x + r, markerY - r),
                                    end = Offset(x - r, markerY + r),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }

                            fret == 0 -> {
                                // Open string circle
                                val markerY = topPad * 0.52f
                                drawCircle(
                                    color = if (isBassRoot) rootColor else accentColor,
                                    radius = dotRadius * 0.58f,
                                    center = Offset(x, markerY),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }

                            else -> {
                                val relFret = fret - voicing.baseFret + 1
                                if (relFret in 1..numFrets) {
                                    val y = topPad + (relFret - 0.5f) * fretSpacing
                                    val dotColor = if (isBassRoot) rootColor else accentColor
                                    drawCircle(
                                        color = dotColor,
                                        radius = dotRadius,
                                        center = Offset(x, y)
                                    )
                                    if (showFingerNumbers && finger in 1..4) {
                                        val fingerLayout = textMeasurer.measure(
                                            text = finger.toString(),
                                            style = TextStyle(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = dotTextColor
                                            )
                                        )
                                        drawText(
                                            textLayoutResult = fingerLayout,
                                            topLeft = Offset(
                                                x - fingerLayout.size.width / 2f,
                                                y - fingerLayout.size.height / 2f
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Draw string tuning labels below fretboard
                    val labels = if (leftHanded) voicing.tuning.stringLabels.reversed() else voicing.tuning.stringLabels
                    for (s in 0 until numStrings) {
                        val x = leftPad + s * stringSpacing
                        val layout = textMeasurer.measure(
                            text = labels[s],
                            style = TextStyle(fontSize = 10.sp, color = labelColor)
                        )
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                x - layout.size.width / 2f,
                                topPad + gridHeight + 4.dp.toPx()
                            )
                        )
                    }
                }
            }
        }
    }
}
