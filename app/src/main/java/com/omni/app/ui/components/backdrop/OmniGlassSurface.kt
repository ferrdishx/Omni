package com.omni.app.ui.components.backdrop

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.omni.app.data.prefs.GlassPreferences

internal fun Modifier.omniGlassSurface(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color,
    profile: GlassPreferences,
    allowEffects: Boolean = true,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        if (allowEffects && profile.blurDp > 0) blur(profile.blurDp.dp.toPx())
        if (allowEffects && Build.VERSION.SDK_INT >= 33 && profile.refractionDp > 0) {
            val depth = profile.refractionDp.dp.toPx()
            lens(depth, depth * 1.25f)
        }
    },
    highlight = { Highlight.Default.copy(alpha = profile.edgeHighlight / 100f) },
    onDrawSurface = { drawRect(tint.copy(alpha = profile.tintOpacity / 100f)) },
)
