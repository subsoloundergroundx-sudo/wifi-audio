package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveMediaMonitor
import com.example.data.AudioBridgeClient
import com.example.data.BridgePreferences
import com.example.data.BridgeResult
import com.example.data.NsdDiscoveryManager
import com.example.data.StreamSearchRepository
import com.example.model.ActiveMediaSession
import com.example.model.AppSettings
import com.example.model.AudioQualityMode
import com.example.model.BridgeStatus
import com.example.model.ConnectionState
import com.example.model.DiscoveredTv
import com.example.model.PairedTv
import com.example.model.PlaybackState
import com.example.model.SleepTimerState
import com.example.model.StreamItem
import com.example.model.TrackInfo
import com.example.model.TransferPromptState
import com.example.service.BridgeMediaSessionController
import com.example.service.TransferNotificationAction
import com.example.service.TransferNotificationBus
import com.example.service.TransferNotificationHelper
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
    val isSendingCommand: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val showNotificationAccessDialog: Boolean = false,
    val activeSessions: List<ActiveMediaSession> = emptyList(),
    val transferPrompt: TransferPromptState? = null,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val isBatteryUnrestricted: Boolean = false,
    val showBatteryDialog: Boolean = false
)

class AudioBridgeViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val preferences = BridgePreferences(application)
    private val nsdDiscovery = NsdDiscoveryManager(application)
    private val bridgeClient = AudioBridgeClient()
    private val streamSearch = StreamSearchRepository()
    private val mediaMonitor = ActiveMediaMonitor(application)
    private val mediaSessionController = BridgeMediaSessionController(
        context = application,
        onPlay = {
            val tv = _uiState.value.pairedTv
            if (tv != null && _uiState.value.status.playbackState != PlaybackState.PLAYING) {
                sendTransportAction(tv, "play")
            }
        },
        onPause = {
            val tv = _uiState.value.pairedTv
            if (tv != null && _uiState.value.status.playbackState == PlaybackState.PLAYING) {
                sendTransportAction(tv, "pause")
            }
        },
        onStop = { stopPlayback() },
        onSkipToNext = { nextTrack() },
        onSkipToPrevious = { previousTrack() },
        onSeekTo = { positionMs -> seekTo(positionMs) }
    )

    private val _uiState = MutableStateFlow(
        BridgeUiState(
            isWifiConnected = nsdDiscovery.isConnectedToWifi(),
            hasNotificationAccess = mediaMonitor.checkNotificationAccess(),
            isBatteryUnrestricted = checkBatteryUnrestricted()
        )
    )
    val uiState: StateFlow<BridgeUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // Tracks session keys that already showed a transfer prompt or were dismissed so we don't repeat.
    private val promptedOrDismissedSessions = mutableSetOf<String>()
    private var previousPlayingKeys = setOf<String>()

    private var searchJob: Job? = null
    private var volumeJob: Job? = null
    private var pollJob: Job? = null
    private var positionTickerJob: Job? = null
    private var userAdjustingVolume = false

    init {
        TransferNotificationHelper.ensureChannel(appContext)
        observeDiscovery()
        observeActiveMedia()
        observeTransferNotificationActions()
        observeMediaSessionSync()
        observePersistedData()
        startPositionTicker()
    }

    private fun observeMediaSessionSync() {
        viewModelScope.launch {
            _uiState.collect { state ->
                mediaSessionController.update(state.pairedTv, state.status)
            }
        }
    }

    fun toggleActiveSessionPlayback(sessionKey: String) {
        val handled = mediaMonitor.toggleSessionPlayback(sessionKey)
        if (!handled) {
            emitMessage("Unable to control this media session.")
        }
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

    private fun observeActiveMedia() {
        viewModelScope.launch {
            mediaMonitor.hasNotificationAccess.collect { granted ->
                _uiState.update { state ->
                    state.copy(
                        hasNotificationAccess = granted,
                        showNotificationAccessDialog = if (granted) false else state.showNotificationAccessDialog
                    )
                }
            }
        }
        viewModelScope.launch {
            mediaMonitor.sessions.collect { sessions ->
                handleActiveSessionsUpdated(sessions)
            }
        }
    }

    private fun observeTransferNotificationActions() {
        viewModelScope.launch {
            TransferNotificationBus.actions.collect { action ->
                when (action) {
                    is TransferNotificationAction.SendToTv -> {
                        val session = _uiState.value.activeSessions
                            .firstOrNull { it.sessionKey == action.sessionKey }
                        if (session != null) {
                            sendActiveSessionToTv(session)
                        }
                        clearTransferPrompt(action.sessionKey)
                    }
                    is TransferNotificationAction.Dismiss -> {
                        clearTransferPrompt(action.sessionKey)
                    }
                }
            }
        }
    }

    private fun handleActiveSessionsUpdated(sessions: List<ActiveMediaSession>) {
        val currentPlayingKeys = sessions.filter { it.isPlaying }.map { it.sessionKey }.toSet()

        // Allow a fresh prompt if a session completely disappears from active media.
        val activeKeys = sessions.map { it.sessionKey }.toSet()
        promptedOrDismissedSessions.retainAll(activeKeys)

        val currentTv = _uiState.value.pairedTv
        val activePrompt = _uiState.value.transferPrompt
        val updatedPrompt = if (activePrompt != null) {
            val matching = sessions.firstOrNull { it.sessionKey == activePrompt.session.sessionKey && it.isPlaying }
            if (matching != null && currentTv != null) {
                TransferPromptState(session = matching, tvName = currentTv.name)
            } else {
                TransferNotificationHelper.cancelPrompt(appContext)
                null
            }
        } else {
            null
        }

        // Prompt when a session starts playing and has not already been shown/dismissed.
        val newlyPlaying = sessions.firstOrNull { session ->
            session.isPlaying &&
                session.sessionKey !in previousPlayingKeys &&
                session.sessionKey !in promptedOrDismissedSessions
        }

        val finalPrompt = if (updatedPrompt == null && newlyPlaying != null && currentTv != null) {
            promptedOrDismissedSessions.add(newlyPlaying.sessionKey)
            TransferNotificationHelper.showTransferPrompt(appContext, newlyPlaying, currentTv.name)
            TransferPromptState(session = newlyPlaying, tvName = currentTv.name)
        } else {
            updatedPrompt
        }

        previousPlayingKeys = currentPlayingKeys
        _uiState.update {
            it.copy(
                activeSessions = sessions,
                transferPrompt = finalPrompt
            )
        }
    }

    private fun observePersistedData() {
        viewModelScope.launch {
            val savedSettings = preferences.settingsFlow.first()
            val savedVolume = preferences.volumeFlow.first()
            val savedQueue = preferences.queueFlow.first()
            val savedTv = preferences.pairedTvFlow.first()
            val (savedTargetMs, savedArmedSec, savedStartOnPlay) = preferences.sleepTimerFlow.first()
            val hasAccess = mediaMonitor.checkNotificationAccess()
            val batteryUnrestricted = checkBatteryUnrestricted()
            val now = System.currentTimeMillis()
            val validTarget = savedTargetMs?.takeIf { it > now }
            val initialRemaining = validTarget?.let { ((it - now) / 1000L).coerceAtLeast(0L) } ?: 0L

            if (savedTargetMs != null && validTarget == null) {
                preferences.clearSleepTimer()
            }

            _uiState.update {
                it.copy(
                    settings = savedSettings,
                    status = it.status.copy(
                        volume = savedVolume.first,
                        isMuted = savedVolume.second
                    ),
                    queue = savedQueue,
                    pairedTv = savedTv,
                    hasNotificationAccess = hasAccess,
                    isBatteryUnrestricted = batteryUnrestricted,
                    showNotificationAccessDialog = !hasAccess && !savedSettings.notificationPromptShown,
                    sleepTimer = SleepTimerState(
                        targetEpochMs = validTarget,
                        armedDurationSeconds = if (validTarget == null) savedArmedSec else null,
                        remainingSeconds = initialRemaining,
                        startOnPlay = savedStartOnPlay
                    ),
                    connectionState = when {
                        savedTv == null -> ConnectionState.NOT_PAIRED
                        savedSettings.autoReconnect -> ConnectionState.CONNECTING
                        else -> ConnectionState.UNREACHABLE
                    }
                )
            }

            if (hasAccess) {
                mediaMonitor.refresh()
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
                var timerExpired = false
                _uiState.update { current ->
                    val track = current.status.track
                    val shouldAdvance = current.connectionState == ConnectionState.PAIRED &&
                        current.status.playbackState == PlaybackState.PLAYING &&
                        track.durationMs > 0L
                    val nextStatus = if (!shouldAdvance) {
                        current.status
                    } else {
                        val nextPos = (track.positionMs + 1000L).coerceAtMost(track.durationMs)
                        current.status.copy(track = track.copy(positionMs = nextPos))
                    }

                    val target = current.sleepTimer.targetEpochMs
                    val nextTimer = if (target != null) {
                        val remaining = ((target - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                        if (remaining == 0L) {
                            timerExpired = true
                            SleepTimerState(startOnPlay = current.sleepTimer.startOnPlay)
                        } else {
                            current.sleepTimer.copy(remainingSeconds = remaining)
                        }
                    } else {
                        current.sleepTimer
                    }

                    current.copy(status = nextStatus, sleepTimer = nextTimer)
                }

                if (timerExpired) {
                    executeScheduledPowerOff()
                }
            }
        }
    }

    // --- Battery Optimization ---

    private fun checkBatteryUnrestricted(): Boolean {
        return powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) ?: true
    }

    fun refreshBatteryStatus() {
        val unrestricted = checkBatteryUnrestricted()
        _uiState.update {
            it.copy(
                isBatteryUnrestricted = unrestricted,
                showBatteryDialog = if (unrestricted) false else it.showBatteryDialog
            )
        }
    }

    fun requestShowBatteryPromptIfNeeded() {
        val state = _uiState.value
        if (!state.isBatteryUnrestricted && !state.settings.batteryPromptShown) {
            _uiState.update { it.copy(showBatteryDialog = true) }
        }
    }

    fun dismissBatteryDialog() {
        viewModelScope.launch {
            preferences.updateSettings(batteryPromptShown = true)
            _uiState.update { it.copy(showBatteryDialog = false) }
        }
    }

    fun markBatteryPromptOpened() {
        viewModelScope.launch {
            preferences.updateSettings(batteryPromptShown = true)
            _uiState.update { it.copy(showBatteryDialog = false) }
        }
    }

    // --- Sleep Timer / TV Power-Off Protocol ---

    fun setSleepTimerDuration(hours: Int, minutes: Int, startWhenPlaying: Boolean): String? {
        val totalSeconds = (hours.coerceAtLeast(0) * 3600L) + (minutes.coerceAtLeast(0) * 60L)
        if (totalSeconds < 60L) {
            return "Select at least 1 minute"
        }

        val label = formatDurationLabel(totalSeconds)
        val currentlyPlaying = _uiState.value.status.playbackState == PlaybackState.PLAYING

        if (startWhenPlaying && !currentlyPlaying) {
            viewModelScope.launch {
                preferences.saveSleepTimer(
                    targetEpochMs = null,
                    armedSeconds = totalSeconds,
                    startOnPlay = true
                )
                _uiState.update {
                    it.copy(
                        sleepTimer = SleepTimerState(
                            targetEpochMs = null,
                            armedDurationSeconds = totalSeconds,
                            remainingSeconds = 0L,
                            startOnPlay = true
                        )
                    )
                }
                emitMessage("Timer armed: will start for $label when audio plays")
                requestShowBatteryPromptIfNeeded()
            }
            return null
        }

        startSleepTimerCountdown(totalSeconds, startWhenPlaying, label)
        return null
    }

    fun setSleepTimerClockTime(hour24: Int, minute: Int) {
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
        }
        val delaySeconds = ((calendar.timeInMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(60L)
        startSleepTimerCountdown(
            delaySeconds = delaySeconds,
            startWhenPlaying = false,
            label = formatClockTime(calendar.timeInMillis)
        )
    }

    private fun startSleepTimerCountdown(
        delaySeconds: Long,
        startWhenPlaying: Boolean,
        label: String
    ) {
        val targetMs = System.currentTimeMillis() + delaySeconds * 1000L
        viewModelScope.launch {
            preferences.saveSleepTimer(
                targetEpochMs = targetMs,
                armedSeconds = null,
                startOnPlay = startWhenPlaying
            )
            _uiState.update {
                it.copy(
                    sleepTimer = SleepTimerState(
                        targetEpochMs = targetMs,
                        armedDurationSeconds = null,
                        remainingSeconds = delaySeconds,
                        startOnPlay = startWhenPlaying
                    )
                )
            }
            val tv = _uiState.value.pairedTv
            if (tv != null) {
                val sentWs = bridgeClient.sendSleepTimerOverWebSocket(delaySeconds, targetMs)
                if (!sentWs) {
                    bridgeClient.setSleepTimer(tv, delaySeconds, targetMs)
                }
            }
            emitMessage("TV sleep timer set for $label")
            requestShowBatteryPromptIfNeeded()
        }
    }

    private fun triggerArmedSleepTimerIfNeeded() {
        val armed = _uiState.value.sleepTimer
        val duration = armed.armedDurationSeconds ?: return
        if (!armed.isArmedWaitingForPlay || duration <= 0L) return
        startSleepTimerCountdown(
            delaySeconds = duration,
            startWhenPlaying = armed.startOnPlay,
            label = formatDurationLabel(duration)
        )
    }

    fun cancelSleepTimer() {
        viewModelScope.launch {
            preferences.clearSleepTimer()
            _uiState.update {
                it.copy(sleepTimer = SleepTimerState(startOnPlay = it.sleepTimer.startOnPlay))
            }
            val tv = _uiState.value.pairedTv
            if (tv != null) {
                val sentWs = bridgeClient.cancelSleepTimerOverWebSocket()
                if (!sentWs) {
                    bridgeClient.cancelSleepTimer(tv)
                }
            }
            emitMessage("Sleep timer canceled")
        }
    }

    fun turnTvOffNow() {
        val tv = _uiState.value.pairedTv ?: run {
            emitMessage("Pair with a TV first to send audio")
            return
        }
        viewModelScope.launch {
            preferences.clearSleepTimer()
            _uiState.update {
                it.copy(
                    sleepTimer = SleepTimerState(startOnPlay = it.sleepTimer.startOnPlay),
                    status = it.status.copy(playbackState = PlaybackState.STOPPED)
                )
            }
            bridgeClient.sendControl(tv, "stop")
            val sentWs = bridgeClient.sendPowerActionOverWebSocket("sleep")
            if (!sentWs) {
                bridgeClient.sendPowerSleep(tv)
            }
            emitMessage("Power-off command sent to ${tv.name}")
        }
    }

    private fun executeScheduledPowerOff() {
        val tv = _uiState.value.pairedTv
        viewModelScope.launch {
            preferences.clearSleepTimer()
            if (tv == null) return@launch
            bridgeClient.sendControl(tv, "stop")
            val sentWs = bridgeClient.sendPowerActionOverWebSocket("sleep")
            if (!sentWs) {
                bridgeClient.sendPowerSleep(tv)
            }
            _uiState.update {
                it.copy(status = it.status.copy(playbackState = PlaybackState.STOPPED))
            }
            emitMessage("Power-off command sent to ${tv.name}")
        }
    }

    private fun formatDurationLabel(totalSeconds: Long): String {
        val h = totalSeconds / 3600L
        val m = (totalSeconds % 3600L) / 60L
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    private fun formatClockTime(epochMs: Long): String {
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        return fmt.format(java.util.Date(epochMs))
    }

    // --- Active Media & Notification Access ---

    fun refreshActiveMedia() {
        mediaMonitor.refresh()
    }

    fun dismissNotificationAccessDialog() {
        viewModelScope.launch {
            preferences.updateSettings(notificationPromptShown = true)
            _uiState.update { it.copy(showNotificationAccessDialog = false) }
        }
    }

    fun markNotificationAccessPromptOpened() {
        viewModelScope.launch {
            preferences.updateSettings(notificationPromptShown = true)
            _uiState.update { it.copy(showNotificationAccessDialog = false) }
        }
    }

    fun dismissTransferPrompt() {
        val key = _uiState.value.transferPrompt?.session?.sessionKey
        clearTransferPrompt(key)
    }

    private fun clearTransferPrompt(sessionKey: String?) {
        sessionKey?.let { promptedOrDismissedSessions.add(it) }
        TransferNotificationHelper.cancelPrompt(appContext)
        _uiState.update { it.copy(transferPrompt = null) }
    }

    /**
     * Transfers an active PLAYING media session to the paired TV over WebSocket.
     * Shows "This app does not support sending to TV." when no stream URL is exposed.
     */
    fun sendActiveSessionToTv(session: ActiveMediaSession) {
        clearTransferPrompt(session.sessionKey)

        if (!session.isPlaying) {
            emitMessage("${session.appName} is paused. Resume playback to send to TV.")
            return
        }

        val tv = _uiState.value.pairedTv
        if (tv == null) {
            emitMessage("Pair with a TV first to send audio")
            return
        }

        val streamUrl = session.streamUrl?.takeIf { it.isNotBlank() }
        if (streamUrl == null) {
            emitMessage("This app does not support sending to TV.")
            return
        }

        val quality = _uiState.value.settings.audioQualityMode
        val title = session.trackTitle.ifBlank { session.appName }
        val subtitle = session.artist.ifBlank { session.appName }

        viewModelScope.launch {
            val item = StreamItem(
                id = streamUrl,
                title = title,
                subtitle = subtitle,
                url = streamUrl,
                isLive = false
            )
            val updatedQueue = listOf(item) + _uiState.value.queue.filterNot { it.url == streamUrl }
            _uiState.update {
                it.copy(
                    queue = updatedQueue,
                    currentQueueIndex = 0,
                    isSendingCommand = true,
                    status = it.status.copy(
                        playbackState = PlaybackState.BUFFERING,
                        track = TrackInfo(
                            title = title,
                            artist = subtitle,
                            url = streamUrl,
                            positionMs = session.positionSeconds * 1000L,
                            durationMs = 0L,
                            isLive = false
                        )
                    )
                )
            }
            preferences.saveQueue(updatedQueue)

            // Prefer sending exact JSON payload over the active WebSocket.
            val sentWs = bridgeClient.sendPlayOverWebSocket(
                url = streamUrl,
                positionSeconds = session.positionSeconds,
                quality = quality
            )
            if (sentWs) {
                _uiState.update {
                    it.copy(
                        isSendingCommand = false,
                        connectionState = ConnectionState.PAIRED,
                        status = it.status.copy(playbackState = PlaybackState.PLAYING)
                    )
                }
                emitMessage("Sent to ${tv.name}")
                triggerArmedSleepTimerIfNeeded()
                return@launch
            }

            // Fallback to HTTP POST /api/play with the same JSON schema if WebSocket is closed.
            when (
                val res = bridgeClient.playStream(
                    tv = tv,
                    url = streamUrl,
                    title = title,
                    artist = subtitle,
                    positionSeconds = session.positionSeconds,
                    quality = quality
                )
            ) {
                is BridgeResult.Success -> {
                    _uiState.update { state ->
                        val nextStatus = res.data ?: state.status.copy(playbackState = PlaybackState.PLAYING)
                        state.copy(
                            connectionState = ConnectionState.PAIRED,
                            isSendingCommand = false,
                            status = nextStatus.copy(
                                track = if (nextStatus.track.hasTrack) nextStatus.track else state.status.track
                            )
                        )
                    }
                    emitMessage("Sent to ${tv.name}")
                    triggerArmedSleepTimerIfNeeded()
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

    fun openPinDialog(tv: DiscoveredTv) {
        _uiState.update { it.copy(pinDialog = PinDialogState(targetTv = tv)) }
    }

    fun dismissPinDialog() {
        if (_uiState.value.pinDialog?.isSubmitting == true) return
        _uiState.update { it.copy(pinDialog = null) }
    }

    fun updatePinInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(4)
        _uiState.update { state ->
            val dialog = state.pinDialog ?: return@update state
            state.copy(pinDialog = dialog.copy(pinInput = digitsOnly, errorMessage = null))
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
        val wasPlaying = _uiState.value.status.playbackState == PlaybackState.PLAYING
        _uiState.update { state ->
            val targetFromTv = remote.sleepTimerTargetEpochMs?.takeIf { it > System.currentTimeMillis() }
            val mergedTimer = if (targetFromTv != null) {
                state.sleepTimer.copy(
                    targetEpochMs = targetFromTv,
                    armedDurationSeconds = null,
                    remainingSeconds = ((targetFromTv - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                )
            } else {
                state.sleepTimer
            }
            state.copy(
                status = remote.copy(
                    volume = if (userAdjustingVolume) state.status.volume else remote.volume,
                    isMuted = if (userAdjustingVolume) state.status.isMuted else remote.isMuted
                ),
                sleepTimer = mergedTimer
            )
        }
        if (!wasPlaying && remote.playbackState == PlaybackState.PLAYING) {
            triggerArmedSleepTimerIfNeeded()
        }
    }

    fun unpair() {
        val tv = _uiState.value.pairedTv ?: return
        pollJob?.cancel()
        bridgeClient.closeSocket()
        TransferNotificationHelper.cancelPrompt(appContext)

        viewModelScope.launch {
            runCatching { bridgeClient.unpair(tv) }
            preferences.clearPairedTv()
            _uiState.update {
                it.copy(
                    pairedTv = null,
                    transferPrompt = null,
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
            streamSearch.searchStations(query, _uiState.value.settings.audioQualityMode)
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
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                _uiState.update { it.copy(isSearchingStreams = true, searchError = null) }
                streamSearch.searchStations(query, _uiState.value.settings.audioQualityMode)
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
        val quality = _uiState.value.settings.audioQualityMode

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

            val sentWs = bridgeClient.sendPlayOverWebSocket(
                url = item.url,
                positionSeconds = 0L,
                quality = quality
            )
            if (sentWs) {
                _uiState.update {
                    it.copy(
                        isSendingCommand = false,
                        connectionState = ConnectionState.PAIRED,
                        status = it.status.copy(playbackState = PlaybackState.PLAYING)
                    )
                }
                emitMessage("Sent to ${tv.name}")
                triggerArmedSleepTimerIfNeeded()
                return@launch
            }

            when (
                val res = bridgeClient.playStream(
                    tv = tv,
                    url = item.url,
                    title = item.title,
                    artist = item.subtitle,
                    positionSeconds = 0L,
                    quality = quality
                )
            ) {
                is BridgeResult.Success -> {
                    _uiState.update { state ->
                        val nextStatus = res.data ?: state.status.copy(playbackState = PlaybackState.PLAYING)
                        state.copy(
                            connectionState = ConnectionState.PAIRED,
                            isSendingCommand = false,
                            status = nextStatus.copy(
                                track = if (nextStatus.track.hasTrack) nextStatus.track else state.status.track
                            )
                        )
                    }
                    emitMessage("Sent to ${tv.name}")
                    triggerArmedSleepTimerIfNeeded()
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
                    if (action == "play") {
                        triggerArmedSleepTimerIfNeeded()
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

    fun setAudioQualityMode(mode: AudioQualityMode) {
        viewModelScope.launch {
            preferences.updateSettings(audioQualityMode = mode)
            emitMessage("Quality mode: ${mode.label}")
        }
    }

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
        mediaSessionController.release()
        mediaMonitor.stop()
        bridgeClient.closeSocket()
        nsdDiscovery.shutdown()
    }
}
