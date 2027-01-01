package com.ausha.receiver

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pulls audio from the Rust core into an [AudioTrack] on a dedicated thread.
 *
 * The pull loop is deliberately the only caller of [Native.nativeFill]; the UI
 * reads [snapshotStats] instead, which the core publishes separately.
 */
class AudioEngine(
    private val onState: (State) -> Unit,
    private val onHandoff: () -> Unit = {},
    private val onUplinkAvailable: (Boolean) -> Unit = {},
) {
    enum class State { Idle, Connecting, Playing, Stopped, Failed }

    /**
     * Ordinals are the contract with the Rust side, so the order must not
     * change without changing `nativeConnect`.
     *
     * [Voice] is not offered as a preset: call mode selects it, because a
     * conversation needs a tighter buffer than any music setting.
     */
    enum class Latency {
        Low,
        Balanced,
        Stable,
        Voice;

        companion object {
            /** The presets a listener chooses between. */
            val presets = listOf(Low, Balanced, Stable)
        }
    }

    private val lock = Any()
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null
    private var retiring: Thread? = null
    @Volatile private var session = 0
    @Volatile private var generation = 0

    @Volatile private var handle: Long = 0
    @Volatile private var capture: Microphone? = null
    private val muted = AtomicBoolean(false)
    private val pendingLatency = AtomicInteger(-1)
    @Volatile var failure: String? = null; private set

    fun start(
        host: String,
        port: Int,
        token: String,
        name: String,
        latency: Latency = Latency.Balanced,
        callMode: Boolean = false,
        simulateLoss: Int = 0,
    ) {
        synchronized(lock) {
            val previous = thread
            retiring = previous
            muted.set(false)
            failure = null
            val mine = ++generation
            if (previous?.isAlive != true) onState(State.Connecting)
            thread = Thread(
                {
                    connectThenPlay(
                        mine,
                        previous,
                        host,
                        port,
                        token,
                        name,
                        latency,
                        callMode,
                        simulateLoss,
                    )
                },
                "ausha-audio",
            ).also { it.start() }
        }
    }

    fun stop() {
        val current: Thread?
        val previous: Thread?
        synchronized(lock) {
            generation += 1
            stopLocked(join = false)
            current = thread
            previous = retiring
        }
        current?.join(STOP_JOIN_MS)
        previous?.join(STOP_JOIN_MS)
        synchronized(lock) {
            if (thread === current && current?.isAlive != true) thread = null
            if (retiring === previous && previous?.isAlive != true) retiring = null
        }
    }

    val isRunning: Boolean
        get() = running.get() || thread?.isAlive == true || retiring?.isAlive == true

    /**
     * Changes the jitter-buffer preset on the live session. The playback
     * thread is the pipeline's owner, so this only records the request.
     */
    fun setLatency(latency: Latency) {
        pendingLatency.set(latency.ordinal)
    }

    val isMuted: Boolean get() = muted.get()

    /** Safe to call from the UI: the native side reads the published monitor copy. */
    fun snapshotStats(): Stats = synchronized(lock) {
        val current = handle
        if (current == 0L) Stats() else Stats.parse(Native.nativeStats(current))
    }

    /**
     * Stops sending the room. Capture keeps running so the device clock stays
     * paced; the frames that go out are silence, and the sender is told so it
     * can match the desktop indicator.
     */
    fun setMuted(on: Boolean) {
        muted.set(on)
        synchronized(lock) {
            val current = handle
            if (current != 0L) Native.nativeSetMuted(current, if (on) 1 else 0)
        }
    }

    private fun stopLocked(join: Boolean) {
        running.set(false)
        capture?.wake()
        muted.set(false)
        val current = thread ?: return
        if (!join) return
        current.join(STOP_JOIN_MS)
        if (!current.isAlive) thread = null
    }

    /**
     * Opens the new session while the old one is still playing, then swaps.
     * Tearing the old session down first is what made the sender unmute the
     * laptop speakers for the length of a handshake.
     */
    private fun connectThenPlay(
        mine: Int,
        previous: Thread?,
        host: String,
        port: Int,
        token: String,
        name: String,
        latency: Latency,
        callMode: Boolean,
        simulateLoss: Int,
    ) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        var localHandle = 0L
        try {
            localHandle = Native.nativeConnect(
                host,
                port,
                token,
                name,
                simulateLoss,
                latency.ordinal,
                if (callMode) 1 else 0,
            )
            if (localHandle == 0L) throw IOException("could not connect")
            val superseded = synchronized(lock) {
                if (generation != mine) {
                    true
                } else {
                    session = mine
                    false
                }
            }
            if (superseded) {
                Native.nativeDisconnect(localHandle)
                return
            }
            previous?.join(STOP_JOIN_MS)
            if (previous?.isAlive == true) {
                Log.e(TAG, "previous playback thread did not stop")
                Native.nativeDisconnect(localHandle)
                localHandle = 0L
                if (generation == mine) {
                    failure = "previous playback thread did not stop"
                    onState(State.Failed)
                }
                return
            }
            synchronized(lock) {
                if (generation != mine) {
                    Native.nativeDisconnect(localHandle)
                    localHandle = 0L
                    return
                }
                running.set(true)
                handle = localHandle
                retiring = null
            }
            onUplinkAvailable(Native.nativeUplinkAvailable(localHandle) == 1)
            onHandoff()
            play(mine, localHandle, callMode)
            localHandle = 0L
        } catch (e: Throwable) {
            Log.w(TAG, "playback failed", e)
            if (localHandle != 0L) {
                runCatching { Native.nativeDisconnect(localHandle) }
            }
            if (generation != mine) return
            if (previous?.isAlive == true) {
                Log.w(TAG, "reconnect failed, keeping the current session")
                return
            }
            failure = e.message ?: e.javaClass.simpleName
            onState(State.Failed)
        }
    }

    private fun play(mine: Int, localHandle: Long, callMode: Boolean) {
        var track: AudioTrack? = null
        var microphone: Thread? = null
        try {
            if (session != mine || !running.get()) {
                if (session == mine) onState(State.Stopped)
                return
            }
            if (callMode) {
                microphone = startMicrophone(localHandle, mine)
                if (session == mine && microphone == null) onUplinkAvailable(false)
            }

            track = buildTrack(callMode)
            // One 20 ms frame of stereo, matching the sender's packet cadence.
            val chunk = FloatArray(FRAME_SAMPLES * CHANNELS)
            track.play()
            if (session == mine) onState(State.Playing)
            logRouting(track, callMode)

            while (session == mine && running.get() && Native.nativeIsRunning(localHandle) == 1) {
                applyPendingLatency(localHandle)
                Native.nativeFill(localHandle, chunk)
                // Blocking writes pace this loop against the audio clock.
                track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING)
            }
            if (session == mine) onState(State.Stopped)
        } catch (e: Throwable) {
            Log.w(TAG, "playback failed", e)
            if (session == mine) {
                failure = e.message ?: e.javaClass.simpleName
                onState(State.Failed)
            }
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            // The microphone thread sends into the same handle, so it has to be
            // gone before the handle is freed. Releasing the device first is
            // what makes that bounded: the thread is otherwise parked in a
            // blocking read that nothing else ends.
            capture?.wake()
            runCatching { microphone?.join(MICROPHONE_STOP_MS) }
            if (session == mine) capture = null
            if (localHandle != 0L) {
                synchronized(lock) {
                    if (microphone?.isAlive == true) {
                        // Freeing the handle under a thread still sending into it
                        // is a use-after-free. Leaking one session is the lesser
                        // fault; the sender reaps it when the keepalive times out.
                        Log.e(TAG, "microphone thread did not stop; leaking the session")
                    } else {
                        Native.nativeDisconnect(localHandle)
                    }
                    if (handle == localHandle) handle = 0
                }
            }
            if (session == mine) running.set(false)
        }
    }

    private fun applyPendingLatency(handle: Long) {
        val next = pendingLatency.getAndSet(-1)
        if (next >= 0) Native.nativeSetLatency(handle, next)
    }

    /**
     * Where the samples actually went, which is not always where they were
     * asked to go: the communication path picks its own output device, and may
     * downmix or resample on the way. Each of those is audible, and none of
     * them is visible from the stats screen.
     *
     * Device types are [android.media.AudioDeviceInfo] constants; 1 is the
     * earpiece and 2 the loudspeaker.
     */
    private fun logRouting(track: AudioTrack, callMode: Boolean) {
        Log.i(
            TAG,
            "playing: callMode=$callMode out=${track.routedDevice?.type} " +
                "rate=${track.sampleRate} channels=${track.channelCount}",
        )
    }

    /**
     * Captures and sends until playback stops.
     *
     * It lives here rather than in its own class because the native handle does:
     * whatever touches the handle has to be gone before [run] frees it, and one
     * owner makes that orderable.
     */
    private fun startMicrophone(handle: Long, mine: Int): Thread? {
        val frameSamples = Native.nativeUplinkFrame(handle)
        if (frameSamples <= 0) {
            Log.w(TAG, "call mode asked for but the sender granted no microphone")
            return null
        }
        val microphone = Microphone(frameSamples)
        capture = microphone
        return Thread({ captureLoop(handle, microphone, frameSamples, mine) }, "ausha-mic")
            .also { it.start() }
    }

    private fun captureLoop(handle: Long, microphone: Microphone, frameSamples: Int, mine: Int) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        try {
            if (!microphone.open()) return
            val frame = FloatArray(frameSamples)
            // The blocking read paces this loop against the capture clock, the
            // way the blocking write paces playback against the output clock.
            while (session == mine && running.get()) {
                if (microphone.read(frame) != frameSamples) continue
                if (muted.get()) frame.fill(0f)
                Native.nativeUplinkSend(handle, frame)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "microphone failed", e)
        } finally {
            microphone.close()
        }
    }

    /**
     * Asks for the smallest buffer the device will give us and the low latency
     * path. Oversizing the buffer here would add delay the jitter buffer has
     * already been tuned to avoid.
     *
     * Call mode gives that up. The echo canceller only references playback on
     * the communication path, so the downlink has to be on it too, and that
     * path does not honour the low-latency mode.
     */
    private fun buildTrack(callMode: Boolean): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(
                        if (callMode) {
                            AudioAttributes.USAGE_VOICE_COMMUNICATION
                        } else {
                            AudioAttributes.USAGE_MEDIA
                        }
                    )
                    .setContentType(
                        if (callMode) {
                            AudioAttributes.CONTENT_TYPE_SPEECH
                        } else {
                            AudioAttributes.CONTENT_TYPE_MUSIC
                        }
                    )
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBytes, FRAME_SAMPLES * CHANNELS * 4 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (!callMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        return builder.build()
    }

    companion object {
        private const val TAG = "ausha"

        /** Handshake, audio write and microphone join can outlast a short wait. */
        private const val STOP_JOIN_MS = 3000L

        /** Long enough for a released device to end a read, short of a hang. */
        private const val MICROPHONE_STOP_MS = 2000L

        const val SAMPLE_RATE = 48000
        const val CHANNELS = 2
        const val FRAME_MS = 20
        const val FRAME_SAMPLES = SAMPLE_RATE / 1000 * FRAME_MS

        /** Bluetooth adds latency the app cannot control; worth telling the user. */
        fun isBluetoothOutput(manager: AudioManager): Boolean =
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
    }
}
