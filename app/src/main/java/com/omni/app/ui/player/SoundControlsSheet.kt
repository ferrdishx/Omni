package com.omni.app.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omni.app.ui.library.FoldersPanel
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val controlSections = listOf("Equalizer", "Playback", "Transitions", "Folders").map { it to it }
private val stockPresets = listOf("Flat", "Bass", "Vocal", "Treble", "Warm")

@Composable
fun SoundControlsSheet(
    viewModel: OmniPlayerViewModel,
    onClose: () -> Unit,
    onSleepTimer: (() -> Unit)? = null,
    backdrop: Backdrop? = null,
) {
    var section by remember { mutableStateOf("Equalizer") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    PlayerGlassSheet(
        title = "Player controls",
        onClose = onClose,
        backdrop = backdrop,
        topBarBlurProgress = if (listState.canScrollBackward) 1f else 0f,
    ) {
        val insets = LocalGlasmioSheetContentPadding.current
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = insets.calculateTopPadding() + 8.dp,
                bottom = insets.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                GlasmioSegmentedControl(
                    items = controlSections,
                    selected = section,
                    onSelected = {
                        section = it
                        scope.launch { listState.scrollToItem(0) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = section) {
                when (section) {
                    "Equalizer" -> PlayerEqualizerControls(viewModel)
                    "Playback" -> PlayerPlaybackControls(viewModel, onSleepTimer)
                    "Transitions" -> TransitionsPanel()
                    else -> FoldersPanel()
                }
            }
        }
    }
}

@Composable
private fun PlayerEqualizerControls(viewModel: OmniPlayerViewModel) {
    val state by viewModel.soundState.collectAsStateWithLifecycle()
    val sampleRate by viewModel.sampleRate.collectAsStateWithLifecycle()
    val presets = remember(state.customPresets) { stockPresets + state.customPresets.keys }
    var savingPreset by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var presetError by remember { mutableStateOf<String?>(null) }
    val alertBackdrop = rememberCanvasBackdrop(MaterialTheme.colorScheme.surface)
    GlasmioAlertDialog(
        onDismissRequest = { savingPreset = false },
        title = "Save preset",
        backdrop = alertBackdrop,
        visible = savingPreset,
        buttons = listOf(
            GlasmioAlertButtonSpec("Cancel", { savingPreset = false }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec("Save", {
                runCatching { SoundEngine.savePreset(presetName) }
                    .onSuccess { savingPreset = false }
                    .onFailure { presetError = it.message }
            }),
        ),
    ) {
        GlasmioTextField(
            value = presetName,
            onValueChange = {
                presetName = it
                presetError = null
            },
            placeholder = "Name",
        )
        presetError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlasmioGroupedList {
            PlayerToggleRow(
                "Equalizer & effects",
                state.enabled,
                SoundEngine::setEnabled,
                subtitle = if (state.enabled) "Edits apply immediately" else "Effects bypassed",
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets, key = { it }) { name ->
                PlayerChoiceButton(name, state.preset == name) { SoundEngine.setPreset(name) }
            }
        }
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Save preset",
                detail = state.preset,
                showTopSeparator = false,
                onClick = {
                    presetName = ""
                    presetError = null
                    savingPreset = true
                },
            )
        }
        EqualizerPanel(state, sampleRate)
        if (state.bassAvailable) {
            PlayerSoundSlider(
                "Bass boost", state.bass / 10f, 0f..100f,
                { SoundEngine.setBass((it * 10).roundToInt()) }, { "${it.toInt()}%" }, state.enabled,
            )
        }
        if (state.spatialAvailable) {
            PlayerSoundSlider(
                "Spatial effect", state.spatial / 10f, 0f..100f,
                { SoundEngine.setSpatial((it * 10).roundToInt()) }, { "${it.toInt()}%" }, state.enabled,
            )
        }
        if (state.gainAvailable) {
            PlayerSoundSlider(
                "Loudness gain", state.gain / 100f, 0f..6f,
                { SoundEngine.setGain((it * 100).roundToInt()) }, { "+%.1f dB".format(Locale.US, it) },
                state.enabled,
            )
        }
    }
}

@Composable
private fun PlayerPlaybackControls(viewModel: OmniPlayerViewModel, onSleepTimer: (() -> Unit)?) {
    val state by viewModel.soundState.collectAsStateWithLifecycle()
    val speed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val pitch by viewModel.playbackPitch.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlasmioGroupedList {
            PlayerToggleRow("Fade on play / pause", state.transportFade, {
                SoundEngine.configureTransportFade(enabled = it)
            })
        }
        PlayerSoundSlider(
            "Fade duration", state.transportFadeMs.toFloat(), 120f..600f,
            { SoundEngine.configureTransportFade(durationMs = it.roundToInt()) },
            { "${it.roundToInt()} ms" }, state.transportFade,
        )
        PlayerSoundSlider(
            "Playback speed", speed, .3f..3f, viewModel::setPlaybackSpeed,
            { "%.2f×".format(Locale.US, it) }, step = .1f,
        )
        PlayerSoundSlider(
            "Pitch", pitch, .5f..2f, viewModel::setPitch, { "%.2f×".format(Locale.US, it) },
        )
        GlasmioGroupedList {
            PlayerToggleRow(
                "Skip silence", state.skipSilence, SoundEngine::setSkipSilence,
                subtitle = "Skip quiet gaps during playback",
            )
            onSleepTimer?.let { GlasmioListRow("Sleep timer", onClick = it) }
            GlasmioListRow(
                title = "Reset playback and effects",
                showDisclosure = false,
                onClick = {
                    SoundEngine.setPreset("Flat")
                    SoundEngine.setPreamp(0f)
                    SoundEngine.setBass(0)
                    SoundEngine.setSpatial(0)
                    SoundEngine.setGain(0)
                    SoundEngine.setSkipSilence(false)
                    viewModel.setPlaybackSpeed(1f)
                    viewModel.setPitch(1f)
                },
            )
        }
    }
}

@Composable
internal fun PlayerToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    GlasmioListRow(
        title = label,
        subtitle = subtitle,
        showTopSeparator = false,
        trailing = {
            GlasmioSwitch(checked, onToggle, Modifier.semantics { contentDescription = label })
        },
    )
}

@Composable
internal fun PlayerSoundSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    format: (Float) -> String,
    enabled: Boolean = true,
    step: Float? = null,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(format(value), style = MaterialTheme.typography.labelLarge)
        }
        GlasmioSlider(
            value = value.coerceIn(range),
            onValueChange = { raw ->
                val next = if (step == null) raw else (raw / step).roundToInt() * step
                val clamped = next.coerceIn(range)
                if (abs(clamped - value) > .0001f) onChange(clamped)
            },
            modifier = Modifier.semantics { contentDescription = label },
            valueRange = range,
            enabled = enabled,
        )
    }
}

@Composable
internal fun PlayerChoiceButton(label: String, choiceSelected: Boolean, onClick: () -> Unit) {
    GlasmioButton(
        onClick = onClick,
        size = GlasmioButtonSize.Small,
        emphasis = if (choiceSelected) GlassEmphasis.Prominent else GlassEmphasis.Regular,
        sampleBackdrop = false,
        modifier = Modifier.semantics { selected = choiceSelected },
    ) { Text(label, maxLines = 1) }
}
