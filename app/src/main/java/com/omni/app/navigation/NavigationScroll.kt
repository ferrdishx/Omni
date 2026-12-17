package com.omni.app.navigation

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalNavigationScrollRegistration =
    staticCompositionLocalOf<((ScrollableState) -> (() -> Unit))?> { null }

@Composable
internal fun BindNavigationScroll(state: ScrollableState?) {
    val register = LocalNavigationScrollRegistration.current
    DisposableEffect(state, register) {
        val unregister = if (state != null) register?.invoke(state) else null
        onDispose { unregister?.invoke() }
    }
}
