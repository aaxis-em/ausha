package com.ausha.receiver

/** Which of the three app screens matches the current session. */
enum class SessionScreen { Connect, Streamer, Phone }

fun sessionScreen(
    state: AudioEngine.State,
    callMode: Boolean,
    sessionWanted: Boolean,
): SessionScreen {
    if (state == AudioEngine.State.Failed || state == AudioEngine.State.Idle) {
        return SessionScreen.Connect
    }
    val live = state == AudioEngine.State.Playing || state == AudioEngine.State.Connecting
    // A mode switch reconnects, and the engine reports Stopped for a moment.
    // That is still the same session, not a trip back to the connect form.
    if (!live && !sessionWanted) return SessionScreen.Connect
    if (!live && state != AudioEngine.State.Stopped) return SessionScreen.Connect
    return if (callMode) SessionScreen.Phone else SessionScreen.Streamer
}
