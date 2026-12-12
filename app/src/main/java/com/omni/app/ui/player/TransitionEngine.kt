package com.omni.app.ui.player

import android.content.Context
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import com.omni.app.ui.player.audio.MusicAnalyzer
import com.omni.app.ui.player.audio.TransitionMath
import kotlin.math.abs
import kotlinx.coroutines.*

/** Keeps MediaSession on the main player; the tail deck only overlaps the outgoing song. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TransitionEngine(
    private val context: Context,
    private val main: ExoPlayer,
    private val tail: ExoPlayer,
    private val scope: CoroutineScope,
) {
    private val analyzer = MusicAnalyzer(context)
    private var analysisJob: Job? = null
    private var outgoing: MusicAnalyzer.Analysis? = null
    private var incoming: MusicAnalyzer.Analysis? = null
    private var pair = ""
    private var warmedId: String? = null
    private var targetId: String? = null
    private var fadeMs = 0L
    private var fadePosition = 0L
    private var fading = false
    private var internalSeek = false
    private val listener =
        object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (!internalSeek) reset()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) reset()
            }

            override fun onPlayerError(error: PlaybackException) {
                reset()
            }
        }
    private val job: Job

    init {
        TransitionSettings.initialize(context)
        main.addListener(listener)
        job =
            scope.launch {
                while (isActive) {
                    try {
                        tick()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        reset()
                        TransitionSettings.status.value = "Transition unavailable for this track"
                    }
                    delay(40)
                }
            }
    }

    private fun audio(item: MediaItem?) =
        item?.mediaMetadata?.mediaType != MediaMetadata.MEDIA_TYPE_VIDEO && item != null

    private fun reset() {
        tail.stop()
        tail.clearMediaItems()
        tail.volume = 0f
        main.volume = 1f
        warmedId = null
        targetId = null
        fading = false
        fadeMs = 0
    }

    private fun tick() {
        val settings = TransitionSettings.state.value
        if (
            settings.mode == "Off" ||
                main.repeatMode == Player.REPEAT_MODE_ONE ||
                !audio(main.currentMediaItem)
        ) {
            if (warmedId != null || fading) reset()
            TransitionSettings.status.value =
                if (settings.mode == "Off") "Transitions off" else "Waiting for an audio queue"
            return
        }
        if (
            !main.playWhenReady ||
                main.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        ) {
            if (warmedId != null || fading) reset()
            return
        }
        if (warmedId != null && tail.playbackParameters != main.playbackParameters)
            tail.playbackParameters = main.playbackParameters
        if (fading) {
            if (main.currentMediaItem?.mediaId != targetId || tail.playerError != null) {
                reset()
                return
            }
            if (main.isPlaying) {
                val progress =
                    (main.currentPosition - fadePosition).toFloat() / fadeMs.coerceAtLeast(1)
                val gains = TransitionMath.gains(progress, settings.equalPower)
                tail.volume = gains[0]
                main.volume = gains[1]
                if (progress >= 1 || tail.playbackState == Player.STATE_ENDED) {
                    reset()
                    TransitionSettings.status.value = "Transition completed"
                }
            }
            return
        }
        if (!main.isPlaying || main.duration == C.TIME_UNSET || main.duration < 8000) return
        val next = main.nextMediaItemIndex
        if (next == C.INDEX_UNSET || !audio(main.getMediaItemAt(next))) {
            if (warmedId != null) reset()
            return
        }
        val current = main.currentMediaItem!!
        val nextItem = main.getMediaItemAt(next)
        val key =
            "${settings.mode}|${current.localConfiguration?.uri}|${nextItem.localConfiguration?.uri}"
        if (pair != key) {
            pair = key
            outgoing = null
            incoming = null
            analysisJob?.cancel()
            if (settings.mode == "AutoMix")
                analysisJob =
                    scope.launch {
                        TransitionSettings.status.value = "Analyzing tempo, intro and outro"
                        val first = current.localConfiguration?.uri?.let { analyzer.analyze(it) }
                        val second = nextItem.localConfiguration?.uri?.let { analyzer.analyze(it) }
                        if (pair == key) {
                            outgoing = first
                            incoming = second
                            TransitionSettings.status.value =
                                if (first == null || second == null)
                                    "Analysis unavailable · using crossfade"
                                else if (first.bpm >= 60)
                                    "AutoMix ready · tempo estimate ${first.bpm.toInt()} BPM"
                                else "AutoMix ready · tempo uncertain"
                        }
                    }
        }
        val requested = settings.seconds * 1000L
        val duration =
            (if (settings.mode == "AutoMix" && outgoing != null && incoming != null)
                    TransitionMath.autoDuration(
                        outgoing!!.bpm,
                        outgoing!!.tailRms,
                        incoming!!.headRms,
                        requested,
                    )
                else requested)
                .coerceAtMost(main.duration / 3)
        val remaining = main.duration - main.currentPosition
        if (remaining <= duration + 4000 && warmedId != current.mediaId) {
            reset()
            warmedId = current.mediaId
            tail.playbackParameters = main.playbackParameters
            tail.setMediaItem(current, main.currentPosition)
            tail.volume = 0f
            tail.prepare()
            tail.play()
        }
        if (
            warmedId == current.mediaId &&
                remaining <= duration &&
                tail.playbackState == Player.STATE_READY
        ) {
            if (abs(tail.currentPosition - main.currentPosition) > 250) {
                tail.seekTo(main.currentPosition)
                return
            }
            analysisJob?.cancel()
            fadeMs = remaining.coerceAtMost(duration).coerceAtLeast(250)
            fadePosition = if (settings.mode == "AutoMix") incoming?.introMs ?: 0 else 0
            targetId = nextItem.mediaId
            fading = true
            tail.volume = 1f
            main.volume = 0f
            internalSeek = true
            try {
                main.seekTo(next, fadePosition)
            } finally {
                internalSeek = false
            }
            TransitionSettings.status.value =
                if (settings.mode == "AutoMix") "AutoMix transition" else "Crossfading"
        }
    }

    fun release() {
        job.cancel()
        analysisJob?.cancel()
        main.removeListener(listener)
        reset()
        tail.release()
    }
}
