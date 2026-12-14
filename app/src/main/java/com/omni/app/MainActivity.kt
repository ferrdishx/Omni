// Copyright (C) [2026] [ferrdishx]. Licensed under the GNU GPL v3.

package com.omni.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.omni.app.data.download.DownloadStatus
import com.omni.app.data.download.DownloadType
import com.omni.app.data.download.DownloadedMedia
import com.omni.app.data.prefs.UserPreferences
import com.omni.app.navigation.OmniNavHost
import com.omni.app.navigation.Screen
import com.omni.app.ui.components.LiquidNavItem
import com.omni.app.ui.components.LiquidNavigationBar
import com.omni.app.ui.onboarding.OnboardingScreen
import com.omni.app.ui.player.OmniPlayerViewModel
import com.omni.app.ui.theme.LocalOmniPreferences
import com.omni.app.ui.theme.OmniTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val MINI_PLAYER_HEIGHT = 68.dp
private val NAV_BAR_HEIGHT = 80.dp // LiquidNavigationBar approx height
private val MINI_CORNER = 36.dp

class MainActivity : ComponentActivity() {

    private val isInPipMode = mutableStateOf(false)

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val vm = ViewModelProvider(this)[OmniPlayerViewModel::class.java]
            val isVideo =
                vm.currentMediaItem.value?.mediaMetadata?.let {
                    it.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO ||
                        it.artist?.toString() == "Video"
                } ?: false
            if (isVideo && vm.isPlaying.value) {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            }
        }
    }

    fun updatePiPParams(isVideo: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setPictureInPictureParams(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .setAutoEnterEnabled(isVideo)
                    .build()
            )
        }
    }

    private fun readSharedMedia(incoming: android.content.Intent?) {
        val text =
            if (incoming?.action == android.content.Intent.ACTION_SEND)
                incoming.getStringExtra(android.content.Intent.EXTRA_TEXT)
            else incoming?.dataString
        com.omni.app.data.ytdlp.MediaLinks.extract(text)?.let {
            com.omni.app.data.ytdlp.SharedMediaLinks.pending.value = it
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readSharedMedia(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readSharedMedia(intent)

        enableEdgeToEdge()
        setContent {
            val inPip by isInPipMode
            OmniTheme { OmniApp(isInPipMode = inPip) }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun OmniApp(isInPipMode: Boolean = false) {
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightDp = maxHeight
        val screenHeightPx = with(density) { screenHeightDp.toPx() }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val incomingMedia by
            com.omni.app.data.ytdlp.SharedMediaLinks.pending.collectAsStateWithLifecycle()

        val settings = LocalOmniPreferences.current
        val userPrefs = remember { UserPreferences(context) }
        val scope = rememberCoroutineScope()

        val backdropBackground = MaterialTheme.colorScheme.background
        val contentBackdrop = rememberLayerBackdrop {
            drawRect(backdropBackground)
            drawContent()
        }
        val playerViewModel: OmniPlayerViewModel = viewModel()
        val currentMedia by playerViewModel.currentMediaItem.collectAsStateWithLifecycle()
        val isPlaying by playerViewModel.isPlaying.collectAsStateWithLifecycle()

        val isVideo =
            currentMedia?.mediaMetadata?.let {
                it.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO || it.artist?.toString() == "Video"
            } ?: false

        val hasMedia = currentMedia != null
        val hideBottomArea =
            currentRoute == Screen.Settings.route || currentRoute == Screen.Player.route

        val reduceMotion = settings.reduceAnimations || settings.lowPerfMode
        val sheetExpansion = remember { Animatable(0f) }
        val sheetEntrance = remember { Animatable(0f) }
        var expandPlayer by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var dragExpansion by remember { mutableFloatStateOf(0f) }
        var settleRequest by remember { mutableIntStateOf(0) }
        var navigationHeightPx by remember {
            mutableFloatStateOf(with(density) { (NAV_BAR_HEIGHT + 20.dp).toPx() })
        }
        val miniPlayerHeightPx = with(density) { MINI_PLAYER_HEIGHT.toPx() }
        val miniGapPx = with(density) { 8.dp.toPx() }
        val collapsedTopPx =
            (screenHeightPx - navigationHeightPx - miniPlayerHeightPx - miniGapPx).coerceAtLeast(1f)
        val progress = (if (isDragging) dragExpansion else sheetExpansion.value).coerceIn(0f, 1f)
        val showSheet = hasMedia && !hideBottomArea && !isInPipMode
        val showNavBar = !hideBottomArea && !isInPipMode

        LaunchedEffect(hasMedia, expandPlayer, settleRequest, reduceMotion, isDragging) {
            if (isDragging) return@LaunchedEffect
            val target = if (hasMedia && expandPlayer) 1f else 0f
            if (reduceMotion) sheetExpansion.snapTo(target)
            else sheetExpansion.animateTo(target, spring(dampingRatio = 1f, stiffness = 340f))
        }
        LaunchedEffect(hasMedia, reduceMotion) {
            if (reduceMotion) sheetEntrance.snapTo(if (hasMedia) 1f else 0f)
            else
                sheetEntrance.animateTo(
                    if (hasMedia) 1f else 0f,
                    tween(280, easing = FastOutSlowInEasing),
                )
        }

        fun expand() {
            expandPlayer = true
        }
        fun collapse() {
            expandPlayer = false
        }

        BackHandler(enabled = showSheet && progress > 0f) { collapse() }

        val dragState = rememberDraggableState { delta ->
            dragExpansion = (dragExpansion - delta / collapsedTopPx).coerceIn(0f, 1f)
        }
        val sheetDragModifier =
            Modifier.draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                startDragImmediately = sheetExpansion.isRunning,
                onDragStarted = {
                    dragExpansion = sheetExpansion.value.coerceIn(0f, 1f)
                    isDragging = true
                    sheetExpansion.stop()
                },
                onDragStopped = { velocity ->
                    sheetExpansion.snapTo(dragExpansion)
                    val flingThreshold = with(density) { 600.dp.toPx() }
                    expandPlayer =
                        if (abs(velocity) > flingThreshold) velocity < 0f else dragExpansion > 0.5f
                    isDragging = false
                    settleRequest++
                },
            )

        val downloadRepository =
            remember(context) { (context.applicationContext as OmniApp).downloadRepository }
        val snackbarState = remember { SnackbarHostState() }
        LaunchedEffect(downloadRepository) {
            val announced =
                downloadRepository.downloads.value
                    .filter { it.status == DownloadStatus.COMPLETED }
                    .mapTo(mutableSetOf()) { it.id }
            downloadRepository.downloads
                .map { items -> items.filter { it.status == DownloadStatus.COMPLETED } }
                .distinctUntilChanged()
                .collect { completed ->
                    val fresh = completed.filter { announced.add(it.id) }
                    val item = fresh.firstOrNull() ?: return@collect
                    snackbarState.currentSnackbarData?.dismiss()
                    scope.launch {
                        val label =
                            if (fresh.size == 1) item.title else "${fresh.size} downloads completed"
                        val result =
                            snackbarState.showSnackbar(
                                message = label,
                                actionLabel = "Play",
                                withDismissAction = true,
                                duration = SnackbarDuration.Short,
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            item.outputPath?.let { path ->
                                playerViewModel.play(
                                    DownloadedMedia(
                                        id = item.id,
                                        title = item.title,
                                        filePath = path,
                                        thumbnailUrl = item.thumbnailUrl,
                                        isAudio = item.type == DownloadType.AUDIO,
                                        author = item.author,
                                        format = item.format,
                                    )
                                )
                                expand()
                            }
                        }
                    }
                }
        }

        if (!settings.isPrefsLoaded) {
            androidx.compose.foundation.layout.Box(
                modifier = androidx.compose.ui.Modifier.fillMaxSize()
            ) {}
            return@BoxWithConstraints
        }
        if (!settings.onboardingCompleted) {
            OnboardingScreen(
                onComplete = { scope.launch { userPrefs.setOnboardingCompleted(true) } }
            )
            return@BoxWithConstraints
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize().layerBackdrop(contentBackdrop),
                bottomBar = {
                    val bottomPad =
                        when {
                            showNavBar && showSheet -> MINI_PLAYER_HEIGHT + NAV_BAR_HEIGHT + 16.dp
                            showNavBar -> NAV_BAR_HEIGHT + 8.dp
                            else -> 0.dp
                        }
                    Spacer(modifier = Modifier.height(bottomPad).navigationBarsPadding())
                },
            ) { innerPadding ->
                LaunchedEffect(currentMedia, isPlaying) {
                    (context as? MainActivity)?.updatePiPParams(isVideo && isPlaying)
                }

                if (isInPipMode && isVideo) {
                    val mediaController by
                        playerViewModel.mediaController.collectAsStateWithLifecycle()
                    AndroidView(
                        factory = { ctx ->
                            (android.view.LayoutInflater.from(ctx)
                                    .inflate(R.layout.omni_player_view, null) as PlayerView)
                                .apply {
                                    player = mediaController
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                        },
                        update = { it.player = mediaController },
                        onRelease = { it.player = null },
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                    )
                } else {
                    Box(
                        modifier =
                            Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())
                    ) {
                        OmniNavHost(
                            navController = navController,
                            playerViewModel = playerViewModel,
                            onOpenPlayer = { expand() },
                        )
                    }
                }
            }

            LaunchedEffect(incomingMedia) {
                if (incomingMedia != null) {
                    expandPlayer = false
                    navController.navigate(Screen.Home.route) { launchSingleTop = true }
                }
            }

            if (showNavBar) {
                com.omni.app.ui.components.FooterBlur(
                    backdrop = contentBackdrop,
                    tint = backdropBackground,
                    enabled = !settings.lowPerfMode,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .height(if (showSheet) 166.dp else 100.dp)
                        .graphicsLayer { alpha = 1f - progress },
                )
            }

            if (showSheet && progress > 0.01f) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.22f * progress))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { collapse() },
                        )
                )
            }

            if (showNavBar) {
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { navigationHeightPx = it.height.toFloat() }
                        .graphicsLayer {
                            translationY = navigationHeightPx * progress
                            alpha = (1f - progress * 1.6f).coerceIn(0f, 1f)
                        }
                        .navigationBarsPadding()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidNavigationBar(
                        backdrop = contentBackdrop,
                        modifier = Modifier.weight(1f),
                        items =
                            listOf(
                                LiquidNavItem(Screen.Home.route, "Home", Icons.Rounded.Home),
                                LiquidNavItem(
                                    Screen.Downloads.route,
                                    "Downloads",
                                    Icons.Rounded.FileDownload,
                                ),
                                LiquidNavItem(
                                    Screen.Library.route,
                                    "Library",
                                    Icons.Rounded.LibraryMusic,
                                ),
                                LiquidNavItem(
                                    Screen.Favorites.route,
                                    "Favorites",
                                    Icons.Rounded.Star,
                                ),
                            ),
                        selectedRoute = currentRoute ?: Screen.Home.route,
                        onItemClick = { route ->
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                        val searchShape = RoundedCornerShape(50)
                        val searchGlass = if (Build.VERSION.SDK_INT >= 31 && settings.glassNavigation && !reduceMotion) {
                            Modifier.drawBackdrop(
                                backdrop = contentBackdrop,
                                shape = { searchShape },
                                effects = { vibrancy(); blur(12.dp.toPx()); lens(18.dp.toPx(), 18.dp.toPx()) },
                                onDrawSurface = { drawRect(backdropBackground.copy(alpha = .48f)) },
                            )
                        } else Modifier.background(MaterialTheme.colorScheme.surfaceContainer, searchShape)
                        IconButton(
                            onClick = {
                                com.omni.app.ui.home.HomeSearchFocus.request()
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            modifier = Modifier.padding(end = 12.dp).size(54.dp).then(searchGlass),
                        ) { Icon(Icons.Rounded.Search, "Search", Modifier.size(29.dp), tint = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }

            if (showSheet) {
                PlayerSheet(
                    progress = progress,
                    dragging = isDragging,
                    expandedHeight = screenHeightDp,
                    backdrop = contentBackdrop,
                    playerViewModel = playerViewModel,
                    onExpand = { expand() },
                    onCollapse = { collapse() },
                    dragModifier = sheetDragModifier,
                    modifier =
                        Modifier.offset {
                                IntOffset(0, (collapsedTopPx * (1f - progress)).roundToInt())
                            }
                            .padding(horizontal = lerp(16.dp, 0.dp, progress))
                            .graphicsLayer {
                                alpha = sheetEntrance.value
                                translationY =
                                    (1f - sheetEntrance.value) * with(density) { 20.dp.toPx() }
                            },
                )
            }
            if (!isInPipMode) {
                SnackbarHost(
                    hostState = snackbarState,
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                start = 12.dp,
                                end = 12.dp,
                                bottom =
                                    if (showSheet && progress > 0.5f) 12.dp
                                    else if (showSheet) MINI_PLAYER_HEIGHT + NAV_BAR_HEIGHT + 16.dp
                                    else if (showNavBar) NAV_BAR_HEIGHT + 12.dp else 12.dp,
                            ),
                ) { data ->
                    Snackbar(
                        action = {
                            data.visuals.actionLabel?.let { label ->
                                TextButton(onClick = { data.performAction() }) { Text(label) }
                            }
                        },
                        dismissAction = {
                            IconButton(onClick = { data.dismiss() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Download completed",
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                data.visuals.message,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerSheet(
    progress: Float,
    dragging: Boolean,
    expandedHeight: Dp,
    backdrop: Backdrop,
    playerViewModel: OmniPlayerViewModel,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    dragModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val cornerRadius = lerp(MINI_CORNER, 0.dp, progress)
    val cardHeight = lerp(MINI_PLAYER_HEIGHT, expandedHeight, progress)
    val elevation = lerp(6.dp, 0.dp, progress)

    val miniAlpha = (1f - progress / 0.28f).coerceIn(0f, 1f)
    val fullAlpha = ((progress - 0.08f) / 0.72f).coerceIn(0f, 1f)
    val settings = LocalOmniPreferences.current
    val reduceMotion = settings.reduceAnimations || settings.lowPerfMode

    val currentMedia by playerViewModel.currentMediaItem.collectAsStateWithLifecycle()
    val isPlaying by playerViewModel.isPlaying.collectAsStateWithLifecycle()
    val position by playerViewModel.currentPosition.collectAsStateWithLifecycle()
    val duration by playerViewModel.duration.collectAsStateWithLifecycle()

    val glassMini =
        settings.appleMusicMode && !reduceMotion && Build.VERSION.SDK_INT >= 31 && progress < .02f
    val glassTint = MaterialTheme.colorScheme.surface.copy(alpha = .48f)
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .height(cardHeight),
        shape = RoundedCornerShape(cornerRadius),
        color = if (glassMini) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = elevation,
        shadowElevation = elevation,
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .then(
                        if (glassMini)
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { RoundedCornerShape(cornerRadius) },
                                effects = {
                                    vibrancy()
                                    blur(18.dp.toPx())
                                    lens(24.dp.toPx(), 20.dp.toPx())
                                },
                                onDrawSurface = { drawRect(glassTint) },
                            )
                        else Modifier
                    )
        ) {
            if (fullAlpha > 0f || dragging) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .height(expandedHeight)
                            .graphicsLayer { alpha = fullAlpha }
                ) {
                    com.omni.app.ui.player.OmniPlayerScreen(
                        viewModel = playerViewModel,
                        onNavigateBack = onCollapse,
                        dragModifier = dragModifier,
                    )
                }
            }

            if (miniAlpha > 0f || dragging) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(MINI_PLAYER_HEIGHT)
                            .then(dragModifier)
                            .graphicsLayer { alpha = miniAlpha }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onExpand,
                            )
                ) {
                    if (duration > 0 && !settings.appleMusicMode) {
                        LinearProgressIndicator(
                            progress = {
                                (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                            },
                            modifier =
                                Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopStart),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artSize = lerp(48.dp, 56.dp, progress)
                        Crossfade(
                            targetState = currentMedia?.mediaMetadata?.artworkUri,
                            animationSpec = tween(if (reduceMotion) 0 else 220),
                            label = "miniArtwork",
                        ) { artwork ->
                            AsyncImage(
                                model = artwork,
                                contentDescription = null,
                                modifier =
                                    Modifier.size(artSize)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        ),
                                contentScale = ContentScale.Crop,
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentMedia?.mediaMetadata?.title?.toString() ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val rawArtist = currentMedia?.mediaMetadata?.artist?.toString()
                            val artist =
                                when {
                                    rawArtist.isNullOrBlank() ||
                                        rawArtist == "Audio" ||
                                        rawArtist == "Video" ->
                                        if (
                                            currentMedia?.mediaMetadata?.mediaType ==
                                                MediaMetadata.MEDIA_TYPE_VIDEO
                                        )
                                            "Video"
                                        else "Audio"
                                    else -> rawArtist
                                }
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (!settings.appleMusicMode)
                            IconButton(onClick = { playerViewModel.playPrevious() }) {
                                Icon(
                                    Icons.Rounded.SkipPrevious,
                                    "Previous track",
                                    modifier = Modifier.size(26.dp),
                                )
                            }

                        val playInteraction = remember { MutableInteractionSource() }
                        val playPressed by playInteraction.collectIsPressedAsState()
                        val playScale by
                            animateFloatAsState(
                                targetValue = if (playPressed && !reduceMotion) 0.92f else 1f,
                                animationSpec =
                                    if (reduceMotion) snap()
                                    else spring(dampingRatio = 1f, stiffness = 600f),
                                label = "miniPlayPress",
                            )
                        FilledTonalIconButton(
                            onClick = { playerViewModel.playPause() },
                            interactionSource = playInteraction,
                            colors =
                                IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor =
                                        if (settings.appleMusicMode) Color.Transparent
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor =
                                        if (settings.appleMusicMode)
                                            MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            modifier =
                                Modifier.size(44.dp).graphicsLayer {
                                    scaleX = playScale
                                    scaleY = playScale
                                },
                        ) {
                            Crossfade(
                                targetState = isPlaying,
                                animationSpec = tween(if (reduceMotion) 0 else 140),
                                label = "miniPlayback",
                            ) { playing ->
                                Icon(
                                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }

                        IconButton(onClick = { playerViewModel.playNext() }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                if (settings.appleMusicMode) Icons.Rounded.FastForward
                                else Icons.Rounded.SkipNext,
                                "Next track",
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
