package com.omni.app.ui.player.lyrics

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omni.app.data.lyrics.LrcParser
import com.omni.app.data.lyrics.LyricsRepository
import com.omni.app.ui.player.OmniPlayerViewModel
import kotlinx.coroutines.*

@Composable
fun LyricsScreen(viewModel: OmniPlayerViewModel, reduceMotion: Boolean, onClose: () -> Unit) {
    val item by viewModel.currentMediaItem.collectAsStateWithLifecycle()
    val metadata by viewModel.mediaMetadata.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val controller by viewModel.mediaController.collectAsStateWithLifecycle()
    val context=LocalContext.current
    val repository=remember { LyricsRepository(context.applicationContext) }
    val identity=item?.localConfiguration?.uri?.toString() ?: item?.mediaId.orEmpty()
    key(identity) {
        val cacheKey=remember(identity) {repository.key(identity)}
        var lyrics by remember {mutableStateOf<LyricsRepository.Lyrics?>(null)}
        var loading by remember {mutableStateOf(true)}
        var message by remember {mutableStateOf<String?>(null)}
        var offset by remember {mutableIntStateOf(repository.offset(cacheKey))}
        var position by remember {mutableLongStateOf(0L)}
        var follow by remember {mutableStateOf(true)}
        var searching by remember {mutableStateOf(false)}
        var title by remember {mutableStateOf(metadata.title?.toString().orEmpty())}
        var artist by remember {mutableStateOf(metadata.artist?.toString().orEmpty())}
        var candidates by remember {mutableStateOf<List<LyricsRepository.Lyrics>>(emptyList())}
        val scope=rememberCoroutineScope()
        var job by remember {mutableStateOf<Job?>(null)}
        fun runLoad(block: suspend () -> Unit) {
            job?.cancel()
            job=scope.launch {
                loading=true;message=null
                try {block()} catch(e: CancellationException){throw e} catch(e: Exception){message=e.message ?: "Could not load lyrics"} finally {loading=false}
            }
        }
        val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri ->
            if(uri!=null) runLoad { lyrics=repository.importLrc(cacheKey,uri,title,artist);follow=true }
        }
        LaunchedEffect(cacheKey) {
            runLoad {
                lyrics=repository.cached(cacheKey)
                if(lyrics==null) {
                    val found=repository.exact(title,artist,metadata.albumTitle?.toString().orEmpty(),duration)
                    if(found!=null) {repository.save(cacheKey,found);lyrics=found}
                    else message="No exact match. Search for this song or import an LRC file."
                }
            }
        }
        LaunchedEffect(controller) {while(isActive) {position=controller?.currentPosition?.coerceAtLeast(0) ?: 0;delay(80)}}
        val lines=lyrics?.lines.orEmpty()
        val active=LrcParser.activeIndex(lines,position+offset)
        val list=rememberLazyListState()
        val dragging by list.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragging) {if(dragging) follow=false}
        LaunchedEffect(active,follow,lines) {
            if(follow && lines.isNotEmpty()) {
                val target=active.coerceAtLeast(0)
                val center=(list.layoutInfo.viewportEndOffset-list.layoutInfo.viewportStartOffset)/3
                if(reduceMotion) list.scrollToItem(target,-center) else list.animateScrollToItem(target,-center)
            }
        }
        Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
            Surface(modifier=Modifier.fillMaxSize(),color=Color(0xFF15131D)) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3B344D),Color(0xFF15131D)))).systemBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        TextButton(onClick=onClose){Text("Done")}
                        TextButton(onClick={searching=true}){Text("Search")}
                        TextButton(onClick={picker.launch(arrayOf("*/*"))}){Text("Import LRC")}
                    }
                    Text(metadata.title?.toString() ?: "Lyrics",modifier=Modifier.padding(horizontal=24.dp),color=Color.White,fontWeight=FontWeight.Bold,fontSize=20.sp)
                    Text(metadata.artist?.toString().orEmpty(),modifier=Modifier.padding(horizontal=24.dp),color=Color.White.copy(alpha=.65f))
                    if(loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                    message?.let {Text(it,Modifier.padding(24.dp),color=Color.White.copy(alpha=.8f))}
                    if(lines.isNotEmpty()) {
                        LazyColumn(state=list,modifier=Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=24.dp,end=24.dp,top=90.dp,bottom=260.dp),verticalArrangement=Arrangement.spacedBy(26.dp)) {
                            itemsIndexed(lines) {index,line ->
                                val selected=index==active
                                val opacity by animateFloatAsState(if(selected) 1f else if(index<active) .46f else .28f,tween(if(reduceMotion) 0 else 350),label="Lyric opacity")
                                val blur by animateFloatAsState(if(selected || reduceMotion || Build.VERSION.SDK_INT<31) 0f else 1.2f,tween(if(reduceMotion) 0 else 400),label="Lyric blur")
                                Text(buildAnnotatedString {
                                    if(selected && line.words.isNotEmpty()) line.words.forEach {word ->
                                        withStyle(SpanStyle(color=Color.White.copy(alpha=if(position+offset>=word.timeMs) 1f else .45f))){append(word.text)}
                                    } else append(line.text.ifBlank {"♪"})
                                },modifier=Modifier.fillMaxWidth().clickable {viewModel.seekTo((line.timeMs-offset).coerceAtLeast(0));follow=true}.blur(blur.dp),color=Color.White.copy(alpha=opacity),fontSize=30.sp,lineHeight=39.sp,fontWeight=FontWeight.Bold)
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                            TextButton(onClick={offset=(offset-250).coerceAtLeast(-10000);repository.offset(cacheKey,offset)}){Text("Later")}
                            TextButton(onClick={offset=0;repository.offset(cacheKey,0)}){Text("${offset} ms")}
                            TextButton(onClick={offset=(offset+250).coerceAtMost(10000);repository.offset(cacheKey,offset)}){Text("Earlier")}
                            if(!follow) TextButton(onClick={follow=true}){Text("Follow")}
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(24.dp)) {
                            item {Text(if(lyrics?.instrumental==true) "Instrumental" else lyrics?.plain?.ifBlank {"Lyrics will appear here"} ?: "Lyrics will appear here",color=Color.White.copy(alpha=.8f),fontSize=24.sp,lineHeight=36.sp)}
                            if(!lyrics?.plain.isNullOrBlank()) item {Text("Unsynced lyrics",color=Color.White.copy(alpha=.5f))}
                        }
                    }
                    val uriHandler=LocalUriHandler.current
                    lyrics?.source?.let {source -> TextButton(onClick={if(source=="LRCLIB") uriHandler.openUri("https://lrclib.net")},modifier=Modifier.padding(horizontal=16.dp)){Text(source)} }
                }
            }
        }
        if(searching) AlertDialog(onDismissRequest={searching=false},title={Text("Find lyrics")},text={
            Column {
                OutlinedTextField(title,{title=it},label={Text("Song title")},singleLine=true)
                OutlinedTextField(artist,{artist=it},label={Text("Artist")},singleLine=true)
                TextButton(onClick={runLoad {candidates=repository.search(title,artist);if(candidates.isEmpty()) message="No matching lyrics found."}},enabled=!loading && title.isNotBlank()){Text(if(loading) "Searching…" else "Search")}
                LazyColumn(Modifier.heightIn(max=280.dp)) {itemsIndexed(candidates) {_,candidate ->
                    TextButton(onClick={runLoad {repository.save(cacheKey,candidate);lyrics=candidate;follow=true};searching=false}) {
                        Text("${candidate.title} · ${candidate.artist}\n${if(candidate.lines.isNotEmpty()) "Synced" else if(candidate.instrumental) "Instrumental" else "Unsynced"}")
                    }
                }}
            }
        },confirmButton={TextButton(onClick={searching=false}){Text("Close")}})
    }
}
