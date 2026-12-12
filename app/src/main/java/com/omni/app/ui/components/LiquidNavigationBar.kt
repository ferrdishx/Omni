package com.omni.app.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.omni.app.ui.theme.LocalOmniPreferences

data class LiquidNavItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun LiquidNavigationBar(
    items: List<LiquidNavItem>,
    selectedRoute: String?,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val settings = LocalOmniPreferences.current
    val reduced = settings.reduceAnimations || settings.lowPerfMode
    val glass =
        settings.glassNavigation &&
            !settings.lowPerfMode &&
            Build.VERSION.SDK_INT >= 31 &&
            backdrop != null
    val selected = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val position by
        animateFloatAsState(
            targetValue = selected.toFloat(),
            animationSpec = if (reduced) snap() else spring(dampingRatio = 0.9f, stiffness = 430f),
            label = "navigationPosition",
        )
    val shape = RoundedCornerShape(32.dp)
    val tint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (glass) 0.58f else 0.98f)
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .height(66.dp)
                .then(
                    if (glass)
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                vibrancy()
                                blur(12.dp.toPx())
                                lens(18.dp.toPx(), 7.dp.toPx())
                            },
                        )
                    else Modifier
                )
                .clip(shape)
                .background(tint)
                .border(
                    0.8.dp,
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                        )
                    ),
                    shape,
                )
    ) {
        val width = maxWidth / items.size.coerceAtLeast(1)
        Box(
            Modifier.offset(x = width * position + 4.dp, y = 4.dp)
                .width(width - 8.dp)
                .height(58.dp)
                .then(
                    if (glass)
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { RoundedCornerShape(28.dp) },
                            effects = {
                                vibrancy()
                                blur(3.dp.toPx())
                                lens(18.dp.toPx(), 10.dp.toPx())
                            },
                        )
                    else Modifier
                )
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.23f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        )
                    )
                )
                .border(
                    0.7.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                    RoundedCornerShape(28.dp),
                )
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by
                    animateFloatAsState(
                        if (pressed && !reduced) 0.91f else 1f,
                        if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 650f),
                        label = "navigationPress",
                    )
                val color by
                    animateColorAsState(
                        if (selected == index) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        tween(if (reduced) 0 else 180),
                        label = "navigationColor",
                    )
                Column(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected == index,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            onItemClick(item.route)
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(23.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        color = color,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
