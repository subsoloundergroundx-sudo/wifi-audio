package com.example.model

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
    val isMuted: Boolean = false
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
    val keepScreenOn: Boolean = true
) {
    companion object {
        const val DEFAULT_RECEIVER_PORT = 8765
    }
}
