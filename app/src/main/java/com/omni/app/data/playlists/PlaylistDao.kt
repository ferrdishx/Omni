package com.omni.app.data.playlists

import androidx.room.*
import com.omni.app.data.download.DownloadedMedia
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class LocalPlaylist(@PrimaryKey val id: String, val name: String, val createdAt: Long)

@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "filePath"],
    foreignKeys =
        [
            ForeignKey(
                entity = LocalPlaylist::class,
                parentColumns = ["id"],
                childColumns = ["playlistId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices = [Index("playlistId")],
)
data class PlaylistEntry(
    val playlistId: String,
    val filePath: String,
    val mediaId: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val isAudio: Boolean,
    val format: String,
    val position: Int,
) {
    fun media() = DownloadedMedia(mediaId, title, filePath, thumbnailUrl, isAudio, author, format)
}

data class PlaylistSummary(
    val id: String,
    val name: String,
    val createdAt: Long,
    val trackCount: Int,
)

@Dao
abstract class PlaylistDao {
    @Query(
        "SELECT p.id, p.name, p.createdAt, COUNT(e.filePath) AS trackCount FROM playlists p LEFT JOIN playlist_entries e ON e.playlistId=p.id GROUP BY p.id ORDER BY p.createdAt DESC"
    )
    abstract fun observePlaylists(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlist_entries WHERE playlistId=:id ORDER BY position, filePath")
    abstract fun observeEntries(id: String): Flow<List<PlaylistEntry>>

    @Query("SELECT * FROM playlist_entries WHERE playlistId=:id ORDER BY position, filePath")
    abstract suspend fun entries(id: String): List<PlaylistEntry>

    @Insert abstract suspend fun insertPlaylist(playlist: LocalPlaylist)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertEntry(entry: PlaylistEntry)

    @Query("UPDATE playlists SET name=:name WHERE id=:id")
    abstract suspend fun rename(id: String, name: String)

    @Query("DELETE FROM playlists WHERE id=:id") abstract suspend fun delete(id: String)

    @Query("DELETE FROM playlist_entries WHERE playlistId=:id AND filePath=:path")
    abstract suspend fun remove(id: String, path: String)

    @Query("UPDATE playlist_entries SET position=:position WHERE playlistId=:id AND filePath=:path")
    abstract suspend fun setPosition(id: String, path: String, position: Int)

    @Query(
        "UPDATE playlist_entries SET title=:title, author=:author, thumbnailUrl=:artwork WHERE filePath=:path"
    )
    abstract suspend fun updateMetadata(
        path: String,
        title: String,
        author: String,
        artwork: String?,
    )

    suspend fun create(name: String): String {
        require(name.isNotBlank()) { "Enter a playlist name" }
        val id = UUID.randomUUID().toString()
        insertPlaylist(LocalPlaylist(id, name.trim(), System.currentTimeMillis()))
        return id
    }

    @Transaction
    open suspend fun append(id: String, media: List<DownloadedMedia>) {
        val existing = entries(id)
        val paths = existing.mapTo(mutableSetOf()) { it.filePath }
        var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
        media.forEach { item ->
            if (paths.add(item.filePath)) {
                insertEntry(
                    PlaylistEntry(
                        id,
                        item.filePath,
                        item.id,
                        item.title,
                        item.author,
                        item.thumbnailUrl,
                        item.isAudio,
                        item.format,
                        position++,
                    )
                )
            }
        }
    }

    @Transaction
    open suspend fun move(id: String, from: Int, to: Int) {
        val list = entries(id).toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        list.add(to, list.removeAt(from))
        list.forEachIndexed { index, entry -> setPosition(id, entry.filePath, index) }
    }
}
