package com.omni.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import com.omni.app.OmniApp
import com.omni.app.data.download.DownloadStatus
import com.omni.app.data.download.downloadDirectory
import com.omni.app.data.prefs.UserPreferences
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StorageUsage(
    val audio: Long,
    val video: Long,
    val artwork: Long,
    val cache: Long,
    val temporary: Long,
    val engine: Long,
    val packageSize: Long,
)

private fun File.bytesOnDisk(): Long =
    if (isFile) length() else walkTopDown().filter { it.isFile }.sumOf { it.length() }

private fun storageSize(bytes: Long): String =
    if (bytes >= 1024L * 1024 * 1024) "%.2f GB".format(Locale.US, bytes / (1024.0 * 1024 * 1024))
    else "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024))

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
fun StorageDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { (context.applicationContext as OmniApp).downloadRepository }
    val downloads by repository.downloads.collectAsState()
    val active =
        downloads.any {
            it.status in
                setOf(
                    DownloadStatus.QUEUED,
                    DownloadStatus.FETCHING_INFO,
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.CONVERTING,
                    DownloadStatus.EMBEDDING,
                    DownloadStatus.SAVING,
                )
        }
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf<StorageUsage?>(null) }
    var pendingCleanup by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var roots by remember { mutableStateOf<List<File>>(emptyList()) }
    fun isTemporary(file: File): Boolean =
        file.name.endsWith(".part") ||
            file.name.endsWith(".ytdl") ||
            Regex(".*\\.part-Frag\\d+$").matches(file.name) ||
            (file.name.startsWith(".omni-edit-") &&
                System.currentTimeMillis() - file.lastModified() > 3_600_000L)
    LaunchedEffect(refresh) {
        usage =
            withContext(Dispatchers.IO) {
                val settings = UserPreferences(context).preferences.first()
                val directories =
                    listOf(downloadDirectory(""), downloadDirectory(settings.downloadPath))
                        .distinctBy { it.absolutePath }
                roots = directories
                val files =
                    directories
                        .flatMap { root -> root.walkTopDown().filter { it.isFile }.toList() }
                        .distinctBy { it.absolutePath }
                val audioExtensions =
                    setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "aac", "aiff", "alac")
                val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "ts", "flv")
                StorageUsage(
                    audio =
                        files
                            .filter {
                                it.extension.lowercase() in audioExtensions && !isTemporary(it)
                            }
                            .sumOf { it.length() },
                    video =
                        files
                            .filter {
                                it.extension.lowercase() in videoExtensions && !isTemporary(it)
                            }
                            .sumOf { it.length() },
                    artwork =
                        files
                            .filter { it.parentFile?.name in setOf(".thumbaudio", ".thumbnails") }
                            .sumOf { it.length() } +
                            File(context.filesDir, "artwork").bytesOnDisk(),
                    cache = context.cacheDir.bytesOnDisk(),
                    temporary = files.filter(::isTemporary).sumOf { it.length() },
                    engine = context.noBackupFilesDir.bytesOnDisk(),
                    packageSize =
                        File(context.applicationInfo.sourceDir).length() +
                            File(context.applicationInfo.nativeLibraryDir).bytesOnDisk(),
                )
            }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Storage") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (usage == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                usage?.let { current ->
                    listOf(
                            "Music" to current.audio,
                            "Videos" to current.video,
                            "Artwork" to current.artwork,
                            "Cache" to current.cache,
                            "Temporary downloads" to current.temporary,
                            "Engine data" to current.engine,
                            "Installed package & libraries" to current.packageSize,
                        )
                        .forEach { (name, size) ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    name,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(storageSize(size), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                }
                HorizontalDivider()
                OutlinedButton(onClick = { pendingCleanup = "cache" }, enabled = !active && !busy) {
                    Text("Clear cache")
                }
                OutlinedButton(
                    onClick = { pendingCleanup = "temporary" },
                    enabled = !active && !busy,
                ) {
                    Text("Remove temporary downloads")
                }
                if (active)
                    Text(
                        "Cleanup is available after active downloads finish.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Close") } },
    )
    pendingCleanup?.let { kind ->
        AlertDialog(
            onDismissRequest = { pendingCleanup = null },
            title = {
                Text(if (kind == "cache") "Clear cached data?" else "Remove temporary downloads?")
            },
            text = {
                Text(
                    if (kind == "cache") "Artwork and engine caches will be rebuilt when needed."
                    else "Partial downloads will lose their saved progress."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCleanup = null
                        busy = true
                        scope.launch {
                            try {
                                val removed =
                                    withContext(Dispatchers.IO) {
                                        val diskCache = context.imageLoader.diskCache
                                        if (kind == "cache") diskCache?.clear()
                                        val targets =
                                            if (kind == "cache")
                                                context.cacheDir.listFiles().orEmpty().filter {
                                                    it.canonicalFile !=
                                                        diskCache
                                                            ?.directory
                                                            ?.toFile()
                                                            ?.canonicalFile
                                                }
                                            else
                                                roots.flatMap { root ->
                                                    root
                                                        .walkTopDown()
                                                        .filter { it.isFile && isTemporary(it) }
                                                        .toList()
                                                }
                                        targets.count {
                                            if (it.isDirectory) it.deleteRecursively()
                                            else it.delete()
                                        }
                                    }
                                context.imageLoader.memoryCache?.clear()
                                repository.invalidateLibrary()
                                message = "Removed $removed cached or temporary entries"
                                refresh++
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = e.message ?: "Some cached entries could not be removed"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !active,
                ) {
                    Text("Clear")
                }
            },
            dismissButton = { TextButton(onClick = { pendingCleanup = null }) { Text("Cancel") } },
        )
    }
}
