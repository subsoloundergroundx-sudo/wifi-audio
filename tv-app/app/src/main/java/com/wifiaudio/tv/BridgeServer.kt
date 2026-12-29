package com.wifiaudio.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import fi.iki.elonen.NanoWSD
import fi.iki.elonen.NanoWSD.WebSocketFrame
import java.security.SecureRandom
import java.util.Collections
import java.util.UUID

/**
 * HTTP + WebSocket server on port 8765 that matches the phone app's AudioBridgeClient:
 *   POST /api/pair       {pin, deviceName} -> {token, tvName}
 *   POST /api/play       {url, position, quality, title, artist}
 *   POST /api/control    {action: play|pause|stop|next|previous|seek, positionMs}
 *   POST /api/volume     {level, muted}
 *   GET  /api/status
 *   POST /api/unpair
 *   WS   /ws             pushes status JSON; every request needs "Authorization: Bearer <token>"
 */
class BridgeServer(
    private val context: Context,
    port: Int,
    private val player: BridgePlayer,
    private val onPhoneCountChanged: (Int) -> Unit
) : NanoWSD(port) {

    private val main = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE)
    private val sockets = Collections.synchronizedSet(mutableSetOf<BridgeSocket>())

    // PIN shown on the TV screen. Regenerated every time the app starts.
    @Volatile var pin: String = newPin()

    fun isPaired(): Boolean = prefs.getString(KEY_TOKEN, null) != null

    /** Called from the TV screen's Unpair button. */
    fun unpairFromUi() {
        unpair()
    }

    fun pairedDeviceName(): String? = prefs.getString(KEY_DEVICE, null)

    fun broadcastStatus() {
        player.refresh()
        val msg = statusJson().toString()
        sockets.forEach { runCatching { it.send(msg) } }
    }

    override fun openWebSocket(handshake: IHTTPSession): WebSocket {
        return BridgeSocket(handshake, this)
    }

    override fun serve(session: IHTTPSession): Response {
        if (session.uri == "/ws") return super.serve(session)

        return try {
            val body = readBody(session)
            when {
                session.method == Method.POST && session.uri == "/api/pair" -> pair(body)
                session.method == Method.POST && session.uri == "/api/unpair" -> authorized(session) { unpair() }
                session.method == Method.POST && session.uri == "/api/play" -> authorized(session) { play(body) }
                session.method == Method.POST && session.uri == "/api/control" -> authorized(session) { control(body) }
                session.method == Method.POST && session.uri == "/api/volume" -> authorized(session) { volume(body) }
                session.method == Method.GET && session.uri == "/api/status" -> authorized(session) { json(statusJson()) }
                else -> error(Response.Status.NOT_FOUND, "Not found")
            }
        } catch (e: Throwable) {
            android.util.Log.e("WifiAudioTV", "Request failed: " + session.uri, e)
            error(Response.Status.INTERNAL_ERROR, e.toString())
        }
    }

    private fun pair(body: String): Response {
        val obj = JSONObject(body)
        if (obj.optString("pin") != pin) {
            return error(Response.Status.UNAUTHORIZED, "Invalid PIN.")
        }
        val token = UUID.randomUUID().toString()
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_DEVICE, obj.optString("deviceName", "Phone"))
            .apply()
        // A new PIN is generated after each pairing so the old one cannot be reused.
        pin = newPin()
        main.post { onPhoneCountChanged(sockets.size) }
        return json(JSONObject().put("token", token).put("tvName", "Wi-Fi Audio TV"))
    }

    private fun unpair(): Response {
        prefs.edit().clear().apply()
        sockets.forEach { runCatching { it.close(WebSocketFrame.CloseCode.NormalClosure, "Unpaired", false) } }
        return json(JSONObject().put("ok", true))
    }

    private fun play(body: String): Response {
        val obj = JSONObject(body)
        val url = obj.optString("url")
        if (url.isBlank()) return error(Response.Status.BAD_REQUEST, "Missing url.")
        val quality = obj.optString("quality", "low_latency")
        val position = obj.optLong("position", 0L)
        main.post {
            player.play(
                url = url,
                positionMs = position * 1000L,
                lossless = quality == "lossless",
                title = obj.optString("title"),
                artist = obj.optString("artist")
            )
            broadcastStatus()
        }
        return json(JSONObject().put("ok", true))
    }

    private fun control(body: String): Response {
        val obj = JSONObject(body)
        val action = obj.optString("action")
        main.post {
            when (action) {
                "play" -> player.resume()
                "pause" -> player.pause()
                "stop" -> player.stop()
                "seek" -> player.seekTo(obj.optLong("positionMs", 0L))
                "next", "previous" -> Unit // playlist support comes with the queue feature
            }
            broadcastStatus()
        }
        return json(statusJson())
    }

    private fun volume(body: String): Response {
        val obj = JSONObject(body)
        main.post {
            player.setVolume(obj.optInt("level", 50).coerceIn(0, 100) / 100f, obj.optBoolean("muted", false))
            broadcastStatus()
        }
        return json(statusJson())
    }

    fun statusJson(): JSONObject {
        val s = player.lastSnapshot
        return JSONObject()
            .put("state", s.state)
            .put("track", JSONObject()
                .put("title", s.title)
                .put("artist", s.artist)
                .put("url", s.url)
                .put("durationMs", s.durationMs)
                .put("positionMs", s.positionMs)
                .put("isLive", s.isLive))
            .put("volume", (s.volume * 100).toInt())
            .put("muted", s.muted)
            .put("quality", if (s.lossless) "lossless" else "low_latency")
            .put("latency_ms", s.latencyMs)
    }

    private fun authorized(session: IHTTPSession, block: () -> Response): Response {
        val header = session.headers["authorization"] ?: ""
        val expected = prefs.getString(KEY_TOKEN, null)
        return if (expected != null && header == "Bearer $expected") block()
        else error(Response.Status.UNAUTHORIZED, "Not paired.")
    }

    private fun readBody(session: IHTTPSession): String {
        val files = HashMap<String, String>()
        if (session.method == Method.POST) runCatching { session.parseBody(files) }
        return files["postData"] ?: ""
    }

    private fun json(obj: JSONObject) = newFixedLengthResponse(Response.Status.OK, "application/json", obj.toString())
    private fun error(status: Response.Status, msg: String) =
        newFixedLengthResponse(status, "application/json", JSONObject().put("error", msg).toString())

    internal fun register(s: BridgeSocket) {
        sockets.add(s)
        main.post { onPhoneCountChanged(sockets.size) }
    }

    internal fun unregister(s: BridgeSocket) {
        sockets.remove(s)
        main.post { onPhoneCountChanged(sockets.size) }
    }

    /** WebSocket is accepted only with a valid token in the handshake. */
    internal fun isTokenValid(handshake: IHTTPSession): Boolean {
        val expected = prefs.getString(KEY_TOKEN, null) ?: return false
        return handshake.headers["authorization"] == "Bearer $expected"
    }

    companion object {
        const val PORT = 8765
        private const val KEY_TOKEN = "token"
        private const val KEY_DEVICE = "device"

        fun newPin(): String = String.format("%04d", SecureRandom().nextInt(10000))
    }
}

class BridgeSocket(
    private val request: NanoHTTPD.IHTTPSession,
    private val server: BridgeServer
) : NanoWSD.WebSocket(request) {

    override fun onOpen() {
        if (!server.isTokenValid(request)) {
            close(WebSocketFrame.CloseCode.PolicyViolation, "Unauthorized", false)
            return
        }
        server.register(this)
        send(server.statusJson().toString())
    }

    override fun onClose(code: WebSocketFrame.CloseCode?, reason: String?, initiatedByRemote: Boolean) {
        server.unregister(this)
    }

    override fun onMessage(message: WebSocketFrame?) {
        // Phone sends control via REST; WebSocket is status-only for lowest-latency updates.
    }

    override fun onPong(pong: WebSocketFrame?) {}

    override fun onException(exception: java.io.IOException?) {
        server.unregister(this)
    }
}
