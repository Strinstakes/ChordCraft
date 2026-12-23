package com.chordcraft.app.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders the minimal ChordCraft pick-and-wave mark inside the UI.
 */
@Composable
fun ChordCraftMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF152736), Color(0xFF0A1118)),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = w * 0.7f
            ),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f)
        )

        val sx = w / 108f
        val sy = h / 108f
        val pickPath = Path().apply {
            moveTo(54f * sx, 24f * sy)
            cubicTo(71f * sx, 24f * sy, 82f * sx, 34f * sy, 82f * sx, 48f * sy)
            cubicTo(82f * sx, 64f * sy, 66f * sx, 85f * sy, 54f * sx, 85f * sy)
            cubicTo(42f * sx, 85f * sy, 26f * sx, 64f * sy, 26f * sx, 48f * sy)
            cubicTo(26f * sx, 34f * sy, 37f * sx, 24f * sy, 54f * sx, 24f * sy)
            close()
        }
        drawPath(
            path = pickPath,
            brush = Brush.verticalGradient(listOf(Color(0xFF34D399), Color(0xFF16A34A)))
        )

        val barColor = Color(0xFF0B1218)
        drawRoundRect(
            color = barColor,
            topLeft = Offset(41f * sx, 41f * sy),
            size = Size(6.5f * sx, 22f * sy),
            cornerRadius = CornerRadius(3.2f * sx, 3.2f * sx)
        )
        drawRoundRect(
            color = barColor,
            topLeft = Offset(50.7f * sx, 36f * sy),
            size = Size(6.5f * sx, 31f * sy),
            cornerRadius = CornerRadius(3.2f * sx, 3.2f * sx)
        )
        drawRoundRect(
            color = barColor,
            topLeft = Offset(60.5f * sx, 41f * sy),
            size = Size(6.5f * sx, 22f * sy),
            cornerRadius = CornerRadius(3.2f * sx, 3.2f * sx)
        )
        drawCircle(
            color = Color(0xFFFBBF24),
            radius = 4.4f * sx,
            center = Offset(54f * sx, 48f * sy)
        )
    }
}

private data class TourStep(
    val title: String,
    val body: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun AppTutorialDialog(
    onDismiss: () -> Unit
) {
    val steps = remember {
        listOf(
            TourStep(
                title = "1. Load Any Song",
                body = "Pick a song from your phone, search public tracks on Internet Archive, or tap Try Demo to test right away.",
                icon = Icons.Rounded.AudioFile,
                accent = EmeraldAccent
            ),
            TourStep(
                title = "2. Follow Synced Chords",
                body = "Watch the active chord, upcoming chord, and fretboard fingerings highlight in real time. Tap any diagram to hear how it sounds.",
                icon = Icons.Rounded.GraphicEq,
                accent = SkyWave
            ),
            TourStep(
                title = "3. Slow Down, Loop & Capo",
                body = "Drop playback to 0.75x, set an A–B loop over hard bars, or slide Capo 0–12 to switch into comfortable open chords.",
                icon = Icons.Rounded.Loop,
                accent = AmberRoot
            ),
            TourStep(
                title = "4. Refine & Share",
                body = "Long-press any chord on the timeline to pick an alternative candidate, or tap Share to export your timestamped chord sheet.",
                icon = Icons.Rounded.Edit,
                accent = EmeraldAccent
            )
        )
    }

    var stepIndex by remember { mutableIntStateOf(0) }
    val current = steps[stepIndex]

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ChordCraft Quick Tour",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onDismiss) {
                    Text("Skip")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = current.accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        imageVector = current.icon,
                        contentDescription = null,
                        tint = current.accent,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = current.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    steps.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = if (idx == stepIndex) 18.dp else 7.dp, height = 7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (idx == stepIndex) current.accent
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (stepIndex < steps.lastIndex) {
                        stepIndex++
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(if (stepIndex < steps.lastIndex) "Next" else "Done")
            }
        },
        dismissButton = {
            if (stepIndex > 0) {
                TextButton(onClick = { stepIndex-- }) {
                    Text("Back")
                }
            }
        }
    )
}
