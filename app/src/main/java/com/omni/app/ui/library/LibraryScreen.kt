package com.omni.app.ui.library

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop as glasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop as rememberGlasmioBackdrop
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omni.app.navigation.BindNavigationScroll
import com.omni.app.data.download.*
import com.omni.app.data.favorites.FavoriteViewModel
import com.omni.app.data.playlists.PlaylistEntry
import com.omni.app.ui.player.OmniPlayerViewModel
import com.omni.app.ui.theme.LocalOmniPreferences
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: DownloadViewModel = viewModel(),
    favoriteViewModel: FavoriteViewModel = viewModel(),
    playerViewModel: OmniPlayerViewModel,
    onNavigateToPlayer: () -> Unit = {},
) {
    var showFolders by remember { mutableStateOf(false) }
    if (showFolders)
        AlertDialog(
            onDismissRequest = { showFolders = false },
            confirmButton = { TextButton(onClick = { showFolders = false }) { Text("Done") } },
            text = { com.omni.app.ui.library.FoldersPanel() },
        )
    val context = LocalContext.current
    val preferences = LocalOmniPreferences.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val dao = remember { AppDatabase.getDatabase(context).playlistDao() }
    val playlistsFlow = remember(dao) { dao.observePlaylists() }
    val playlists by playlistsFlow.collectAsStateWithLifecycle(emptyList())
    val library by viewModel.scannedFiles.collectAsStateWithLifecycle()
    var overview by
        remember(preferences.appleMusicMode) { mutableStateOf(preferences.appleMusicMode) }
    var mode by remember { mutableStateOf("Tracks") }
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("Recent") }
    var group by remember(mode) { mutableStateOf<String?>(null) }
    var playlistId by remember { mutableStateOf<String?>(null) }
    val entriesFlow = remember(playlistId) { dao.observeEntries(playlistId.orEmpty()) }
    val entries by entriesFlow.collectAsStateWithLifecycle(emptyList())
    var selection by remember { mutableStateOf(setOf<String>()) }
    var menuMedia by remember { mutableStateOf<DownloadedMedia?>(null) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    var editing by remember { mutableStateOf<DownloadedMedia?>(null) }
    var adding by remember { mutableStateOf<List<DownloadedMedia>?>(null) }
    var deleteSelection by remember { mutableStateOf(false) }
    var playlistNameDialog by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var deletePlaylist by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<List<PlaylistEntry>>(emptyList()) }
    val playlist = playlists.firstOrNull { it.id == playlistId }
    val selected = library.filter { it.id in selection }
    val reduced = preferences.reduceAnimations || preferences.lowPerfMode

    fun runAction(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "The action could not be completed")
            }
        }
    }
    fun play(media: List<DownloadedMedia>, index: Int = 0) {
        val available =
            media.filter { com.omni.app.data.library.FolderLibrary.available(context, it.filePath) }
        if (available.isEmpty()) return
        val target = media.getOrNull(index)?.filePath
        playerViewModel.playAllMedia(
            available,
            available.indexOfFirst { it.filePath == target }.coerceAtLeast(0),
        )
        onNavigateToPlayer()
    }
    fun share(media: List<DownloadedMedia>) {
        runAction {
            val uris =
                ArrayList(
                    media
                        .filter {
                            com.omni.app.data.library.FolderLibrary.available(context, it.filePath)
                        }
                        .map {
                            if (com.omni.app.data.library.FolderLibrary.isDocument(it.filePath))
                                Uri.parse(it.filePath)
                            else
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    File(it.filePath),
                                )
                        }
                )
            check(uris.isNotEmpty()) { "No available files to share" }
            val intent =
                Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
                    .apply {
                        type = if (media.all { it.isAudio }) "audio/*" else "*/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
                        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        clipData =
                            android.content.ClipData.newUri(
                                    context.contentResolver,
                                    "Media",
                                    uris.first(),
                                )
                                .apply {
                                    uris.drop(1).forEach {
                                        addItem(android.content.ClipData.Item(it))
                                    }
                                }
                    }
            context.startActivity(Intent.createChooser(intent, "Share media"))
        }
    }

    val exportPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("audio/x-mpegurl")
        ) { uri ->
            if (uri != null)
                runAction {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            output ->
                            output.appendLine("#EXTM3U")
                            exporting.forEach { entry ->
                                output.appendLine(
                                    "#EXTINF:-1,${entry.author.replace('\n', ' ')} - ${entry.title.replace('\n', ' ')}"
                                )
                                output.appendLine(entry.filePath)
                            }
                        } ?: error("Could not create the playlist file")
                    }
                    snackbar.showSnackbar("Playlist exported")
                }
        }
    val importPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null)
                runAction {
                    val paths =
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                                input ->
                                input
                                    .readLines()
                                    .map { it.trim().removePrefix("\uFEFF") }
                                    .filter { it.isNotBlank() && !it.startsWith('#') }
                            } ?: error("Could not read the playlist")
                        }
                    val matched =
                        paths
                            .mapNotNull { path ->
                                library.find {
                                    it.filePath == path ||
                                        Uri.fromFile(File(it.filePath)).toString() == path
                                }
                                    ?: library
                                        .filter {
                                            com.omni.app.data.library.FolderLibrary.fileName(
                                                it.filePath
                                            ) == File(path).name
                                        }
                                        .singleOrNull()
                            }
                            .distinctBy { it.filePath }
                    check(matched.isNotEmpty()) { "No matching files were found in your library" }
                    val id = dao.create("Imported playlist")
                    dao.append(id, matched)
                    mode = "Playlists"
                    playlistId = id
                    snackbar.showSnackbar(
                        "Imported ${matched.size} tracks · ${paths.size - matched.size} unmatched entries"
                    )
                }
        }

    val filtered =
        remember(library, query, filter, sort) {
            val matching =
                library.filter { media ->
                    (filter == "All" || (filter == "Audio") == media.isAudio) &&
                        (query.isBlank() ||
                            listOf(media.title, media.author, media.album).any {
                                it.contains(query, true)
                            })
                }
            when (sort) {
                "Title" -> matching.sortedBy { it.title.lowercase() }
                "Artist" -> matching.sortedBy { it.author.lowercase() }
                "Duration" -> matching.sortedByDescending { it.durationMs }
                else -> matching.sortedByDescending { it.timestamp }
            }
        }
    fun groupKey(media: DownloadedMedia): String =
        when (mode) {
            "Artists" -> media.author.ifBlank { "Unknown artist" }
            "Albums" -> media.album.ifBlank { "Unknown album" }
            "Folders" -> com.omni.app.data.library.FolderLibrary.folder(media.filePath)
            else -> ""
        }
    val grouped = remember(filtered, mode, overview, preferences.appleMusicMode, playlistId) {
        if ((overview && preferences.appleMusicMode) || playlistId != null ||
            mode !in listOf("Artists", "Albums", "Folders")
        ) {
            emptyMap()
        } else {
            filtered.groupBy(::groupKey)
        }
    }
    val visible = group?.let { grouped[it].orEmpty() } ?: filtered
    val playlistMedia = remember(entries, library) {
        if (entries.isEmpty()) {
            emptyList()
        } else {
            val byPath = HashMap<String, DownloadedMedia>(library.size)
            library.forEach { track -> byPath.putIfAbsent(track.filePath, track) }
            entries.map { entry -> byPath[entry.filePath] ?: entry.media() }
        }
    }
    BackHandler(
        enabled =
            selection.isNotEmpty() ||
                group != null ||
                playlistId != null ||
                (preferences.appleMusicMode && !overview)
    ) {
        when {
            selection.isNotEmpty() -> selection = emptySet()
            playlistId != null -> playlistId = null
            else -> {
                group = null
                overview = true
            }
        }
    }

    val menuBackdrop = rememberGlasmioBackdrop()
    Scaffold(
        modifier = Modifier.glasmioLayerBackdrop(menuBackdrop),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selection.isNotEmpty()) "${selection.size} selected"
                        else
                            playlist?.name
                                ?: group?.let { if (mode == "Folders") File(it).name else it }
                                ?: "Library",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style =
                            if (preferences.appleMusicMode) MaterialTheme.typography.headlineLarge
                            else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    if (
                        selection.isNotEmpty() ||
                            group != null ||
                            playlistId != null ||
                            (preferences.appleMusicMode && !overview)
                    )
                        IconButton(
                            onClick = {
                                if (selection.isNotEmpty()) selection = emptySet()
                                else {
                                    group = null
                                    playlistId = null
                                    overview = true
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                },
                actions = {
                    IconButton(
                        onClick = {
                            selection =
                                if (selection.size == visible.size) emptySet()
                                else visible.mapTo(mutableSetOf()) { it.id }
                        }
                    ) {
                        Icon(Icons.Rounded.Checklist, "Select tracks")
                    }
                    IconButton(onClick = { showFolders = true }) {
                        Icon(Icons.Rounded.FolderOpen, "Music folders")
                    }
                    IconButton(onClick = { showSort = true }) { Icon(Icons.Rounded.Sort, "Sort") }
                    DropdownMenu(showSort, { showSort = false }) {
                        listOf("Recent", "Title", "Artist", "Duration").forEach { label ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    sort = label
                                    showSort = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Refresh library") },
                            onClick = {
                                viewModel.refresh()
                                showSort = false
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (overview && preferences.appleMusicMode) {
                MusicLibraryOverview(
                    library,
                    onCategory = { label ->
                        mode = label
                        overview = false
                    },
                    onPlay = { media -> play(listOf(media)) },
                    onMenu = { media, bounds -> menuAnchor = bounds; menuMedia = media },
                )
            } else {
                TextField(
                    query,
                    { query = it },
                    placeholder = { Text("Search tracks, artists or albums") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(listOf("Tracks", "Artists", "Albums", "Folders", "Playlists")) { label ->
                        com.omni.app.ui.components.MusicPill(
                            mode == label,
                            {
                                mode = label
                                playlistId = null
                            },
                            label = { Text(label) },
                        )
                    }
                }
                if (selection.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        IconButton(onClick = { play(selected) }) {
                            Icon(Icons.Rounded.PlayArrow, "Play selected")
                        }
                        IconButton(onClick = { share(selected) }) {
                            Icon(Icons.Rounded.Share, "Share selected")
                        }
                        IconButton(onClick = { adding = selected }) {
                            Icon(Icons.Rounded.PlaylistAdd, "Add selected to playlist")
                        }
                        IconButton(onClick = { deleteSelection = true }) {
                            Icon(Icons.Rounded.Delete, "Delete selected")
                        }
                    }
                } else if (mode != "Playlists") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf("All", "Audio", "Video").forEach { label ->
                            com.omni.app.ui.components.MusicPill(filter == label, { filter = label }, label = { Text(label) })
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { play(visible) }, enabled = visible.isNotEmpty()) {
                            Icon(Icons.Rounded.PlayArrow, "Play all")
                        }
                    }
                }
                val listState = rememberLazyListState()
                BindNavigationScroll(listState)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding =
                        PaddingValues(start = 16.dp, end = 16.dp, bottom = 190.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (mode == "Playlists" && playlistId == null) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        renaming = false
                                        playlistName = ""
                                        playlistNameDialog = true
                                    }
                                ) {
                                    Text("New playlist")
                                }
                                OutlinedButton(
                                    onClick = {
                                        importPicker.launch(
                                            arrayOf("audio/*", "text/*", "application/octet-stream")
                                        )
                                    }
                                ) {
                                    Text("Import M3U")
                                }
                            }
                        }
                        if (playlists.isEmpty())
                            item {
                                Text(
                                    "Create a playlist to keep your favorite tracks together",
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        items(playlists, key = { it.id }) { list ->
                            ListItem(
                                headlineContent = { Text(list.name) },
                                supportingContent = { Text("${list.trackCount} tracks") },
                                leadingContent = { Icon(Icons.Rounded.QueueMusic, null) },
                                modifier =
                                    Modifier.combinedClickable(
                                        onClick = { playlistId = list.id },
                                        onLongClick = {
                                            playlistId = list.id
                                            playlistName = list.name
                                            renaming = true
                                            playlistNameDialog = true
                                        },
                                    ),
                            )
                        }
                    } else if (mode == "Playlists") {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { play(playlistMedia) }) { Text("Play all") }
                                TextButton(
                                    onClick = {
                                        exporting = entries
                                        exportPicker.launch("${playlist?.name ?: "playlist"}.m3u")
                                    }
                                ) {
                                    Text("Export")
                                }
                                TextButton(
                                    onClick = {
                                        playlistName = playlist?.name.orEmpty()
                                        renaming = true
                                        playlistNameDialog = true
                                    }
                                ) {
                                    Text("Rename")
                                }
                                IconButton(onClick = { deletePlaylist = true }) {
                                    Icon(Icons.Rounded.Delete, "Delete playlist")
                                }
                            }
                        }
                        if (entries.isEmpty())
                            item {
                                Text(
                                    "Add tracks from the library menu",
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        items(entries.size, key = { entries[it].filePath }) { index ->
                            val media = playlistMedia[index]
                            PlaylistTrackRow(
                                media,
                                onPlay = { play(playlistMedia, index) },
                                onMove = { offset ->
                                    val id = playlistId ?: return@PlaylistTrackRow
                                    runAction {
                                        dao.move(
                                            id,
                                            index,
                                            (index + offset).coerceIn(entries.indices),
                                        )
                                    }
                                },
                                onRemove = {
                                    val id = playlistId ?: return@PlaylistTrackRow
                                    runAction { dao.remove(id, media.filePath) }
                                },
                            )
                        }
                    } else if (mode != "Tracks" && group == null) {
                        items(grouped.keys.sorted(), key = { it }) { name ->
                            val tracks = grouped.getValue(name)
                            Surface(
                                onClick = { group = name },
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MediaCover(tracks.first(), Modifier.size(70.dp))
                                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                        Text(
                                            if (mode == "Folders") File(name).name else name,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${tracks.size} tracks",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null)
                                }
                            }
                        }
                    } else {
                        if (visible.isEmpty())
                            item {
                                Text(
                                    if (library.isEmpty()) "Your downloaded media will appear here"
                                    else "No matching tracks",
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        items(visible, key = { it.id }) { media ->
                            LibraryTrackRow(
                                media = media,
                                selected = media.id in selection,
                                onClick = {
                                    if (selection.isEmpty()) play(visible, visible.indexOf(media))
                                    else
                                        selection =
                                            if (media.id in selection) selection - media.id
                                            else selection + media.id
                                },
                                onMenu = { bounds -> menuAnchor = bounds; menuMedia = media },
                                modifier =
                                    if (reduced) Modifier
                                    else
                                        Modifier.animateItem(
                                            placementSpec =
                                                spring(
                                                    dampingRatio = 1f,
                                                    stiffness = Spring.StiffnessMedium,
                                                )
                                        ),
                            )
                        }
                    }
                }
            }
        }
    }
    menuMedia?.let { media ->
        val isFavorite by favoriteViewModel.isFavorite(media.id).collectAsStateWithLifecycle(false)
        val actions = listOf(
            "Play" to { play(listOf(media)) },
            "Play next" to { playerViewModel.playNext(media) },
            "Add to queue" to { playerViewModel.addToQueue(media) },
            "Add to playlist" to { adding = listOf(media) },
            (if (isFavorite) "Remove from favorites" else "Add to favorites") to
                { favoriteViewModel.toggle(media) },
            "Edit information" to { editing = media },
            "Share file" to { share(listOf(media)) },
            "Select track" to { selection = selection + media.id },
            "Delete file" to {
                selection = setOf(media.id)
                deleteSelection = true
            },
        )
        TrackContextMenu(media, menuAnchor, actions, menuBackdrop, onClose = { menuMedia = null })
    }
    editing?.let { media ->
        MetadataEditorDialog(
            media,
            { editing = null },
            { saved ->
                editing = null
                playerViewModel.refreshMetadata(saved)
                viewModel.refresh()
            },
        )
    }
    adding?.let { tracks ->
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text("Add to playlist") },
            text = {
                LazyColumn {
                    item {
                        TextButton(
                            onClick = {
                                renaming = false
                                playlistName = ""
                                playlistNameDialog = true
                            }
                        ) {
                            Text("Create playlist")
                        }
                    }
                    items(playlists) { list ->
                        TextButton(
                            onClick = {
                                runAction {
                                    dao.append(list.id, tracks)
                                    adding = null
                                    snackbar.showSnackbar("Added to ${list.name}")
                                }
                            }
                        ) {
                            Text(list.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = null }) { Text("Close") } },
        )
    }
    if (playlistNameDialog)
        AlertDialog(
            onDismissRequest = { playlistNameDialog = false },
            title = { Text(if (renaming) "Rename playlist" else "New playlist") },
            text = {
                OutlinedTextField(
                    playlistName,
                    { playlistName = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = playlistName.isNotBlank(),
                    onClick = {
                        runAction {
                            if (renaming) dao.rename(playlistId.orEmpty(), playlistName.trim())
                            else {
                                val id = dao.create(playlistName)
                                adding?.let {
                                    dao.append(id, it)
                                    adding = null
                                }
                            }
                            playlistNameDialog = false
                        }
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistNameDialog = false }) { Text("Cancel") }
            },
        )
    if (deleteSelection)
        AlertDialog(
            onDismissRequest = { deleteSelection = false },
            title = { Text("Delete ${selected.size} files?") },
            text = { Text("The selected media files will be removed from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        runAction {
                            withContext(Dispatchers.IO) {
                                selected.forEach { media ->
                                    (context.applicationContext as com.omni.app.OmniApp)
                                        .downloadRepository
                                        .deleteMedia(media)
                                }
                            }
                            selection = emptySet()
                            deleteSelection = false
                            viewModel.refresh()
                        }
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { deleteSelection = false }) { Text("Cancel") } },
        )
    if (deletePlaylist)
        AlertDialog(
            onDismissRequest = { deletePlaylist = false },
            title = { Text("Delete playlist?") },
            text = { Text("This removes the saved playlist and its track order.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        runAction {
                            dao.delete(playlistId.orEmpty())
                            playlistId = null
                            deletePlaylist = false
                        }
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { deletePlaylist = false }) { Text("Cancel") } },
        )
}

@Composable
private fun LibraryTrackRow(
    media: DownloadedMedia,
    selected: Boolean,
    onClick: () -> Unit,

    onMenu: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Surface(
        modifier = modifier.onGloballyPositioned { bounds = it.boundsInWindow() }
            .combinedClickable(onClick = onClick, onLongClick = { onMenu(bounds) }),
        shape = RoundedCornerShape(18.dp),
        color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaCover(media, Modifier.size(62.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    media.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    listOf(media.author, mediaDuration(media.durationMs))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected)
                Icon(
                    Icons.Rounded.CheckCircle,
                    "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                )
            IconButton(onClick = { onMenu(bounds) }) { Icon(Icons.Rounded.MoreHoriz, "Track menu") }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    media: DownloadedMedia,
    onPlay: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val density = LocalDensity.current
    val move by rememberUpdatedState(onMove)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.DragHandle,
            "Hold and drag to reorder",
            Modifier.size(42.dp).pointerInput(media.filePath) {
                var distance = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = { distance = 0f },
                    onDrag = { change, delta ->
                        change.consume()
                        distance += delta.y
                        val threshold = with(density) { 64.dp.toPx() }
                        if (abs(distance) > threshold) {
                            move(if (distance > 0) 1 else -1)
                            distance = 0f
                        }
                    },
                )
            },
        )
        Surface(
            onClick = onPlay,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                MediaCover(media, Modifier.size(46.dp))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        media.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        if (
                            com.omni.app.data.library.FolderLibrary.available(
                                androidx.compose.ui.platform.LocalContext.current,
                                media.filePath,
                            )
                        )
                            media.author
                        else "File unavailable",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Remove from playlist") }
    }
}
