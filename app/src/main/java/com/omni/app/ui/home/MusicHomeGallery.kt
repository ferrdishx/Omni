package com.omni.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.ui.library.MusicCoverCard

@Composable
fun MusicHomeGallery(
    media: List<DownloadedMedia>,
    listState: LazyListState,
    onPlay: (DownloadedMedia) -> Unit,
) {
    val music = remember(media) { media.filter { it.isAudio }.sortedByDescending { it.timestamp } }
    val recent = remember(music) { music.take(10) }
    val byArtist = remember(music) { music.distinctBy { it.author }.take(10) }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 190.dp)) {
        item {
            Text(
                "Your music",
                Modifier.padding(vertical = 16.dp),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        if (music.isEmpty())
            item {
                Text("Your collection starts here", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Search for music, paste a link, or add a folder in Library.",
                    Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        else {
            item {
                Text(
                    "Recently Added",
                    Modifier.padding(bottom = 14.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(recent, key = { it.id }) { track ->
                        MusicCoverCard(track, onPlay, Modifier.width(170.dp))
                    }
                }
            }
            item {
                Text(
                    "Made for your library",
                    Modifier.padding(top = 30.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(byArtist, key = { it.id }) { track ->
                        MusicCoverCard(track, onPlay, Modifier.width(142.dp))
                    }
                }
            }
        }
    }
}
