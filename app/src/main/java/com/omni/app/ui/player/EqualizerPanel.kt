package com.omni.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omni.app.ui.player.audio.PcmEqualizer
import java.util.Locale
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
fun EqualizerPanel(state: SoundEngine.State, sampleRate: Int) {
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val bandWidth = (maxWidth / 11).coerceAtLeast(30.dp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                BandFader("Preamp", state.preamp, -12f..0f, maxOf(bandWidth, 64.dp), SoundEngine::setPreamp)
                state.centers.forEachIndexed { index, hz ->
                    BandFader(
                        if (hz >= 1000) "${hz / 1000}K" else "$hz",
                        state.levels[index] / 100f,
                        -15f..15f,
                        bandWidth,
                        { SoundEngine.setBand(index, (it * 100).toInt()) },
                    )
                }
            }
        }
        Text(
            "Swipe bands to see all frequencies · Values in dB",
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.height(12.dp))
        val color = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        val rate = sampleRate.takeIf { it >= 8000 } ?: 48000
        val response by produceState(
            initialValue = FloatArray(128),
            state.enabled, state.levels, state.bass, state.gain, state.preamp, rate,
        ) {
            value = withContext(Dispatchers.Default) {
                val levels = state.levels.toIntArray()
                FloatArray(128) { index ->
                    ensureActive()
                    val frequency = 20.0 * ((rate / 2.0 * 0.95) / 20.0).pow(index / 127.0)
                    PcmEqualizer.responseDb(
                        frequency, rate, state.enabled, levels, state.bass, state.gain, state.preamp,
                    ).toFloat()
                }
            }
        }
        Spacer(Modifier.fillMaxWidth().height(72.dp).drawWithCache {
            val mid = size.height / 2
            val path = Path()
            response.forEachIndexed { index, value ->
                val x = size.width * index / 127
                val y = mid - value.coerceIn(-30f, 30f) / 30f * mid
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            onDrawBehind {
                drawLine(grid, Offset(0f, mid), Offset(size.width, mid))
                drawPath(path, color, style = Stroke(2.dp.toPx()))
            }
        })
        Text(
            "Frequency response · ${rate / 1000f} kHz",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun BandFader(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    width: androidx.compose.ui.unit.Dp,
    onChange: (Float) -> Unit,
) {
    val latestOnChange by rememberUpdatedState(onChange)
    val primary = MaterialTheme.colorScheme.onSurface.copy(alpha = .62f)
    val track = MaterialTheme.colorScheme.outlineVariant
    val thumb = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.width(width),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(String.format(Locale.US, "%+.1f", value), fontSize = 10.sp)
        Canvas(
            Modifier.fillMaxWidth()
                .height(220.dp)
                .semantics {
                    contentDescription = "$label band"
                    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                    setProgress {
                        latestOnChange(it.coerceIn(range))
                        true
                    }
                }
                .pointerInput(range) {
                    detectTapGestures { offset ->
                        val fraction =
                            (1f - (offset.y - 20.dp.toPx()) / (size.height - 40.dp.toPx()))
                                .coerceIn(0f, 1f)
                        latestOnChange(range.start + fraction * (range.endInclusive - range.start))
                    }
                }
                .pointerInput(range) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val fraction =
                            (1f - (change.position.y - 20.dp.toPx()) / (size.height - 40.dp.toPx()))
                                .coerceIn(0f, 1f)
                        latestOnChange(range.start + fraction * (range.endInclusive - range.start))
                    }
                }
        ) {
            val top = 20.dp.toPx()
            val bottom = size.height - top
            val x = size.width / 2
            val y =
                bottom - (value - range.start) / (range.endInclusive - range.start) * (bottom - top)
            drawLine(track, Offset(x, top), Offset(x, bottom), 3.dp.toPx())
            drawLine(primary, Offset(x, bottom), Offset(x, y), 3.dp.toPx())
            drawCircle(thumb, radius = 8.dp.toPx(), center = Offset(x, y))
        }
        Text(label, fontSize = 12.sp)
    }
}
