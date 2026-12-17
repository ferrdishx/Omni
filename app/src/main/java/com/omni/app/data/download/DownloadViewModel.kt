package com.omni.app.data.download

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.omni.app.OmniApp
import com.omni.app.data.prefs.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

class DownloadViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as OmniApp).downloadRepository
    private val preferences = UserPreferences(app)
    private var scanJob: Job? = null
    private val inspectedMetadata = java.util.concurrent.ConcurrentHashMap<String, Pair<String, DownloadedMedia>>()

    val downloads: StateFlow<List<DownloadItem>> = repo.downloads

    val completedMedia: StateFlow<List<DownloadedMedia>> =
        repo.completedMedia.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _scannedFiles = MutableStateFlow<List<DownloadedMedia>>(emptyList())
    val scannedFiles: StateFlow<List<DownloadedMedia>> = _scannedFiles.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow("Date") // "Date", "Name", "Size"
    val sortOrder = _sortOrder.asStateFlow()

    private val _typeFilter = MutableStateFlow("All") // "All", "Audio", "Video"
    val typeFilter = _typeFilter.asStateFlow()

    val filteredFiles = combine(scannedFiles, searchQuery, sortOrder, typeFilter) { files, query, sort, type ->
        val filteredByType = when (type) {
            "Audio" -> files.filter { it.isAudio }
            "Video" -> files.filter { !it.isAudio }
            else -> files
        }

        val filteredByQuery = if (query.isBlank()) {
            filteredByType
        } else {
            filteredByType.filter { it.title.contains(query, ignoreCase = true) }
        }

        when (sort) {
            "Name" -> filteredByQuery.sortedBy { it.title }
            "Size" -> filteredByQuery.sortedByDescending { File(it.filePath).length() }
            else -> filteredByQuery.sortedByDescending { it.timestamp }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: String) {
        _sortOrder.value = order
    }

    fun setTypeFilter(type: String) {
        _typeFilter.value = type
    }

    val ytdlpSetupProgress: StateFlow<Float?> = repo.ytdlpSetupProgress

    init {
        viewModelScope.launch {
            combine(repo.completedMedia, repo.libraryRevision, com.omni.app.data.library.FolderLibrary.revision) { media, revision, folders -> Triple(media, revision, folders) }.collect {
                refreshScannedFiles()
            }
        }
    }

    fun enqueue(item: DownloadItem) = repo.enqueue(item)
    fun cancel(id: String)          = repo.cancel(id)
    fun retry(id: String)           = repo.retry(id)
    fun remove(id: String)          = repo.remove(id)

    fun deleteMedia(item: DownloadedMedia) {
        viewModelScope.launch {
            repo.deleteMedia(item)
            refreshScannedFiles()
        }
    }

    fun refresh() = refreshScannedFiles()

    fun refreshScannedFiles() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()

                val canReadAllFiles = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    android.os.Environment.isExternalStorageManager()
                val canReadAudio: Boolean
                val canReadVideo: Boolean
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    canReadAudio = canReadAllFiles || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.READ_MEDIA_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    canReadVideo = canReadAllFiles || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.READ_MEDIA_VIDEO
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    val canReadStorage = canReadAllFiles || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.READ_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                    canReadAudio = canReadStorage
                    canReadVideo = canReadStorage
                }

                val dbByPath = repo.completedMedia.first().distinctBy { it.filePath }.associateBy { it.filePath }
                val configuredDir = downloadDirectory(preferences.preferences.first().downloadPath)
                val audioExtensions = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "alac", "aiff")
                val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "3gp", "avi", "flv", "ts")
                val recognizedExtensions = when {
                    canReadAudio && canReadVideo -> audioExtensions + videoExtensions
                    canReadAudio -> audioExtensions
                    canReadVideo -> videoExtensions
                    else -> emptySet()
                }
                val localFiles = setOf(downloadDirectory(""), configuredDir)
                    .asSequence()
                    .filter { recognizedExtensions.isNotEmpty() && it.isDirectory && it.parentFile != null }
                    .flatMap { directory ->
                        directory.walkTopDown().onEnter { !it.name.startsWith('.') }
                    }
                    .filter { file ->
                        ensureActive()
                        file.extension.lowercase() in recognizedExtensions && file.isFile
                    }

                val physicalFiles = (dbByPath.keys.asSequence().map(::File).filter { it.isFile } + localFiles)
                    .distinctBy { it.absolutePath }

                val editor = com.omni.app.data.library.MediaEditor(context)
                val resultList = physicalFiles.toList().map { file ->
                    val dbMatch = dbByPath[file.absolutePath]
                    val base = if (dbMatch != null) {
                        dbMatch
                    } else {
                        val nameNoExt = file.nameWithoutExtension
                        val omniDir = file.parentFile?.parentFile
                        val thumbVideoDir = File(omniDir, ".thumbnails")
                        val thumbAudioDir = File(omniDir, ".thumbaudio")

                        val localThumb = File(file.parent, "$nameNoExt.jpg").takeIf { it.exists() }
                            ?: File(file.parent, "$nameNoExt.png").takeIf { it.exists() }
                            ?: File(thumbVideoDir, "$nameNoExt.jpg").takeIf { it.exists() }
                            ?: File(thumbAudioDir, "$nameNoExt.jpg").takeIf { it.exists() }

                        DownloadedMedia(
                            id = file.absolutePath,
                            title = file.name,
                            filePath = file.absolutePath,
                            thumbnailUrl = localThumb?.absolutePath ?: file.absolutePath,
                            isAudio = file.extension.lowercase() in audioExtensions,
                            author = "Local File",
                            format = file.extension.uppercase(),
                            timestamp = file.lastModified()
                        )
                    }
                    val signature = "${file.lastModified()}:${file.length()}"
                    val cached = inspectedMetadata[file.absolutePath]?.takeIf { entry ->
                        entry.first == signature && entry.second.thumbnailUrl?.let { !it.startsWith("/") || File(it).isFile } != false
                    }?.second
                    val metadata = cached ?: editor.inspect(base).also {
                        inspectedMetadata[file.absolutePath] = signature to it
                    }
                    base.copy(
                        title = if (dbMatch == null) metadata.title else base.title,
                        author = base.author.takeUnless { it == "Unknown" || it == "Local File" }.orEmpty().ifBlank { metadata.author },
                        album = base.album.ifBlank { metadata.album },
                        genre = base.genre.ifBlank { metadata.genre },
                        year = base.year.ifBlank { metadata.year },
                        trackNumber = base.trackNumber.ifBlank { metadata.trackNumber },
                        durationMs = metadata.durationMs,
                        thumbnailUrl = if (base.thumbnailUrl.isNullOrBlank() || base.thumbnailUrl == base.filePath ||
                            (base.thumbnailUrl.startsWith("/") && !File(base.thumbnailUrl).isFile)) metadata.thumbnailUrl else base.thumbnailUrl
                    )
                }.sortedByDescending { it.timestamp }

                ensureActive()
                val allResults = (resultList + com.omni.app.data.library.FolderLibrary.scan(context, dbByPath)).distinctBy { it.filePath }
                _scannedFiles.value = allResults
                repo.indexMedia(allResults.filter { it != dbByPath[it.filePath] })
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                android.util.Log.w("OmniLibrary", "Could not read downloaded files", e)
            }
        }
    }
}
