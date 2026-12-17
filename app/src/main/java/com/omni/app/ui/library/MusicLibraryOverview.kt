package com.omni.app.ui.library

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omni.app.navigation.BindNavigationScroll
import com.omni.app.data.download.DownloadedMedia

@Composable
fun MusicLibraryOverview(
    media: List<DownloadedMedia>,
    onCategory: (String) -> Unit,
    onPlay: (DownloadedMedia) -> Unit,
    onMenu: (DownloadedMedia, Rect) -> Unit,
) {
    val recent = remember(media) { media.sortedByDescending { it.timestamp }.take(12) }
    val listState = rememberLazyListState()
    BindNavigationScroll(listState)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 190.dp),
    ) {
        item {
            listOf(
                    "Playlists" to Icons.Rounded.QueueMusic,
                    "Artists" to Icons.Rounded.Mic,
                    "Albums" to Icons.Rounded.Album,
                    "Tracks" to Icons.Rounded.MusicNote,
                    "Folders" to Icons.Rounded.FolderOpen,
                )
                .forEach { (name, icon) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onCategory(name) }
                            .padding(vertical = 17.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            icon,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            if (name == "Tracks") "Songs" else name,
                            Modifier.weight(1f).padding(start = 20.dp),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(start = 46.dp),
                    )
                }
            Text(
                "Recently Added",
                Modifier.padding(top = 28.dp, bottom = 16.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (recent.isEmpty())
            item {
                Text(
                    "Add music from Downloads or choose a folder on your phone or SD card.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        items(recent.chunked(2)) { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                row.forEach { track -> MusicCoverCard(track, onPlay, Modifier.weight(1f), onMenu) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun MusicCoverCard(
    track: DownloadedMedia,
    onPlay: (DownloadedMedia) -> Unit,
    modifier: Modifier = Modifier,
    onMenu: ((DownloadedMedia, Rect) -> Unit)? = null,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val interaction = if (onMenu == null) Modifier.clickable { onPlay(track) }
        else Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }
            .combinedClickable(onClick = { onPlay(track) }, onLongClick = { onMenu(track, bounds) })
    Column(modifier.then(interaction)) {
        MediaCover(track, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(
            track.title,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            track.author,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
