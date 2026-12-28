package com.example.data

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState as AndroidPlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.example.model.ActiveMediaSession
import com.example.service.BridgeNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors active media sessions via Android's MediaSessionManager.
 * Strictly reads session metadata, playback state, position, and any exposed stream URL;
 * never captures or re-routes raw audio from other apps.
 */
class ActiveMediaMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent = ComponentName(
        appContext,
        BridgeNotificationListenerService::class.java
    )
    private val mainHandler = Handler(Looper.getMainLooper())

    private val registeredControllers = mutableMapOf<MediaController, MediaController.Callback>()
    private val controllersByKey = mutableMapOf<String, MediaController>()
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var isMonitoring = false

    private val _hasNotificationAccess = MutableStateFlow(checkNotificationAccess())
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _sessions = MutableStateFlow<List<ActiveMediaSession>>(emptyList())
    val sessions: StateFlow<List<ActiveMediaSession>> = _sessions.asStateFlow()

    fun toggleSessionPlayback(sessionKey: String): Boolean {
        val controller = controllersByKey[sessionKey] ?: return false
        val state = controller.playbackState?.state ?: return false
        return runCatching {
            if (state == AndroidPlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            true
        }.getOrDefault(false)
    }

    fun checkNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(
            appContext.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val flat = listenerComponent.flattenToString()
        val shortFlat = listenerComponent.flattenToShortString()
        return enabled.split(':').any { entry ->
            entry.equals(flat, ignoreCase = true) || entry.equals(shortFlat, ignoreCase = true)
        }
    }

    /**
     * Refreshes permission state and starts/stops observing active sessions accordingly.
     */
    fun refresh() {
        val granted = checkNotificationAccess()
        _hasNotificationAccess.value = granted
        if (!granted) {
            stop()
            _sessions.value = emptyList()
            return
        }
        if (!isMonitoring) {
            start()
        } else {
            runCatching {
                val active = mediaSessionManager?.getActiveSessions(listenerComponent).orEmpty()
                handleSessionsChanged(active)
            }.onFailure { err ->
                Log.w(TAG, "Unable to query active media sessions", err)
            }
        }
    }

    private fun start() {
        val manager = mediaSessionManager ?: return
        if (isMonitoring) return

        val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            handleSessionsChanged(controllers.orEmpty())
        }
        sessionsListener = listener

        runCatching {
            manager.addOnActiveSessionsChangedListener(listener, listenerComponent, mainHandler)
            isMonitoring = true
            handleSessionsChanged(manager.getActiveSessions(listenerComponent).orEmpty())
        }.onFailure { err ->
            Log.w(TAG, "Could not register active session listener", err)
            sessionsListener = null
            isMonitoring = false
            _hasNotificationAccess.value = false
        }
    }

    fun stop() {
        val manager = mediaSessionManager
        sessionsListener?.let { listener ->
            runCatching { manager?.removeOnActiveSessionsChangedListener(listener) }
        }
        sessionsListener = null
        isMonitoring = false
        clearControllerCallbacks()
    }

    private fun handleSessionsChanged(controllers: List<MediaController>) {
        clearControllerCallbacks()
        val filtered = controllers.filterNot { it.packageName == appContext.packageName }

        filtered.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: AndroidPlaybackState?) {
                    publishSnapshots(filtered)
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    publishSnapshots(filtered)
                }

                override fun onSessionDestroyed() {
                    publishSnapshots(filtered.filterNot { it == controller })
                }
            }
            registeredControllers[controller] = callback
            runCatching { controller.registerCallback(callback, mainHandler) }
        }
        publishSnapshots(filtered)
    }

    private fun publishSnapshots(controllers: List<MediaController>) {
        controllersByKey.clear()
        val snapshots = controllers.mapNotNull { controller ->
            val snapshot = toActiveSession(controller) ?: return@mapNotNull null
            controllersByKey[snapshot.sessionKey] = controller
            snapshot
        }.sortedWith(
            compareByDescending<ActiveMediaSession> { it.isPlaying }
                .thenBy { it.appName.lowercase() }
        )
        _sessions.value = snapshots
    }

    private fun toActiveSession(controller: MediaController): ActiveMediaSession? {
        val playback = controller.playbackState ?: return null
        val state = playback.state
        // Include only playing or paused media sessions.
        if (state != AndroidPlaybackState.STATE_PLAYING && state != AndroidPlaybackState.STATE_PAUSED) {
            return null
        }

        val pkg = controller.packageName.orEmpty()
        val appName = resolveAppName(pkg)
        val metadata = controller.metadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""

        val isPlaying = state == AndroidPlaybackState.STATE_PLAYING
        val positionSeconds = computePositionSeconds(playback, isPlaying)
        val streamUrl = extractStreamUrl(metadata, playback)

        // Session key remains stable for the same active media session/track so prompts do not repeat.
        val mediaId = metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
            ?.takeIf { it.isNotBlank() }
            ?: title.ifBlank { controller.sessionToken.hashCode().toString() }
        val sessionKey = "$pkg::$mediaId"

        return ActiveMediaSession(
            sessionKey = sessionKey,
            packageName = pkg,
            appName = appName,
            trackTitle = title,
            artist = artist,
            isPlaying = isPlaying,
            positionSeconds = positionSeconds,
            streamUrl = streamUrl
        )
    }

    private fun computePositionSeconds(
        playback: AndroidPlaybackState,
        isPlaying: Boolean
    ): Long {
        val basePos = playback.position.coerceAtLeast(0L)
        val adjusted = if (isPlaying && playback.lastPositionUpdateTime > 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - playback.lastPositionUpdateTime).coerceAtLeast(0L)
            val speed = if (playback.playbackSpeed > 0f) playback.playbackSpeed else 1f
            basePos + (elapsed * speed).toLong()
        } else {
            basePos
        }
        return (adjusted / 1000L).coerceAtLeast(0L)
    }

    /**
     * Checks only explicitly exposed stream URIs in session metadata/extras.
     * DRM-protected or app-internal streams return null.
     */
    private fun extractStreamUrl(
        metadata: MediaMetadata?,
        playback: AndroidPlaybackState
    ): String? {
        val candidates = listOf(
            metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_URI),
            playback.extras?.getString("stream_url"),
            playback.extras?.getString("url"),
            playback.extras?.getString("uri"),
            playback.extras?.getString("android.media.metadata.MEDIA_URI")
        )
        return candidates
            .mapNotNull { it?.trim() }
            .firstOrNull { StreamSearchRepository.isValidStreamUrl(it) }
    }

    private fun resolveAppName(packageName: String): String {
        if (packageName.isBlank()) return "Media app"
        return runCatching {
            val pm = appContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString().ifBlank { packageName }
        }.getOrDefault(packageName)
    }

    private fun clearControllerCallbacks() {
        registeredControllers.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        registeredControllers.clear()
        controllersByKey.clear()
    }

    companion object {
        private const val TAG = "ActiveMediaMonitor"
    }
}
