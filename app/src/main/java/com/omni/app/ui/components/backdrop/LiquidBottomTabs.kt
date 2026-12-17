// Copyright Kyant0. Apache-2.0. Adapted from AndroidLiquidGlass tag 1.0.6.
package com.omni.app.ui.components.backdrop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.shapes.Capsule

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = scheme.surfaceContainer.copy(alpha = .78f)
    val indicatorColor = if (scheme.surface.luminance() > .5f) Color.Black else Color.White

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val tabWidth = with(density) { (constraints.maxWidth - 8.dp.toPx()).coerceAtLeast(1f) / tabsCount }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val scope = rememberCoroutineScope()
        val latestWidth by rememberUpdatedState(tabWidth)
        val latestIsLtr by rememberUpdatedState(isLtr)
        val latestOnSelected by rememberUpdatedState(onTabSelected)
        val selectedIndex = selectedTabIndex()
        val drag = remember(scope, tabsCount) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = .001f,
                initialScale = 1f,
                pressedScale = 1.08f,
                onDragStarted = {},
                onDragStopped = {
                    val index = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    latestOnSelected(index)
                    animateToValue(index.toFloat())
                },
                onDrag = { _, amount ->
                    val direction = if (latestIsLtr) 1f else -1f
                    updateValue(targetValue + amount.x * direction / latestWidth)
                },
            )
        }
        LaunchedEffect(selectedIndex) {
            val index = selectedIndex.toFloat()
            if (drag.targetValue != index) drag.animateToValue(index)
        }

        // The plate samples a theme color. Tabs are drawn once and the pill is a simple overlay.
        Row(
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {},
                    onDrawSurface = { drawRect(containerColor) },
                )
                .height(64.dp)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        Box(
            Modifier.padding(horizontal = 4.dp)
                .graphicsLayer {
                    val position = if (isLtr) drag.value else tabsCount - 1f - drag.value
                    translationX = position * tabWidth
                    scaleX = drag.scaleX
                    scaleY = drag.scaleY
                }
                .then(drag.modifier)
                .clip(Capsule())
                .drawBehind { drawRect(indicatorColor, alpha = .10f + .06f * drag.pressProgress) }
                .height(56.dp)
                .fillMaxWidth(1f / tabsCount),
        )
    }
}
