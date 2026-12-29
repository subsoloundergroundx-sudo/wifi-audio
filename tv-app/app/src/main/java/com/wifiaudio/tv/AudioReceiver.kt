package com.wifiaudio.tv

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.net.ServerSocket
import java.net.Socket

/**
 * Receives raw PCM audio over TCP from the phone and plays it on the TV.
 * Format: 16-bit little-endian, stereo, 48 kHz, no header.
 * Listens on AUDIO_PORT, separate from the control server (8765 is used by another app on this TV).
 */
class AudioReceiver(private val port: Int) {

    @Volatile private var running = false
    private var server: ServerSocket? = null

    fun start() {
        if (running) return
        running = true
        Thread {
            try {
                val s = ServerSocket(port)
                server = s
                Log.i(TAG, "audio receiver listening on $port")
                while (running) {
                    val client = s.accept()
                    Log.i(TAG, "phone audio connected: ${client.inetAddress}")
                    handle(client)
                }
            } catch (e: Exception) {
                Log.e(TAG, "audio receiver stopped", e)
            }
        }.start()
    }

    private fun handle(sock: Socket) {
        val rate = 48000
        val channels = AudioFormat.CHANNEL_OUT_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioTrack.getMinBufferSize(rate, channels, encoding)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setChannelMask(channels)
                    .setEncoding(encoding)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        track.play()
        try {
            val input = sock.getInputStream()
            val buf = ByteArray(minBuf)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                track.write(buf, 0, n)
            }
        } catch (e: Exception) {
            Log.e(TAG, "audio stream ended", e)
        } finally {
            track.stop()
            track.release()
            sock.close()
        }
    }

    fun stop() {
        running = false
        server?.close()
    }

    companion object {
        const val AUDIO_PORT = 8766
        private const val TAG = "WifiAudioTV"
    }
}
