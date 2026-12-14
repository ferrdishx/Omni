package com.omni.app.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundControlsSheet(
    viewModel: OmniPlayerViewModel,
    onClose: () -> Unit,
    onSleepTimer: (() -> Unit)? = null,
) {
    var section by remember { mutableStateOf("Equalizer") }
    val state by viewModel.soundState.collectAsStateWithLifecycle()
    val speed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val sampleRate by viewModel.sampleRate.collectAsStateWithLifecycle()
    val pitch by viewModel.playbackPitch.collectAsStateWithLifecycle()
    var savingPreset by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var presetError by remember { mutableStateOf<String?>(null) }
    if (savingPreset)
        AlertDialog(
            onDismissRequest = { savingPreset = false },
            title = { Text("Save preset") },
            text = {
                Column {
                    OutlinedTextField(
                        presetName,
                        {
                            presetName = it
                            presetError = null
                        },
                        label = { Text("Name") },
                        singleLine = true,
                    )
                    presetError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching { SoundEngine.savePreset(presetName) }
                            .onSuccess { savingPreset = false }
                            .onFailure { presetError = it.message }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { savingPreset = false }) { Text("Cancel") } },
        )
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Player controls", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            when (section) {
                                "Equalizer" ->
                                    if (state.enabled)
                                        "10-band audio processing · Edits apply immediately"
                                    else "Effects bypassed · Adjust settings, then enable"
                                "Playback" -> "Speed, pitch and sleep timer"
                                "Transitions" -> "Crossfade curves and temporary filters"
                                "Appearance" -> "Player layouts and motion"
                                else -> "Phone and SD card music folders"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
                }
            }
            item {
                ScrollableTabRow(
                    selectedTabIndex =
                        listOf("Equalizer", "Playback", "Transitions", "Appearance", "Folders")
                            .indexOf(section),
                    edgePadding = 0.dp,
                ) {
                    listOf("Equalizer", "Playback", "Transitions", "Appearance", "Folders")
                        .forEach { label ->
                            Tab(
                                selected = section == label,
                                onClick = { section = label },
                                text = { Text(label) },
                            )
                        }
                }
            }
            if (section == "Equalizer") {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Equalizer & effects",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Switch(state.enabled, SoundEngine::setEnabled)
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf("Flat", "Bass", "Vocal", "Treble", "Warm") +
                                state.customPresets.keys
                        ) { name ->
                            FilterChip(
                                selected = state.preset == name,
                                onClick = { SoundEngine.setPreset(name) },
                                enabled = true,
                                label = { Text(name) },
                            )
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.preset, style = MaterialTheme.typography.titleSmall)
                        TextButton(
                            onClick = {
                                presetName = ""
                                presetError = null
                                savingPreset = true
                            }
                        ) {
                            Text("Save preset")
                        }
                    }
                    EqualizerPanel(state, sampleRate)
                }
                if (state.bassAvailable)
                    item {
                        SoundSlider(
                            "Bass boost",
                            state.bass / 10f,
                            0f..100f,
                            { SoundEngine.setBass((it * 10).toInt()) },
                            { "${it.toInt()}%" },
                            state.enabled,
                        )
                    }
                if (state.spatialAvailable)
                    item {
                        SoundSlider(
                            "Spatial effect",
                            state.spatial / 10f,
                            0f..100f,
                            { SoundEngine.setSpatial((it * 10).toInt()) },
                            { "${it.toInt()}%" },
                            state.enabled,
                        )
                    }
                if (state.gainAvailable)
                    item {
                        SoundSlider(
                            "Loudness gain",
                            state.gain / 100f,
                            0f..6f,
                            { SoundEngine.setGain((it * 100).toInt()) },
                            { "+%.1f dB".format(Locale.US, it) },
                            state.enabled,
                        )
                    }
            }
            if (section == "Playback") {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Fade on play / pause")
                        Switch(
                            state.transportFade,
                            { SoundEngine.configureTransportFade(enabled = it) },
                        )
                    }
                    SoundSlider(
                        "Fade duration",
                        state.transportFadeMs.toFloat(),
                        120f..600f,
                        { SoundEngine.configureTransportFade(durationMs = it.toInt()) },
                        { "${it.toInt()} ms" },
                        enabled = state.transportFade,
                    )
                }
                item { HorizontalDivider() }
                item {
                    SoundSlider(
                        "Playback speed",
                        speed.coerceIn(0.3f, 3f),
                        0.3f..3f,
                        { viewModel.setPlaybackSpeed(kotlin.math.round(it * 10f) / 10f) },
                        { "%.2f×".format(Locale.US, it) },
                    )
                }
                item {
                    SoundSlider(
                        "Pitch",
                        pitch.coerceIn(0.5f, 2f),
                        0.5f..2f,
                        viewModel::setPitch,
                        { "%.2f×".format(Locale.US, it) },
                    )
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Skip silence")
                            Text(
                                "Skip quiet gaps during playback",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(state.skipSilence, SoundEngine::setSkipSilence)
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                SoundEngine.setPreset("Flat")
                                SoundEngine.setPreamp(0f)
                                SoundEngine.setBass(0)
                                SoundEngine.setSpatial(0)
                                SoundEngine.setGain(0)
                                SoundEngine.setSkipSilence(false)
                                viewModel.setPlaybackSpeed(1f)
                                viewModel.setPitch(1f)
                            }
                        ) {
                            Text("Reset")
                        }
                        onSleepTimer?.let { action ->
                            FilledTonalButton(onClick = action) { Text("Sleep timer") }
                        }
                    }
                }
            }
            if (section == "Transitions") item { TransitionsPanel() }
            if (section == "Appearance") item { AppearancePanel() }
            if (section == "Folders") item { com.omni.app.ui.library.FoldersPanel() }
        }
    }
}

@Composable
private fun SoundSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    format: (Float) -> String,
    enabled: Boolean = true,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                format(value),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Slider(
            value.coerceIn(range),
            onChange,
            valueRange = range,
            enabled = enabled,
            steps = if (label == "Playback speed") 26 else 0,
        )
    }
}
