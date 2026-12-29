package com.wifiaudio.tv

import android.app.Activity
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * TV receiver screen: shows the pairing PIN, the connected phone, and advertises
 * the service so phones on the same Wi-Fi can find this TV (_wifiaudio._tcp).
 */
/** Process-wide holder so the HTTP server is bound to the port only once. */
object BridgeHolder {
    var server: BridgeServer? = null
    var player: BridgePlayer? = null
    var audio: AudioReceiver? = null
    var startError: String? = null
}

class MainActivity : Activity() {

    private lateinit var player: BridgePlayer
    private lateinit var server: BridgeServer
    private lateinit var pinView: TextView
    private lateinit var statusView: TextView
    private lateinit var phonesView: TextView
    private lateinit var unpairButton: Button
    private var nsd: NsdManager? = null
    private var registration: NsdManager.RegistrationListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Reuse the server if the activity is recreated, so the port is bound only once.
        val existing = BridgeHolder.server
        val firstStart = existing == null
        if (existing != null) {
            server = existing
            player = BridgeHolder.player!!
        } else {
            player = BridgePlayer(applicationContext)
            server = BridgeServer(applicationContext, BridgeServer.PORT, player) { count ->
                render(count)
            }
            BridgeHolder.server = server
            BridgeHolder.player = player
            BridgeHolder.audio = AudioReceiver(AudioReceiver.AUDIO_PORT).also { it.start() }
            runCatching { server.start(SOCKET_TIMEOUT_MS) }
                .onFailure { BridgeHolder.startError = it.message ?: it.toString() }
        }
        buildUi()
        render(0)
        BridgeHolder.startError?.let { statusView.text = "Could not start server: $it" }
        if (firstStart) advertise()
    }

    // The server and player live for the whole app process, so onDestroy does not stop them.
    override fun onDestroy() {
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Remote OK on the PIN refreshes the code while nothing is paired.
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER && !server.isPaired()) {
            pinView.text = BridgeServer.newPin().also { server.pin = it }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun render(phones: Int) {
        runOnUiThread {
            if (server.isPaired()) {
                statusView.text = "Paired with ${server.pairedDeviceName() ?: "phone"}"
                pinView.visibility = View.GONE
                unpairButton.visibility = View.VISIBLE
            } else {
                statusView.text = "Not paired"
                pinView.text = server.pin
                pinView.visibility = View.VISIBLE
                unpairButton.visibility = View.GONE
            }
            phonesView.text = if (phones == 0) "No phone connected" else "$phones phone(s) connected"
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF000000.toInt())
            setPadding(64, 64, 64, 64)
        }
        val title = text("Wi-Fi Audio", 36f, 0xFFFFFFFF.toInt())
        statusView = text("", 24f, 0xFF9AA0A6.toInt())
        pinView = text("", 96f, 0xFF34D399.toInt())
        phonesView = text("", 22f, 0xFF9AA0A6.toInt())
        val hint = text("Open Wi-Fi Audio on your phone and pair with the code above.", 20f, 0xFF6B7280.toInt())
        unpairButton = Button(this).apply {
            text = "Unpair"
            setOnClickListener {
                runCatching { server.unpairFromUi() }
                render(0)
            }
        }
        root.addView(title)
        root.addView(statusView)
        root.addView(pinView)
        root.addView(phonesView)
        root.addView(hint)
        root.addView(unpairButton)
        setContentView(root)
    }

    private fun text(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(0, 16, 0, 16)
    }

    private fun advertise() {
        nsd = getSystemService(NSD_SERVICE) as NsdManager
        val info = NsdServiceInfo().apply {
            serviceName = "Wi-Fi Audio TV"
            serviceType = "_wifiaudio._tcp"
            port = BridgeServer.PORT
        }
        registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                runOnUiThread { statusView.text = "Discovery unavailable (code $errorCode)" }
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
    }

    companion object {
        private const val SOCKET_TIMEOUT_MS = 5000
    }
}
