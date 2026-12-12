package com.omni.app.ui.player

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlayerAppearance {
    data class State(val style: String = "Classic", val motion: Boolean = true)

    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()
    private var prefs: android.content.SharedPreferences? = null

    fun initialize(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("player_appearance", 0)
        prefs = p
        mutable.value =
            State(p.getString("style", "Classic") ?: "Classic", p.getBoolean("motion", true))
    }

    fun update(style: String = state.value.style, motion: Boolean = state.value.motion) {
        mutable.value = State(style, motion)
        prefs?.edit()?.putString("style", style)?.putBoolean("motion", motion)?.apply()
    }
}

@Composable
fun AppearancePanel() {
    val context = LocalContext.current
    remember {
        PlayerAppearance.initialize(context)
        true
    }
    val state by PlayerAppearance.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Player appearance", style = MaterialTheme.typography.titleLarge)
        listOf(
                "Classic" to "Large artwork and an album-colored backdrop.",
                "Glass" to "Soft moving light, translucent surfaces and rounded artwork.",
                "Vinyl" to
                    "A rotating record with grooves and artwork on the label. Rotation pauses with your music.",
                "Minimal" to "Compact artwork and a quiet, uncluttered background.",
            )
            .forEach { (name, description) ->
                OutlinedCard(
                    onClick = { PlayerAppearance.update(style = name) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp)) {
                        RadioButton(state.style == name, { PlayerAppearance.update(style = name) })
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Dynamic motion")
            Switch(state.motion, { PlayerAppearance.update(motion = it) })
        }
        Text(
            "Appearance is saved automatically. Motion follows playback and respects reduced-animation settings.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun AmbientPlayerLight(
    color: Color,
    playing: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val phase = remember { Animatable(0.2f) }
    LaunchedEffect(playing, reduced) {
        if (playing && !reduced)
            while (true) {
                phase.animateTo(phase.value + 1f, tween(24000, easing = LinearEasing))
                phase.snapTo(phase.value % 1f)
            }
    }

    Canvas(modifier) {
        val t = phase.value
        val x = size.width * (0.5f + 0.25f * sin(t * 2 * PI).toFloat())
        val y = size.height * (0.32f + 0.18f * cos(t * 2 * PI).toFloat())
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.32f), Color.Transparent),
                center = Offset(x, y),
                radius = size.maxDimension * 0.75f,
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.15f), Color.Transparent),
                center = Offset(size.width - x, size.height - y),
                radius = size.maxDimension * 0.5f,
            )
        )
    }
}

@Composable
fun RecordGrooves() {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF28282B), Color(0xFF08080A), Color(0xFF242429))),
            radius,
        )
        for (i in 0..20) drawCircle(
            Color.White.copy(alpha = if (i % 3 == 0) 0.13f else 0.055f),
            radius * (0.65f + i * 0.016f),
            style = Stroke(0.7.dp.toPx()),
        )
        drawCircle(Color.White.copy(alpha = 0.2f), radius * 0.98f, style = Stroke(1.dp.toPx()))
    }
}
