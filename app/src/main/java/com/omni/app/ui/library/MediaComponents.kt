package com.omni.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.ui.theme.LocalOmniPreferences
import java.io.File

@Composable
fun MediaCover(media: DownloadedMedia, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preferences = LocalOmniPreferences.current
    val request =
        remember(media.thumbnailUrl, media.filePath, preferences.reduceAnimations) {
            val source =
                media.thumbnailUrl?.takeIf { it.startsWith("http") || File(it).isFile }
                    ?: media.filePath
            ImageRequest.Builder(context)
                .data(source)
                .size(256)
                .crossfade(!preferences.reduceAnimations && !preferences.lowPerfMode)
                .apply {
                    if (!media.isAudio && source == media.filePath)
                        decoderFactory(VideoFrameDecoder.Factory())
                }
                .build()
        }
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (media.isAudio) Icons.Rounded.MusicNote else Icons.Rounded.Videocam,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AsyncImage(
            request,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

fun mediaDuration(durationMs: Long): String {
    if (durationMs <= 0) return ""
    val seconds = durationMs / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
