package com.omni.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.omni.app.navigation.Screen
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScrollState
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationScrollHint
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

private val tabs = listOf(
    GlasmioTabItem(Screen.Home.route, "Home", SfSymbol.HouseFilled),
    GlasmioTabItem(Screen.Downloads.route, "Downloads", SfSymbol.DownloadFilled),
    GlasmioTabItem(Screen.Library.route, "Library", SfSymbol.MusicNoteSquareStackFilled),
    GlasmioTabItem(Screen.Favorites.route, "Favorites", SfSymbol.StarFilled),
)

@Composable
fun LiquidNavigationBar(
    selectedRoute: String,
    navigationScroll: GlasmioNavigationScrollState,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) {
        defaultGlassColors(scheme.surface.luminance() < .5f, scheme.primary)
    }
    CompositionLocalProvider(
        LocalGlassColors provides colors,
        LocalGlassAppearance provides GlassAppearance(),
    ) {
        if (backdrop != null) {
            GlasmioNavigationBar(
                items = tabs,
                selectedKey = selectedRoute,
                onSelected = onItemClick,
                onExpand = navigationScroll::expand,
                compactProgress = navigationScroll.compactProgress,
                compactSize = 56.dp,
                modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, bottom = 10.dp)
                    .glasmioNavigationScrollHint(navigationScroll.scrollHintProgress),
                backdrop = backdrop,
            )
        } else {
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
        }
    }
}
