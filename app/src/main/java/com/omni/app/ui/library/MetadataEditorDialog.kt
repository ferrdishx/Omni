package com.omni.app.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.data.library.MediaEditor
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun MetadataEditorDialog(
    media: DownloadedMedia,
    onClose: () -> Unit,
    onSaved: (DownloadedMedia) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(media.id) { mutableStateOf(media) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val canWriteTags =
        !media.filePath.startsWith("content://") &&
            File(media.filePath).extension.lowercase() in MediaEditor.tagFormats
    var writeTags by remember { mutableStateOf(canWriteTags) }
    val artworkPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { cover = it }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Edit media information") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncImage(
                    cover ?: draft.thumbnailUrl,
                    contentDescription = "Artwork",
                    modifier = Modifier.size(96.dp),
                )
                TextButton(
                    onClick = { artworkPicker.launch("image/*") },
                    enabled = !busy && !media.filePath.startsWith("content://"),
                ) {
                    Text("Change artwork")
                }
                OutlinedTextField(
                    draft.title,
                    { draft = draft.copy(title = it) },
                    label = { Text("Title") },
                    enabled = !busy,
                    singleLine = true,
                )
                OutlinedTextField(
                    draft.author,
                    { draft = draft.copy(author = it) },
                    label = { Text("Artist") },
                    enabled = !busy,
                    singleLine = true,
                )
                OutlinedTextField(
                    draft.album,
                    { draft = draft.copy(album = it) },
                    label = { Text("Album") },
                    enabled = !busy,
                    singleLine = true,
                )
                OutlinedTextField(
                    draft.genre,
                    { draft = draft.copy(genre = it) },
                    label = { Text("Genre") },
                    enabled = !busy,
                    singleLine = true,
                )
                OutlinedTextField(
                    draft.year,
                    { draft = draft.copy(year = it) },
                    label = { Text("Year") },
                    enabled = !busy,
                    singleLine = true,
                )
                OutlinedTextField(
                    draft.trackNumber,
                    { draft = draft.copy(trackNumber = it) },
                    label = { Text("Track number") },
                    enabled = !busy,
                    singleLine = true,
                )
                Row {
                    Checkbox(writeTags, { writeTags = it }, enabled = canWriteTags && !busy)
                    Text("Save tags inside the file", modifier = Modifier.padding(top = 12.dp))
                }
                Text(
                    if (canWriteTags)
                        "Artwork is embedded in MP3, M4A and FLAC. Other formats use the library artwork."
                    else if (media.filePath.startsWith("content://"))
                        "Document folders use library-only metadata editing."
                    else "This format supports library-only editing.",
                    style = MaterialTheme.typography.bodySmall,
                )
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Saving changes…")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && draft.title.isNotBlank(),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val saved =
                                MediaEditor(context)
                                    .save(
                                        draft.copy(
                                            title = draft.title.trim(),
                                            author = draft.author.trim(),
                                        ),
                                        cover,
                                        writeTags,
                                    )
                            onSaved(saved)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save this file"
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Cancel") } },
    )
}
