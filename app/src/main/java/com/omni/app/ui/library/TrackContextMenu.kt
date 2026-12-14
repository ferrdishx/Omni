package com.omni.app.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.omni.app.data.download.DownloadedMedia

@Composable
internal fun TrackContextMenu(
    media: DownloadedMedia,
    actions: List<Pair<String, () -> Unit>>,
    reducedMotion: Boolean,
    onClose: () -> Unit,
) {
    val opening = remember { Animatable(if (reducedMotion) 540f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) opening.snapTo(540f)
        else opening.animateTo(540f, tween(540, easing = LinearEasing))
    }
    Dialog(onDismissRequest = onClose) {
        Surface(
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                val progress = GlasmioMenuMotion.previewProgress(opening.value)
                alpha = progress.coerceIn(0f, 1f)
                scaleX = .9f + .1f * progress
                scaleY = scaleX
            },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            LazyColumn(Modifier.heightIn(max = 540.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MediaCover(media, Modifier.size(54.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(media.title, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            if (media.author.isNotBlank()) Text(media.author, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(actions, key = { it.first }) { (label, action) ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { onClose(); action() }.padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(label, color = if (label == "Delete file") MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
