package com.omni.app.ui.player

import androidx.compose.ui.draw.drawWithCache
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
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
    LaunchedEffect(context) { TransitionSettings.initialize(context) }
    val settings by TransitionSettings.state.collectAsStateWithLifecycle()
    val status by TransitionSettings.status.collectAsStateWithLifecycle()
    val progress = TransitionSettings.progress.collectAsStateWithLifecycle()
    val pair by TransitionSettings.pair.collectAsStateWithLifecycle()
    val canPreview by TransitionSettings.canPreview.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlasmioGroupedList {
            PlayerToggleRow("Crossfade", settings.mode != "Off", {
                TransitionSettings.update(mode = if (it) "Crossfade" else "Off")
            })
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Quick", "Smooth", "Long", "Filtered")) { name ->
                PlayerChoiceButton(name, settings.preset == name) { TransitionSettings.preset(name) }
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
        Spacer(Modifier.fillMaxWidth().height(130.dp).drawWithCache {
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
            onDrawBehind {
                drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
                drawPath(outPath, outColor, style = Stroke(3.dp.toPx()))
                drawPath(inPath, inColor, style = Stroke(3.dp.toPx()))
                progress.value?.let {
                    val x = size.width * it
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                }
            }
        })
        Text(
            pair.second.ifBlank { "Next track" },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
        PlayerSoundSlider(
            "Crossfade duration", settings.seconds.toFloat(), 1f..12f,
            { TransitionSettings.update(seconds = it.roundToInt()) },
            { "${it.roundToInt()} seconds" }, step = 1f,
        )
        Text("Volume curve")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Equal power", "Linear", "S-curve")) { curve ->
                PlayerChoiceButton(curve, settings.curve == curve) { TransitionSettings.update(curve = curve) }
            }
        }
        PlayerSoundSlider(
            "Blend midpoint", settings.midpoint, 0.25f..0.75f,
            { TransitionSettings.update(midpoint = it) },
            { "${(it * 100).roundToInt()}%" },
        )
        Text("Transition filter")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("None", "Low-pass out", "High-pass in")) { effect ->
                PlayerChoiceButton(effect, settings.filter == effect) { TransitionSettings.update(filter = effect) }
            }
        }
        Text(
            "Filters only affect the overlap. Your saved equalizer stays intact.",
            style = MaterialTheme.typography.bodySmall,
        )
        GlasmioButton(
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
