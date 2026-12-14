package com.omni.app.ui.player.lyrics

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omni.app.data.lyrics.LrcParser
import com.omni.app.data.lyrics.LyricsRepository
import com.omni.app.ui.player.OmniPlayerViewModel
import kotlinx.coroutines.*

@Composable
fun LyricsPane(
    viewModel: OmniPlayerViewModel,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val item by viewModel.currentMediaItem.collectAsStateWithLifecycle()
    val observedMetadata by viewModel.mediaMetadata.collectAsStateWithLifecycle()
    val metadata = item?.mediaMetadata ?: observedMetadata
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val controller by viewModel.mediaController.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repository = remember { LyricsRepository(context.applicationContext) }
    val identity = item?.localConfiguration?.uri?.toString() ?: item?.mediaId.orEmpty()
    key(identity) {
        val cacheKey = remember(identity) { repository.key(identity) }
        var lyrics by remember { mutableStateOf<LyricsRepository.Lyrics?>(null) }
        var loading by remember { mutableStateOf(true) }
        var message by remember { mutableStateOf<String?>(null) }
        var offset by remember { mutableIntStateOf(repository.offset(cacheKey)) }
        var position by remember { mutableLongStateOf(0L) }
        var follow by remember { mutableStateOf(true) }
        var searching by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf(metadata.title?.toString().orEmpty()) }
        var artist by remember { mutableStateOf(metadata.artist?.toString().orEmpty()) }
        var candidates by remember { mutableStateOf<List<LyricsRepository.Lyrics>>(emptyList()) }
        val scope = rememberCoroutineScope()
        var job by remember { mutableStateOf<Job?>(null) }
        fun runLoad(block: suspend () -> Unit) {
            job?.cancel()
            job =
                scope.launch {
                    loading = true
                    message = null
                    try {
                        block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = e.message ?: "Could not load lyrics"
                    } finally {
                        loading = false
                    }
                }
        }
        val picker =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null)
                    runLoad {
                        lyrics = repository.importLrc(cacheKey, uri, title, artist)
                        follow = true
                    }
            }
        LaunchedEffect(cacheKey) {
            runLoad {
                lyrics = repository.cached(cacheKey)
                if (lyrics == null) {
                    val found =
                        repository.exact(
                            title,
                            artist,
                            metadata.albumTitle?.toString().orEmpty(),
                            duration,
                        )
                    if (found != null) {
                        repository.save(cacheKey, found)
                        lyrics = found
                    } else message = "No exact match. Search for this song or import an LRC file."
                }
            }
        }
        LaunchedEffect(controller) {
            while (isActive) {
                position = controller?.currentPosition?.coerceAtLeast(0) ?: 0
                delay(80)
            }
        }
        val lines = lyrics?.lines.orEmpty()
        val active = LrcParser.activeIndex(lines, position + offset)
        val list = rememberLazyListState()
        val dragging by list.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragging) { if (dragging) follow = false }
        LaunchedEffect(active, follow, lines) {
            if (follow && lines.isNotEmpty()) {
                val target = active.coerceAtLeast(0)
                val center =
                    (list.layoutInfo.viewportEndOffset - list.layoutInfo.viewportStartOffset) / 5
                val visible = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                if (reduceMotion) list.scrollToItem(target, -center)
                else if (visible != null)
                    list.animateScrollBy(
                        (visible.offset - center).toFloat(),
                        tween(720, easing = FastOutSlowInEasing),
                    )
                else list.animateScrollToItem(target, -center)
            }
        }
        var options by remember { mutableStateOf(false) }
        Box(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (loading)
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = .1f),
                    )
                if (lines.isNotEmpty()) {
                    LazyColumn(
                        state = list,
                        modifier =
                            Modifier.weight(1f)
                                .fillMaxWidth()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            .12f to Color.Black,
                                            .88f to Color.Black,
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                        contentPadding =
                            PaddingValues(start = 28.dp, end = 28.dp, top = 52.dp, bottom = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        itemsIndexed(lines) { index, line ->
                            val selected = index == active
                            val opacity by
                                animateFloatAsState(
                                    if (selected) 1f else if (index < active) .27f else .22f,
                                    tween(if (reduceMotion) 0 else 450),
                                    label = "Lyric opacity",
                                )
                            val blur by
                                animateFloatAsState(
                                    if (selected || reduceMotion || Build.VERSION.SDK_INT < 31) 0f
                                    else if (kotlin.math.abs(index - active) > 1) 3f else 1.8f,
                                    tween(if (reduceMotion) 0 else 500),
                                    label = "Lyric blur",
                                )
                            val scale by
                                animateFloatAsState(
                                    if (selected) 1f else .965f,
                                    if (reduceMotion) snap() else spring(.9f, 280f),
                                    label = "Lyric focus",
                                )
                            TimedLyricText(
                                line,
                                selected,
                                position + offset,
                                lines.getOrNull(index + 1)?.timeMs ?: duration,
                                reduceMotion,
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        viewModel.seekTo((line.timeMs - offset).coerceAtLeast(0))
                                        follow = true
                                    }
                                    .graphicsLayer {
                                        alpha = opacity
                                        scaleX = scale
                                        scaleY = scale
                                        transformOrigin = TransformOrigin(0f, .5f)
                                    }
                                    .blur(blur.dp),
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(28.dp),
                    ) {
                        item {
                            Text(
                                if (lyrics?.instrumental == true) "Instrumental"
                                else lyrics?.plain?.ifBlank { "No lyrics yet" } ?: "No lyrics yet",
                                color = Color.White.copy(alpha = .8f),
                                fontSize = 28.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        item {
                            Text(
                                message
                                    ?: if (!lyrics?.plain.isNullOrBlank()) "Unsynced lyrics"
                                    else "Find lyrics or import a timed LRC file.",
                                Modifier.padding(top = 16.dp),
                                color = Color.White.copy(alpha = .6f),
                            )
                        }
                        item {
                            TextButton(onClick = { searching = true }) {
                                Text("Find lyrics", color = Color.White)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.align(Alignment.BottomEnd).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!follow)
                    TextButton(onClick = { follow = true }) { Text("Follow", color = Color.White) }
                IconButton(onClick = { options = true }) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        "Lyrics options",
                        tint = Color.White.copy(alpha = .6f),
                    )
                }
            }
        }
        if (options)
            AlertDialog(
                onDismissRequest = { options = false },
                title = { Text("Lyrics options") },
                text = {
                    Column {
                        Text(
                            lyrics?.source ?: "No lyrics loaded",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        message?.let { Text(it, Modifier.padding(vertical = 8.dp)) }
                        TextButton(
                            onClick = {
                                options = false
                                searching = true
                            }
                        ) {
                            Text("Find another version")
                        }
                        TextButton(
                            onClick = {
                                options = false
                                picker.launch(arrayOf("*/*"))
                            }
                        ) {
                            Text("Import LRC")
                        }
                        if (lines.isNotEmpty()) {
                            Text("Sync offset · $offset ms")
                            Row {
                                TextButton(
                                    onClick = {
                                        offset = (offset - 250).coerceAtLeast(-10000)
                                        repository.offset(cacheKey, offset)
                                    }
                                ) {
                                    Text("Later")
                                }
                                TextButton(
                                    onClick = {
                                        offset = 0
                                        repository.offset(cacheKey, 0)
                                    }
                                ) {
                                    Text("Reset")
                                }
                                TextButton(
                                    onClick = {
                                        offset = (offset + 250).coerceAtMost(10000)
                                        repository.offset(cacheKey, offset)
                                    }
                                ) {
                                    Text("Earlier")
                                }
                            }
                        }
                        val uriHandler = LocalUriHandler.current
                        if (lyrics?.source == "LRCLIB")
                            TextButton(onClick = { uriHandler.openUri("https://lrclib.net") }) {
                                Text("Lyrics by LRCLIB")
                            }
                    }
                },
                confirmButton = { TextButton(onClick = { options = false }) { Text("Done") } },
            )
        if (searching)
            AlertDialog(
                onDismissRequest = { searching = false },
                title = { Text("Find lyrics") },
                text = {
                    Column {
                        OutlinedTextField(
                            title,
                            { title = it },
                            label = { Text("Song title") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            artist,
                            { artist = it },
                            label = { Text("Artist") },
                            singleLine = true,
                        )
                        TextButton(
                            onClick = {
                                runLoad {
                                    candidates = repository.search(title, artist)
                                    if (candidates.isEmpty()) message = "No matching lyrics found."
                                }
                            },
                            enabled = !loading && title.isNotBlank(),
                        ) {
                            Text(if (loading) "Searching…" else "Search")
                        }
                        LazyColumn(Modifier.heightIn(max = 280.dp)) {
                            itemsIndexed(candidates) { _, candidate ->
                                TextButton(
                                    onClick = {
                                        runLoad {
                                            repository.save(cacheKey, candidate)
                                            lyrics = candidate
                                            follow = true
                                        }
                                        searching = false
                                    }
                                ) {
                                    Text(
                                        "${candidate.title} · ${candidate.artist}\n${if(candidate.lines.isNotEmpty()) "Synced" else if(candidate.instrumental) "Instrumental" else "Unsynced"}"
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { searching = false }) { Text("Close") } },
            )
    }
}

/** Word sweep is derived only from enhanced LRC word timestamps, never guessed from text length. */
@Composable
private fun TimedLyricText(
    line: LrcParser.Line,
    active: Boolean,
    position: Long,
    end: Long,
    reduced: Boolean,
    modifier: Modifier,
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val smoothPosition by
        animateFloatAsState(
            position.toFloat(),
            tween(if (reduced) 0 else 85, easing = LinearEasing),
            label = "Word time",
        )
    val style =
        MaterialTheme.typography.headlineLarge.copy(
            fontSize = 30.sp,
            lineHeight = 39.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-.5).sp,
        )
    val words = active && line.words.isNotEmpty()
    Box(modifier) {
        Text(
            line.text.ifBlank { "♪" },
            color = Color.White.copy(alpha = if (words) .35f else 1f),
            style = style,
            onTextLayout = { layout = it },
        )
        if (words)
            Text(
                line.text,
                color = Color.White,
                style = style,
                modifier =
                    Modifier.drawWithContent {
                        val measured = layout ?: return@drawWithContent
                        val path = Path()
                        var offset = 0
                        line.words.forEachIndexed { index, word ->
                            val stop =
                                line.words.getOrNull(index + 1)?.timeMs
                                    ?: end.coerceAtLeast(word.timeMs + 1)
                            val progress =
                                ((smoothPosition - word.timeMs) /
                                        (stop - word.timeMs).coerceAtLeast(1))
                                    .coerceIn(0f, 1f)
                            word.text.forEachIndexed { i, _ ->
                                val at = offset + i
                                if (at < line.text.length) {
                                    val rect = measured.getBoundingBox(at)
                                    val portion = (progress * word.text.length - i).coerceIn(0f, 1f)
                                    if (portion > 0f)
                                        path.addRect(
                                            Rect(
                                                rect.left,
                                                rect.top,
                                                rect.left + rect.width * portion,
                                                rect.bottom,
                                            )
                                        )
                                }
                            }
                            offset += word.text.length
                        }
                        clipPath(path) { this@drawWithContent.drawContent() }
                    },
            )
    }
}
