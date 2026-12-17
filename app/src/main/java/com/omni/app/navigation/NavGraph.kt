package com.omni.app.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.navigation3.runtime.NavEntry
import com.omni.app.ui.downloads.DownloadsScreen
import com.omni.app.ui.favorites.FavoritesScreen
import com.omni.app.ui.home.HomeScreen
import com.omni.app.ui.library.LibraryScreen
import com.omni.app.ui.player.OmniPlayerViewModel
import com.omni.app.ui.settings.SettingsScreen
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationOperation
import io.github.neoruaa.glasmio.scaffold.GlasmioOverscrollHost
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.navigation.iosPopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosPredictivePopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosTransitionSpec

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Downloads : Screen("downloads")
    object Library : Screen("library")
    object Favorites : Screen("favorites")
    object Settings : Screen("settings")
}

private val tabRoutes = setOf(
    Screen.Home.route,
    Screen.Downloads.route,
    Screen.Library.route,
    Screen.Favorites.route,
)

@Composable
fun OmniNavHost(
    route: String,
    playerViewModel: OmniPlayerViewModel,
    reduceMotion: Boolean,
    pageScrollStates: MutableMap<String, ScrollableState>,
    onNavigate: (String) -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val backStack = remember(route) {
        if (route == Screen.Home.route) listOf(route) else listOf(Screen.Home.route, route)
    }
    val motion = remember {
        GlasmioNavHeaderMotion(route) { from, to, pop ->
            when {
                from in tabRoutes && to in tabRoutes -> GlasmioNavigationOperation.Tab
                pop -> GlasmioNavigationOperation.Pop
                else -> GlasmioNavigationOperation.Push
            }
        }
    }
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current.density
    val push = remember(layoutDirection, density) { iosTransitionSpec<String>(layoutDirection, density) }
    val pop = remember(layoutDirection, density) { iosPopTransitionSpec<String>(layoutDirection, density) }
    val predictivePop = remember(layoutDirection, density) {
        iosPredictivePopTransitionSpec<String>(layoutDirection, density)
    }
    val latestNavigate = rememberUpdatedState(onNavigate)
    val latestOpenPlayer = rememberUpdatedState(onOpenPlayer)
    val latestReduceMotion = rememberUpdatedState(reduceMotion)
    val entries: (String) -> NavEntry<String> = remember(playerViewModel, pageScrollStates) {
        { key ->
            NavEntry(key = key, contentKey = key) {
                val register: (ScrollableState) -> (() -> Unit) = remember(key, pageScrollStates) {
                    { state ->
                        pageScrollStates[key] = state
                        val unregister: () -> Unit = {
                            if (pageScrollStates[key] === state) pageScrollStates.remove(key)
                        }
                        unregister
                    }
                }
                CompositionLocalProvider(LocalNavigationScrollRegistration provides register) {
                    PageOverscroll(enabled = !latestReduceMotion.value) {
                        when (key) {
                            Screen.Home.route -> HomeScreen(
                                onSettingsClick = { latestNavigate.value(Screen.Settings.route) },
                                playerViewModel = playerViewModel,
                                onOpenPlayer = { latestOpenPlayer.value() },
                            )
                            Screen.Downloads.route -> DownloadsScreen(
                                playerViewModel = playerViewModel,
                                onNavigateToPlayer = { latestOpenPlayer.value() },
                            )
                            Screen.Library.route -> LibraryScreen(
                                playerViewModel = playerViewModel,
                                onNavigateToPlayer = { latestOpenPlayer.value() },
                            )
                            Screen.Favorites.route -> FavoritesScreen(
                                playerViewModel = playerViewModel,
                                onNavigateToPlayer = { latestOpenPlayer.value() },
                            )
                            Screen.Settings.route -> SettingsScreen(
                                onBack = { latestNavigate.value(Screen.Home.route) },
                                playerViewModel = playerViewModel,
                            )
                        }
                    }
                }
            }
        }
    }
    GlasmioNavDisplay(
        backStack = backStack,
        motion = motion,
        modifier = Modifier.fillMaxSize(),
        onBack = { onNavigate(Screen.Home.route) },
        swipeBackEnabled = !reduceMotion,
        retainedTabKeys = if (reduceMotion) emptySet() else tabRoutes,
        transitionSpec = {
            val from = initialState.entries.last().contentKey
            val to = targetState.entries.last().contentKey
            if (reduceMotion || (from in tabRoutes && to in tabRoutes)) {
                ContentTransform(EnterTransition.None, ExitTransition.None)
            } else push(this)
        },
        popTransitionSpec = {
            if (reduceMotion) ContentTransform(EnterTransition.None, ExitTransition.None)
            else pop(this)
        },
        predictivePopTransitionSpec = { edge ->
            if (reduceMotion) ContentTransform(EnterTransition.None, ExitTransition.None)
            else predictivePop(this, edge)
        },
        entryProvider = entries,
    )
}

@Composable
private fun PageOverscroll(enabled: Boolean, content: @Composable () -> Unit) {
    if (enabled) {
        GlasmioOverscrollHost { content() }
    } else {
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
