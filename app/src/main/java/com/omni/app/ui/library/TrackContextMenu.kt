package com.omni.app.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.ui.components.OmniGlasmioOverlayTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

@Composable
internal fun TrackContextMenu(
    media: DownloadedMedia,
    source: Rect,
    actions: List<Pair<String, () -> Unit>>,
    backdrop: Backdrop,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    OmniGlasmioOverlayTheme(isDark = colors.surface.luminance() < .5f, colorScheme = colors, typography = typography) {
        GlasmioBackdropProvider(backdrop) {
            GlasmioCascadingMenu(
                anchorBounds = source,
                title = "Track options",
                expandedDescription = "Track options expanded",
                collapsedDescription = "Track options collapsed",
                onDismiss = onClose,
                morphFromAnchor = false,
                headerContentHeight = 78.dp,
                headerContent = {
                    Row(
                        Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MediaCover(media, Modifier.size(54.dp))
                        Column(Modifier.weight(1f)) {
                            Text(media.title, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            Text(media.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = colors.onSurfaceVariant)
                        }
                    }
                },
                items = actions.map { (label, action) ->
                    val icon = when (label) {
                        "Play" -> Icons.Rounded.PlayArrow
                        "Play next" -> Icons.Rounded.SkipNext
                        "Add to queue" -> Icons.Rounded.QueueMusic
                        "Add to playlist" -> Icons.Rounded.PlaylistAdd
                        "Add to favorites", "Remove from favorites" -> Icons.Rounded.Star
                        "Edit information" -> Icons.Rounded.Edit
                        "Share file" -> Icons.Rounded.Share
                        "Select track" -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.Delete
                    }
                    GlasmioCascadingMenuItem(
                        title = label,
                        onClick = action,
                        icon = { Icon(icon, null, Modifier.size(19.dp)) },
                        separatorBefore = label == "Delete file",
                        destructive = label == "Delete file",
                    )
                },
            )
        }
    }
}
