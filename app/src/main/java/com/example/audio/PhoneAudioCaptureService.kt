package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import java.net.Socket

/**
 * Captures the audio other apps are playing (Android 10+, AudioPlaybackCapture) and streams it
 * as raw PCM (16-bit, stereo, 48 kHz) over TCP to the TV receiver on AUDIO_PORT.
 * Apps that disallow capture (android:allowAudioPlaybackCapture=false) produce silence.
 */
class PhoneAudioCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var record: AudioRecord? = null
    private var socket: Socket? = null
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val host = intent?.getStringExtra(EXTRA_HOST)
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = pendingProjectionData
        pendingProjectionData = null
        if (host.isNullOrBlank() || data == null || resultCode == 0) {
            Log.e(TAG, "missing host or projection permission")
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification(host))

        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = mgr.getMediaProjection(resultCode, data)
        projection = proj
        startStreaming(host, proj)
        return START_NOT_STICKY
    }

    private fun startStreaming(host: String, proj: MediaProjection) {
        running = true
        Thread {
            try {
                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(proj)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build()
                val minBuf = AudioRecord.getMinBufferSize(
                    RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT
                )
                val rec = AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBuf * 2)
                    .build()
                record = rec

                val sock = Socket(host, AUDIO_PORT)
                sock.tcpNoDelay = true
                socket = sock
                val out = sock.getOutputStream()

                rec.startRecording()
                Log.i(TAG, "streaming phone audio to $host:$AUDIO_PORT")
                val buf = ByteArray(minBuf)
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) out.write(buf, 0, n)
                }
            } catch (e: Exception) {
                Log.e(TAG, "capture/stream failed", e)
            } finally {
                cleanup()
                stopSelf()
            }
        }.start()
    }

    private fun cleanup() {
        running = false
        runCatching { record?.stop() }
        runCatching { record?.release() }
        runCatching { socket?.close() }
        runCatching { projection?.stop() }
        record = null
        socket = null
        projection = null
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Phone audio to TV", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(host: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Sending audio to TV")
            .setContentText("Streaming phone audio to $host")
            .setOngoing(true)
            .build()

    companion object {
        const val ACTION_STOP = "com.example.audio.STOP"
        const val EXTRA_HOST = "host"
        const val EXTRA_RESULT_CODE = "result_code"
        const val AUDIO_PORT = 8766
        const val RATE = 48000
        private const val CHANNEL_ID = "phone_audio_capture"
        private const val NOTIFICATION_ID = 4107
        private const val TAG = "PhoneAudioCapture"

        /** The consent Intent is handed over here instead of through extras. */
        var pendingProjectionData: Intent? = null
    }
}
