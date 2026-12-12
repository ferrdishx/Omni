package com.omni.app.ui.player

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.media3.common.*
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.*
import androidx.media3.session.*
import com.omni.app.ui.player.audio.EqualizerAudioProcessor
import com.omni.app.ui.player.audio.PcmEqualizer
import kotlinx.coroutines.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class OmniPlayerService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var transitions: TransitionEngine? = null
    private var activePlayer: ExoPlayer? = null
    private val decks = linkedMapOf<ExoPlayer, PcmEqualizer>()
    private lateinit var queueStorage: QueueStorage
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioAttributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

    private fun createDeck(equalizer: PcmEqualizer, focus: Boolean): ExoPlayer {
        val factory =
            object : DefaultRenderersFactory(this) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean,
                    ): AudioSink =
                        DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(false)
                            .setAudioProcessors(arrayOf(EqualizerAudioProcessor(equalizer)))
                            .build()
                }
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        return ExoPlayer.Builder(this, factory)
            .setAudioAttributes(audioAttributes, focus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { deck ->
                decks[deck] = equalizer
                val session =
                    (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
                if (session > 0) deck.audioSessionId = session
                deck.addAnalyticsListener(
                    object : AnalyticsListener {
                        override fun onAudioSessionIdChanged(
                            eventTime: AnalyticsListener.EventTime,
                            audioSessionId: Int,
                        ) {
                            if (deck === activePlayer) SoundEngine.attach(audioSessionId)
                        }
                    }
                )
            }
    }

    override fun onCreate() {
        super.onCreate()
        TransitionSettings.initialize(this)
        queueStorage = QueueStorage(this)
        val player = createDeck(SoundEngine.pcmEqualizer, true)
        activePlayer = player
        SoundEngine.initialize(this, player, serviceScope)
        SoundEngine.attach(player.audioSessionId)
        val spare = createDeck(SoundEngine.createEqualizer(), false)
        val prefs = getSharedPreferences("omni_playback", MODE_PRIVATE)
        player.playbackParameters =
            PlaybackParameters(
                prefs.getFloat("speed", 1f).coerceIn(0.3f, 3f),
                prefs.getFloat("pitch", 1f).coerceIn(0.5f, 2f),
            )
        decks.keys.forEach { deck ->
            deck.addListener(
                object : Player.Listener {
                    override fun onEvents(p: Player, events: Player.Events) {
                        if (deck !== activePlayer) return
                        if (
                            events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                                events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)
                        )
                            queueStorage.saveQueue(deck)
                        if (
                            events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                                events.contains(Player.EVENT_IS_PLAYING_CHANGED)
                        )
                            queueStorage.savePosition(deck)
                    }

                    override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
                        if (deck === activePlayer)
                            prefs
                                .edit()
                                .putFloat("speed", parameters.speed)
                                .putFloat("pitch", parameters.pitch)
                                .apply()
                    }
                }
            )
        }
        queueStorage.restore(player)
        mediaSession = MediaSession.Builder(this, player).build()
        transitions =
            TransitionEngine(
                player,
                spare,
                serviceScope,
                promote = { incoming, outgoing ->
                    activePlayer = incoming
                    outgoing.setAudioAttributes(audioAttributes, false)
                    incoming.setAudioAttributes(audioAttributes, true)
                    mediaSession?.setPlayer(incoming)
                    SoundEngine.bindPlayer(incoming)
                    queueStorage.saveQueue(incoming)
                },
                filter = { deck, type, cutoff -> decks[deck]?.setTransitionFilter(type, cutoff) },
            )
        serviceScope.launch {
            while (isActive) {
                delay(5000)
                activePlayer?.let { if (it.isPlaying) queueStorage.savePosition(it) }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        activePlayer?.let(queueStorage::saveQueue)
        transitions?.release()
        transitions = null
        serviceScope.cancel()
        SoundEngine.release()
        mediaSession?.release()
        mediaSession = null
        decks.keys.forEach { it.release() }
        decks.clear()
        activePlayer = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        activePlayer?.let {
            queueStorage.savePosition(it)
            if (!it.playWhenReady) stopSelf()
        }
    }
}
