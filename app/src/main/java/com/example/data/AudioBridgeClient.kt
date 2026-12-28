package com.example.data

import android.os.Build
import com.example.model.AudioQualityMode
import com.example.model.BridgeStatus
import com.example.model.DiscoveredTv
import com.example.model.PairedTv
import com.example.model.PlaybackState
import com.example.model.TrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class BridgeResult<out T> {
    data class Success<T>(val data: T) : BridgeResult<T>()
    data class Failure(val message: String, val isUnauthorized: Boolean = false) : BridgeResult<Nothing>()
}

/**
 * HTTP + WebSocket client talking to an Android TV receiver implementing the _wifiaudio._tcp API.
 * Only sends stream URLs and playback commands; never captures phone notifications or system audio.
 */
class AudioBridgeClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private var activeWebSocket: WebSocket? = null
    @Volatile private var isSocketOpen: Boolean = false

    suspend fun pair(tv: DiscoveredTv, pin: String): BridgeResult<PairedTv> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("pin", pin.trim())
            put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/pair"))
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        executeCall(request) { responseBody ->
            val obj = runCatching { JSONObject(responseBody) }.getOrNull()
                ?: return@executeCall BridgeResult.Failure("Unexpected response from TV receiver.")
            val token = obj.optString("token")
            if (token.isBlank()) {
                return@executeCall BridgeResult.Failure(
                    obj.optString("error").ifBlank { "Invalid PIN or pairing rejected by TV." }
                )
            }
            val tvName = obj.optString("tvName").ifBlank { tv.name }
            BridgeResult.Success(
                PairedTv(
                    name = tvName,
                    host = tv.host,
                    port = tv.port,
                    token = token,
                    serviceName = tv.serviceName
                )
            )
        }
    }

    suspend fun unpair(tv: PairedTv): BridgeResult<Unit> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/unpair"))
            .header("Authorization", "Bearer ${tv.token}")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { BridgeResult.Success(Unit) }
    }

    suspend fun fetchStatus(tv: PairedTv): BridgeResult<BridgeStatus> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/status"))
            .header("Authorization", "Bearer ${tv.token}")
            .get()
            .build()
        executeCall(request) { body ->
            val status = parseStatus(body)
                ?: return@executeCall BridgeResult.Failure("Could not read playback status from TV.")
            BridgeResult.Success(status)
        }
    }

    /**
     * Sends playback over the open WebSocket using the required JSON payload:
     * {"type":"play","url":"<stream url>","position":<seconds>,"quality":"low_latency|lossless"}
     */
    fun sendPlayOverWebSocket(
        url: String,
        positionSeconds: Long,
        quality: AudioQualityMode
    ): Boolean {
        val socket = activeWebSocket ?: return false
        if (!isSocketOpen) return false
        val payload = JSONObject().apply {
            put("type", "play")
            put("url", url)
            put("position", positionSeconds.coerceAtLeast(0L))
            put("quality", quality.wireValue)
        }
        return runCatching { socket.send(payload.toString()) }.getOrDefault(false)
    }

    suspend fun playStream(
        tv: PairedTv,
        url: String,
        title: String,
        artist: String,
        positionSeconds: Long = 0L,
        quality: AudioQualityMode = AudioQualityMode.LOW_LATENCY
    ): BridgeResult<BridgeStatus?> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("type", "play")
            put("url", url)
            put("position", positionSeconds.coerceAtLeast(0L))
            put("quality", quality.wireValue)
            put("title", title)
            put("artist", artist)
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/play"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { body -> BridgeResult.Success(parseStatus(body)) }
    }

    suspend fun sendControl(
        tv: PairedTv,
        action: String,
        positionMs: Long? = null
    ): BridgeResult<BridgeStatus?> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("action", action)
            positionMs?.let { put("positionMs", it.coerceAtLeast(0L)) }
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/control"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { body -> BridgeResult.Success(parseStatus(body)) }
    }

    suspend fun setVolume(
        tv: PairedTv,
        level: Int,
        muted: Boolean
    ): BridgeResult<BridgeStatus?> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("level", level.coerceIn(0, 100))
            put("muted", muted)
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/volume"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { body -> BridgeResult.Success(parseStatus(body)) }
    }

    /**
     * Schedules a TV power-off timer over WebSocket:
     * {"type":"sleep_timer","action":"set","delay_seconds":<sec>,"shutdown_at_epoch_ms":<ms>}
     */
    fun sendSleepTimerOverWebSocket(delaySeconds: Long, shutdownAtEpochMs: Long): Boolean {
        val socket = activeWebSocket ?: return false
        if (!isSocketOpen) return false
        val payload = JSONObject().apply {
            put("type", "sleep_timer")
            put("action", "set")
            put("delay_seconds", delaySeconds.coerceAtLeast(1L))
            put("shutdown_at_epoch_ms", shutdownAtEpochMs)
        }
        return runCatching { socket.send(payload.toString()) }.getOrDefault(false)
    }

    fun cancelSleepTimerOverWebSocket(): Boolean {
        val socket = activeWebSocket ?: return false
        if (!isSocketOpen) return false
        val payload = JSONObject().apply {
            put("type", "sleep_timer")
            put("action", "cancel")
        }
        return runCatching { socket.send(payload.toString()) }.getOrDefault(false)
    }

    /**
     * Requests immediate TV sleep / power-off over WebSocket:
     * {"type":"power","action":"sleep"}
     */
    fun sendPowerActionOverWebSocket(action: String = "sleep"): Boolean {
        val socket = activeWebSocket ?: return false
        if (!isSocketOpen) return false
        val payload = JSONObject().apply {
            put("type", "power")
            put("action", action)
        }
        return runCatching { socket.send(payload.toString()) }.getOrDefault(false)
    }

    suspend fun setSleepTimer(
        tv: PairedTv,
        delaySeconds: Long,
        shutdownAtEpochMs: Long
    ): BridgeResult<BridgeStatus?> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("type", "sleep_timer")
            put("action", "set")
            put("delay_seconds", delaySeconds.coerceAtLeast(1L))
            put("shutdown_at_epoch_ms", shutdownAtEpochMs)
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/sleep_timer"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { body -> BridgeResult.Success(parseStatus(body)) }
    }

    suspend fun cancelSleepTimer(tv: PairedTv): BridgeResult<BridgeStatus?> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("type", "sleep_timer")
            put("action", "cancel")
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/sleep_timer"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { body -> BridgeResult.Success(parseStatus(body)) }
    }

    suspend fun sendPowerSleep(tv: PairedTv): BridgeResult<Unit> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("type", "power")
            put("action", "sleep")
        }
        val request = Request.Builder()
            .url(buildUrl(tv.host, tv.port, "/api/power"))
            .header("Authorization", "Bearer ${tv.token}")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        executeCall(request) { BridgeResult.Success(Unit) }
    }

    fun openStatusSocket(
        tv: PairedTv,
        onStatus: (BridgeStatus) -> Unit,
        onConnected: () -> Unit,
        onDisconnected: () -> Unit
    ) {
        closeSocket()
        val wsHost = formatHostForUrl(tv.host)
        val request = Request.Builder()
            .url("ws://$wsHost:${tv.port}/ws")
            .header("Authorization", "Bearer ${tv.token}")
            .build()

        activeWebSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isSocketOpen = true
                onConnected()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseStatus(text)?.let(onStatus)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                isSocketOpen = false
                webSocket.close(1000, null)
                onDisconnected()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isSocketOpen = false
                onDisconnected()
            }
        })
    }

    fun closeSocket() {
        isSocketOpen = false
        activeWebSocket?.close(1000, "Client closed")
        activeWebSocket = null
    }

    private inline fun <T> executeCall(
        request: Request,
        parser: (String) -> BridgeResult<T>
    ): BridgeResult<T> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> parser(body)
                    response.code == 401 || response.code == 403 -> {
                        val serverMsg = runCatching { JSONObject(body).optString("error") }.getOrNull()
                        BridgeResult.Failure(
                            message = serverMsg?.takeIf { it.isNotBlank() }
                                ?: "Pairing rejected. Check the 4-digit PIN on your TV.",
                            isUnauthorized = true
                        )
                    }
                    else -> {
                        val serverMsg = runCatching { JSONObject(body).optString("error") }.getOrNull()
                        BridgeResult.Failure(
                            message = serverMsg?.takeIf { it.isNotBlank() }
                                ?: "TV returned error ${response.code}."
                        )
                    }
                }
            }
        } catch (e: IOException) {
            BridgeResult.Failure("Could not reach TV at ${request.url.host}:${request.url.port}.")
        } catch (e: IllegalArgumentException) {
            BridgeResult.Failure("Invalid TV address or URL.")
        }
    }

    private fun parseStatus(raw: String): BridgeStatus? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val state = PlaybackState.fromRemote(obj.optString("state"))
            val trackObj = obj.optJSONObject("track") ?: obj
            val title = trackObj.optString("title")
            val artist = trackObj.optString("artist")
            val url = trackObj.optString("url")
            val durationMs = trackObj.optLong("durationMs", 0L).coerceAtLeast(0L)
            val positionMs = trackObj.optLong("positionMs", 0L).coerceAtLeast(0L)
            val isLive = trackObj.optBoolean("isLive", durationMs == 0L && url.isNotBlank())
            val volume = obj.optInt("volume", 50).coerceIn(0, 100)
            val isMuted = obj.optBoolean("muted", false)
            val reportedQuality = AudioQualityMode.fromWireOrNull(
                obj.optString("quality").takeIf { it.isNotBlank() }
            )
            val latencyMs = if (obj.has("latency_ms") && !obj.isNull("latency_ms")) {
                obj.optInt("latency_ms").coerceAtLeast(0)
            } else {
                null
            }
            val sleepTimerTargetEpochMs = when {
                obj.has("sleep_timer_at_ms") && !obj.isNull("sleep_timer_at_ms") -> {
                    obj.optLong("sleep_timer_at_ms").takeIf { it > 0L }
                }
                obj.has("sleep_timer_remaining_seconds") && !obj.isNull("sleep_timer_remaining_seconds") -> {
                    val rem = obj.optLong("sleep_timer_remaining_seconds")
                    if (rem > 0L) System.currentTimeMillis() + rem * 1000L else null
                }
                else -> null
            }
            BridgeStatus(
                playbackState = state,
                track = TrackInfo(
                    title = title,
                    artist = artist,
                    url = url,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    isLive = isLive
                ),
                volume = volume,
                isMuted = isMuted,
                reportedQuality = reportedQuality,
                latencyMs = latencyMs,
                sleepTimerTargetEpochMs = sleepTimerTargetEpochMs
            )
        }.getOrNull()
    }

    private fun buildUrl(host: String, port: Int, path: String): String {
        val formattedHost = formatHostForUrl(host)
        return "http://$formattedHost:$port$path"
    }

    private fun formatHostForUrl(host: String): String {
        val trimmed = host.trim()
        return if (trimmed.contains(':') && !trimmed.startsWith('[')) "[$trimmed]" else trimmed
    }

    companion object {
        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
