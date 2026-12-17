package com.omni.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import com.omni.app.data.prefs.GlassPreferences
import com.omni.app.ui.components.backdrop.omniGlassSurface
import com.omni.app.ui.components.backdrop.LiquidBottomTab
import com.omni.app.ui.components.backdrop.LiquidBottomTabs
import com.omni.app.navigation.Screen
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScrollState

private data class NavigationTab(val key: String, val label: String, val symbol: SfSymbol)

private val tabs = listOf(
    NavigationTab(Screen.Home.route, "Home", SfSymbol.HouseFilled),
    NavigationTab(Screen.Downloads.route, "Downloads", SfSymbol.DownloadFilled),
    NavigationTab(Screen.Library.route, "Library", SfSymbol.MusicNoteSquareStackFilled),
    NavigationTab(Screen.Favorites.route, "Favorites", SfSymbol.StarFilled),
)

@Composable
fun LiquidNavigationBar(
    selectedRoute: String,
    navigationScroll: GlasmioNavigationScrollState,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    profile: GlassPreferences = GlassPreferences.Navigation,
) {
    if (backdrop == null) {
        NavigationBar(modifier = modifier, windowInsets = WindowInsets(0, 0, 0, 0)) {
            tabs.forEach { tab ->
                NavigationBarItem(
                    selected = tab.key == selectedRoute,
                    onClick = { onItemClick(tab.key) },
                    icon = { SfIcon(tab.symbol, null) },
                    label = { Text(tab.label) },
                )
            }
        }
        return
    }

    val index = tabs.indexOfFirst { it.key == selectedRoute }.coerceAtLeast(0)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, bottom = 10.dp)
            .height(64.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (navigationScroll.isCompact) {
            IconButton(
                onClick = navigationScroll::expand,
                modifier = Modifier.size(56.dp).omniGlassSurface(backdrop, Capsule(), scheme.surfaceContainer, profile),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor = scheme.primary,
                ),
            ) {
                SfIcon(tabs[index].symbol, "Expand navigation", tint = scheme.primary, size = 26.dp)
            }
        } else {
            LiquidBottomTabs(
                selectedTabIndex = { index },
                onTabSelected = { onItemClick(tabs[it].key) },
                backdrop = backdrop,
                profile = profile,
                tabsCount = tabs.size,
                modifier = Modifier.fillMaxWidth(),
            ) {
                tabs.forEachIndexed { tabIndex, tab ->
                    val active = tabIndex == index
                    val color = if (active) scheme.primary else scheme.onSurfaceVariant
                    LiquidBottomTab(
                        onClick = { onItemClick(tab.key) },
                        modifier = Modifier.semantics { selected = active },
                    ) {
                        SfIcon(tab.symbol, null, tint = color, size = 26.dp)
                        Text(tab.label, color = color, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
