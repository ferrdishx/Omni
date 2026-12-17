package com.omni.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeAction
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeActions
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import kotlin.math.abs

@Composable
fun QueueSheet(viewModel: OmniPlayerViewModel, onClose: () -> Unit, backdrop: Backdrop? = null) {
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val current by viewModel.queueIndex.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffleModeEnabled.collectAsStateWithLifecycle()
    val repeat by viewModel.repeatMode.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    var revealedItem by remember { mutableStateOf<String?>(null) }
    val itemKeys = remember(queue) {
        val counts = mutableMapOf<String, Int>()
        queue.map { item ->
            val occurrence = counts.getOrDefault(item.mediaId, 0)
            counts[item.mediaId] = occurrence + 1
            "${item.mediaId}#$occurrence"
        }
    }
    PlayerGlassSheet(
        title = "Up next",
        onClose = onClose,
        backdrop = backdrop,
        topBarBlurProgress = if (listState.canScrollBackward) 1f else 0f,
    ) {
        val insets = LocalGlasmioSheetContentPadding.current
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = insets.calculateTopPadding() + 8.dp,
                bottom = insets.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerChoiceButton("Shuffle", shuffle) { viewModel.toggleShuffle() }
                    PlayerChoiceButton(
                        if (repeat == androidx.media3.common.Player.REPEAT_MODE_ONE) "Repeat one" else "Repeat",
                        repeat != androidx.media3.common.Player.REPEAT_MODE_OFF,
                    ) { viewModel.toggleRepeatMode() }
                }
                GlasmioListRow(
                    title = "Clear upcoming",
                    enabled = current + 1 < queue.size,
                    showDisclosure = false,
                    onClick = viewModel::clearUpcoming,
                )
            }
            items(queue.size, key = { itemKeys[it] }) { index ->
                val item = queue[index]
                val latestIndex by rememberUpdatedState(index)
                val latestCount by rememberUpdatedState(queue.size)
                val key = itemKeys[index]
                GlasmioListSwipeActions(
                    revealed = revealedItem == key,
                    onRevealedChange = { revealed ->
                        if (revealed) revealedItem = key
                        else if (revealedItem == key) revealedItem = null
                    },
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)),
                    actions = {
                        GlasmioListSwipeAction(
                            systemName = "trash",
                            onClick = {
                                revealedItem = null
                                viewModel.removeQueueItem(index)
                            },
                            containerColor = MaterialTheme.colorScheme.error,
                            contentDescription = "Remove track",
                        )
                    },
                ) {
                    GlasmioListRow(
                        title = item.mediaMetadata.title?.toString().orEmpty(),
                        subtitle = if (index == current) "Now playing"
                            else item.mediaMetadata.artist?.toString().orEmpty(),
                        modifier = Modifier.semantics {
                            customActions = listOf(CustomAccessibilityAction("Remove track") {
                                viewModel.removeQueueItem(index)
                                true
                            })
                        }.background(
                            if (index == current) MaterialTheme.colorScheme.primary.copy(alpha = .10f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                            androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        ),
                        leading = {
                            AsyncImage(
                                item.mediaMetadata.artworkUri,
                                null,
                                Modifier.size(44.dp).clip(
                                    androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                                ),
                                contentScale = ContentScale.Crop,
                            )
                        },
                        onClick = { viewModel.skipToQueueItem(index) },
                        trailing = {
                            Icon(
                                Icons.Rounded.DragHandle,
                                "Reorder track",
                                Modifier.size(32.dp).pointerInput(itemKeys[index]) {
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
                        },
                    )
                }
            }
        }
    }
}
