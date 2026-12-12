package com.omni.app.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun TransitionsPanel() {
    val context = LocalContext.current
    remember {
        TransitionSettings.initialize(context)
        true
    }
    val settings by TransitionSettings.state.collectAsState()
    val status by TransitionSettings.status.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Song transitions", style = MaterialTheme.typography.titleLarge)
        listOf(
                "Off" to "Play each track in full.",
                "Crossfade" to "Overlap the outgoing and incoming songs for a fixed duration.",
                "AutoMix" to
                    "Estimate tempo and intro/outro energy to choose the overlap and skip leading silence. Experimental; does not match keys or stretch beats.",
            )
            .forEach { (mode, description) ->
                OutlinedCard(
                    onClick = { TransitionSettings.update(mode = mode) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp)) {
                        RadioButton(
                            settings.mode == mode,
                            { TransitionSettings.update(mode = mode) },
                        )
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(mode, style = MaterialTheme.typography.titleMedium)
                            Text(description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        Text(
            if (settings.mode == "AutoMix") "Maximum overlap: ${settings.seconds} s"
            else "Overlap: ${settings.seconds} s"
        )
        Slider(
            settings.seconds.toFloat(),
            { TransitionSettings.update(seconds = it.toInt()) },
            valueRange = 1f..12f,
            steps = 10,
            enabled = settings.mode != "Off",
        )
        Text("Volume curve", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                settings.equalPower,
                { TransitionSettings.update(equalPower = true) },
                label = { Text("Equal power") },
            )
            FilterChip(
                !settings.equalPower,
                { TransitionSettings.update(equalPower = false) },
                label = { Text("Linear") },
            )
        }
        Text(status, color = MaterialTheme.colorScheme.primary)
        Text(
            "Audio queues only. Pause, seek, manual skips and repeat-one end the overlap safely. Tracks that cannot be analyzed use the crossfade duration.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
