package com.omni.app.ui.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object TransitionSettings {
    data class State(
        val mode: String = "Off",
        val seconds: Int = 6,
        val curve: String = "Equal power",
        val midpoint: Float = 0.5f,
        val filter: String = "None",
        val preset: String = "Smooth",
    )

    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()
    val status = MutableStateFlow("Crossfade off")
    val progress = MutableStateFlow<Float?>(null)
    val pair = MutableStateFlow("Current track" to "Next track")
    val canPreview = MutableStateFlow(false)
    val previewRequest = MutableStateFlow(0)
    private var preferences: android.content.SharedPreferences? = null

    fun initialize(context: Context) {
        if (preferences != null) return
        val p = context.getSharedPreferences("transitions", 0)
        preferences = p
        val mode = if (p.getString("mode", "Off") == "Off") "Off" else "Crossfade"
        mutable.value =
            State(
                mode,
                p.getInt("seconds", 6).coerceIn(1, 12),
                p.getString(
                    "curve",
                    if (p.getBoolean("equal_power", true)) "Equal power" else "Linear",
                ) ?: "Equal power",
                p.getFloat("midpoint", 0.5f).coerceIn(0.25f, 0.75f),
                p.getString("filter", "None") ?: "None",
                p.getString("preset", "Smooth") ?: "Smooth",
            )
    }

    fun update(
        mode: String = state.value.mode,
        seconds: Int = state.value.seconds,
        curve: String = state.value.curve,
        midpoint: Float = state.value.midpoint,
        filter: String = state.value.filter,
        preset: String = "Custom",
    ) {
        val s =
            State(
                if (mode == "Off") "Off" else "Crossfade",
                seconds.coerceIn(1, 12),
                curve,
                midpoint.coerceIn(0.25f, 0.75f),
                filter,
                preset,
            )
        mutable.value = s
        preferences
            ?.edit()
            ?.putString("mode", s.mode)
            ?.putInt("seconds", s.seconds)
            ?.putString("curve", s.curve)
            ?.putFloat("midpoint", s.midpoint)
            ?.putString("filter", s.filter)
            ?.putString("preset", s.preset)
            ?.apply()
    }

    fun preset(name: String) {
        when (name) {
            "Quick" ->
                update(
                    mode = "Crossfade",
                    seconds = 2,
                    curve = "Linear",
                    midpoint = 0.5f,
                    filter = "None",
                    preset = name,
                )
            "Long" ->
                update(
                    mode = "Crossfade",
                    seconds = 10,
                    curve = "Equal power",
                    midpoint = 0.5f,
                    filter = "None",
                    preset = name,
                )
            "Filtered" ->
                update(
                    mode = "Crossfade",
                    seconds = 6,
                    curve = "S-curve",
                    midpoint = 0.5f,
                    filter = "Low-pass out",
                    preset = name,
                )
            else ->
                update(
                    mode = "Crossfade",
                    seconds = 6,
                    curve = "Equal power",
                    midpoint = 0.5f,
                    filter = "None",
                    preset = "Smooth",
                )
        }
    }
}
