package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as AndroidPlaybackState
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BridgeStatus
import com.example.model.PairedTv
import com.example.model.PlaybackState

/**
 * Publishes an Android MediaSession representing playback on the paired Android TV receiver.
 * Enables lock-screen, Quick Settings, and Bluetooth/headset media button control without
 * capturing or forwarding phone notifications or other apps' raw audio.
 */
class BridgeMediaSessionController(
    context: Context,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onStop: () -> Unit,
    private val onSkipToNext: () -> Unit,
    private val onSkipToPrevious: () -> Unit,
    private val onSeekTo: (Long) -> Unit
) {
    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private val mediaSession: MediaSession = MediaSession(appContext, SESSION_TAG).apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = this@BridgeMediaSessionController.onPlay()
            override fun onPause() = this@BridgeMediaSessionController.onPause()
            override fun onStop() = this@BridgeMediaSessionController.onStop()
            override fun onSkipToNext() = this@BridgeMediaSessionController.onSkipToNext()
            override fun onSkipToPrevious() = this@BridgeMediaSessionController.onSkipToPrevious()
            override fun onSeekTo(pos: Long) = this@BridgeMediaSessionController.onSeekTo(pos)
        })
        setSessionActivity(buildContentPendingIntent())
    }

    init {
        ensureChannel()
    }

    fun update(pairedTv: PairedTv?, status: BridgeStatus) {
        val isActivePlayback = status.playbackState == PlaybackState.PLAYING ||
            status.playbackState == PlaybackState.PAUSED ||
            status.playbackState == PlaybackState.BUFFERING
        val tv = pairedTv
        if (tv == null || !isActivePlayback) {
            if (mediaSession.isActive) {
                mediaSession.isActive = false
            }
            cancelNotification()
            return
        }

        val track = status.track
        val title = track.title.ifBlank { tv.name }
        val subtitle = track.artist.ifBlank { "Playing on ${tv.name}" }

        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, tv.name)
            .apply {
                if (track.durationMs > 0L) {
                    putLong(MediaMetadata.METADATA_KEY_DURATION, track.durationMs)
                }
            }
            .build()
        mediaSession.setMetadata(metadata)

        val androidState = when (status.playbackState) {
            PlaybackState.PLAYING -> AndroidPlaybackState.STATE_PLAYING
            PlaybackState.PAUSED -> AndroidPlaybackState.STATE_PAUSED
            PlaybackState.BUFFERING -> AndroidPlaybackState.STATE_BUFFERING
            PlaybackState.STOPPED -> AndroidPlaybackState.STATE_STOPPED
            PlaybackState.IDLE -> AndroidPlaybackState.STATE_NONE
        }

        var actions = AndroidPlaybackState.ACTION_PLAY or
            AndroidPlaybackState.ACTION_PAUSE or
            AndroidPlaybackState.ACTION_PLAY_PAUSE or
            AndroidPlaybackState.ACTION_STOP or
            AndroidPlaybackState.ACTION_SKIP_TO_NEXT or
            AndroidPlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (track.durationMs > 0L) {
            actions = actions or AndroidPlaybackState.ACTION_SEEK_TO
        }

        val speed = if (status.playbackState == PlaybackState.PLAYING) 1f else 0f
        mediaSession.setPlaybackState(
            AndroidPlaybackState.Builder()
                .setActions(actions)
                .setState(androidState, track.positionMs.coerceAtLeast(0L), speed)
                .build()
        )

        if (!mediaSession.isActive) {
            mediaSession.isActive = true
        }

        postMediaNotification(title, subtitle)
    }

    private fun postMediaNotification(title: String, subtitle: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val style = Notification.MediaStyle()
            .setMediaSession(mediaSession.sessionToken)

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(appContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(appContext)
        }
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(buildContentPendingIntent())
            .setStyle(style)
            .setOngoing(false)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()

        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun cancelNotification() {
        runCatching { notificationManager?.cancel(NOTIFICATION_ID) }
    }

    private fun buildContentPendingIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            REQUEST_CONTENT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager?.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    appContext.getString(R.string.media_session_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = appContext.getString(R.string.media_session_channel_desc)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                notificationManager?.createNotificationChannel(channel)
            }
        }
    }

    fun release() {
        cancelNotification()
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
    }

    companion object {
        private const val SESSION_TAG = "WiFiAudioBridgeTV"
        private const val CHANNEL_ID = "tv_media_session"
        private const val NOTIFICATION_ID = 4103
        private const val REQUEST_CONTENT = 41
    }
}
