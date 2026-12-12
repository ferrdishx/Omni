package com.omni.app.data.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import androidx.room.withTransaction
import com.omni.app.data.download.AppDatabase
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.data.ytdlp.YtDlpManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MediaEditor(private val context: Context) {
    companion object {
        private val editMutex = Mutex()
        val tagFormats = setOf("mp3", "m4a", "flac", "ogg", "opus", "mp4", "mkv", "mov", "wav")
        val coverFormats = setOf("mp3", "m4a", "flac")
    }

    suspend fun save(media: DownloadedMedia, cover: Uri?, writeTags: Boolean): DownloadedMedia =
        editMutex.withLock {
            withContext(Dispatchers.IO) {
                if (FolderLibrary.isDocument(media.filePath)) {
                    check(!writeTags && cover == null) { "Tag writing for document folders is not supported yet" }
                    val db = AppDatabase.getDatabase(context)
                    db.withTransaction {
                        db.downloadDao().insert(media)
                        db.favoriteDao().updateMetadata(media.filePath, media.title, media.author, media.thumbnailUrl)
                        db.playlistDao().updateMetadata(media.filePath, media.title, media.author, media.thumbnailUrl)
                    }
                    return@withContext media
                }
                val source = File(media.filePath)
                check(source.isFile) { "The media file could not be found" }
                val extension = source.extension.lowercase()
                val artFile =
                    cover?.let { uri ->
                        val directory = File(context.filesDir, "artwork").apply { mkdirs() }
                        val file = File(directory, "${java.util.UUID.randomUUID()}.jpg")
                        try {
                            val bitmap =
                                context.contentResolver.openInputStream(uri).use { input ->
                                    val options =
                                        android.graphics.BitmapFactory.Options().apply {
                                            inJustDecodeBounds = true
                                        }
                                    android.graphics.BitmapFactory.decodeStream(
                                        input,
                                        null,
                                        options,
                                    )
                                    val sample =
                                        (maxOf(options.outWidth, options.outHeight) / 1200)
                                            .coerceAtLeast(1)
                                    context.contentResolver.openInputStream(uri).use { bytes ->
                                        android.graphics.BitmapFactory.decodeStream(
                                            bytes,
                                            null,
                                            android.graphics.BitmapFactory.Options().apply {
                                                inSampleSize = sample
                                            },
                                        )
                                    }
                                } ?: error("Could not read the selected artwork")
                            file.outputStream().use {
                                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
                            }
                            bitmap.recycle()
                            file
                        } catch (error: Exception) {
                            file.delete()
                            throw error
                        }
                    }
                var preparedFile: File? = null
                var committed = false
                try {
                    if (writeTags) {
                        check(extension in tagFormats) {
                            "This format supports library-only metadata editing"
                        }
                        check(YtDlpManager.initialize(context)) {
                            "Could not start the media engine"
                        }
                        val temporary =
                            File(
                                source.parentFile,
                                ".omni-edit-${java.util.UUID.randomUUID()}.$extension",
                            )
                        preparedFile = temporary
                        run {
                            val command =
                                mutableListOf(
                                    File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
                                        .absolutePath,
                                    "-nostdin",
                                    "-y",
                                    "-i",
                                    source.absolutePath,
                                )
                            if (artFile != null && media.isAudio && extension in coverFormats) {
                                command +=
                                    listOf(
                                        "-i",
                                        artFile.absolutePath,
                                        "-map",
                                        "0:a",
                                        "-map",
                                        "1:v",
                                        "-c",
                                        "copy",
                                        "-c:v",
                                        "mjpeg",
                                        "-disposition:v",
                                        "attached_pic",
                                    )
                            } else {
                                command += listOf("-map", "0", "-c", "copy")
                            }
                            command +=
                                listOf(
                                    "-metadata",
                                    "title=${media.title}",
                                    "-metadata",
                                    "artist=${media.author}",
                                    "-metadata",
                                    "album=${media.album}",
                                    "-metadata",
                                    "genre=${media.genre}",
                                    "-metadata",
                                    "date=${media.year}",
                                    "-metadata",
                                    "track=${media.trackNumber}",
                                )
                            if (extension == "mp3") command += listOf("-id3v2_version", "3")
                            command += temporary.absolutePath
                            val builder = ProcessBuilder(command).redirectErrorStream(true)
                            val packages =
                                File(context.noBackupFilesDir, "youtubedl-android/packages")
                            builder.environment()["LD_LIBRARY_PATH"] =
                                File(packages, "ffmpeg/usr/lib").absolutePath
                            runInterruptible {
                                val process = builder.start()
                                try {
                                    val log =
                                        process.inputStream.bufferedReader().use { it.readText() }
                                    check(
                                        process.waitFor() == 0 &&
                                            temporary.isFile &&
                                            temporary.length() > 0
                                    ) {
                                        log.lines().takeLast(8).joinToString("\n").ifBlank {
                                            "The file could not be updated"
                                        }
                                    }
                                } finally {
                                    process.destroy()
                                }
                            }
                        }
                    }
                    val updated =
                        media.copy(thumbnailUrl = artFile?.absolutePath ?: media.thumbnailUrl)
                    withContext(NonCancellable) {
                        val db = AppDatabase.getDatabase(context)
                        val backup =
                            preparedFile?.let {
                                File(
                                    source.parentFile,
                                    ".omni-original-${java.util.UUID.randomUUID()}.$extension",
                                )
                            }
                        if (backup != null)
                            android.system.Os.rename(source.absolutePath, backup.absolutePath)
                        try {
                            preparedFile?.let {
                                android.system.Os.rename(it.absolutePath, source.absolutePath)
                            }
                            db.withTransaction {
                                db.downloadDao().insert(updated)
                                db.favoriteDao()
                                    .updateMetadata(
                                        updated.filePath,
                                        updated.title,
                                        updated.author,
                                        updated.thumbnailUrl,
                                    )
                                db.playlistDao()
                                    .updateMetadata(
                                        updated.filePath,
                                        updated.title,
                                        updated.author,
                                        updated.thumbnailUrl,
                                    )
                            }
                            committed = true
                            backup?.delete()
                        } catch (error: Exception) {
                            if (backup?.isFile == true)
                                android.system.Os.rename(backup.absolutePath, source.absolutePath)
                            throw error
                        }
                        runCatching {
                            MediaScannerConnection.scanFile(
                                context,
                                arrayOf(updated.filePath),
                                null,
                                null,
                            )
                        }
                    }
                    updated
                } finally {
                    preparedFile?.delete()
                    if (!committed) artFile?.delete()
                }
            }
        }

    suspend fun inspect(media: DownloadedMedia): DownloadedMedia =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (FolderLibrary.isDocument(media.filePath)) retriever.setDataSource(context, android.net.Uri.parse(media.filePath)) else retriever.setDataSource(media.filePath)
                fun tag(key: Int) = retriever.extractMetadata(key).orEmpty()
                var artwork = media.thumbnailUrl
                val localArtworkMissing =
                    artwork.isNullOrBlank() ||
                        artwork == media.filePath ||
                        (artwork.startsWith("/") && !File(artwork).isFile)
                if (localArtworkMissing && media.isAudio) {
                    retriever.embeddedPicture?.let { bytes ->
                        val directory = File(context.cacheDir, "embeddedArtwork").apply { mkdirs() }
                        val file =
                            File(
                                directory,
                                "${java.security.MessageDigest.getInstance("SHA-256").digest(media.filePath.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }}-${File(media.filePath).lastModified()}.img",
                            )
                        if (!file.isFile) file.writeBytes(bytes)
                        artwork = file.absolutePath
                    }
                }
                media.copy(
                    title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE).ifBlank { media.title },
                    author =
                        tag(MediaMetadataRetriever.METADATA_KEY_ARTIST).ifBlank { media.author },
                    album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM).ifBlank { media.album },
                    genre = tag(MediaMetadataRetriever.METADATA_KEY_GENRE).ifBlank { media.genre },
                    year = tag(MediaMetadataRetriever.METADATA_KEY_YEAR).ifBlank { media.year },
                    trackNumber =
                        tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER).ifBlank {
                            media.trackNumber
                        },
                    durationMs =
                        tag(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull()
                            ?: media.durationMs,
                    thumbnailUrl = artwork,
                )
            } catch (_: Exception) {
                media
            } finally {
                retriever.release()
            }
        }
}
