package com.omni.app.ui.player

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur as imageBlur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.omni.app.ui.player.lyrics.LyricsPane
import com.omni.app.ui.components.OmniGlasmioOverlayTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop as glasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop as rememberGlasmioBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioActionSheetContent
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** One persistent player surface. Lyrics replace artwork, never open another player window. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicStylePlayer(
    viewModel: OmniPlayerViewModel,
    background: Color,
    reduced: Boolean,
    onClose: () -> Unit,
    handleModifier: Modifier = Modifier,
    accent: Color = Color(0xFF663346),
) {
    val metadata by viewModel.mediaMetadata.collectAsStateWithLifecycle()
    val item by viewModel.currentMediaItem.collectAsStateWithLifecycle()
    val playing by viewModel.isPlaying.collectAsStateWithLifecycle()
    val favorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val position by viewModel.currentPosition.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    var lyrics by rememberSaveable { mutableStateOf(false) }
    var queue by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf(false) }
    var timer by remember { mutableStateOf(false) }
    val context = LocalContext.current
    BackHandler { if (lyrics) lyrics = false else onClose() }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember {
        audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volume by remember {
        mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat())
    }
    var adjustingVolume by remember { mutableStateOf(false) }
    LaunchedEffect(audio) {
        while (isActive) {
            if (!adjustingVolume)
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            delay(750)
        }
    }
    val artwork = metadata.artworkUri
    val playerBackdrop = rememberLayerBackdrop()
    val menuBackdrop = rememberGlasmioBackdrop()
    BoxWithConstraints(Modifier.fillMaxSize().glasmioLayerBackdrop(menuBackdrop).background(Color(0xFF191B1A))) {
        val compact = maxHeight < 650.dp
        Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
            ArtworkGlow(background, accent, reduced || !playing)
            Crossfade(
                artwork,
                animationSpec = tween(if (reduced) 0 else 850),
                label = "Music background",
            ) { art ->
                AsyncImage(
                    art,
                    null,
                    Modifier.fillMaxSize().imageBlur(if (reduced) 0.dp else 65.dp).graphicsLayer {
                        alpha = .4f
                        scaleX = 1.3f
                        scaleY = 1.3f
                    },
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                background.copy(alpha = .40f),
                                Color(0xFF121918).copy(alpha = .80f),
                            )
                        )
                    )
            )
        }
        CompositionLocalProvider(
            LocalContentColor provides Color.White,
            LocalMusicBackdrop provides
                if (!reduced && Build.VERSION.SDK_INT >= 31) playerBackdrop else null,
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(36.dp)
                        .then(handleModifier)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(36.dp, 5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = .35f))
                    )
                }
                AnimatedVisibility(
                    lyrics,
                    enter =
                        fadeIn(tween(if (reduced) 0 else 250)) +
                            expandVertically(tween(if (reduced) 0 else 420)),
                    exit =
                        fadeOut(tween(if (reduced) 0 else 180)) +
                            shrinkVertically(tween(if (reduced) 0 else 420)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            artwork,
                            null,
                            Modifier.size(if (compact) 48.dp else 64.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(14.dp))
                        SongLabel(
                            metadata.title?.toString().orEmpty(),
                            metadata.artist?.toString().orEmpty(),
                            Modifier.weight(1f),
                        )
                        MusicIcon(
                            if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            "Favorite",
                            selected = favorite,
                        ) {
                            viewModel.toggleFavorite()
                        }
                        NowPlayingMenu(
                            backdrop = menuBackdrop,
                            favorite = favorite,
                            lyrics = lyrics,
                            onFavorite = { viewModel.toggleFavorite() },
                            onLyrics = { lyrics = !lyrics },
                            onQueue = { queue = true },
                            onOutput = { output = true },
                            onTimer = { timer = true },
                            onControls = { controls = true },
                        )
                    }
                }
                AnimatedContent(
                    lyrics,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        (fadeIn(tween(if (reduced) 0 else 400)) +
                            scaleIn(
                                tween(if (reduced) 0 else 500),
                                initialScale = .98f,
                            )) togetherWith fadeOut(tween(if (reduced) 0 else 220))
                    },
                    label = "Artwork to lyrics",
                ) { showingLyrics ->
                    if (showingLyrics) LyricsPane(viewModel, reduced)
                    else
                        Box(
                            Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val coverScale by
                                animateFloatAsState(
                                    if (playing || reduced) 1f else .88f,
                                    if (reduced) snap() else spring(.9f, 250f),
                                    label = "Cover pause",
                                )
                            Crossfade(
                                artwork,
                                animationSpec = tween(if (reduced) 0 else 450),
                                label = "Music artwork",
                            ) { art ->
                                Box(
                                    Modifier.fillMaxSize().graphicsLayer {
                                        scaleX = coverScale
                                        scaleY = coverScale
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        art,
                                        null,
                                        Modifier.fillMaxWidth()
                                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = .06f)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    if (art == null)
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            null,
                                            Modifier.size(96.dp),
                                            tint = Color.White.copy(alpha = .25f),
                                        )
                                }
                            }
                        }
                }
                AnimatedVisibility(
                    !lyrics,
                    enter = expandVertically(tween(if (reduced) 0 else 400)) + fadeIn(),
                    exit = shrinkVertically(tween(if (reduced) 0 else 400)) + fadeOut(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SongLabel(
                            metadata.title?.toString().orEmpty(),
                            metadata.artist?.toString().orEmpty(),
                            Modifier.weight(1f),
                        )
                        MusicIcon(
                            if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            "Favorite",
                            selected = favorite,
                        ) {
                            viewModel.toggleFavorite()
                        }
                        NowPlayingMenu(
                            backdrop = menuBackdrop,
                            favorite = favorite,
                            lyrics = lyrics,
                            onFavorite = { viewModel.toggleFavorite() },
                            onLyrics = { lyrics = !lyrics },
                            onQueue = { queue = true },
                            onOutput = { output = true },
                            onTimer = { timer = true },
                            onControls = { controls = true },
                        )
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                    MusicSeekBar(position, duration, item?.mediaId, onSeek = viewModel::seekTo)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = if (compact) 8.dp else 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MusicIcon(Icons.Rounded.FastRewind, "Previous track", large = true) {
                            viewModel.playPrevious()
                        }
                        IconButton(
                            onClick = viewModel::playPause,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Crossfade(
                                playing,
                                animationSpec = tween(if (reduced) 0 else 140),
                                label = "Music playback",
                            ) { isPlaying ->
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if (isPlaying) "Pause" else "Play",
                                    Modifier.size(64.dp),
                                )
                            }
                        }
                        MusicIcon(Icons.Rounded.FastForward, "Next track", large = true) {
                            viewModel.playNext()
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.VolumeDown,
                            null,
                            Modifier.size(20.dp),
                            tint = Color.White.copy(alpha = .55f),
                        )
                        Slider(
                            volume,
                            {
                                volume = it
                                adjustingVolume = true
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
                            },
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            valueRange = 0f..maxVolume.toFloat(),
                            onValueChangeFinished = { adjustingVolume = false },
                            colors =
                                SliderDefaults.colors(
                                    activeTrackColor = Color.White.copy(alpha = .65f),
                                    inactiveTrackColor = Color.White.copy(alpha = .2f),
                                    thumbColor = Color.White,
                                ),
                            thumb = { Box(Modifier.size(0.dp)) },
                            track = { state -> ThinTrack(state) },
                        )
                        Icon(
                            Icons.Rounded.VolumeUp,
                            null,
                            Modifier.size(20.dp),
                            tint = Color.White.copy(alpha = .55f),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MusicIcon(Icons.Rounded.FormatQuote, "Lyrics", selected = lyrics) {
                            lyrics = !lyrics
                        }
                        MusicIcon(Icons.Rounded.SpeakerGroup, "Audio output") { output = true }
                        MusicIcon(
                            Icons.AutoMirrored.Rounded.PlaylistPlay,
                            "Playing next",
                            selected = queue,
                        ) {
                            queue = true
                        }
                    }
                }
            }
        }
    }
    if (queue) QueueSheet(viewModel, onClose = { queue = false }, backdrop = menuBackdrop)
    if (controls)
        SoundControlsSheet(
            viewModel,
            { controls = false },
            backdrop = menuBackdrop,
            onSleepTimer = {
                controls = false
                timer = true
            },
        )
    PlayerActionSheet("Sleep timer", timer, menuBackdrop, onDismiss = { timer = false }) {
        listOf(15, 30, 45, 60, 90).forEachIndexed { index, minutes ->
            GlasmioListRow(
                title = "$minutes minutes",
                showDisclosure = false,
                showTopSeparator = index != 0,
                onClick = {
                    viewModel.startSleepTimer(minutes)
                    timer = false
                },
            )
        }
        GlasmioListRow(
            title = "Turn off timer",
            showDisclosure = false,
            onClick = {
                viewModel.stopSleepTimer()
                timer = false
            },
        )
    }
    PlayerActionSheet("Audio output", output, menuBackdrop, onDismiss = { output = false }) {
        GlasmioListRow(
            title = "Bluetooth devices",
            showTopSeparator = false,
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                output = false
            },
        )
        GlasmioListRow(
            title = "Sound settings",
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                output = false
            },
        )
        GlasmioListRow("Done", showDisclosure = false, onClick = { output = false })
    }
}

@Composable
private fun PlayerActionSheet(
    title: String,
    visible: Boolean,
    backdrop: GlasmioBackdrop,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    OmniGlasmioOverlayTheme(isDark = true) {
        GlasmioBottomSheet(
            title = title,
            visible = visible,
            fitContent = true,
            backdrop = backdrop,
            onDismissRequest = onDismiss,
        ) {
            GlasmioActionSheetContent(
                title = title,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

@Composable
private fun SongLabel(title: String, artist: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title.ifBlank { "Unknown title" },
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Color.White,
        )
        Text(
            artist,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Color.White.copy(alpha = .6f),
        )
    }
}

private val LocalMusicBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
private fun MusicIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean = false,
    large: Boolean = false,
    onClick: () -> Unit,
) {
    val backdrop = LocalMusicBackdrop.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by
        animateFloatAsState(if (pressed) .9f else 1f, spring(.85f, 600f), label = "Transport press")
    val shape = RoundedCornerShape(12.dp)
    val glass =
        if (selected && backdrop != null)
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(6.dp.toPx())
                    lens(10.dp.toPx(), 10.dp.toPx())
                },
                onDrawSurface = { drawRect(Color.White.copy(alpha = .13f)) },
            )
        else if (selected) Modifier.background(Color.White.copy(alpha = .18f), shape) else Modifier
    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier =
            Modifier.size(if (large) 60.dp else 48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(glass),
    ) {
        val glyph = when (icon) {
            Icons.Rounded.FormatQuote -> com.omni.app.R.drawable.ic_lucide_message_square_quote
            Icons.Rounded.SpeakerGroup -> com.omni.app.R.drawable.ic_lucide_radio
            Icons.AutoMirrored.Rounded.PlaylistPlay -> com.omni.app.R.drawable.ic_lucide_list_music
            else -> null
        }
        val tint = Color.White.copy(alpha = if (large || selected) 1f else .65f)
        val size = Modifier.size(if (large) 42.dp else 26.dp)
        if (glyph == null) Icon(icon, label, size, tint = tint)
        else Icon(androidx.compose.ui.res.painterResource(glyph), label, size, tint = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThinTrack(state: SliderState, engaged: Boolean = false) {
    SliderDefaults.Track(
        sliderState = state,
        modifier = Modifier.height(if (engaged) 8.dp else 5.dp),
        colors =
            SliderDefaults.colors(
                activeTrackColor = Color.White.copy(alpha = .8f),
                inactiveTrackColor = Color.White.copy(alpha = .23f),
            ),
        thumbTrackGapSize = 0.dp,
        trackInsideCornerSize = 0.dp,
        drawStopIndicator = null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicSeekBar(position: Long, duration: Long, key: String?, onSeek: (Long) -> Unit) {
    var drag by remember(key) { mutableStateOf<Long?>(null) }
    var pending by remember(key) { mutableStateOf<Long?>(null) }
    LaunchedEffect(position, pending) {
        pending?.let { if (kotlin.math.abs(position - it) < 150) pending = null }
    }
    LaunchedEffect(pending) {
        if (pending != null) {
            delay(3200)
            pending = null
        }
    }
    val shown = drag ?: pending ?: position
    Column {
        Slider(
            shown.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
            {
                drag = it.toLong()
                pending = null
            },
            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            onValueChangeFinished = {
                drag?.let {
                    pending = it
                    onSeek(it)
                }
                drag = null
            },
            thumb = { Box(Modifier.size(0.dp)) },
            track = { state -> ThinTrack(state, drag != null) },
            colors =
                SliderDefaults.colors(
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = .2f),
                ),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(musicTime(shown), fontSize = 11.sp, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = Color.White.copy(alpha = .5f))
            Text(
                "−" + musicTime((duration - shown).coerceAtLeast(0)),
                fontSize = 11.sp, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = Color.White.copy(alpha = .5f),
            )
        }
    }
}

private fun musicTime(time: Long): String {
    val seconds = time.coerceAtLeast(0) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun ArtworkGlow(dominant: Color, accent: Color, still: Boolean) {
    val phase = if (still) remember { mutableFloatStateOf(.3f) } else
        rememberInfiniteTransition(label = "Artwork glow").animateFloat(
            .1f, .9f, infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
            label = "Glow position",
        )
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        drawRect(dominant)
        drawRect(Brush.radialGradient(
            listOf(accent.copy(alpha = .75f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(size.width * phase.value, size.height * .25f),
            radius = size.maxDimension * .75f,
        ))
    }
}

@Composable
private fun NowPlayingMenu(
    backdrop: GlasmioBackdrop,
    favorite: Boolean,
    lyrics: Boolean,
    onFavorite: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onOutput: () -> Unit,
    onTimer: () -> Unit,
    onControls: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberGlasmioMenuAnchorState()
    Box(Modifier.glasmioMenuAnchor(anchor)) {
        MusicIcon(Icons.Rounded.MoreHoriz, "Playback options", selected = expanded) { expanded = true }
    }
    if (expanded) {
        val actions = listOf(
            Triple(if (favorite) "Remove favorite" else "Favorite", Icons.Rounded.Star, onFavorite),
            Triple(if (lyrics) "Hide lyrics" else "Lyrics", Icons.Rounded.FormatQuote, onLyrics),
            Triple("Playing next", Icons.AutoMirrored.Rounded.PlaylistPlay, onQueue),
            Triple("Audio output", Icons.Rounded.SpeakerGroup, onOutput),
            Triple("Sleep timer", Icons.Rounded.Schedule, onTimer),
            Triple("Player controls", Icons.Rounded.Tune, onControls),
        )
        OmniGlasmioOverlayTheme(isDark = true) {
            GlasmioBackdropProvider(backdrop) {
                GlasmioCascadingMenu(
                    anchorBounds = anchor.bounds,
                    menuAnchorState = anchor,
                    items = actions.mapIndexed { index, (label, icon, action) ->
                        GlasmioCascadingMenuItem(
                            title = label,
                            icon = { Icon(icon, null, Modifier.size(19.dp)) },
                            separatorBefore = index == 3,
                            onClick = action,
                        )
                    },
                    title = "Playback options",
                    expandedDescription = "Options expanded",
                    collapsedDescription = "Options collapsed",
                    onDismiss = { expanded = false },
                    expandFromAnchor = Alignment.End,
                )
            }
        }
    }
}
