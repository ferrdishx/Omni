package com.omni.app.data.prefs

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey

data class GlassPreferences(
    val enabled: Boolean = true,
    val liveBackground: Boolean = false,
    val blurDp: Int = 0,
    val refractionDp: Int = 0,
    val tintOpacity: Int = 78,
    val edgeHighlight: Int = 100,
) {
    companion object {
        val Navigation = GlassPreferences()
        val Miniplayer = GlassPreferences(refractionDp = 8, tintOpacity = 72)
    }
}

internal class GlassPreferenceKeys(
    prefix: String,
    private val defaults: GlassPreferences,
    private val enabled: Preferences.Key<Boolean> = booleanPreferencesKey("${prefix}_enabled"),
) {
    private val liveBackground = booleanPreferencesKey("${prefix}_live_background")
    private val blur = intPreferencesKey("${prefix}_blur")
    private val refraction = intPreferencesKey("${prefix}_refraction")
    private val tint = intPreferencesKey("${prefix}_tint")
    private val highlight = intPreferencesKey("${prefix}_highlight")

    fun read(prefs: Preferences) = GlassPreferences(
        enabled = prefs[enabled] ?: defaults.enabled,
        liveBackground = prefs[liveBackground] ?: defaults.liveBackground,
        blurDp = (prefs[blur] ?: defaults.blurDp).coerceIn(0, 32),
        refractionDp = (prefs[refraction] ?: defaults.refractionDp).coerceIn(0, 24),
        tintOpacity = (prefs[tint] ?: defaults.tintOpacity).coerceIn(0, 100),
        edgeHighlight = (prefs[highlight] ?: defaults.edgeHighlight).coerceIn(0, 100),
    )

    fun write(prefs: MutablePreferences, profile: GlassPreferences) {
        prefs[enabled] = profile.enabled
        prefs[liveBackground] = profile.liveBackground
        prefs[blur] = profile.blurDp
        prefs[refraction] = profile.refractionDp
        prefs[tint] = profile.tintOpacity
        prefs[highlight] = profile.edgeHighlight
    }
}
