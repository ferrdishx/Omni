package com.omni.app.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlasmioDisplayCutoutFixEnabled
import io.github.neoruaa.glasmio.core.defaultGlassColors

@Composable
internal fun OmniGlasmioOverlayTheme(
    isDark: Boolean,
    colorScheme: ColorScheme = MaterialTheme.colorScheme,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val colors = defaultGlassColors(isDark, colorScheme.primary)
    // The activity already owns the edge-to-edge inset callbacks.
    CompositionLocalProvider(LocalGlasmioDisplayCutoutFixEnabled provides false) {
        GlasmioTheme(
            isDark = isDark,
            colorScheme = colorScheme,
            typography = typography,
            colors = colors.copy(container = colors.container.copy(alpha = if (isDark) .34f else .44f)),
            appearance = GlassAppearance(glassDiffusion = .10f),
            content = content,
        )
    }
}
