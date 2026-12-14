package com.omni.app.ui.player

import android.os.SystemClock
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import com.omni.app.ui.player.audio.TransitionMath
import kotlinx.coroutines.*

/** Prepares the incoming deck. Never seeks or reconstructs the audible outgoing deck. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TransitionEngine(
    initial: ExoPlayer,
    spare: ExoPlayer,
    scope: CoroutineScope,
    private val promote: (ExoPlayer, ExoPlayer) -> Unit,
    private val filter: (ExoPlayer, Int, Float) -> Unit,
) {
    private val decks = listOf(initial, spare)
    private var active = initial
    private var standby = spare
    private var outgoing: ExoPlayer? = null
    private var revision = 0L
    private var preparedKey = ""
    private var durationMs = 0L
    private var elapsedMs = 0L
    private var lastTick = SystemClock.elapsedRealtime()
    private var fadeSettings = TransitionSettings.State()
    private var previewRequest = TransitionSettings.previewRequest.value
    private var pausedInternally = false
    private val listeners =
        decks.associateWith { deck ->
            object : Player.Listener {
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (deck === active && !pausedInternally) cancel()
                }

                override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                    if (deck === active) {
                        revision++
                        if (outgoing == null) clearStandby()
                    }
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (deck === active && !playWhenReady) cancel()
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (deck === active) cancel()
                }
            }
        }
    private val job: Job

    init {
        listeners.forEach { (deck, listener) -> deck.addListener(listener) }
        job =
            scope.launch {
                while (isActive) {
                    try {
                        tick()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        cancel()
                        TransitionSettings.status.value = "Transition unavailable for this queue"
                    }
                    delay(20)
                }
            }
    }

    private fun audio(item: MediaItem?) =
        item != null && item.mediaMetadata.mediaType != MediaMetadata.MEDIA_TYPE_VIDEO

    private fun clearStandby() {
        if (outgoing != null) return
        preparedKey = ""
        standby.stop()
        standby.clearMediaItems()
        SoundEngine.setDeckVolume(standby, 0f)
        filter(standby, 0, 20000f)
    }

    private fun cancel() {
        outgoing?.let { old ->
            SoundEngine.setDeckVolume(old, 0f)
            old.stop()
            old.clearMediaItems()
            filter(old, 0, 20000f)
        }
        outgoing = null
        SoundEngine.setDeckVolume(active, 1f)
        filter(active, 0, 20000f)
        TransitionSettings.progress.value = null
        clearStandby()
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val delta = (now - lastTick).coerceIn(0, 100)
        lastTick = now
        val settings = TransitionSettings.state.value
        val next = active.nextMediaItemIndex
        val nextAudio = next != C.INDEX_UNSET && audio(active.getMediaItemAt(next))
        TransitionSettings.canPreview.value =
            audio(active.currentMediaItem) &&
                nextAudio &&
                active.duration > 4000 &&
                active.repeatMode != Player.REPEAT_MODE_ONE
        if (previewRequest != TransitionSettings.previewRequest.value) {
            previewRequest = TransitionSettings.previewRequest.value
            if (TransitionSettings.canPreview.value) {
                cancel()
                active.seekTo((active.duration - settings.seconds * 1000L - 4000).coerceAtLeast(0))
                SoundEngine.requestPlayback(true)
            }
        }
        if (
            settings.mode == "Off" ||
                !audio(active.currentMediaItem) ||
                active.repeatMode == Player.REPEAT_MODE_ONE
        ) {
            if (preparedKey.isNotEmpty() || outgoing != null) cancel()
            TransitionSettings.status.value =
                if (settings.mode == "Off") "Crossfade off"
                else "Crossfade waits for an audio queue"
            return
        }
        if (
            !active.playWhenReady ||
                active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        ) {
            if (preparedKey.isNotEmpty() || outgoing != null) cancel()
            return
        }
        outgoing?.let { old ->
            if (old.playbackParameters != active.playbackParameters)
                old.playbackParameters = active.playbackParameters
            if (active.isPlaying) elapsedMs += delta
            val progress = (elapsedMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
            val gains = TransitionMath.envelope(progress, fadeSettings.curve, fadeSettings.midpoint)
            SoundEngine.setDeckVolume(old, gains[0])
            SoundEngine.setDeckVolume(active, gains[1])
            when (fadeSettings.filter) {
                "Low-pass out" -> filter(old, 1, TransitionMath.cutoff(progress, false))
                "High-pass in" ->
                    filter(
                        active,
                        if (progress > 0.98f) 0 else 2,
                        TransitionMath.cutoff(progress, true),
                    )
            }
            TransitionSettings.progress.value = progress
            if (progress >= 1 || old.playbackState == Player.STATE_ENDED || !old.playWhenReady) {
                cancel()
                TransitionSettings.status.value = "Transition completed"
            }
            return
        }
        if (
            !active.isPlaying ||
                !nextAudio ||
                active.duration == C.TIME_UNSET ||
                active.duration < 4000
        ) {
            if (preparedKey.isNotEmpty()) clearStandby()
            return
        }
        TransitionSettings.pair.value =
            active.mediaMetadata.title?.toString().orEmpty() to
                active.getMediaItemAt(next).mediaMetadata.title?.toString().orEmpty()
        val rate = active.playbackParameters.speed.coerceAtLeast(0.3f)
        val requested =
            (settings.seconds * 1000L).coerceAtMost((active.duration / 3 / rate).toLong())
        val remaining = ((active.duration - active.currentPosition) / rate).toLong()
        if (remaining > requested + 10000) return
        val key = "$revision:${active.currentMediaItemIndex}:$next"
        if (preparedKey != key) {
            clearStandby()
            preparedKey = key
            standby.playbackParameters = active.playbackParameters
            standby.skipSilenceEnabled = active.skipSilenceEnabled
            standby.pauseAtEndOfMediaItems = false
            standby.repeatMode = active.repeatMode
            standby.shuffleModeEnabled = active.shuffleModeEnabled
            standby.setMediaItems(
                (0 until active.mediaItemCount).map { active.getMediaItemAt(it) },
                next,
                0L,
            )
            SoundEngine.setDeckVolume(standby, 0f)
            standby.prepare()
            TransitionSettings.pair.value =
                (active.mediaMetadata.title?.toString().orEmpty() to
                    standby.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty())
            TransitionSettings.status.value = "Preparing next track"
        }
        if (standby.playbackParameters != active.playbackParameters)
            standby.playbackParameters = active.playbackParameters
        if (
            remaining > requested ||
                standby.playbackState != Player.STATE_READY ||
                standby.playerError != null
        )
            return
        val old = active
        val incoming = standby
        val incomingLimit =
            if (incoming.duration > 0 && incoming.duration != C.TIME_UNSET)
                (incoming.duration / 2 / rate).toLong()
            else requested
        durationMs = minOf(requested, remaining, incomingLimit).coerceAtLeast(100)
        fadeSettings = settings
        elapsedMs = 0
        lastTick = now
        old.pauseAtEndOfMediaItems = true
        SoundEngine.setDeckVolume(old, 1f)
        SoundEngine.setDeckVolume(incoming, 0f)
        pausedInternally = true
        try {
            active = incoming
            standby = old
            outgoing = old
            incoming.play()
            promote(incoming, old)
        } finally {
            pausedInternally = false
        }
        TransitionSettings.progress.value = 0f
        TransitionSettings.status.value = "Crossfading"
    }

    fun release() {
        job.cancel()
        cancel()
        listeners.forEach { (deck, listener) -> deck.removeListener(listener) }
    }
}
