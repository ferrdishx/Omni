package com.omni.app.data.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.omni.app.data.download.DownloadedMedia
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow

object FolderLibrary {
    val revision = MutableStateFlow(0)
    val problems = MutableStateFlow<Map<String, String>>(emptyMap())
    val progress = MutableStateFlow<Int?>(null)

    fun roots(context: Context): Set<String> =
        context
            .getSharedPreferences("media_folders", 0)
            .getStringSet("roots", emptySet())
            .orEmpty()
            .toSet()

    fun add(context: Context, uri: Uri) {
        runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            .getOrElse {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        context
            .getSharedPreferences("media_folders", 0)
            .edit()
            .putStringSet("roots", roots(context) + uri.toString())
            .apply()
        revision.value++
    }

    fun remove(context: Context, root: String) {
        context
            .getSharedPreferences("media_folders", 0)
            .edit()
            .putStringSet("roots", roots(context) - root)
            .apply()
        context.contentResolver.persistedUriPermissions
            .firstOrNull { it.uri.toString() == root }
            ?.let { grant ->
                val flags =
                    (if (grant.isReadPermission)
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    else 0) or
                        (if (grant.isWritePermission)
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        else 0)
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(grant.uri, flags)
                }
            }

        revision.value++
    }

    fun isDocument(path: String) = path.startsWith("content://")

    fun uri(path: String): Uri = if (isDocument(path)) Uri.parse(path) else Uri.fromFile(File(path))

    fun available(context: Context, path: String): Boolean =
        if (!isDocument(path)) File(path).isFile
        else roots(context).any { path.startsWith(it + "/document/") }

    fun fileName(path: String): String =
        if (isDocument(path))
            runCatching { DocumentsContract.getDocumentId(Uri.parse(path)).substringAfterLast('/') }
                .getOrDefault(path)
        else File(path).name

    fun folder(path: String): String =
        if (isDocument(path))
            runCatching {
                    DocumentsContract.getDocumentId(Uri.parse(path)).substringBeforeLast('/')
                }
                .getOrDefault("External folder")
        else File(path).parent.orEmpty()

    suspend fun scan(
        context: Context,
        existing: Map<String, DownloadedMedia>,
    ): List<DownloadedMedia> {
        val result = mutableListOf<DownloadedMedia>()
        val errors = mutableMapOf<String, String>()
        progress.value = 0
        try {
            for (root in roots(context)) {
                val tree = Uri.parse(root)
                val pending = ArrayDeque<String>()
                pending.add(DocumentsContract.getTreeDocumentId(tree))
                val seen = mutableSetOf<String>()
                while (pending.isNotEmpty() && seen.size < 50000) {
                    currentCoroutineContext().ensureActive()
                    val id = pending.removeFirst()
                    if (!seen.add(id)) continue
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
                    try {
                        context.contentResolver
                            .query(
                                children,
                                arrayOf(
                                    "document_id",
                                    "_display_name",
                                    "mime_type",
                                    "last_modified",
                                ),
                                null,
                                null,
                                null,
                            )
                            ?.use { cursor ->
                                while (cursor.moveToNext()) {
                                    currentCoroutineContext().ensureActive()
                                    val childId = cursor.getString(0)
                                    val name = cursor.getString(1).orEmpty()
                                    val mime = cursor.getString(2).orEmpty()
                                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                        pending.add(childId)
                                        continue
                                    }
                                    val extension = name.substringAfterLast('.', "").lowercase()
                                    val audio =
                                        mime.startsWith("audio/") ||
                                            extension in
                                                setOf(
                                                    "mp3",
                                                    "m4a",
                                                    "flac",
                                                    "ogg",
                                                    "opus",
                                                    "wav",
                                                    "aac",
                                                    "aiff",
                                                    "alac",
                                                )
                                    if (
                                        !audio &&
                                            !mime.startsWith("video/") &&
                                            extension !in setOf("mp4", "mkv", "webm", "mov", "3gp")
                                    )
                                        continue
                                    val path =
                                        DocumentsContract.buildDocumentUriUsingTree(tree, childId)
                                            .toString()
                                    val old = existing[path]
                                    val base =
                                        old
                                            ?: DownloadedMedia(
                                                path,
                                                name.substringBeforeLast('.'),
                                                path,
                                                null,
                                                audio,
                                                "Local File",
                                                extension.uppercase(),
                                                timestamp = cursor.getLong(3),
                                            )
                                    result.add(
                                        if (
                                            old != null &&
                                                old.durationMs > 0 &&
                                                old.timestamp == cursor.getLong(3)
                                        )
                                            old
                                        else
                                            MediaEditor(context)
                                                .inspect(base.copy(timestamp = cursor.getLong(3)))
                                    )
                                }
                            }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        errors[root] = "Folder unavailable. Reconnect storage or select it again."
                    }
                    progress.value = result.size
                }
            }
            problems.value = errors
            return result
        } finally {
            progress.value = null
        }
    }
}
