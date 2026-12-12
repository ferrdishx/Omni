package com.omni.app.ui.player

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class OmniPlayerService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var transitions: TransitionEngine? = null
    private lateinit var queueStorage: QueueStorage
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val renderersFactory =
            object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
                    override fun buildAudioSink(
                        context: android.content.Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean,
                    ): androidx.media3.exoplayer.audio.AudioSink =
                        androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(false)
                            .setAudioProcessors(
                                arrayOf(
                                    com.omni.app.ui.player.audio.EqualizerAudioProcessor(
                                        SoundEngine.pcmEqualizer
                                    )
                                )
                            )
                            .build()
                }
                .setExtensionRendererMode(
                    androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                )
        val player =
            ExoPlayer.Builder(this, renderersFactory)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
        val playbackPreferences = getSharedPreferences("omni_playback", MODE_PRIVATE)
        player.playbackParameters =
            PlaybackParameters(
                playbackPreferences.getFloat("speed", 1f).coerceIn(0.25f, 3f),
                playbackPreferences.getFloat("pitch", 1f).coerceIn(0.5f, 2f),
            )
        SoundEngine.initialize(this, player, serviceScope)
        val audioManager =
            getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        val sessionId = audioManager.generateAudioSessionId()
        if (sessionId > 0) {
            player.audioSessionId = sessionId
            SoundEngine.attach(sessionId)
        }
        player.addAnalyticsListener(
            object : AnalyticsListener {
                override fun onAudioSessionIdChanged(
                    eventTime: AnalyticsListener.EventTime,
                    audioSessionId: Int,
                ) {
                    SoundEngine.attach(audioSessionId)
                }
            }
        )
        val tailFactory =
            object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
                private val equalizer = SoundEngine.createEqualizer()

                override fun buildAudioSink(
                    context: android.content.Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): androidx.media3.exoplayer.audio.AudioSink =
                    androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setAudioProcessors(
                            arrayOf(com.omni.app.ui.player.audio.EqualizerAudioProcessor(equalizer))
                        )
                        .build()
            }
        val tail =
            ExoPlayer.Builder(this, tailFactory)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false,
                )
                .setHandleAudioBecomingNoisy(true)
                .build()
        transitions = TransitionEngine(this, player, tail, serviceScope)
        queueStorage = QueueStorage(this)
        queueStorage.restore(player)
        player.addListener(
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (
                        events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                            events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)
                    ) {
                        queueStorage.saveQueue(player)
                    }
                    if (
                        events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                            events.contains(Player.EVENT_IS_PLAYING_CHANGED)
                    ) {
                        queueStorage.savePosition(player)
                    }
                }

                override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                    playbackPreferences
                        .edit()
                        .putFloat("speed", playbackParameters.speed)
                        .putFloat("pitch", playbackParameters.pitch)
                        .apply()
                }
            }
        )
        mediaSession = MediaSession.Builder(this, player).build()
        serviceScope.launch {
            while (isActive) {
                delay(5_000)
                if (player.isPlaying) queueStorage.savePosition(player)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        transitions?.release()
        transitions = null
        serviceScope.cancel()
        mediaSession?.run {
            queueStorage.saveQueue(player)
            SoundEngine.release()
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.let { player ->
            queueStorage.savePosition(player)
            if (!player.playWhenReady) stopSelf()
        }
    }
}
