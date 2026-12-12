package com.omni.app.ui.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal class QueueStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("omni_queue", Context.MODE_PRIVATE)

    fun saveQueue(player: Player) {
        val entries = JSONArray()
        repeat(player.mediaItemCount) { index ->
            val item = player.getMediaItemAt(index)
            val metadata = item.mediaMetadata
            entries.put(
                JSONObject().apply {
                    put("id", item.mediaId)
                    put("uri", item.localConfiguration?.uri?.toString().orEmpty())
                    put("title", metadata.title?.toString().orEmpty())
                    put("artist", metadata.artist?.toString().orEmpty())
                    put("album", metadata.albumTitle?.toString().orEmpty())
                    put("artwork", metadata.artworkUri?.toString().orEmpty())
                    put("type", metadata.mediaType ?: MediaMetadata.MEDIA_TYPE_MUSIC)
                }
            )
        }
        prefs.edit().putString("items", entries.toString()).apply()
        savePosition(player)
    }

    fun savePosition(player: Player) {
        prefs
            .edit()
            .putString("current_id", player.currentMediaItem?.mediaId.orEmpty())
            .putInt("index", player.currentMediaItemIndex.coerceAtLeast(0))
            .putLong("position", player.currentPosition.coerceAtLeast(0L))
            .apply()
    }

    fun restore(player: Player) {
        val items =
            runCatching {
                    val entries = JSONArray(prefs.getString("items", "[]"))
                    (0 until entries.length()).mapNotNull { index ->
                        val json = entries.getJSONObject(index)
                        val uri = Uri.parse(json.optString("uri"))
                        if (
                            uri.toString().isBlank() ||
                                (uri.scheme == "file" && !File(uri.path.orEmpty()).isFile) ||
                                (uri.scheme == "content" && !com.omni.app.data.library.FolderLibrary.available(context, uri.toString()))
                        )
                            return@mapNotNull null
                        val metadata =
                            MediaMetadata.Builder()
                                .setTitle(json.optString("title"))
                                .setArtist(json.optString("artist"))
                                .setAlbumTitle(json.optString("album"))
                                .setMediaType(json.optInt("type", MediaMetadata.MEDIA_TYPE_MUSIC))
                                .apply {
                                    json
                                        .optString("artwork")
                                        .takeIf { it.isNotBlank() }
                                        ?.let { setArtworkUri(Uri.parse(it)) }
                                }
                                .build()
                        MediaItem.Builder()
                            .setMediaId(json.optString("id"))
                            .setUri(uri)
                            .setMediaMetadata(metadata)
                            .build()
                    }
                }
                .getOrElse { emptyList() }
        if (items.isEmpty()) return
        val previousId = prefs.getString("current_id", "")
        val index =
            items.indexOfFirst { it.mediaId == previousId }.takeIf { it >= 0 }
                ?: prefs.getInt("index", 0).coerceIn(items.indices)
        player.setMediaItems(items, index, prefs.getLong("position", 0L).coerceAtLeast(0L))
        player.prepare()
    }
}
