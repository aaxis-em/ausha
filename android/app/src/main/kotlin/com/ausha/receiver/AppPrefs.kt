package com.ausha.receiver

import android.content.Context

data class SavedConfig(
    val latency: AudioEngine.Latency = AudioEngine.Latency.Balanced,
    val callMode: Boolean = false,
    val detailsOpen: Boolean = false,
    val helpOpen: Boolean = false,
)

/** Persists user preferences and UI state across app restarts. */
object AppPrefs {
    private const val PREFS = "ausha.config"
    private const val LATENCY = "latency"
    private const val CALL_MODE = "call_mode"
    private const val DETAILS_OPEN = "details_open"
    private const val HELP_OPEN = "help_open"

    fun load(context: Context): SavedConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val latencyName = prefs.getString(LATENCY, AudioEngine.Latency.Balanced.name)
        val latency = AudioEngine.Latency.presets.firstOrNull { it.name == latencyName }
            ?: AudioEngine.Latency.Balanced
        return SavedConfig(
            latency = latency,
            callMode = prefs.getBoolean(CALL_MODE, false),
            detailsOpen = prefs.getBoolean(DETAILS_OPEN, false),
            helpOpen = prefs.getBoolean(HELP_OPEN, false),
        )
    }

    fun saveLatency(context: Context, latency: AudioEngine.Latency) {
        if (latency !in AudioEngine.Latency.presets) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(LATENCY, latency.name)
            .apply()
    }

    fun saveCallMode(context: Context, callMode: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(CALL_MODE, callMode)
            .apply()
    }

    fun saveDetailsOpen(context: Context, open: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(DETAILS_OPEN, open)
            .apply()
    }

    fun saveHelpOpen(context: Context, open: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(HELP_OPEN, open)
            .apply()
    }
}
