package com.omni.app.data.download

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_media")
data class DownloadedMedia(
    @PrimaryKey val id: String,
    val title: String,
    val filePath: String,
    val thumbnailUrl: String?,
    val isAudio: Boolean,
    val author: String = "Unknown",
    val format: String = "Unknown",
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''") val album: String = "",
    @ColumnInfo(defaultValue = "''") val genre: String = "",
    @ColumnInfo(defaultValue = "''") val year: String = "",
    @ColumnInfo(defaultValue = "''") val trackNumber: String = "",
    @ColumnInfo(defaultValue = "0") val durationMs: Long = 0L
)
