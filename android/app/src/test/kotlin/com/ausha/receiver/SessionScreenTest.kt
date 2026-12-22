package com.ausha.receiver

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionScreenTest {

    @Test
    fun `disconnected states show the connect screen`() {
        assertEquals(
            SessionScreen.Connect,
            sessionScreen(AudioEngine.State.Idle, callMode = false, sessionWanted = false),
        )
        assertEquals(
            SessionScreen.Connect,
            sessionScreen(AudioEngine.State.Stopped, callMode = true, sessionWanted = false),
        )
        assertEquals(
            SessionScreen.Connect,
            sessionScreen(AudioEngine.State.Failed, callMode = true, sessionWanted = true),
        )
    }

    @Test
    fun `a live session without call mode is the streamer`() {
        assertEquals(
            SessionScreen.Streamer,
            sessionScreen(AudioEngine.State.Connecting, callMode = false, sessionWanted = true),
        )
        assertEquals(
            SessionScreen.Streamer,
            sessionScreen(AudioEngine.State.Playing, callMode = false, sessionWanted = true),
        )
    }

    @Test
    fun `a live session with call mode is the phone`() {
        assertEquals(
            SessionScreen.Phone,
            sessionScreen(AudioEngine.State.Connecting, callMode = true, sessionWanted = true),
        )
        assertEquals(
            SessionScreen.Phone,
            sessionScreen(AudioEngine.State.Playing, callMode = true, sessionWanted = true),
        )
    }

    @Test
    fun `a reconnect keeps the current mode`() {
        assertEquals(
            SessionScreen.Phone,
            sessionScreen(AudioEngine.State.Stopped, callMode = true, sessionWanted = true),
        )
        assertEquals(
            SessionScreen.Streamer,
            sessionScreen(AudioEngine.State.Stopped, callMode = false, sessionWanted = true),
        )
    }
}
