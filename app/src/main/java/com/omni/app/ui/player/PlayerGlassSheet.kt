package com.omni.app.ui.player

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.luminance
import com.omni.app.ui.components.OmniGlasmioOverlayTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.launch

@Composable
internal fun PlayerGlassSheet(
    title: String,
    onClose: () -> Unit,
    backdrop: Backdrop?,
    topBarBlurProgress: Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val fallback = rememberCanvasBackdrop(surface)
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState()
    OmniGlasmioOverlayTheme(isDark = surface.luminance() < .5f) {
        GlasmioBackdropProvider(backdrop ?: fallback) {
            GlasmioBottomSheet(
                title = title,
                onDismissRequest = onClose,
                sheetState = sheetState,
                topBarBlurProgress = topBarBlurProgress,
                topBar = {
                    GlasmioSheetTopToolbar(title = title, actions = {
                        GlasmioSheetToolbarButton(onClick = { scope.launch { sheetState.hide() } }) {
                            SfIcon(SfSymbol.Close, "Close")
                        }
                    })
                },
                content = content,
            )
        }
    }
}
