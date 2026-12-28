package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioBridgeClient
import com.example.data.BridgePreferences
import com.example.data.BridgeResult
import com.example.data.NsdDiscoveryManager
import com.example.data.StreamSearchRepository
import com.example.model.AppSettings
import com.example.model.BridgeStatus
import com.example.model.ConnectionState
import com.example.model.DiscoveredTv
import com.example.model.PairedTv
import com.example.model.PlaybackState
import com.example.model.StreamItem
import com.example.model.TrackInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PinDialogState(
    val targetTv: DiscoveredTv,
    val pinInput: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null
)

data class BridgeUiState(
    val connectionState: ConnectionState = ConnectionState.NOT_PAIRED,
    val pairedTv: PairedTv? = null,
    val status: BridgeStatus = BridgeStatus(),
    val searchQuery: String = "",
    val isDirectUrl: Boolean = false,
    val isSearchingStreams: Boolean = false,
    val searchResults: List<StreamItem> = emptyList(),
    val searchError: String? = null,
    val queue: List<StreamItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val settings: AppSettings = AppSettings(),
    val isWifiConnected: Boolean = true,
    val isDiscovering: Boolean = false,
    val discoveredTvs: List<DiscoveredTv> = emptyList(),
    val discoveryError: String? = null,
    val pinDialog: PinDialogState? = null,
    val isSendingCommand: Boolean = false
)

class AudioBridgeViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = BridgePreferences(application)
    private val nsdDiscovery = NsdDiscoveryManager(application)
    private val bridgeClient = AudioBridgeClient()
    private val streamSearch = StreamSearchRepository()

    private val _uiState = MutableStateFlow(
        BridgeUiState(isWifiConnected = nsdDiscovery.isConnectedToWifi())
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var searchJob: Job? = null
    private var volumeJob: Job? = null
    private var pollJob: Job? = null
    private var positionTickerJob: Job? = null
    private var userAdjustingVolume = false

    init {
        observeDiscovery()
        observePersistedData()
        startPositionTicker()
    }

    private fun observeDiscovery() {
        viewModelScope.launch {
            nsdDiscovery.isSearching.collect { searching ->
                _uiState.update { it.copy(isDiscovering = searching) }
            }
        }
        viewModelScope.launch {
            nsdDiscovery.discoveredTvs.collect { list ->
                _uiState.update { it.copy(discoveredTvs = list) }
            }
        }
        viewModelScope.launch {
            nsdDiscovery.discoveryError.collect { err ->
                _uiState.update { it.copy(discoveryError = err) }
            }
        }
    }

    private fun observePersistedData() {
        viewModelScope.launch {
            val savedSettings = preferences.settingsFlow.first()
            val savedVolume = preferences.volumeFlow.first()
            val savedQueue = preferences.queueFlow.first()
            val savedTv = preferences.pairedTvFlow.first()

            _uiState.update {
                it.copy(
                    settings = savedSettings,
                    status = it.status.copy(
                        volume = savedVolume.first,
                        isMuted = savedVolume.second
                    ),
                    queue = savedQueue,
                    pairedTv = savedTv,
                    connectionState = when {
                        savedTv == null -> ConnectionState.NOT_PAIRED
                        savedSettings.autoReconnect -> ConnectionState.CONNECTING
                        else -> ConnectionState.UNREACHABLE
                    }
                )
            }

            if (savedTv != null && savedSettings.autoReconnect) {
                connectToPairedTv(savedTv)
            }
        }

        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                _uiState.update { current ->
                    val track = current.status.track
                    val shouldAdvance = current.connectionState == ConnectionState.PAIRED &&
                        current.status.playbackState == PlaybackState.PLAYING &&
                        track.durationMs > 0L
                    if (!shouldAdvance) {
                        current
                    } else {
                        val nextPos = (track.positionMs + 1000L).coerceAtMost(track.durationMs)
                        current.copy(
                            status = current.status.copy(
                                track = track.copy(positionMs = nextPos)
                            )
                        )
                    }
                }
            }
        }
    }

    // --- Discovery & Pairing ---

    fun refreshWifiState() {
        _uiState.update { it.copy(isWifiConnected = nsdDiscovery.isConnectedToWifi()) }
    }

    fun startDiscovery() {
        refreshWifiState()
        nsdDiscovery.startDiscovery()
    }

    fun stopDiscovery() {
        nsdDiscovery.stopDiscovery()
    }

    fun toggleDiscovery() {
        if (_uiState.value.isDiscovering) {
            stopDiscovery()
        } else {
            startDiscovery()
        }
    }

    fun openPinDialog(tv: DiscoveredTv) {
        _uiState.update {
            it.copy(
                pinDialog = PinDialogState(targetTv = tv)
            )
        }
    }

    fun dismissPinDialog() {
        if (_uiState.value.pinDialog?.isSubmitting == true) return
        _uiState.update { it.copy(pinDialog = null) }
    }

    fun updatePinInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(4)
        _uiState.update { state ->
            val dialog = state.pinDialog ?: return@update state
            state.copy(
                pinDialog = dialog.copy(
                    pinInput = digitsOnly,
                    errorMessage = null
                )
            )
        }
    }

    fun submitPin(onPaired: () -> Unit) {
        val dialog = _uiState.value.pinDialog ?: return
        if (dialog.pinInput.length != 4) {
            _uiState.update {
                it.copy(pinDialog = dialog.copy(errorMessage = "Enter all 4 digits shown on your TV."))
            }
            return
        }
        if (dialog.isSubmitting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(pinDialog = dialog.copy(isSubmitting = true, errorMessage = null))
            }
            when (val result = bridgeClient.pair(dialog.targetTv, dialog.pinInput)) {
                is BridgeResult.Success -> {
                    val tv = result.data
                    preferences.savePairedTv(tv)
                    nsdDiscovery.stopDiscovery()
                    _uiState.update {
                        it.copy(
                            pinDialog = null,
                            pairedTv = tv,
                            connectionState = ConnectionState.PAIRED
                        )
                    }
                    connectToPairedTv(tv)
                    emitMessage("Paired with ${tv.name}")
                    onPaired()
                }
                is BridgeResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            pinDialog = dialog.copy(
                                isSubmitting = false,
                                errorMessage = result.message
                            )
                        )
                    }
                }
            }
        }
    }

    fun pairByManualIp(hostRaw: String, portRaw: String): String? {
        val host = hostRaw.trim().removePrefix("http://").removePrefix("https://").substringBefore('/')
        val port = portRaw.trim().toIntOrNull()
        if (host.isBlank() || !isValidHost(host)) {
            return "Enter a valid IP address or hostname."
        }
        if (port == null || port !in 1..65535) {
            return "Enter a port between 1 and 65535."
        }
        openPinDialog(
            DiscoveredTv(
                name = host,
                host = host,
                port = port,
                serviceName = "manual:$host:$port",
                isManual = true
            )
        )
        return null
    }

    fun reconnect() {
        val tv = _uiState.value.pairedTv ?: return
        connectToPairedTv(tv)
    }

    private fun connectToPairedTv(tv: PairedTv) {
        pollJob?.cancel()
        bridgeClient.closeSocket()
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING) }

        viewModelScope.launch {
            when (val result = bridgeClient.fetchStatus(tv)) {
                is BridgeResult.Success -> {
                    applyRemoteStatus(result.data)
                    _uiState.update { it.copy(connectionState = ConnectionState.PAIRED) }
                }
                is BridgeResult.Failure -> {
                    if (result.isUnauthorized) {
                        preferences.clearPairedTv()
                        _uiState.update {
                            it.copy(
                                pairedTv = null,
                                connectionState = ConnectionState.NOT_PAIRED
                            )
                        }
                        emitMessage("Pairing expired on TV. Pair again with PIN.")
                        return@launch
                    } else {
                        _uiState.update { it.copy(connectionState = ConnectionState.UNREACHABLE) }
                    }
                }
            }

            bridgeClient.openStatusSocket(
                tv = tv,
                onStatus = { status ->
                    viewModelScope.launch { applyRemoteStatus(status) }
                },
                onConnected = {
                    viewModelScope.launch {
                        _uiState.update {
                            if (it.pairedTv != null) it.copy(connectionState = ConnectionState.PAIRED)
                            else it
                        }
                    }
                },
                onDisconnected = {
                    viewModelScope.launch {
                        _uiState.update {
                            if (it.pairedTv != null) it.copy(connectionState = ConnectionState.UNREACHABLE)
                            else it
                        }
                    }
                }
            )
        }

        // Lightweight background poll keeps state fresh if WebSocket is blocked on a router.
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(5000L)
                val activeTv = _uiState.value.pairedTv ?: break
                when (val res = bridgeClient.fetchStatus(activeTv)) {
                    is BridgeResult.Success -> {
                        applyRemoteStatus(res.data)
                        _uiState.update { it.copy(connectionState = ConnectionState.PAIRED) }
                    }
                    is BridgeResult.Failure -> {
                        if (res.isUnauthorized) {
                            preferences.clearPairedTv()
                            _uiState.update {
                                it.copy(
                                    pairedTv = null,
                                    connectionState = ConnectionState.NOT_PAIRED
                                )
                            }
                            break
                        } else {
                            _uiState.update {
                                it.copy(connectionState = ConnectionState.UNREACHABLE)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyRemoteStatus(remote: BridgeStatus) {
        _uiState.update { state ->
            state.copy(
                status = remote.copy(
                    volume = if (userAdjustingVolume) state.status.volume else remote.volume,
                    isMuted = if (userAdjustingVolume) state.status.isMuted else remote.isMuted
                )
            )
        }
    }

    fun unpair() {
        val tv = _uiState.value.pairedTv ?: return
        pollJob?.cancel()
        bridgeClient.closeSocket()

        viewModelScope.launch {
            runCatching { bridgeClient.unpair(tv) }
            preferences.clearPairedTv()
            _uiState.update {
                it.copy(
                    pairedTv = null,
                    connectionState = ConnectionState.NOT_PAIRED,
                    status = BridgeStatus(
                        volume = it.status.volume,
                        isMuted = it.status.isMuted
                    )
                )
            }
            emitMessage("Unpaired ${tv.name}")
        }
    }

    // --- Search & Stream URL ---

    fun updateSearchQuery(query: String) {
        val isUrl = StreamSearchRepository.isValidStreamUrl(query)
        _uiState.update {
            it.copy(
                searchQuery = query,
                isDirectUrl = isUrl,
                searchError = null,
                searchResults = if (query.isBlank() || isUrl) emptyList() else it.searchResults
            )
        }

        searchJob?.cancel()
        if (query.trim().length < 2 || isUrl) {
            _uiState.update { it.copy(isSearchingStreams = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(400L)
            _uiState.update { it.copy(isSearchingStreams = true, searchError = null) }
            streamSearch.searchStations(query)
                .onSuccess { items ->
                    _uiState.update {
                        it.copy(
                            isSearchingStreams = false,
                            searchResults = items,
                            searchError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSearchingStreams = false,
                            searchResults = emptyList(),
                            searchError = err.message ?: "Unable to search streams."
                        )
                    }
                }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                isDirectUrl = false,
                isSearchingStreams = false,
                searchResults = emptyList(),
                searchError = null
            )
        }
    }

    fun submitSearchOrUrl() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isBlank()) return

        if (StreamSearchRepository.isValidStreamUrl(query)) {
            val item = StreamItem(
                id = query,
                title = StreamSearchRepository.buildTitleFromUrl(query),
                subtitle = StreamSearchRepository.buildHostFromUrl(query),
                url = query,
                isLive = !query.lowercase().let {
                    it.endsWith(".mp3") || it.endsWith(".m4a") || it.endsWith(".flac") ||
                        it.endsWith(".wav") || it.endsWith(".ogg")
                }
            )
            playStreamItem(item)
            clearSearch()
        } else {
            // Trigger immediate search when user presses search on keyboard.
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                _uiState.update { it.copy(isSearchingStreams = true, searchError = null) }
                streamSearch.searchStations(query)
                    .onSuccess { items ->
                        _uiState.update {
                            it.copy(
                                isSearchingStreams = false,
                                searchResults = items,
                                searchError = null
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isSearchingStreams = false,
                                searchResults = emptyList(),
                                searchError = err.message ?: "Unable to search streams."
                            )
                        }
                    }
            }
        }
    }

    fun addToQueue(item: StreamItem) {
        viewModelScope.launch {
            val updated = buildList {
                addAll(_uiState.value.queue.filterNot { it.url == item.url })
                add(item.copy(addedAtMs = System.currentTimeMillis()))
            }
            _uiState.update { it.copy(queue = updated) }
            preferences.saveQueue(updated)
            emitMessage("Added to queue")
        }
    }

    fun removeFromQueue(item: StreamItem) {
        viewModelScope.launch {
            val currentList = _uiState.value.queue
            val updated = currentList.filterNot { it.url == item.url }
            val currentIndex = updated.indexOfFirst { it.url == _uiState.value.status.track.url }
            _uiState.update { it.copy(queue = updated, currentQueueIndex = currentIndex) }
            preferences.saveQueue(updated)
        }
    }

    fun playStreamItem(item: StreamItem) {
        val tv = _uiState.value.pairedTv
        if (tv == null) {
            emitMessage("Pair with a TV first to send audio")
            return
        }

        // Persist in queue/recent list right away.
        viewModelScope.launch {
            val existing = _uiState.value.queue.filterNot { it.url == item.url }
            val updated = listOf(item.copy(addedAtMs = System.currentTimeMillis())) + existing
            _uiState.update {
                it.copy(
                    queue = updated,
                    currentQueueIndex = 0,
                    isSendingCommand = true,
                    status = it.status.copy(
                        playbackState = PlaybackState.BUFFERING,
                        track = TrackInfo(
                            title = item.title,
                            artist = item.subtitle,
                            url = item.url,
                            durationMs = 0L,
                            positionMs = 0L,
                            isLive = item.isLive
                        )
                    )
                )
            }
            preferences.saveQueue(updated)

            when (val res = bridgeClient.playStream(tv, item.url, item.title, item.subtitle)) {
                is BridgeResult.Success -> {
                    _uiState.update { state ->
                        val nextStatus = res.data ?: state.status.copy(
                            playbackState = PlaybackState.PLAYING
                        )
                        state.copy(
                            connectionState = ConnectionState.PAIRED,
                            isSendingCommand = false,
                            status = nextStatus.copy(
                                track = if (nextStatus.track.hasTrack) nextStatus.track else state.status.track
                            )
                        )
                    }
                    emitMessage("Sent to ${tv.name}")
                }
                is BridgeResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSendingCommand = false,
                            connectionState = if (res.isUnauthorized) ConnectionState.NOT_PAIRED
                            else ConnectionState.UNREACHABLE,
                            status = it.status.copy(playbackState = PlaybackState.STOPPED)
                        )
                    }
                    emitMessage(res.message)
                }
            }
        }
    }

    // --- Transport Controls ---

    fun togglePlayPause() {
        val currentState = _uiState.value
        val tv = currentState.pairedTv
        if (tv == null) {
            emitMessage("Pair with a TV first to send audio")
            return
        }
        val action = if (currentState.status.playbackState == PlaybackState.PLAYING ||
            currentState.status.playbackState == PlaybackState.BUFFERING
        ) {
            "pause"
        } else {
            "play"
        }
        sendTransportAction(tv, action)
    }

    fun stopPlayback() {
        val tv = _uiState.value.pairedTv ?: run {
            emitMessage("Pair with a TV first to send audio")
            return
        }
        sendTransportAction(tv, "stop")
    }

    fun nextTrack() {
        val state = _uiState.value
        val tv = state.pairedTv ?: run {
            emitMessage("Pair with a TV first to send audio")
            return
        }
        if (state.queue.size > 1) {
            val nextIdx = (state.currentQueueIndex + 1).mod(state.queue.size)
            _uiState.update { it.copy(currentQueueIndex = nextIdx) }
            playStreamItem(state.queue[nextIdx])
        } else {
            sendTransportAction(tv, "next")
        }
    }

    fun previousTrack() {
        val state = _uiState.value
        val tv = state.pairedTv ?: run {
            emitMessage("Pair with a TV first to send audio")
            return
        }
        if (state.queue.size > 1) {
            val prevIdx = (state.currentQueueIndex - 1).mod(state.queue.size)
            _uiState.update { it.copy(currentQueueIndex = prevIdx) }
            playStreamItem(state.queue[prevIdx])
        } else {
            sendTransportAction(tv, "previous")
        }
    }

    fun seekTo(positionMs: Long) {
        val tv = _uiState.value.pairedTv ?: return
        val clamped = positionMs.coerceIn(0L, _uiState.value.status.track.durationMs.coerceAtLeast(0L))
        _uiState.update {
            it.copy(
                status = it.status.copy(
                    track = it.status.track.copy(positionMs = clamped)
                )
            )
        }
        viewModelScope.launch {
            bridgeClient.sendControl(tv, "seek", clamped)
        }
    }

    private fun sendTransportAction(tv: PairedTv, action: String) {
        viewModelScope.launch {
            val optimisticState = when (action) {
                "play" -> PlaybackState.PLAYING
                "pause" -> PlaybackState.PAUSED
                "stop" -> PlaybackState.STOPPED
                else -> _uiState.value.status.playbackState
            }
            _uiState.update {
                it.copy(
                    isSendingCommand = true,
                    status = it.status.copy(
                        playbackState = optimisticState,
                        track = if (action == "stop") it.status.track.copy(positionMs = 0L)
                        else it.status.track
                    )
                )
            }
            when (val res = bridgeClient.sendControl(tv, action)) {
                is BridgeResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isSendingCommand = false,
                            connectionState = ConnectionState.PAIRED,
                            status = res.data ?: state.status
                        )
                    }
                }
                is BridgeResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSendingCommand = false,
                            connectionState = ConnectionState.UNREACHABLE
                        )
                    }
                    emitMessage(res.message)
                }
            }
        }
    }

    // --- Volume Controls ---

    fun setVolumePreview(level: Int) {
        userAdjustingVolume = true
        val clamped = level.coerceIn(0, 100)
        _uiState.update {
            it.copy(
                status = it.status.copy(
                    volume = clamped,
                    isMuted = if (clamped > 0) false else it.status.isMuted
                )
            )
        }
        volumeJob?.cancel()
        volumeJob = viewModelScope.launch {
            delay(120L)
            commitVolume(clamped, _uiState.value.status.isMuted)
        }
    }

    fun finishVolumeChange() {
        userAdjustingVolume = false
        volumeJob?.cancel()
        val level = _uiState.value.status.volume
        val muted = _uiState.value.status.isMuted
        viewModelScope.launch {
            commitVolume(level, muted)
        }
    }

    fun stepVolume(delta: Int) {
        val next = (_uiState.value.status.volume + delta).coerceIn(0, 100)
        val muted = next == 0
        _uiState.update {
            it.copy(status = it.status.copy(volume = next, isMuted = muted))
        }
        viewModelScope.launch {
            commitVolume(next, muted)
        }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.status.isMuted
        val level = _uiState.value.status.volume
        _uiState.update {
            it.copy(status = it.status.copy(isMuted = nextMuted))
        }
        viewModelScope.launch {
            commitVolume(level, nextMuted)
        }
    }

    private suspend fun commitVolume(level: Int, muted: Boolean) {
        preferences.saveVolume(level, muted)
        val tv = _uiState.value.pairedTv ?: return
        when (val res = bridgeClient.setVolume(tv, level, muted)) {
            is BridgeResult.Success -> {
                _uiState.update { it.copy(connectionState = ConnectionState.PAIRED) }
            }
            is BridgeResult.Failure -> {
                _uiState.update { it.copy(connectionState = ConnectionState.UNREACHABLE) }
                emitMessage(res.message)
            }
        }
    }

    // --- Settings ---

    fun updateDefaultPort(portText: String): Boolean {
        val port = portText.trim().toIntOrNull() ?: return false
        if (port !in 1..65535) return false
        viewModelScope.launch {
            preferences.updateSettings(defaultPort = port)
            emitMessage("Default port saved ($port)")
        }
        return true
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { preferences.updateSettings(autoReconnect = enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferences.updateSettings(keepScreenOn = enabled) }
    }

    fun clearQueueAndRecent() {
        viewModelScope.launch {
            preferences.clearQueue()
            _uiState.update { it.copy(queue = emptyList(), currentQueueIndex = -1) }
            emitMessage("Queue and recent history cleared")
        }
    }

    fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }

    private fun isValidHost(host: String): Boolean {
        val ipv4 = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        if (ipv4.matches(host)) {
            return host.split('.').all { it.toIntOrNull() in 0..255 }
        }
        val hostname = Regex("""^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$""")
        return hostname.matches(host) || (host.contains(':') && !host.contains(' '))
    }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
        positionTickerJob?.cancel()
        volumeJob?.cancel()
        searchJob?.cancel()
        bridgeClient.closeSocket()
        nsdDiscovery.shutdown()
    }
}
