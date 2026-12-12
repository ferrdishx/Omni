package com.omni.app.ui.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object TransitionSettings {
    data class State(
        val mode: String = "Off",
        val seconds: Int = 6,
        val equalPower: Boolean = true,
    )

    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()
    val status = MutableStateFlow("Transitions off")
    private var preferences: android.content.SharedPreferences? = null

    fun initialize(context: Context) {
        if (preferences != null) return
        preferences = context.getSharedPreferences("transitions", 0)
        val p = preferences!!
        mutable.value =
            State(
                p.getString("mode", "Off") ?: "Off",
                p.getInt("seconds", 6).coerceIn(1, 12),
                p.getBoolean("equal_power", true),
            )
    }

    fun update(
        mode: String = state.value.mode,
        seconds: Int = state.value.seconds,
        equalPower: Boolean = state.value.equalPower,
    ) {
        mutable.value = State(mode, seconds.coerceIn(1, 12), equalPower)
        status.value =
            if (mode == "Off") "Transitions off" else "$mode enabled · Play an audio queue"
        preferences
            ?.edit()
            ?.putString("mode", mode)
            ?.putInt("seconds", state.value.seconds)
            ?.putBoolean("equal_power", equalPower)
            ?.apply()
    }
}
