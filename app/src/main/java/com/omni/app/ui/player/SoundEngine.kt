package com.omni.app.ui.player

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import androidx.media3.exoplayer.ExoPlayer
import com.omni.app.ui.player.audio.PcmEqualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Owns audio effects for the playback service's audio session. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object SoundEngine {
    data class State(
        val attached: Boolean = false,
        val enabled: Boolean = false,
        val centers: List<Int> = PcmEqualizer.CENTERS.toList(),
        val levels: List<Int> = List(10) { 0 },
        val minimum: Int = -1500,
        val maximum: Int = 1500,
        val preset: String = "Flat",
        val bassAvailable: Boolean = true,
        val spatialAvailable: Boolean = false,
        val gainAvailable: Boolean = true,
        val bass: Int = 0,
        val spatial: Int = 0,
        val gain: Int = 0,
        val preamp: Float = 0f,
        val skipSilence: Boolean = false,
        val customPresets: Map<String, List<Int>> = emptyMap(),
    )

    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()
    val pcmEqualizer = PcmEqualizer()
    private val additionalEqualizers = mutableListOf<PcmEqualizer>()

    fun createEqualizer(): PcmEqualizer =
        PcmEqualizer().also {
            additionalEqualizers.add(it)
            applyEffects()
        }

    private var virtualizer: Virtualizer? = null
    private var preferences: SharedPreferences? = null
    private var player: ExoPlayer? = null
    private var session = 0
    private var timerScope: CoroutineScope? = null
    private var timerJob: Job? = null
    private val mutableSleepRemaining = MutableStateFlow<Long?>(null)
    val sleepTimerRemaining = mutableSleepRemaining.asStateFlow()

    fun initialize(context: Context, playback: ExoPlayer, scope: CoroutineScope) {
        timerScope = scope
        preferences = context.getSharedPreferences("omni_sound", Context.MODE_PRIVATE)
        player = playback
        val prefs = preferences!!
        mutableState.value =
            mutableState.value.copy(
                enabled = prefs.getBoolean("enabled", false),
                bass = prefs.getInt("bass", 0).coerceIn(0, 1000),
                spatial = prefs.getInt("spatial", 0).coerceIn(0, 1000),
                gain = prefs.getInt("gain", 0).coerceIn(0, 600),
                preamp = prefs.getFloat("preamp", 0f).coerceIn(-12f, 0f),
                skipSilence = prefs.getBoolean("skip_silence", false),
                preset = prefs.getString("preset", "Flat") ?: "Flat",
            )
        val saved =
            prefs.getString("levels", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        val custom =
            runCatching {
                    val json = org.json.JSONObject(prefs.getString("custom_presets", "{}") ?: "{}")
                    json.keys().asSequence().associateWith { name ->
                        val values = json.getJSONArray(name)
                        List(10) { values.optInt(it, 0).coerceIn(-1500, 1500) }
                    }
                }
                .getOrDefault(emptyMap())
        mutableState.value =
            mutableState.value.copy(
                levels = List(10) { saved.getOrElse(it) { 0 }.coerceIn(-1500, 1500) },
                customPresets = custom,
            )

        playback.volume = 1f
        applyEffects()
        playback.skipSilenceEnabled = mutableState.value.skipSilence
    }

    fun attach(sessionId: Int) {
        if (sessionId <= 0 || sessionId == session) return
        releaseEffects()
        session = sessionId
        virtualizer = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        mutableState.value =
            mutableState.value.copy(
                attached = true,
                spatialAvailable =
                    runCatching { virtualizer?.strengthSupported == true }.getOrDefault(false),
            )
        applyEffects()
    }

    private fun applyEffects() {
        val current = mutableState.value
        (listOf(pcmEqualizer) + additionalEqualizers).forEach { processor ->
            processor.update(
                current.enabled,
                current.levels.toIntArray(),
                current.bass,
                current.gain,
                current.preamp,
            )
        }
        runCatching {
            virtualizer?.setStrength(current.spatial.toShort())
            virtualizer?.enabled = current.enabled && current.spatial > 0
        }
    }

    fun setEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(enabled = enabled)
        preferences?.edit()?.putBoolean("enabled", enabled)?.apply()
        applyEffects()
    }

    fun setBand(index: Int, level: Int) {
        val current = mutableState.value
        if (index !in current.levels.indices) return
        val levels = current.levels.toMutableList()
        levels[index] = level.coerceIn(current.minimum, current.maximum)
        mutableState.value = current.copy(levels = levels, preset = "Custom")
        saveLevels()
        applyEffects()
    }

    fun setPreset(name: String) {
        val current = mutableState.value
        val levels =
            current.customPresets[name]
                ?: current.centers.map { hz ->
                    when (name) {
                        "Bass" -> if (hz < 250) 500 else if (hz < 1000) 100 else 0
                        "Vocal" -> if (hz in 500..4000) 400 else -150
                        "Treble" -> if (hz > 4000) 400 else if (hz > 1000) 150 else 0
                        "Warm" -> if (hz < 500) 250 else if (hz > 4000) -200 else 0
                        else -> 0
                    }.coerceIn(current.minimum, current.maximum)
                }
        mutableState.value = current.copy(levels = levels, preset = name)
        saveLevels()
        applyEffects()
    }

    fun savePreset(name: String) {
        val title = name.trim().take(40)
        require(
            title.isNotBlank() &&
                title !in listOf("Flat", "Bass", "Vocal", "Treble", "Warm", "Custom")
        ) {
            "Choose a different preset name"
        }
        val presets =
            mutableState.value.customPresets + (title to mutableState.value.levels.toList())
        mutableState.value = mutableState.value.copy(customPresets = presets, preset = title)
        val json = org.json.JSONObject()
        presets.forEach { (key, values) -> json.put(key, org.json.JSONArray(values)) }
        preferences?.edit()?.putString("custom_presets", json.toString())?.apply()
        saveLevels()
    }

    private fun saveLevels() {
        preferences
            ?.edit()
            ?.putString("levels", mutableState.value.levels.joinToString(","))
            ?.putString("preset", mutableState.value.preset)
            ?.apply()
    }

    fun setBass(value: Int) {
        mutableState.value = mutableState.value.copy(bass = value.coerceIn(0, 1000))
        preferences?.edit()?.putInt("bass", mutableState.value.bass)?.apply()
        applyEffects()
    }

    fun setSpatial(value: Int) {
        mutableState.value = mutableState.value.copy(spatial = value.coerceIn(0, 1000))
        preferences?.edit()?.putInt("spatial", mutableState.value.spatial)?.apply()
        applyEffects()
    }

    fun setGain(value: Int) {
        mutableState.value = mutableState.value.copy(gain = value.coerceIn(0, 600))
        preferences?.edit()?.putInt("gain", mutableState.value.gain)?.apply()
        applyEffects()
    }

    fun setPreamp(value: Float) {
        val gain = value.coerceIn(-12f, 0f)
        mutableState.value = mutableState.value.copy(preamp = gain)
        preferences?.edit()?.putFloat("preamp", gain)?.apply()
        applyEffects()
    }

    fun setSkipSilence(value: Boolean) {
        mutableState.value = mutableState.value.copy(skipSilence = value)
        preferences?.edit()?.putBoolean("skip_silence", value)?.apply()
        player?.skipSilenceEnabled = value
    }

    fun bindPlayer(playback: ExoPlayer) {
        player = playback
        playback.skipSilenceEnabled = mutableState.value.skipSilence
        attach(playback.audioSessionId)
    }

    fun startSleepTimer(minutes: Int) {
        stopSleepTimer()
        if (minutes <= 0) return
        val endTime = SystemClock.elapsedRealtime() + minutes * 60_000L
        timerJob =
            timerScope?.launch {
                while (SystemClock.elapsedRealtime() < endTime) {
                    mutableSleepRemaining.value =
                        (endTime - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    delay(1000)
                }
                mutableSleepRemaining.value = null
                player?.pause()
            }
    }

    fun stopSleepTimer() {
        timerJob?.cancel()
        timerJob = null
        mutableSleepRemaining.value = null
    }

    private fun releaseEffects() {
        listOf(virtualizer).forEach { runCatching { it?.release() } }
        virtualizer = null
    }

    fun release() {
        stopSleepTimer()
        timerScope = null
        additionalEqualizers.clear()
        releaseEffects()
        player = null
        session = 0
        mutableState.value = mutableState.value.copy(attached = false, spatialAvailable = false)
    }
}
