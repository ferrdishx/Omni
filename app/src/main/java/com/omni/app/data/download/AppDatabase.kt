package com.omni.app.data.download

import android.content.Context
import com.omni.app.data.playlists.LocalPlaylist
import com.omni.app.data.playlists.PlaylistEntry
import com.omni.app.data.playlists.PlaylistDao
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.omni.app.data.favorites.FavoriteDao
import com.omni.app.data.favorites.FavoriteItem

@Database(
    entities = [DownloadedMedia::class, FavoriteItem::class, LocalPlaylist::class, PlaylistEntry::class],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `favorites` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL DEFAULT '',
                        `duration` TEXT NOT NULL DEFAULT '',
                        `thumbnailUrl` TEXT,
                        `isAudio` INTEGER NOT NULL,
                        `format` TEXT NOT NULL DEFAULT '',
                        `filePath` TEXT NOT NULL,
                        `website` TEXT NOT NULL DEFAULT '',
                        `fileSize` INTEGER NOT NULL DEFAULT 0,
                        `addedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("album", "genre", "year", "trackNumber").forEach { column ->
                    db.execSQL("ALTER TABLE downloaded_media ADD COLUMN `$column` TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE downloaded_media ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS playlists (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS playlist_entries (playlistId TEXT NOT NULL, filePath TEXT NOT NULL, mediaId TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, thumbnailUrl TEXT, isAudio INTEGER NOT NULL, format TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(playlistId, filePath), FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_entries_playlistId ON playlist_entries(playlistId)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "omni_database"
                )
                .addMigrations(MIGRATION_5_6, MIGRATION_7_8)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
