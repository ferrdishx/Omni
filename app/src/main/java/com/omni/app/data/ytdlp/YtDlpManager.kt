package com.omni.app.data.ytdlp

import android.content.Context
import android.net.Uri
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import com.omni.app.R
import java.security.MessageDigest
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo as YtVideoInfo
import com.omni.app.data.download.AvailableFormat
import com.omni.app.data.download.DownloadItem
import com.omni.app.data.download.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

object YtDlpManager {

    private const val BUNDLED_ENGINE_VERSION = "2026.12.06"
    private const val BUNDLED_ENGINE_SHA256 = "72dc239eb5d7706361f166198753981d5353ef2d44672d0a5034a57ce595b26d"
    private const val METADATA_PREFIX = "OMNI_METADATA:"
    private const val OUTPUT_PATH_PREFIX = "OMNI_OUTPUT_PATH:"
    private val initializationMutex = Mutex()
    private val previewCache = LruCache<String, VideoInfo>(32)
    @Volatile
    private var engineCachePath: String? = null

    @Volatile
    var isReady = false
        private set

    private fun YoutubeDLRequest.addSearchOptions() {
        addOption("--socket-timeout", "20")
    }

    private fun YoutubeDLRequest.addDownloadOptions() {
        addOption("--socket-timeout", "30")
        addOption("--retries", "10")
        addOption("--force-ipv4")

        // Let the installed extractor select compatible YouTube clients.
        addOption("--remote-components", "ejs:github")
        engineCachePath?.let { addOption("--cache-dir", it) }
    }

    fun currentVersion(context: Context): String = listOfNotNull(
        YoutubeDL.getInstance().version(context),
        context.getSharedPreferences("download_engine", Context.MODE_PRIVATE).getString("bundled_engine_version", null)
    ).maxOrNull() ?: BUNDLED_ENGINE_VERSION

    suspend fun initialize(context: Context, onProgress: (Float) -> Unit = {}): Boolean =
        initializationMutex.withLock {
            if (isReady) return@withLock true
            withContext(Dispatchers.IO) {
                try {
                    engineCachePath = File(context.cacheDir, "yt-dlp").absolutePath
                    FFmpeg.getInstance().init(context)
                    val engine = YoutubeDL.getInstance()
                    engine.init(context)
                    val updatePrefs = context.getSharedPreferences("download_engine", Context.MODE_PRIVATE)
                    installBundledEngine(context, engine)
                    val now = System.currentTimeMillis()
                    val lastUpdate = updatePrefs.getLong("last_successful_update", 0L)
                    try {
                        if (now - lastUpdate >= 24 * 60 * 60 * 1000L) {
                            val updated = withTimeoutOrNull(8_000L) {
                                runInterruptible {
                                    engine.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
                                }
                                true
                            } ?: false
                            if (updated) updatePrefs.edit().putLong("last_successful_update", now).apply()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // The bundled engine also works offline.
                    }
                    onProgress(100f)
                    isReady = true
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
            }
        }

    private fun installBundledEngine(context: Context, engine: YoutubeDL) {
        val prefs = context.getSharedPreferences("download_engine", Context.MODE_PRIVATE)
        val installedVersion = engine.version(context).orEmpty()
        if (installedVersion >= BUNDLED_ENGINE_VERSION ||
            prefs.getString("bundled_engine_version", "") == BUNDLED_ENGINE_VERSION
        ) return

        val directory = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp")
        check(directory.isDirectory || directory.mkdirs()) { "Could not create the engine folder" }
        val temporary = File.createTempFile("engine-", ".tmp", directory)
        try {
            context.resources.openRawResource(R.raw.ytdlp).use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            }
            val digest = MessageDigest.getInstance("SHA-256")
            temporary.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val checksum = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(checksum == BUNDLED_ENGINE_SHA256) { "Bundled download engine failed verification" }
            check(temporary.renameTo(File(directory, "yt-dlp"))) { "Could not install the download engine" }
            prefs.edit()
                .putString("bundled_engine_version", BUNDLED_ENGINE_VERSION)
                .putLong("last_successful_update", System.currentTimeMillis())
                .apply()
        } finally {
            temporary.delete()
        }
    }

    data class VideoInfo(
        val title: String?,
        val thumbnailUrl: String?,
        val duration: Long?,
        val viewCount: Long?,
        val uploader: String?,
        val availableFormats: List<AvailableFormat> = emptyList(),
        val estimatedBytes: Long? = null
    )

    suspend fun fetchMediaPreview(url: String, context: Context): VideoInfo? =
        withContext(Dispatchers.IO) {
            previewCache.get(url)?.let { return@withContext it }
            val host = Uri.parse(MediaLinks.extract(url) ?: url).host?.lowercase().orEmpty()
            val isYouTube = host == "youtu.be" || host == "youtube.com" ||
                host.endsWith(".youtube.com") || host == "youtube-nocookie.com" ||
                host.endsWith(".youtube-nocookie.com")
            if (!isYouTube) return@withContext fetchVideoInfoWithFormats(url, context)
            try {
                withTimeoutOrNull(8_000L) {
                    runInterruptible {
                        val encodedUrl = URLEncoder.encode(url, "UTF-8")
                        val connection = URL("https://www.youtube.com/oembed?format=json&url=$encodedUrl")
                            .openConnection() as HttpURLConnection
                        connection.connectTimeout = 4_000
                        connection.readTimeout = 4_000
                        try {
                            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runInterruptible null
                            val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
                            val title = json.optString("title").takeIf { it.isNotBlank() }
                                ?: return@runInterruptible null
                            VideoInfo(
                                title = title,
                                uploader = json.optString("author_name").takeIf { it.isNotBlank() },
                                thumbnailUrl = json.optString("thumbnail_url").takeIf { it.startsWith("https://") },
                                duration = null,
                                viewCount = null
                            ).also { previewCache.put(url, it) }
                        } finally {
                            connection.disconnect()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    data class SearchResult(
        val id: String,
        val url: String,
        val title: String,
        val thumbnailUrl: String?,
        val duration: Int,
        val uploader: String?,
        val viewCountText: String? = null
    )

    suspend fun searchVideos(query: String, context: Context, count: Int = 20): List<SearchResult> = withContext(Dispatchers.IO) {
        check(initialize(context)) { "Could not initialize the download engine" }
        try {
            val request = YoutubeDLRequest("ytsearch$count:$query")
            request.addOption("--dump-single-json")
            request.addOption("--flat-playlist")
            request.addSearchOptions()
            val response = runInterruptible { YoutubeDL.getInstance().execute(request) }
            val json = response.out

            if (json.isBlank()) {
                return@withContext emptyList()
            }

            val root = JSONObject(json)
            val entriesArray = root.optJSONArray("entries")

            if (entriesArray == null) {
                return@withContext emptyList()
            }

            val results = mutableListOf<SearchResult>()

            for (i in 0 until entriesArray.length()) {
                val entry = entriesArray.optJSONObject(i) ?: continue
                val id = entry.optString("id")
                if (id.isEmpty()) continue

                val url = "https://www.youtube.com/watch?v=$id"

                var thumbUrl = if (entry.has("thumbnail")) entry.optString("thumbnail") else null
                if (thumbUrl.isNullOrEmpty() && entry.has("thumbnails")) {
                    val thumbs = entry.optJSONArray("thumbnails")
                    if (thumbs != null && thumbs.length() > 0) {
                        thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                    }
                }
                if (thumbUrl.isNullOrEmpty()) {
                    thumbUrl = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
                }

                results.add(
                    SearchResult(
                        id = id,
                        url = url,
                        title = entry.optString("title", "Unknown"),
                        thumbnailUrl = thumbUrl,
                        duration = entry.optInt("duration", 0),
                        uploader = entry.optString("uploader", "Unknown"),
                        viewCountText = entry.optString("view_count", "")
                    )
                )
            }
            results
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw e
        }
    }

    suspend fun fetchVideoInfoWithFormats(url: String, context: Context): VideoInfo? = withContext(Dispatchers.IO) {
        if (!initialize(context)) return@withContext null
        try {

            val request = YoutubeDLRequest(MediaLinks.extract(url) ?: url)
            request.addOption("--no-playlist")
            request.addDownloadOptions()

            request.addOption("--socket-timeout", "10")
            request.addOption("--extractor-retries", "1")
            val info: YtVideoInfo = withTimeoutOrNull(25_000L) {
                runInterruptible { YoutubeDL.getInstance().getInfo(request) }
            } ?: return@withContext null

            val formats = info.formats?.filter {
                it.height >= 144 && it.ext != "mhtml" &&
                    !it.vcodec.isNullOrBlank() && it.vcodec != "none" && !it.formatId.isNullOrBlank()
            }
                ?.map { f ->
                    val h = f.height
                    val fpsValue = f.fps
                    val label = "${h}p" + (if (fpsValue >= 49) "60" else "")

                    AvailableFormat(
                        formatId = f.formatId ?: "",
                        height = h,
                        fps = fpsValue,
                        ext = f.ext ?: "",
                        filesize = f.fileSize,
                        label = label
                    )
                }
                ?.sortedWith(compareByDescending<AvailableFormat> { it.height }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.filesize ?: 0L })
                ?.distinctBy { it.label } // keeps only 1 at home (ex: one 1080p, one 1080p60)
                ?.sortedByDescending { it.height } ?: emptyList()

            VideoInfo(
                title = info.title,
                thumbnailUrl = info.thumbnail,
                duration = info.duration.toLong(),
                viewCount = info.viewCount?.toLongOrNull() ?: 0L,
                uploader = info.uploader,
                availableFormats = formats
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    data class PlaylistInfo(
        val title: String,
        val author: String?,
        val videoCount: Int,
        val entries: List<PlaylistItem>
    )

    data class PlaylistItem(
        val url: String,
        val title: String,
        val duration: Int,
        val uploader: String?,
        val thumbnailUrl: String?
    )

    suspend fun fetchPlaylistInfo(url: String, context: Context): PlaylistInfo? = withContext(Dispatchers.IO) {
        if (!initialize(context)) return@withContext null
        try {

            val request = YoutubeDLRequest(MediaLinks.extract(url) ?: url)
            request.addOption("--flat-playlist")
            request.addOption("--dump-single-json")
            request.addSearchOptions()
            val response = runInterruptible { YoutubeDL.getInstance().execute(request) }
            val json = response.out

            if (json.isBlank()) {
                return@withContext null
            }

            val root = JSONObject(json)
            val title = root.optString("title", "Unknown Playlist")
            val uploader = if (root.has("uploader")) root.getString("uploader") else null
            val entriesArray = root.optJSONArray("entries")

            val playlistItems = mutableListOf<PlaylistItem>()
            if (entriesArray != null) {

                for (i in 0 until entriesArray.length()) {
                    val entry = entriesArray.optJSONObject(i) ?: continue
                    val id = entry.optString("id")
                    val entryUrl = entry.optString("url")

                    val fullUrl = when {
                        entryUrl.startsWith("http") -> entryUrl
                        id.isNotEmpty() -> "https://www.youtube.com/watch?v=$id"
                        else -> continue
                    }

                    var thumbUrl = if (entry.has("thumbnail")) entry.optString("thumbnail") else null
                    if (thumbUrl.isNullOrEmpty() && entry.has("thumbnails")) {
                        val thumbs = entry.optJSONArray("thumbnails")
                        if (thumbs != null && thumbs.length() > 0) {
                            thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
                        }
                    }

                    if (thumbUrl.isNullOrEmpty() && id.isNotEmpty()) {
                        thumbUrl = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
                    }

                    playlistItems.add(
                        PlaylistItem(
                            url = fullUrl,
                            title = entry.optString("title", "Unknown Video"),
                            duration = entry.optInt("duration", 0),
                            uploader = if (entry.has("uploader")) entry.getString("uploader") else uploader,
                            thumbnailUrl = thumbUrl
                        )
                    )
                }
            }

            PlaylistInfo(
                title = title,
                author = uploader,
                videoCount = playlistItems.size,
                entries = playlistItems
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadVideo(
        item: DownloadItem,
        outputDir: File,
        maxHeight: Int?,
        onProgress: (Float, String, String) -> Unit = { _, _, _ -> },
        onMetadata: (VideoInfo) -> Unit = {},
        onStage: (DownloadStatus) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        try {

            outputDir.mkdirs()
            val request = YoutubeDLRequest(MediaLinks.extract(item.url) ?: item.url)

            val fmt = when {
                item.selectedFormatId != null ->
                    "${item.selectedFormatId}+bestaudio/${item.selectedFormatId}"
                maxHeight != null -> {
                    if (item.prefer60fps)
                        "bestvideo[height<=$maxHeight][fps<=60]+bestaudio/bestvideo[height<=$maxHeight]+bestaudio/best[height<=$maxHeight]/best"
                    else
                        "bestvideo[height<=$maxHeight]+bestaudio/best[height<=$maxHeight]/best"
                }
                else ->
                    if (item.prefer60fps) "bestvideo[fps<=60]+bestaudio/bestvideo+bestaudio/best"
                    else "bestvideo+bestaudio/best"
            }

            request.addOption("-f", fmt)
            val container = item.format.lowercase()
            request.addOption("--merge-output-format", container)
            request.addOption("--remux-video", container)
            request.addOption("--no-playlist")
            request.addDownloadOptions()

            applyAdvancedOptions(request, item, isAudio = false)

            request.addOption("-o", "${outputDir.absolutePath}/${item.outputTemplate}")

            Result.success(executeDownload(request, onProgress, onStage) { info ->
                previewCache.put(item.url, info)
                onMetadata(info)
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadAudio(
        item: DownloadItem,
        outputDir: File,
        onProgress: (Float, String, String) -> Unit = { _, _, _ -> },
        onMetadata: (VideoInfo) -> Unit = {},
        onStage: (DownloadStatus) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        try {

            outputDir.mkdirs()
            val request = YoutubeDLRequest(MediaLinks.extract(item.url) ?: item.url)
            request.addOption("-f", "bestaudio/best")
            request.addOption("--extract-audio")
            request.addOption("--audio-format", item.format.lowercase().ifBlank { "mp3" })

            val bitrate = item.quality
                .replace("kbps", "").replace("K", "").trim()
                .takeIf { it.all { c -> c.isDigit() } } ?: "0"
            if (bitrate.isNotEmpty() && bitrate != "0") request.addOption("--audio-quality", "${bitrate}K")

            request.addOption("--no-playlist")
            request.addDownloadOptions()
            if (item.embedThumbnail) {
                request.addOption("--embed-thumbnail")
                request.addOption("--convert-thumbnails", "jpg")
            }

            applyAdvancedOptions(request, item, isAudio = true)

            request.addOption("-o", "${outputDir.absolutePath}/${item.outputTemplate}")

            Result.success(executeDownload(request, onProgress, onStage) { info ->
                previewCache.put(item.url, info)
                onMetadata(info)
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun executeDownload(
        request: YoutubeDLRequest,
        onProgress: (Float, String, String) -> Unit,
        onStage: (DownloadStatus) -> Unit,
        onMetadata: (VideoInfo) -> Unit
    ): File {
        request.addOption("--print", "after_move:${OUTPUT_PATH_PREFIX}%(filepath)j")
        request.addOption("--print", "before_dl:${METADATA_PREFIX}%(.{title,uploader,thumbnail,filesize,filesize_approx})j")
        request.addOption("--no-simulate")
        request.addOption("--progress")
        request.addOption("--newline")
        request.addOption("--no-quiet")
        val response = coroutineScope {
            val prepared = CompletableDeferred<Unit>()
            val execution = async {
                runInterruptible {
                    YoutubeDL.getInstance().execute(request) { progress, etaInSeconds, line ->
                        if (line.startsWith(METADATA_PREFIX)) {
                            val metadata = JSONObject(line.removePrefix(METADATA_PREFIX))
                            onMetadata(VideoInfo(
                                title = metadata.optString("title").takeIf { it.isNotBlank() && it != "null" },
                                uploader = metadata.optString("uploader").takeIf { it.isNotBlank() && it != "null" },
                                thumbnailUrl = metadata.optString("thumbnail").takeIf { it.startsWith("http") },
                                duration = null,
                                viewCount = null,
                                estimatedBytes = metadata.optLong("filesize").takeIf { it > 0 }
                                    ?: metadata.optLong("filesize_approx").takeIf { it > 0 }
                            ))
                            prepared.complete(Unit)
                        } else if (listOf("[ExtractAudio]", "[Merger]", "[VideoRemuxer]", "[VideoConvertor]").any { line.startsWith(it) }) {
                            onStage(DownloadStatus.CONVERTING)
                        } else if (listOf("[Metadata]", "[EmbedThumbnail]", "[EmbedSubtitle]", "[EmbedChapter]").any { line.startsWith(it) }) {
                            onStage(DownloadStatus.EMBEDDING)
                        } else if (line.startsWith("[download]") && progress.isFinite() && progress in 0f..100f) {
                            prepared.complete(Unit)
                            onProgress(progress, parseSpeed(line), formatEta(etaInSeconds))
                        }
                    }
                }
            }
            execution.invokeOnCompletion { cause ->
                if (cause == null) prepared.complete(Unit) else prepared.completeExceptionally(cause)
            }
            check(withTimeoutOrNull(60_000L) { prepared.await(); true } == true) {
                "Video preparation timed out. Please retry or check your connection."
            }
            execution.await()
        }

        val encodedPath = response.out.lineSequence()
            .lastOrNull { it.startsWith(OUTPUT_PATH_PREFIX) }
            ?.removePrefix(OUTPUT_PATH_PREFIX)
        val path = encodedPath?.let { JSONTokener(it).nextValue() as? String }
        val file = path?.let(::File)
        check(file != null && file.isFile && file.length() > 0) {
            "Could not find the final media file after processing"
        }
        return file
    }

    private fun applyAdvancedOptions(request: YoutubeDLRequest, item: DownloadItem, isAudio: Boolean) {

        if (item.speedLimit.isNotBlank()) {
            request.addOption("--rate-limit", item.speedLimit)
        }

        if (item.proxy.isNotBlank()) {
            request.addOption("--proxy", item.proxy)
        }

        request.addOption("--concurrent-fragments", item.maxFragments)

        if (item.cookieSource != com.omni.app.data.download.CookieSource.NONE) {
            val browser = when (item.cookieSource) {
                com.omni.app.data.download.CookieSource.CHROME -> "chrome"
                com.omni.app.data.download.CookieSource.FIREFOX -> "firefox"
                com.omni.app.data.download.CookieSource.EDGE -> "edge"
                com.omni.app.data.download.CookieSource.BRAVE -> "brave"
                else -> null
            }
            if (browser != null) {
                request.addOption("--cookies-from-browser", browser)
            }
        }

        if (item.embedSubtitles && !isAudio) {
            request.addOption("--write-subs")
            if (item.autoGeneratedSubtitles) {
                request.addOption("--write-auto-subs")
            }
            request.addOption("--sub-langs", item.subtitleLanguage)
            request.addOption("--convert-subs", "srt")

            request.addOption("--embed-subs")
        }

        if (item.embedChapters) {
            request.addOption("--embed-chapters")
        }
        if (item.splitByChapters) {
            request.addOption("--split-chapters")
        }

        if (item.writeMetadata) {
            request.addOption("--add-metadata")
        }

        if (item.sponsorBlockEnabled && !isAudio) {
            val categories = item.sponsorBlockCategories.joinToString(",")
            if (item.sponsorBlockAction == com.omni.app.data.download.SponsorBlockAction.REMOVE) {
                request.addOption("--sponsorblock-remove", categories)
            } else {
                request.addOption("--sponsorblock-mark", categories)
            }
        }

        if (item.startTime.isNotBlank() || item.endTime.isNotBlank()) {
            val start = item.startTime.ifBlank { "00:00:00" }
            val end = item.endTime.ifBlank { "99:59:59" }
            request.addOption("--download-sections", "*$start-$end")
        }

        val filters = mutableListOf<String>()
        if (item.normalizeAudio) {
            filters.add("loudnorm")
        }
        if (item.trimSilence) {
            filters.add("silenceremove=1:0:-50dB")
        }
        if (filters.isNotEmpty()) {
            request.addOption("--postprocessor-args", "ffmpeg:-af ${filters.joinToString(",")}")
        }

        if (item.customArgs.isNotBlank()) {
            item.customArgs.split(" ").filter { it.isNotBlank() }.forEach {
                request.addOption(it)
            }
        }
    }

    private fun parseSpeed(line: String): String = Regex("""\bat\s+(\S+)""").find(line)?.groupValues?.get(1).orEmpty()
    private fun formatEta(seconds: Long): String = if (seconds <= 0) "00:00" else String.format("%02d:%02d", seconds / 60, seconds % 60)
}
