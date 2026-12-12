package com.omni.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omni.app.ui.player.audio.TransitionMath
import kotlin.math.roundToInt

@Composable
fun TransitionsPanel() {
    val context = LocalContext.current
    remember {
        TransitionSettings.initialize(context)
        true
    }
    val settings by TransitionSettings.state.collectAsState()
    val status by TransitionSettings.status.collectAsState()
    val progress by TransitionSettings.progress.collectAsState()
    val pair by TransitionSettings.pair.collectAsState()
    val canPreview by TransitionSettings.canPreview.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Crossfade editor", style = MaterialTheme.typography.titleLarge)
            Switch(
                settings.mode != "Off",
                { TransitionSettings.update(mode = if (it) "Crossfade" else "Off") },
            )
        }
        Text(
            "The next song is buffered before the overlap. Settings are saved automatically and apply to the next transition.",
            style = MaterialTheme.typography.bodySmall,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Quick", "Smooth", "Long", "Filtered")) { name ->
                FilterChip(
                    settings.preset == name,
                    { TransitionSettings.preset(name) },
                    label = { Text(name) },
                )
            }
        }
        Text(
            pair.first.ifBlank { "Current track" },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        val outColor = MaterialTheme.colorScheme.primary
        val inColor = MaterialTheme.colorScheme.tertiary
        val grid = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
            val outPath = Path()
            val inPath = Path()
            for (i in 0..100) {
                val gains = TransitionMath.envelope(i / 100f, settings.curve, settings.midpoint)
                val x = size.width * i / 100
                val yOut = size.height * (1 - gains[0])
                val yIn = size.height * (1 - gains[1])
                if (i == 0) {
                    outPath.moveTo(x, yOut)
                    inPath.moveTo(x, yIn)
                } else {
                    outPath.lineTo(x, yOut)
                    inPath.lineTo(x, yIn)
                }
            }
            drawPath(outPath, outColor, style = Stroke(3.dp.toPx()))
            drawPath(inPath, inColor, style = Stroke(3.dp.toPx()))
            progress?.let {
                val x = size.width * it
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
        }
        Text(
            pair.second.ifBlank { "Next track" },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        Text(
            "Volume envelopes · ${settings.seconds} seconds",
            style = MaterialTheme.typography.bodySmall,
        )
        Slider(
            settings.seconds.toFloat(),
            { TransitionSettings.update(seconds = it.roundToInt()) },
            valueRange = 1f..12f,
            steps = 10,
        )
        Text("Volume curve")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Equal power", "Linear", "S-curve")) { curve ->
                FilterChip(
                    settings.curve == curve,
                    { TransitionSettings.update(curve = curve) },
                    label = { Text(curve) },
                )
            }
        }
        Text("Blend midpoint: ${(settings.midpoint*100).roundToInt()}%")
        Slider(
            settings.midpoint,
            { TransitionSettings.update(midpoint = it) },
            valueRange = 0.25f..0.75f,
        )
        Text("Transition filter")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("None", "Low-pass out", "High-pass in")) { effect ->
                FilterChip(
                    settings.filter == effect,
                    { TransitionSettings.update(filter = effect) },
                    label = { Text(effect) },
                )
            }
        }
        Text(
            "Filters only affect the overlap. Your saved equalizer stays intact.",
            style = MaterialTheme.typography.bodySmall,
        )
        FilledTonalButton(
            enabled = canPreview && settings.mode != "Off",
            onClick = { TransitionSettings.previewRequest.value++ },
        ) {
            Text("Preview transition")
        }
        Text(
            "Preview jumps near the end of the current song and continues into the next queued song.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(status, color = MaterialTheme.colorScheme.primary)
    }
}
