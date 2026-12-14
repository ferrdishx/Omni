package com.omni.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(viewModel: OmniPlayerViewModel, onClose: () -> Unit) {
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val current by viewModel.queueIndex.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffleModeEnabled.collectAsStateWithLifecycle()
    val repeat by viewModel.repeatMode.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    ModalBottomSheet(
        onDismissRequest = onClose,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxHeight(0.85f).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Up next", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${queue.size} tracks · Hold a handle to reorder",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close queue") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(shuffle, { viewModel.toggleShuffle() }, label = { Text("Shuffle") })
                FilterChip(
                    repeat != androidx.media3.common.Player.REPEAT_MODE_OFF,
                    { viewModel.toggleRepeatMode() },
                    label = {
                        Text(
                            if (repeat == androidx.media3.common.Player.REPEAT_MODE_ONE)
                                "Repeat one"
                            else "Repeat"
                        )
                    },
                )
            }
            TextButton(onClick = viewModel::clearUpcoming, enabled = current + 1 < queue.size) {
                Text("Clear upcoming")
            }
            LazyColumn(
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    queue.size,
                    key = { index ->
                        "${queue[index].mediaId}#${queue.take(index).count { it.mediaId == queue[index].mediaId }}"
                    },
                ) { index ->
                    val item = queue[index]
                    val latestIndex by rememberUpdatedState(index)
                    val latestCount by rememberUpdatedState(queue.size)
                    Row(
                        Modifier.fillMaxWidth()
                            .background(
                                if (index == current) MaterialTheme.colorScheme.primaryContainer
                                else androidx.compose.ui.graphics.Color.Transparent,
                                androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f)
                                .clickable { viewModel.skipToQueueItem(index) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                item.mediaMetadata.artworkUri,
                                null,
                                Modifier.size(44.dp)
                                    .clip(
                                        androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                                    ),
                                contentScale = ContentScale.Crop,
                            )
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(
                                    item.mediaMetadata.title?.toString().orEmpty(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    if (index == current) "Now playing"
                                    else item.mediaMetadata.artist?.toString().orEmpty(),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.removeQueueItem(index) }) {
                            Icon(Icons.Rounded.Close, "Remove track", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            Icons.Rounded.DragHandle,
                            "Reorder track",
                            Modifier.size(32.dp).pointerInput(item.mediaId) {
                                var distance = 0f
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { distance = 0f },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        distance += delta.y
                                        if (abs(distance) > with(density) { 64.dp.toPx() }) {
                                            val target =
                                                (latestIndex + if (distance > 0) 1 else -1)
                                                    .coerceIn(0, latestCount - 1)
                                            viewModel.moveQueueItem(latestIndex, target)
                                            distance = 0f
                                        }
                                    },
                                )
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
