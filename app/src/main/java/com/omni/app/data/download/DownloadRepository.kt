package com.omni.app.data.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaScannerConnection
import android.os.Environment
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.omni.app.data.prefs.UserPreferences
import com.omni.app.data.ytdlp.YtDlpManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.FileOutputStream

class DownloadRepository(private val context: Context) {

    private val database = AppDatabase.getDatabase(context)
    private val downloadDao = database.downloadDao()
    private val notificationHelper = DownloadNotificationHelper(context)
    private val userPreferences = UserPreferences(context)

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    val completedMedia = downloadDao.getAllMedia()
    private val mutableLibraryRevision = MutableStateFlow(0)
    val libraryRevision = mutableLibraryRevision.asStateFlow()

    fun invalidateLibrary() { mutableLibraryRevision.update { it + 1 } }

    suspend fun indexMedia(media: List<DownloadedMedia>) {
        if (media.isNotEmpty()) downloadDao.insertAll(media)
    }

    suspend fun insertMedia(media: DownloadedMedia) {
        downloadDao.insert(media)
        MediaScannerConnection.scanFile(context, arrayOf(media.filePath), null, null)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val heightInPixels = Regex("""(\d+)p""", RegexOption.IGNORE_CASE)
    private val queueLock = Any()
    private val committingDownloads = mutableSetOf<String>()
    private val activeJobs = mutableMapOf<String, Job>()

    private val _ytdlpProgress = MutableStateFlow<Float?>(null)
    val ytdlpSetupProgress: StateFlow<Float?> = _ytdlpProgress.asStateFlow()

    fun ensureYtDlp() {
        if (YtDlpManager.isReady) return
        scope.launch { initializeEngine() }
    }

    private suspend fun initializeEngine(): Boolean {
        return try {
            YtDlpManager.initialize(context) { _ytdlpProgress.value = it }
        } finally {
            _ytdlpProgress.value = null
        }
    }

    private suspend fun downloadThumbnail(url: String?, targetFile: File): String? {
        if (url.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) {
            try {
                targetFile.parentFile?.mkdirs()

                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                if (result is SuccessResult) {
                    val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                    if (bitmap != null) {
                        FileOutputStream(targetFile).use { out ->
                            if (bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                                return@withContext targetFile.absolutePath
                            }
                        }
                    }
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    fun enqueue(item: DownloadItem) {
        synchronized(queueLock) {
            if (_downloads.value.any { it.id == item.id }) return
            _downloads.update { listOf(item) + it }
        }
        processQueue()
    }

    private fun processQueue() {
        scope.launch {
            val maxConcurrent = userPreferences.preferences.first().concurrentDownloads.coerceIn(1, 5)
            synchronized(queueLock) {
                val freeSlots = (maxConcurrent - activeJobs.size).coerceAtLeast(0)
                _downloads.value.asSequence()
                    .filter { it.status == DownloadStatus.QUEUED && it.id !in activeJobs }
                    .sortedBy { it.addedAt }
                    .take(freeSlots)
                    .forEach(::startDownload)
            }
        }
    }

    private fun update(id: String, transform: DownloadItem.() -> DownloadItem) {
        _downloads.update { items -> items.map { if (it.id == id) it.transform() else it } }
    }

    // Called while queueLock is held so the slot is reserved before the job runs.
    private fun startDownload(item: DownloadItem) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (!YtDlpManager.isReady) {
                    updateActive(item.id) { copy(status = DownloadStatus.FETCHING_INFO) }
                    check(initializeEngine()) { "Could not start the download engine" }
                }

                val prefs = userPreferences.preferences.first()
                val omniDir = downloadDirectory(prefs.downloadPath)
                val isAudio = item.type == DownloadType.AUDIO
                val outputDir = File(omniDir, if (isAudio) "Musics" else "Videos")
                check(outputDir.isDirectory || outputDir.mkdirs() || outputDir.isDirectory) {
                    "Could not create the download folder"
                }

                updateActive(item.id) { copy(status = DownloadStatus.FETCHING_INFO, progress = 0f) }
                var lastNotifiedPercent = -1
                val onProgress: (Float, String, String) -> Unit = { progress, speed, eta ->
                    synchronized(queueLock) {
                        if (isActive && _downloads.value.any { it.id == item.id && it.status != DownloadStatus.CANCELLED }) {
                            val status = if (progress >= 100f) DownloadStatus.CONVERTING else DownloadStatus.DOWNLOADING
                            update(item.id) { copy(status = status, progress = progress, speed = speed, eta = eta) }
                            val percent = progress.toInt()
                            if (percent != lastNotifiedPercent) {
                                notificationHelper.showProgressNotification(item.id, item.title, percent, speed)
                                lastNotifiedPercent = percent
                            }
                        }
                    }
                }

                val onMetadata: (YtDlpManager.VideoInfo) -> Unit = { info ->
                    synchronized(queueLock) {
                        if (isActive) {
                            update(item.id) {
                                copy(
                                    title = info.title ?: title,
                                    author = info.uploader ?: author,
                                    thumbnailUrl = info.thumbnailUrl ?: thumbnailUrl,
                                    fileSize = info.estimatedBytes?.let { "≈ %.1f MB".format(java.util.Locale.US, it / (1024.0 * 1024)) } ?: fileSize
                                )
                            }
                        }
                    }
                }
                val onStage: (DownloadStatus) -> Unit = { stage ->
                    synchronized(queueLock) {
                        if (isActive) updateActive(item.id) { copy(status = stage, speed = "", eta = "") }
                    }
                }
                val file = if (isAudio) {
                    YtDlpManager.downloadAudio(item, outputDir, onProgress, onMetadata, onStage)
                } else {
                    val maxHeight = heightInPixels.find(item.quality)?.groupValues?.get(1)?.toIntOrNull()
                    YtDlpManager.downloadVideo(item, outputDir, maxHeight, onProgress, onMetadata, onStage)
                }.getOrThrow()

                val resolvedItem = _downloads.value.firstOrNull { it.id == item.id } ?: item
                val resolvedTitle = resolvedItem.title.takeUnless {
                    it.isBlank() || it == "Downloading…" || it == "Fetching..."
                } ?: file.nameWithoutExtension
                val thumbnail = if (isAudio) {
                    val thumbFile = File(omniDir, ".thumbaudio/${file.nameWithoutExtension}.jpg")
                    downloadThumbnail(resolvedItem.thumbnailUrl, thumbFile) ?: resolvedItem.thumbnailUrl
                } else {
                    file.absolutePath
                }

                synchronized(queueLock) {
                    ensureActive()
                    committingDownloads.add(item.id)
                    update(item.id) { copy(status = DownloadStatus.SAVING) }
                }
                if (!isAudio && item.embedSubtitles) moveSubtitles(file, omniDir)

                val media = DownloadedMedia(
                    id = item.id,
                    title = resolvedTitle,
                    filePath = file.absolutePath,
                    thumbnailUrl = thumbnail,
                    isAudio = isAudio,
                    author = resolvedItem.author,
                    format = file.extension.ifBlank { item.format },
                    timestamp = System.currentTimeMillis()
                )
                insertMedia(media)
                update(item.id) {
                    copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 100f,
                        speed = "",
                        eta = "",
                        outputPath = file.absolutePath
                    )
                }
                notificationHelper.showCompletedNotification(item.id, media.title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                synchronized(queueLock) {
                    if (isActive) {
                        val details = e.message.orEmpty().trim()
                        val rawMessage = details.lineSequence().filter { it.trimStart().startsWith("ERROR:") }
                            .lastOrNull()?.trim() ?: details
                        val message = when {
                            details.contains("HTTP Error 403", true) -> "The site refused this download. Please try again in a moment."
                            details.contains("HTTP Error 500", true) -> "The source server failed. Try another link or retry later."
                            details.contains("DRM", true) -> "This source uses protected media and cannot be downloaded."
                            details.contains("HTTP Error 429", true) -> "The site is limiting requests. Wait a little before retrying."
                            details.contains("Requested format is not available", true) -> "No playable format was returned for this video. Please retry."
                            details.contains("Unsupported URL", true) -> "This link is not supported by the download engine."
                            details.contains("Sign in", true) || details.contains("LOGIN_REQUIRED", true) || details.contains("logged-in", true) || details.contains("login required", true) -> "This video requires sign-in. Try a publicly accessible video."
                            details.contains("timed out", true) -> "The connection timed out. Check your network and try again."
                            details.contains("No space left", true) -> "There is not enough free storage for this download."
                            details.contains("Permission denied", true) -> "Storage access was denied. Check the download folder and app permissions."
                            else -> rawMessage.ifBlank { "Download failed. Please try again." }
                        }
                        update(item.id) { copy(status = DownloadStatus.FAILED, errorMessage = message, errorDetails = details) }
                        notificationHelper.showFailedNotification(item.id, item.title, message)
                    }
                }
            }
        }
        activeJobs[item.id] = job
        job.invokeOnCompletion {
            synchronized(queueLock) {
                committingDownloads.remove(item.id)
                activeJobs.remove(item.id)
            }
            processQueue()
        }
        job.start()
    }

    private fun updateActive(id: String, transform: DownloadItem.() -> DownloadItem) {
        synchronized(queueLock) {
            update(id) { if (status == DownloadStatus.CANCELLED) this else transform() }
        }
    }

    private fun moveSubtitles(file: File, omniDir: File) {
        val subtitleDir = File(omniDir, ".subtitles")
        val subtitleExtensions = setOf("srt", "vtt", "ass")
        file.parentFile?.listFiles()?.forEach { subtitle ->
            if (subtitle.name.startsWith("${file.nameWithoutExtension}.") && subtitle.extension in subtitleExtensions) {
                subtitleDir.mkdirs()
                subtitle.renameTo(File(subtitleDir, subtitle.name))
            }
        }
    }

    fun cancel(id: String) {
        synchronized(queueLock) {
            val item = _downloads.value.firstOrNull { it.id == id } ?: return
            if (id in committingDownloads || item.status == DownloadStatus.COMPLETED ||
                item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELLED
            ) return
            update(id) { copy(status = DownloadStatus.CANCELLED, speed = "", eta = "") }
            activeJobs[id]?.cancel()
            notificationHelper.cancelNotification(id)
        }
        processQueue()
    }

    fun retry(id: String) {
        synchronized(queueLock) {
            if (_downloads.value.none {
                    it.id == id && (it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED)
                }
            ) return
            update(id) { copy(status = DownloadStatus.QUEUED, progress = 0f, speed = "", eta = "", errorMessage = null, errorDetails = null) }
        }
        processQueue()
    }

    fun remove(id: String) {
        synchronized(queueLock) {
            if (id in committingDownloads) return
            cancel(id)
            _downloads.update { items -> items.filter { it.id != id } }
            notificationHelper.cancelNotification(id)
        }
    }

    suspend fun deleteMedia(item: DownloadedMedia) {
        withContext(Dispatchers.IO) {
            val file = File(item.filePath)
            check(if (item.filePath.startsWith("content://")) android.provider.DocumentsContract.deleteDocument(context.contentResolver, android.net.Uri.parse(item.filePath)) else !file.exists() || file.delete()) { "The file could not be deleted. Check storage permissions." }
            downloadDao.deleteById(item.id)
            database.favoriteDao().deleteById(item.id)

            item.thumbnailUrl?.let {
                if (it.startsWith("/")) {
                    val thumbFile = File(it)
                    val generated = thumbFile.parentFile?.name in setOf(".thumbaudio", ".thumbnails", "artwork", "embeddedArtwork")
                    if (generated && thumbFile.absolutePath != file.absolutePath && thumbFile.exists()) thumbFile.delete()
                }
            }

            MediaScannerConnection.scanFile(context, arrayOf(item.filePath), null, null)
        }
    }
}

internal fun downloadDirectory(path: String): File {
    val customPath = path.removePrefix("primary:").trim('/')
    return if (customPath.isEmpty() || customPath == "Downloads/Omni") {
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Omni")
    } else {
        File(Environment.getExternalStorageDirectory(), customPath)
    }
}
