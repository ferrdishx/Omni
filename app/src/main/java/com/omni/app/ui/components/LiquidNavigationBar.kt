package com.omni.app.ui.components

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.omni.app.ui.components.backdrop.LiquidBottomTab
import com.omni.app.ui.components.backdrop.LiquidBottomTabs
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
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val glass =
        settings.glassNavigation &&
            !settings.lowPerfMode &&
            !settings.reduceAnimations &&
            Build.VERSION.SDK_INT >= 31 &&
            backdrop != null
    if (glass) {
        // Use the upstream catalogue component, including its draggable refracting selector.
        LiquidBottomTabs(
            selectedTabIndex = { selectedIndex },
            onTabSelected = { index -> onItemClick(items[index].route) },
            backdrop = backdrop!!,
            tabsCount = items.size,
            modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            items.forEachIndexed { index, item ->
                LiquidBottomTab(
                    onClick = { onItemClick(item.route) },
                    modifier = Modifier.semantics { selected = index == selectedIndex },
                ) {
                    Icon(
                        item.icon,
                        null,
                        Modifier.size(22.dp),
                        tint =
                            if (index == selectedIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        item.label,
                        color =
                            if (index == selectedIndex) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        NavigationBar(modifier = modifier, windowInsets = WindowInsets(0, 0, 0, 0)) {
            items.forEachIndexed { index, item ->
                NavigationBarItem(
                    selected = index == selectedIndex,
                    onClick = { onItemClick(item.route) },
                    icon = { Icon(item.icon, null) },
                    label = { Text(item.label) },
                )
            }
        }
    }
}
