package com.ausha.receiver

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {

    private val pairingFromLink = MutableStateFlow<Pairing?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        consumeLink(intent)
        setContent { AushaTheme { AushaApp(pairingFromLink) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeLink(intent)
    }

    private fun consumeLink(intent: Intent?) {
        intent?.data?.toString()?.let { Pairing.parse(it) }?.let { pairingFromLink.value = it }
    }
}

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AushaApp(links: MutableStateFlow<Pairing?>) {
    val context = LocalContext.current
    val discovery = remember { Discovery(context) }
    val link by links.collectAsState()

    val savedPairing = remember { LastPairing.load(context) }
    val savedConfig = remember { AppPrefs.load(context) }
    var host by rememberSaveable { mutableStateOf(savedPairing.host) }
    var port by rememberSaveable { mutableStateOf(savedPairing.port) }
    var token by rememberSaveable { mutableStateOf(savedPairing.token) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var latency by rememberSaveable { mutableStateOf(savedConfig.latency) }
    var callMode by rememberSaveable { mutableStateOf(savedConfig.callMode) }
    var detailsOpen by rememberSaveable { mutableStateOf(savedConfig.detailsOpen) }
    var helpOpen by rememberSaveable { mutableStateOf(savedConfig.helpOpen) }
    var sessionWanted by rememberSaveable { mutableStateOf(false) }
    var hadSuccessfulPairing by rememberSaveable {
        mutableStateOf(savedPairing.host.isNotBlank() && savedPairing.token.isNotBlank())
    }
    val state by Playback.state.collectAsState()
    val muted by Playback.muted.collectAsState()
    val uplinkUnavailable by Playback.uplinkUnavailable.collectAsState()
    val screen = sessionScreen(state, callMode, sessionWanted)
    val discover = screen == SessionScreen.Connect && !scanning
    val senderFlow = remember(discovery, discover) {
        if (discover) discovery.senders() else flowOf(emptyList())
    }
    val senders by senderFlow.collectAsState(emptyList())

    val notifications = if (Build.VERSION.SDK_INT >= 33) {
        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    } else null
    val camera = rememberPermissionState(Manifest.permission.CAMERA)
    val connected = screen != SessionScreen.Connect

    fun connect(withCallMode: Boolean) {
        sessionWanted = true
        Playback.resetUplinkUnavailable()
        LastPairing.save(context, host.trim(), port, token.trim())
        PlaybackService.start(
            context,
            host.trim(),
            port.toIntOrNull() ?: Pairing.DEFAULT_PORT,
            token.trim(),
            Build.MODEL,
            latency,
            withCallMode,
        )
    }

    // A pairing carries everything needed, so acting on it immediately is the
    // point: scanning a code should start playback, not fill in a form.
    fun pair(pairing: Pairing, withCallMode: Boolean) {
        host = pairing.host
        port = pairing.port.toString()
        token = pairing.token
        scanning = false
        connect(withCallMode)
    }

    fun setCallMode(enabled: Boolean) {
        if (callMode == enabled) return
        callMode = enabled
        AppPrefs.saveCallMode(context, enabled)
    }

    fun stopSession() {
        Playback.setMuted(false)
        Playback.resetUplinkUnavailable()
        PlaybackService.stop(context)
        setCallMode(false)
        sessionWanted = false
    }

    val latestCallMode by rememberUpdatedState(callMode)
    val latestConnected by rememberUpdatedState(connected)

    // Call mode is agreed in the handshake, so changing it mid-session means
    // reconnecting, and only once the microphone can actually be used.
    val microphone = rememberPermissionState(Manifest.permission.RECORD_AUDIO) { granted ->
        if (granted && latestCallMode && latestConnected) {
            PlaybackService.reconfigure(context, latency, callMode = true)
        }
    }

    fun enterPhoneMode() {
        setCallMode(true)
        when {
            !microphone.status.isGranted -> microphone.launchPermissionRequest()
            connected -> PlaybackService.reconfigure(context, latency, callMode = true)
        }
    }

    fun leavePhoneMode() {
        Playback.setMuted(false)
        setCallMode(false)
        if (connected) PlaybackService.reconfigure(context, latency, callMode = false)
    }

    // Call mode plays on the voice call stream, which carries its own volume.
    // Left alone, the hardware buttons go on moving the media volume, which by
    // then controls nothing the listener can hear.
    LaunchedEffect(callMode) {
        (context as? ComponentActivity)?.volumeControlStream = when {
            callMode -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
    }

    LaunchedEffect(link) {
        link?.let {
            links.value = null
            // A link from outside the app never turns the microphone on: it
            // can arrive while the app is in the background, where a microphone
            // foreground service cannot be started.
            setCallMode(false)
            pair(it, withCallMode = false)
        }
    }

    LaunchedEffect(uplinkUnavailable) {
        if (uplinkUnavailable && callMode) {
            Playback.setMuted(false)
            setCallMode(false)
            if (connected) {
                PlaybackService.reconfigure(context, latency, callMode = false)
            }
        }
    }

    LaunchedEffect(state) {
        if (state == AudioEngine.State.Playing) {
            hadSuccessfulPairing = true
            sessionWanted = true
        }
        if (state == AudioEngine.State.Failed) {
            setCallMode(false)
            sessionWanted = false
        }
    }

    LaunchedEffect(Unit) {
        notifications?.takeIf { !it.status.isGranted }?.launchPermissionRequest()
        if (host.isBlank() || token.isBlank()) {
            val saved = LastPairing.load(context)
            if (host.isBlank()) host = saved.host
            if (token.isBlank()) token = saved.token
            if (port.isBlank()) port = saved.port
            if (saved.host.isNotBlank() && saved.token.isNotBlank()) hadSuccessfulPairing = true
        }
    }

    if (scanning) {
        ScanPairing(
            cameraGranted = camera.status.isGranted,
            onRequestCamera = { camera.launchPermissionRequest() },
            onPaired = { pair(it, withCallMode = false) },
            onCancel = { scanning = false },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when (screen) {
                                SessionScreen.Connect -> R.string.screen_connect
                                SessionScreen.Streamer -> R.string.screen_streamer
                                SessionScreen.Phone -> R.string.screen_phone
                            },
                        ),
                    )
                },
                navigationIcon = {
                    Icon(
                        painterResource(R.drawable.ic_ausha_mark),
                        contentDescription = stringResource(R.string.app_mark_description),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (screen) {
                SessionScreen.Connect -> ConnectScreen(
                    state = state,
                    failure = Playback.engine.failure,
                    senders = senders,
                    host = host,
                    port = port,
                    token = token,
                    onHostChange = { host = it },
                    onPortChange = { port = it.filter(Char::isDigit).take(5) },
                    onTokenChange = { token = it },
                    onPickSender = { sender ->
                        host = sender.host
                        port = sender.port.toString()
                    },
                    onConnect = { connect(withCallMode = false) },
                    onScanQr = { scanning = true },
                    showLastPairing = hadSuccessfulPairing,
                )
                SessionScreen.Streamer, SessionScreen.Phone -> ModePager(
                    callMode = callMode,
                    callModeAvailable = !uplinkUnavailable,
                    onShowStreamer = { leavePhoneMode() },
                    onShowPhone = { enterPhoneMode() },
                    streamer = {
                        StreamerScreen(
                            state = state,
                            failure = Playback.engine.failure,
                            latency = latency,
                            onLatencyChange = { option ->
                                if (option == latency) return@StreamerScreen
                                latency = option
                                AppPrefs.saveLatency(context, option)
                                if (connected) {
                                    PlaybackService.reconfigure(context, option, callMode = callMode)
                                }
                            },
                            detailsOpen = detailsOpen,
                            onDetailsOpenChange = { open ->
                                detailsOpen = open
                                AppPrefs.saveDetailsOpen(context, open)
                            },
                            onStop = { stopSession() },
                        )
                    },
                    phone = {
                        PhoneScreen(
                            state = state,
                            failure = Playback.engine.failure,
                            microphoneGranted = microphone.status.isGranted,
                            muted = muted,
                            helpOpen = helpOpen,
                            onHelpOpenChange = { open ->
                                helpOpen = open
                                AppPrefs.saveHelpOpen(context, open)
                            },
                            onMuteChange = { Playback.setMuted(it) },
                            onEnd = { stopSession() },
                            onRequestMicrophone = { microphone.launchPermissionRequest() },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ScanPairing(
    cameraGranted: Boolean,
    onRequestCamera: () -> Unit,
    onPaired: (Pairing) -> Unit,
    onCancel: () -> Unit,
) {
    val cancelDescription = stringResource(R.string.cancel_scan_description)
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (cameraGranted) {
                QrScanner(Modifier.weight(1f), onPaired)
            } else {
                LaunchedEffect(Unit) { onRequestCamera() }
                Box(Modifier.weight(1f), Alignment.Center) {
                    Text(stringResource(R.string.camera_permission_needed))
                }
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier.padding(16.dp).semantics { contentDescription = cancelDescription },
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
