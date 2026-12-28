package com.wifiaudio.tv

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer

data class PlayerSnapshot(
    val state: String,
    val title: String,
    val artist: String,
    val url: String,
    val durationMs: Long,
    val positionMs: Long,
    val isLive: Boolean,
    val volume: Float,
    val muted: Boolean,
    val lossless: Boolean,
    val latencyMs: Int
)

/**
 * Plays audio streams on the TV. Must be used from the main thread.
 * Low-latency mode uses a small buffer; lossless mode uses a larger buffer for stability.
 */
class BridgePlayer(private val appContext: Context) {

    private var lossless = false
    private var title = ""
    private var artist = ""
    private var url = ""
    private var volume = 0.5f
    private var muted = false

    private var player: ExoPlayer = buildPlayer(appContext, lossless)

    private fun buildPlayer(context: Context, lossless: Boolean): ExoPlayer {
        val (minBuffer, maxBuffer) = if (lossless) 15_000 to 50_000 else 1_000 to 5_000
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuffer, maxBuffer, 500, 1_000)
            .build()
        return ExoPlayer.Builder(context).setLoadControl(loadControl).build().apply {
            volume = this@BridgePlayer.volume
        }
    }

    fun play(url: String, positionMs: Long, lossless: Boolean, title: String, artist: String) {
        if (lossless != this.lossless) {
            // Quality changes rebuild the buffer policy, so recreate the player.
            player.release()
            this.lossless = lossless
            player = buildPlayer(appContext, lossless)
        }
        this.url = url
        this.title = title
        this.artist = artist
        val metadata = MediaMetadata.Builder().setTitle(title).setArtist(artist).build()
        player.setMediaItem(MediaItem.Builder().setUri(url).setMediaMetadata(metadata).build(), positionMs)
        player.prepare()
        player.playWhenReady = true
    }

    fun resume() { player.playWhenReady = true }
    fun pause() { player.playWhenReady = false }
    fun stop() { player.stop(); player.clearMediaItems() }
    fun seekTo(positionMs: Long) { player.seekTo(positionMs) }

    fun setVolume(level: Float, muted: Boolean) {
        volume = level
        this.muted = muted
        player.volume = if (muted) 0f else level
    }

    fun snapshot(): PlayerSnapshot {
        val state = when {
            player.playbackState == Player.STATE_BUFFERING -> "buffering"
            player.isPlaying -> "playing"
            player.playbackState == Player.STATE_IDLE -> "stopped"
            else -> "paused"
        }
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        return PlayerSnapshot(
            state = state,
            title = title,
            artist = artist,
            url = url,
            durationMs = duration,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isLive = duration == 0L && url.isNotBlank(),
            volume = volume,
            muted = muted,
            lossless = lossless,
            latencyMs = 0
        )
    }

    /** Last snapshot taken on the main thread; safe to read from HTTP threads. */
    @Volatile var lastSnapshot: PlayerSnapshot = PlayerSnapshot(
        "stopped", "", "", "", 0L, 0L, false, 0.5f, false, false, 0
    )
        private set

    /** Must be called on the main thread. */
    fun refresh() {
        lastSnapshot = snapshot()
    }

    fun release() = player.release()
}
