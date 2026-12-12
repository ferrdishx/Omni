package com.omni.app.ui.player.audio

import android.content.Context
import android.media.*
import android.net.Uri
import android.os.SystemClock
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Bounded local PCM analysis. Tempo is an estimate, not beat or key matching. */
class MusicAnalyzer(private val context: Context) {
    data class Analysis(
        val bpm: Double,
        val headRms: Double,
        val tailRms: Double,
        val introMs: Long,
    )

    private val cache = android.util.LruCache<String, Analysis>(64)

    suspend fun analyze(uri: Uri): Analysis? =
        withContext(Dispatchers.IO) {
            cache.get(uri.toString())?.let {
                return@withContext it
            }
            try {
                val retriever = MediaMetadataRetriever()
                val duration =
                    try {
                        retriever.setDataSource(context, uri)
                        retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0
                    } finally {
                        retriever.release()
                    }
                val head = envelope(uri, 0)
                val tail = envelope(uri, (duration - 12000).coerceAtLeast(0))
                if (head.isEmpty() || tail.isEmpty()) return@withContext null
                val onset = head.zipWithNext { a, b -> (b - a).coerceAtLeast(0.0) }
                var best = 0.0
                var tempo = 0.0
                for (lag in 32..100) {
                    if (onset.size <= lag) continue
                    var score = 0.0
                    for (i in lag until onset.size) score += onset[i] * onset[i - lag]
                    score /= (onset.size - lag)
                    if (score > best) {
                        best = score
                        tempo = 6000.0 / lag
                    }
                }
                val first = head.indexOfFirst { it > 0.008 }.coerceAtLeast(0)
                Analysis(tempo, head.average(), tail.average(), (first * 10L).coerceAtMost(3000))
                    .also { cache.put(uri.toString(), it) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun envelope(uri: Uri, startMs: Long): List<Double> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track =
                (0 until extractor.trackCount).firstOrNull {
                    extractor
                        .getTrackFormat(it)
                        .getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                } ?: return emptyList()
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = android.media.AudioFormat.ENCODING_PCM_16BIT
            val result = mutableListOf<Double>()
            var sum = 0.0
            var count = 0
            var inputEnd = false
            val info = MediaCodec.BufferInfo()
            val deadline = SystemClock.elapsedRealtime() + 6000
            while (result.size < 1200 && SystemClock.elapsedRealtime() < deadline) {
                currentCoroutineContext().ensureActive()
                if (!inputEnd) {
                    val index = decoder.dequeueInputBuffer(1000)
                    if (index >= 0) {
                        val buffer = decoder.getInputBuffer(index)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0 || extractor.sampleTime > (startMs + 12500) * 1000) {
                            decoder.queueInputBuffer(
                                index,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputEnd = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, 1000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = decoder.outputFormat
                    rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (out.containsKey(MediaFormat.KEY_PCM_ENCODING))
                        encoding = out.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else if (index >= 0) {
                    if (
                        encoding != android.media.AudioFormat.ENCODING_PCM_16BIT &&
                            encoding != android.media.AudioFormat.ENCODING_PCM_FLOAT
                    )
                        return emptyList()
                    val buffer =
                        decoder
                            .getOutputBuffer(index)!!
                            .duplicate()
                            .order(java.nio.ByteOrder.nativeOrder())
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    if (info.presentationTimeUs >= startMs * 1000) {
                        val bytes =
                            if (encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                        while (buffer.remaining() >= bytes) {
                            val sample =
                                if (bytes == 4) buffer.float.toDouble() else buffer.short / 32768.0
                            sum += sample * sample
                            count++
                            if (count >= (rate * channels / 100).coerceAtLeast(1)) {
                                result.add(sqrt(sum / count))
                                sum = 0.0
                                count = 0
                            }
                        }
                    }
                    decoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return result.take(1200)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
