package com.omni.app.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.shapes.Capsule
import com.omni.app.data.prefs.GlassPreferences
import com.omni.app.ui.components.backdrop.omniGlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import kotlin.math.roundToInt

@Composable
internal fun GlassSettingsDialog(
    navigation: GlassPreferences,
    miniplayer: GlassPreferences,
    reducedEffects: Boolean,
    onDismiss: () -> Unit,
    onApply: (GlassPreferences, GlassPreferences) -> Unit,
) {
    var navDraft by remember { mutableStateOf(navigation) }
    var miniDraft by remember { mutableStateOf(miniplayer) }
    var editingNavigation by remember { mutableStateOf(true) }
    val profile = if (editingNavigation) navDraft else miniDraft
    fun update(next: GlassPreferences) {
        if (editingNavigation) navDraft = next else miniDraft = next
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Liquid Glass") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = if (editingNavigation) 0 else 1) {
                    Tab(editingNavigation, { editingNavigation = true }, text = { Text("Navigation") })
                    Tab(!editingNavigation, { editingNavigation = false }, text = { Text("Miniplayer") })
                }
                GlassPreview(profile, editingNavigation)
                if (reducedEffects) {
                    Text(
                        "Reduced effects are active. The preview shows your full settings.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column(
                    Modifier.heightIn(max = 295.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassToggle("Enable glass", profile.enabled) { update(profile.copy(enabled = it)) }
                    GlassToggle(
                        "Live background",
                        profile.liveBackground,
                        enabled = profile.enabled,
                    ) { update(profile.copy(liveBackground = it)) }
                    Text(
                        "Enable Live background to see blur and refraction on the content behind the glass.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    GlassValue("Blur", profile.blurDp, 32, " dp", profile.enabled) {
                        update(profile.copy(blurDp = it))
                    }
                    GlassValue(
                        "Refraction", profile.refractionDp, 24, " dp",
                        profile.enabled && Build.VERSION.SDK_INT >= 33,
                    ) { update(profile.copy(refractionDp = it)) }
                    GlassValue("Tint opacity", profile.tintOpacity, 100, "%", profile.enabled) {
                        update(profile.copy(tintOpacity = it))
                    }
                    GlassValue("Edge highlight", profile.edgeHighlight, 100, "%", profile.enabled) {
                        update(profile.copy(edgeHighlight = it))
                    }
                    TextButton(onClick = {
                        update(if (editingNavigation) GlassPreferences.Navigation else GlassPreferences.Miniplayer)
                    }) { Text("Reset this surface") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(navDraft, miniDraft) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GlassToggle(label: String, checked: Boolean, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(
            checked, onToggle, enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun GlassValue(
    label: String,
    value: Int,
    max: Int,
    unit: String,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text("$value$unit")
        }
        Slider(
            value.toFloat(),
            { onChange(it.roundToInt()) },
            modifier = Modifier.semantics { contentDescription = label },
            valueRange = 0f..max.toFloat(),
            enabled = enabled,
        )
    }
}

private val previewTabs = listOf(SfSymbol.HouseFilled, SfSymbol.DownloadFilled, SfSymbol.MusicNoteSquareStackFilled, SfSymbol.StarFilled)

@Composable
private fun GlassPreview(profile: GlassPreferences, navigation: Boolean) {
    val colors = MaterialTheme.colorScheme
    val previewBackground = remember(colors) {
        Brush.horizontalGradient(
            0f to colors.tertiaryContainer,
            .33f to colors.tertiaryContainer,
            .34f to colors.surface,
            .58f to colors.surface,
            .59f to colors.secondaryContainer,
            1f to colors.secondaryContainer,
        )
    }
    val source = rememberCanvasBackdrop {
        if (profile.liveBackground) drawRect(previewBackground) else drawRect(colors.background)
    }
    val shape = if (navigation) Capsule() else RoundedCornerShape(30.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Live preview", style = MaterialTheme.typography.labelLarge)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(previewBackground).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.fillMaxWidth().height(54.dp).then(
                    if (profile.enabled) Modifier.omniGlassSurface(source, shape, colors.surfaceContainer, profile)
                    else Modifier.background(colors.surfaceContainer, shape),
                ).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (navigation) {
                    previewTabs.forEachIndexed { i, icon ->
                        SfIcon(icon, null, tint = if (i == 0) colors.primary else colors.onSurface, size = 23.dp)
                    }
                } else {
                    SfIcon(SfSymbol.MusicNote, null, tint = colors.primary, size = 22.dp)
                    Text("Miniplayer", Modifier.weight(1f).padding(horizontal = 8.dp),
                        color = colors.onSurface, maxLines = 1)
                    SfIcon(SfSymbol.PlayFilled, null, tint = colors.onSurface, size = 22.dp)
                }
            }
        }
    }
}
