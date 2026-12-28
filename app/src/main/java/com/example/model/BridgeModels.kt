package com.example.model

/**
 * Audio quality mode sent with playback requests to the Android TV receiver.
 */
enum class AudioQualityMode(val wireValue: String, val label: String) {
    LOW_LATENCY("low_latency", "Low Latency"),
    LOSSLESS("lossless", "Lossless");

    companion object {
        fun fromWire(raw: String?): AudioQualityMode = when (raw?.lowercase()) {
            "lossless" -> LOSSLESS
            else -> LOW_LATENCY
        }

        fun fromWireOrNull(raw: String?): AudioQualityMode? = when (raw?.lowercase()) {
            "lossless" -> LOSSLESS
            "low_latency" -> LOW_LATENCY
            else -> null
        }
    }
}

/**
 * Receiver discovered via mDNS/NSD (_wifiaudio._tcp) or entered manually by IP.
 */
data class DiscoveredTv(
    val name: String,
    val host: String,
    val port: Int,
    val serviceName: String = name,
    val isManual: Boolean = false
) {
    val addressLabel: String get() = "$host:$port"
}

/**
 * Persisted pairing metadata returned by the Android TV receiver after PIN verification.
 */
data class PairedTv(
    val name: String,
    val host: String,
    val port: Int,
    val token: String,
    val serviceName: String = name
) {
    val addressLabel: String get() = "$host:$port"
}

enum class ConnectionState {
    NOT_PAIRED,
    CONNECTING,
    PAIRED,
    UNREACHABLE
}

enum class PlaybackState {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    STOPPED;

    companion object {
        fun fromRemote(raw: String?): PlaybackState = when (raw?.lowercase()) {
            "playing" -> PLAYING
            "paused" -> PAUSED
            "buffering", "loading" -> BUFFERING
            "stopped" -> STOPPED
            else -> IDLE
        }
    }
}

data class TrackInfo(
    val title: String = "",
    val artist: String = "",
    val url: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isLive: Boolean = false
) {
    val hasTrack: Boolean get() = title.isNotBlank() || url.isNotBlank()
}

data class BridgeStatus(
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val track: TrackInfo = TrackInfo(),
    val volume: Int = 50,
    val isMuted: Boolean = false,
    val reportedQuality: AudioQualityMode? = null,
    val latencyMs: Int? = null,
    val sleepTimerTargetEpochMs: Long? = null
)

/**
 * Tracks a scheduled TV power-off timer either running immediately or armed to start when audio plays.
 */
data class SleepTimerState(
    val targetEpochMs: Long? = null,
    val armedDurationSeconds: Long? = null,
    val remainingSeconds: Long = 0L,
    val startOnPlay: Boolean = false
) {
    val isRunning: Boolean get() = targetEpochMs != null && remainingSeconds > 0L
    val isArmedWaitingForPlay: Boolean get() = targetEpochMs == null && armedDurationSeconds != null && armedDurationSeconds > 0L
    val isActive: Boolean get() = isRunning || isArmedWaitingForPlay
}

/**
 * Active media session discovered through Android MediaSessionManager.
 * No raw audio is captured; only metadata, playback state, and any exposed stream URL.
 */
data class ActiveMediaSession(
    val sessionKey: String,
    val packageName: String,
    val appName: String,
    val trackTitle: String,
    val artist: String,
    val isPlaying: Boolean,
    val positionSeconds: Long = 0L,
    val streamUrl: String? = null
) {
    val hasStreamUrl: Boolean get() = !streamUrl.isNullOrBlank()
    val isTransferCandidate: Boolean get() = isPlaying
}

/**
 * Transient prompt shown when a media session begins playing while paired to a TV.
 */
data class TransferPromptState(
    val session: ActiveMediaSession,
    val tvName: String
)

/**
 * Stream entry from URL paste, radio search, or local queue/recent history.
 */
data class StreamItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val isLive: Boolean = true,
    val addedAtMs: Long = System.currentTimeMillis()
)

data class AppSettings(
    val defaultPort: Int = DEFAULT_RECEIVER_PORT,
    val autoReconnect: Boolean = true,
    val keepScreenOn: Boolean = true,
    val audioQualityMode: AudioQualityMode = AudioQualityMode.LOW_LATENCY,
    val notificationPromptShown: Boolean = false,
    val batteryPromptShown: Boolean = false
) {
    companion object {
        const val DEFAULT_RECEIVER_PORT = 8765
    }
}
