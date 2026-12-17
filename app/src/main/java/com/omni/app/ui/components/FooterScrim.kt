package com.omni.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Composable
internal fun FooterScrim(tint: Color, opacity: () -> Float, modifier: Modifier = Modifier) {
    val gradient = remember(tint) {
        Brush.verticalGradient(
            0f to tint.copy(alpha = 0f),
            .65f to tint.copy(alpha = .80f),
            1f to tint,
        )
    }
    Box(
        modifier.fillMaxWidth().drawWithCache {
            onDrawBehind { drawRect(gradient, alpha = opacity().coerceIn(0f, 1f)) }
        },
    )
}
