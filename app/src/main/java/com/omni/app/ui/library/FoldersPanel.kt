package com.omni.app.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import com.omni.app.ui.components.OmniGlasmioOverlayTheme
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import com.omni.app.data.library.FolderLibrary

@Composable
fun FoldersPanel() {
    val context = LocalContext.current
    val revision by FolderLibrary.revision.collectAsState()
    val problems by FolderLibrary.problems.collectAsState()
    val progress by FolderLibrary.progress.collectAsState()
    val roots = remember(revision) { FolderLibrary.roots(context).toList() }
    var error by remember { mutableStateOf<String?>(null) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                runCatching { FolderLibrary.add(context, it) }.onFailure { error = it.message }
            }
        }
    OmniGlasmioOverlayTheme(isDark = MaterialTheme.colorScheme.surface.luminance() < .5f) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Music folders", style = MaterialTheme.typography.titleLarge)
            Text("Add a folder from this device or an SD card.", style = MaterialTheme.typography.bodySmall)
            GlasmioButton(onClick = { picker.launch(null) }, sampleBackdrop = false) { Text("Add folder") }
            progress?.let {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Scanning media: $it")
            }
            if (roots.isNotEmpty()) {
                GlasmioGroupedList {
                    roots.forEachIndexed { index, root ->
                        GlasmioListRow(
                            title = Uri.decode(root.substringAfterLast('/')),
                            subtitle = problems[root],
                            showTopSeparator = index > 0,
                        )
                        GlasmioListRow(
                            title = "Remove from library",
                            titleColor = MaterialTheme.colorScheme.error,
                            showDisclosure = false,
                            onClick = { FolderLibrary.remove(context, root) },
                        )
                    }
                }
            }
            if (roots.isNotEmpty()) {
                Text("Removing a folder from the library keeps its files on your device.",
                    style = MaterialTheme.typography.bodySmall)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
