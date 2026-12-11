package com.ausha.receiver

import android.content.Context
import android.os.PowerManager

/**
 * Turns the screen off while something is against the proximity sensor, so a
 * phone held to an ear during call mode cannot be tapped by the cheek.
 *
 * Unlike the other locks this one never keeps the screen on; it only blanks it.
 */
class ProximityScreenLock(context: Context) {

    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var lock: PowerManager.WakeLock? = null

    fun acquire() {
        if (lock != null) return
        if (!power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
        lock = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "ausha:proximity").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    /**
     * Waits for the ear to move away before lighting the screen, so ending call
     * mode with the phone still raised does not wake it under the cheek.
     */
    fun release() {
        runCatching {
            lock?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
        }
        lock = null
    }
}
