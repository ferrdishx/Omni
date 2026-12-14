package com.omni.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun MusicPill(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
        shape = CircleShape,
        color = if (selected) colors.onSurface.copy(alpha = .16f) else colors.surfaceContainer,
        contentColor = if (selected) colors.onSurface else colors.onSurfaceVariant,
    ) {
        Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
            label()
        }
    }
}
