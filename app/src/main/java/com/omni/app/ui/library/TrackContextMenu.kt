package com.omni.app.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.omni.app.data.download.DownloadedMedia
import kotlin.math.roundToInt

@Composable
internal fun TrackContextMenu(
    media: DownloadedMedia,
    source: Rect,
    actions: List<Pair<String, () -> Unit>>,
    reducedMotion: Boolean,
    onClose: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val safeInsets = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val margin = with(density) { 14.dp.roundToPx() }
    val topInset = safeInsets.getTop(density)
    val bottomInset = safeInsets.getBottom(density)
    val position = remember(source, margin, topInset, bottomInset) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
                val top = topInset + margin
                val maxY = (windowSize.height - bottomInset - popupContentSize.height - margin)
                    .coerceAtLeast(top)
                val alignedX = if (layoutDirection == LayoutDirection.Ltr) source.left
                    else source.right - popupContentSize.width
                return IntOffset(
                    alignedX.roundToInt().coerceIn(margin, maxX),
                    source.top.roundToInt().coerceIn(top, maxY),
                )
            }
        }
    }
    Popup(position, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        val opening = remember { Animatable(if (reducedMotion) 540f else 0f) }
        LaunchedEffect(reducedMotion) {
            if (reducedMotion) opening.snapTo(540f)
            else opening.animateTo(540f, tween(540, easing = LinearEasing))
        }
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.width((configuration.screenWidthDp.dp - 28.dp).coerceIn(200.dp, 320.dp))
                .graphicsLayer {
                    val progress = GlasmioMenuMotion.previewProgress(opening.value)
                    alpha = progress.coerceIn(0f, 1f)
                    scaleX = .93f + .07f * progress
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(.15f, 0f)
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainerHigh,
                shadowElevation = 8.dp,
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    MediaCover(media, Modifier.size(62.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(media.title, fontWeight = FontWeight.SemiBold, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Text(media.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = colors.onSurfaceVariant)
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainerHigh.copy(alpha = .96f),
                shadowElevation = 12.dp,
            ) {
                LazyColumn(Modifier.heightIn(max = (configuration.screenHeightDp.dp - 138.dp).coerceIn(104.dp, 400.dp))) {
                    items(actions, key = { it.first }) { (label, action) ->
                        val tint = if (label == "Delete file") colors.error else colors.onSurface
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
                        if (label == "Delete file") HorizontalDivider(color = colors.outlineVariant)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable {
                                onClose()
                                action()
                            }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = tint)
                            Text(label, color = tint)
                        }
                    }
                }
            }
        }
    }
}
