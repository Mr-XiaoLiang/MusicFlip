package com.lollipop.auditory.output.network

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.wifi.WifiManager
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.output.OutputConnectionState
import com.lollipop.auditory.output.OutputErrorCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/** DLNA 投送会话：负责媒体服务、AVTransport/RenderingControl 控制、GENA 订阅与轮询回退。 */
class DlnaCastSession(
    private val context: Context,
    private val renderer: DlnaRenderer,
    private val resolver: (String) -> DlnaTrackSource?,
    private val onState: (CastState) -> Unit,
    private val onRemoteStopped: () -> Unit,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val server = LocalMediaServer(context, renderer, resolver)
    private var eventServer: DlnaEventServer? = null
    private var subscriptionSid: String? = null
    private var pollJob: Job? = null
    private var currentTrack: Track? = null
    private var currentNextTrack: Track? = null
    private var volume = 50
    private var active = false
    private var supportsNextUri = renderer.supportsNextUri
    private var supportsSeek = renderer.supportsSeek
    private var lastFormat: String? = null
    private var lastRemoteState: String? = null
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var wifiLock: WifiManager.WifiLock? = null
    private var focusRequest: AudioFocusRequest? = null

    private val serviceType = "urn:schemas-upnp-org:service:AVTransport:1"
    private val renderingServiceType = "urn:schemas-upnp-org:service:RenderingControl:1"
    private companion object {
        const val VOLUME_SEND_DELAY_MS = 180L
        const val SUBSCRIPTION_TIMEOUT_SECONDS = 180
        const val SUBSCRIPTION_RENEW_DELAY = 60_000L
        const val POLL_INTERVAL_WITH_EVENTS = 8_000L
        const val POLL_INTERVAL_WITHOUT_EVENTS = 1_500L
        const val POLL_FAILURE_LIMIT = 3
        const val REMOTE_STOP_CONFIRM_MS = 1_200L
    }
    private var renewalJob: Job? = null
    private var volumeJob: Job? = null
    private var lastSentVolume: Int? = null
    private var pollFailures = 0

    fun start(track: Track, nextTrack: Track?, positionMs: Long, isPlaying: Boolean) {
        active = true
        currentTrack = track
        currentNextTrack = nextTrack
        scope.launch {
            acquireLocksAndFocus()
            if (!server.start()) {
                fail(OutputErrorCode.STREAM_SERVER_FAILED, "Local media server failed to start")
                return@launch
            }
            publish(OutputConnectionState.CONNECTING)
            startEvents()
            val ok = loadTrack(track, positionMs, isPlaying)
            if (ok) {
                if (isPlaying && supportsSeek && positionMs > 0L) {
                    runCatching { invoke(serviceType, renderer.controlUrl, "Seek", listOf(
                        "InstanceID" to "0",
                        "Unit" to "REL_TIME",
                        "Target" to DlnaSoap.formatDuration(positionMs),
                    )) }
                }
                if (isPlaying) runCatching { invoke(serviceType, renderer.controlUrl, "Play", listOf(
                    "InstanceID" to "0",
                    "Speed" to "1",
                )) }
                publish(if (isPlaying) OutputConnectionState.STREAMING else OutputConnectionState.CONNECTED)
                setVolume(volume)
            }
        }
    }

    fun onTrackChanged(track: Track, nextTrack: Track?, positionMs: Long, isPlaying: Boolean) {
        if (!active) return
        currentTrack = track
        currentNextTrack = nextTrack
        scope.launch {
            if (loadTrack(track, positionMs, isPlaying)) {
                if (isPlaying) {
                    runCatching { invoke(serviceType, renderer.controlUrl, "Play", listOf(
                        "InstanceID" to "0",
                        "Speed" to "1",
                    )) }
                }
                publish(if (isPlaying) OutputConnectionState.STREAMING else OutputConnectionState.CONNECTED)
            }
        }
    }

    private suspend fun loadTrack(track: Track, positionMs: Long, isPlaying: Boolean): Boolean {
        val plan = server.mediaPlan(track)
        val url = plan.url
        if (url == null) {
            fail(OutputErrorCode.TRANSCODE_FAILED, "No playable media source")
            return false
        }
        lastFormat = plan.mimeType
        val didl = DlnaSoap.buildDidl(
            title = track.displayName,
            artist = track.artist,
            album = track.album,
            durationMs = track.duration,
            mimeType = plan.mimeType ?: "audio/wav",
            url = url,
            albumArtUri = server.coverUrl(track),
        )
        val ok = runCatching {
            invoke(serviceType, renderer.controlUrl, "SetAVTransportURI", listOf(
                "InstanceID" to "0",
                "CurrentURI" to url,
                "CurrentURIMetaData" to didl,
            ))
        }.isSuccess
        if (!ok) {
            fail(OutputErrorCode.RENDERER_REJECTED, "Renderer rejected media URI")
            return false
        }
        currentNextTrack?.let { next -> prepareNext(next) }
        return true
    }

    private fun prepareNext(next: Track) {
        if (!supportsNextUri) return
        val plan = server.mediaPlan(next)
        val url = plan.url ?: return
        val didl = DlnaSoap.buildDidl(
            title = next.displayName,
            artist = next.artist,
            album = next.album,
            durationMs = next.duration,
            mimeType = plan.mimeType ?: "audio/wav",
            url = url,
            albumArtUri = server.coverUrl(next),
        )
        val result = runCatching {
            invoke(serviceType, renderer.controlUrl, "SetNextAVTransportURI", listOf(
                "InstanceID" to "0",
                "NextURI" to url,
                "NextURIMetaData" to didl,
            ))
        }
        if (result.isFailure) {
            supportsNextUri = false
        }
    }

    fun setPlaying(isPlaying: Boolean) {
        if (!active) return
        scope.launch {
            runCatching {
                if (isPlaying) {
                    invoke(serviceType, renderer.controlUrl, "Play", listOf(
                        "InstanceID" to "0",
                        "Speed" to "1",
                    ))
                } else {
                    invoke(serviceType, renderer.controlUrl, "Pause", listOf("InstanceID" to "0"))
                }
            }
            publish(if (isPlaying) OutputConnectionState.STREAMING else OutputConnectionState.PAUSED)
        }
    }

    fun seek(positionMs: Long) {
        if (!active || !supportsSeek) return
        scope.launch {
            runCatching {
                invoke(serviceType, renderer.controlUrl, "Seek", listOf(
                    "InstanceID" to "0",
                    "Unit" to "REL_TIME",
                    "Target" to DlnaSoap.formatDuration(positionMs),
                ))
            }
        }
    }

    fun setVolume(percent: Int) {
        volume = percent.coerceIn(0, 100)
        if (!active) return
        val controlUrl = renderer.renderingControlUrl ?: return
        if (volume == lastSentVolume) return
        // 拖动音量时会产生大量请求；取消旧任务并只发送最终值
        volumeJob?.cancel()
        volumeJob = scope.launch {
            delay(VOLUME_SEND_DELAY_MS)
            if (!active || volume == lastSentVolume) return@launch
            runCatching {
                invoke(
                    renderingServiceType,
                    controlUrl,
                    "SetVolume",
                    listOf(
                        "InstanceID" to "0",
                        "Channel" to "Master",
                        "DesiredVolume" to volume.toString(),
                    ),
                )
            }.onSuccess { lastSentVolume = volume }
        }
    }

    private fun startEvents() {
        val eventUrl = renderer.eventUrl
        if (eventUrl != null) {
            val serverInstance = DlnaEventServer { attributes -> handleEvent(attributes) }
            if (serverInstance.start()) {
                eventServer = serverInstance
                val callback = "http://${DlnaSoap.localIpAddress() ?: "127.0.0.1"}:${serverInstance.port}/event"
                subscriptionSid = subscribeRaw(eventUrl, callback)
            }
        }
        if (subscriptionSid == null) {
            startPolling(POLL_INTERVAL_WITHOUT_EVENTS)
        } else {
            startRenewal()
            startPolling(POLL_INTERVAL_WITH_EVENTS)
        }
    }

    private fun startRenewal() {
        renewalJob?.cancel()
        renewalJob = scope.launch {
            while (active && subscriptionSid != null) {
                delay(SUBSCRIPTION_RENEW_DELAY)
                if (!active || subscriptionSid == null) break
                val renewed = renewSubscription()
                if (!renewed) {
                    subscriptionSid = null
                    startPolling(POLL_INTERVAL_WITHOUT_EVENTS)
                    break
                }
            }
        }
    }

    private fun handleEvent(attributes: Map<String, String>) {
        val state = attributes["TransportState"] ?: return
        val previous = lastRemoteState
        lastRemoteState = state
        if (!active) return
        if ((state == "STOPPED" || state == "NO_MEDIA_PRESENT") && previous == "PLAYING") {
            onRemoteStopped()
        }
        publish(if (state == "PLAYING") OutputConnectionState.STREAMING else OutputConnectionState.PAUSED)
    }

    private fun acquireLocksAndFocus() {
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifi != null && wifiLock == null) {
                wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MusicFlipDlnaCast").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
        runCatching {
            val manager = audioManager ?: return@runCatching
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                        change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                    ) {
                        if (active) onRemoteStopped()
                    }
                }
                .build()
            focusRequest = request
            manager.requestAudioFocus(request)
        }
    }

    private fun releaseLocksAndFocus() {
        runCatching { wifiLock?.release() }
        wifiLock = null
        runCatching { focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    private fun startPolling(intervalMs: Long) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (active) {
                delay(intervalMs)
                if (!active) break
                val response = runCatching {
                    invoke(serviceType, renderer.controlUrl, "GetTransportInfo", listOf("InstanceID" to "0"))
                }.onFailure { pollFailures++ }.getOrNull()
                if (response == null) {
                    if (pollFailures >= POLL_FAILURE_LIMIT) {
                        fail(OutputErrorCode.RENDERER_LOST, null)
                        onRemoteStopped()
                        break
                    }
                    continue
                }
                pollFailures = 0
                val state = DlnaSoap.extractTag(response, "CurrentTransportState") ?: continue
                if (state == "STOPPED" && lastRemoteState == "PLAYING") {
                    // 延迟确认，避免曲目自然结束时误判为远端异常断开
                    delay(REMOTE_STOP_CONFIRM_MS)
                    if (!active) break
                    val confirm = runCatching {
                        invoke(serviceType, renderer.controlUrl, "GetTransportInfo", listOf("InstanceID" to "0"))
                    }.getOrNull()
                    val confirmedStop = DlnaSoap.extractTag(confirm.orEmpty(), "CurrentTransportState") == "STOPPED"
                    if (confirmedStop && lastRemoteState == "PLAYING") {
                        onRemoteStopped()
                    }
                }
                if (state == "PLAYING" || state == "PAUSED_PLAYBACK" || state == "STOPPED") {
                    lastRemoteState = state
                }
            }
        }
    }

    private fun renewSubscription(): Boolean {
        val sid = subscriptionSid ?: return false
        val eventUrl = renderer.eventUrl ?: return false
        return runCatching {
            val uri = URI(eventUrl)
            val host = uri.host ?: return false
            val port = if (uri.port > 0) uri.port else 80
            val path = uri.rawPath?.ifBlank { "/" } ?: "/"
            Socket().use { socket ->
                LanNetwork.bindSocket(context, socket)
                socket.connect(InetSocketAddress(host, port), 3000)
                socket.soTimeout = 3000
                val request = buildString {
                    append("SUBSCRIBE $path HTTP/1.1\r\n")
                    append("HOST: $host:$port\r\n")
                    append("SID: $sid\r\n")
                    append("TIMEOUT: Second-${SUBSCRIPTION_TIMEOUT_SECONDS}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                val text = socket.getInputStream().bufferedReader().readText()
                DlnaSoap.parseHeaderValue(text, "SID") == sid
            }
        }.getOrDefault(false)
    }

    private fun subscribeRaw(eventUrl: String, callbackUrl: String): String? {
        return runCatching {
            val uri = URI(eventUrl)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 80
            val path = uri.rawPath?.ifBlank { "/" } ?: "/"
            Socket().use { socket ->
                LanNetwork.bindSocket(context, socket)
                socket.connect(InetSocketAddress(host, port), 3000)
                socket.soTimeout = 3000
                val request = buildString {
                    append("SUBSCRIBE $path HTTP/1.1\r\n")
                    append("HOST: $host:$port\r\n")
                    append("CALLBACK: <$callbackUrl>\r\n")
                    append("NT: upnp:event\r\n")
                    append("TIMEOUT: Second-180\r\n")
                    append("Connection: close\r\n\r\n")
                }
                socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                val text = socket.getInputStream().bufferedReader().readText()
                DlnaSoap.parseHeaderValue(text, "SID")
            }
        }.getOrNull()
    }

    private fun unsubscribeRaw() {
        val sid = subscriptionSid ?: return
        subscriptionSid = null
        val eventUrl = renderer.eventUrl ?: return
        runCatching {
            val uri = URI(eventUrl)
            val host = uri.host ?: return
            val port = if (uri.port > 0) uri.port else 80
            val path = uri.rawPath?.ifBlank { "/" } ?: "/"
            Socket().use { socket ->
                LanNetwork.bindSocket(context, socket)
                socket.connect(InetSocketAddress(host, port), 2000)
                val request = "UNSUBSCRIBE $path HTTP/1.1\r\nHOST: $host:$port\r\nSID: $sid\r\nConnection: close\r\n\r\n"
                socket.getOutputStream().write(request.toByteArray(Charsets.US_ASCII))
                socket.getInputStream().read()
            }
        }
    }

    private fun invoke(
        type: String,
        controlUrl: String,
        action: String,
        args: List<Pair<String, String>>,
    ): String? {
        val envelope = DlnaSoap.buildEnvelope(type, action, args)
        val response = DlnaDiscovery.httpPostSoap(context, controlUrl, type, action, envelope)
            ?: throw IllegalStateException("SOAP $action failed")
        DlnaSoap.parseUpnpError(response)?.let { (code, description) ->
            throw IllegalStateException("UPnP $code $description")
        }
        return response
    }

    private fun publish(connectionState: OutputConnectionState) {
        onState(
            CastState(
                active = active,
                rendererName = renderer.displayName,
                connectionState = connectionState,
                negotiatedFormat = lastFormat,
                remoteState = lastRemoteState,
                volume = volume,
            )
        )
    }

    private fun fail(code: OutputErrorCode, message: String?) {
        onState(
            CastState(
                active = true,
                rendererName = renderer.displayName,
                connectionState = OutputConnectionState.ERROR,
                negotiatedFormat = lastFormat,
                remoteState = lastRemoteState,
                volume = volume,
                errorCode = code,
                message = null,
            )
        )
    }

    fun stop() {
        active = false
        releaseLocksAndFocus()
        renewalJob?.cancel()
        renewalJob = null
        volumeJob?.cancel()
        volumeJob = null
        pollJob?.cancel()
        pollJob = null
        unsubscribeRaw()
        eventServer?.stop()
        eventServer = null
        scope.launch {
            runCatching {
                invoke(serviceType, renderer.controlUrl, "Stop", listOf("InstanceID" to "0"))
            }
            server.stop()
        }
        scope.launch {
            delay(300)
            scope.cancel()
        }
    }

}
