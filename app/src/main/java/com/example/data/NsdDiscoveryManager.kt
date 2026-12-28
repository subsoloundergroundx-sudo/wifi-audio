package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.model.DiscoveredTv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.util.ArrayDeque
import java.util.concurrent.Executors

/**
 * Discovers Android TV receivers advertising mDNS/NSD service type "_wifiaudio._tcp"
 * on the local Wi-Fi network.
 */
class NsdDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private val resolveExecutor = Executors.newSingleThreadExecutor()

    private var multicastLock: WifiManager.MulticastLock? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val activeCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()

    // Legacy NsdManager allows only one resolveService call at a time.
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var isResolving = false

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _discoveredTvs = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discoveredTvs: StateFlow<List<DiscoveredTv>> = _discoveredTvs.asStateFlow()

    private val _discoveryError = MutableStateFlow<String?>(null)
    val discoveryError: StateFlow<String?> = _discoveryError.asStateFlow()

    fun isConnectedToWifi(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun startDiscovery() {
        val manager = nsdManager ?: run {
            _discoveryError.value = "Network discovery is unavailable on this device."
            return
        }
        if (_isSearching.value) return

        _discoveryError.value = null
        _discoveredTvs.value = emptyList()
        resolveQueue.clear()
        isResolving = false

        acquireMulticastLock()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Start discovery failed: $errorCode")
                mainHandler.post {
                    _isSearching.value = false
                    _discoveryError.value = "Could not start Wi-Fi search (code $errorCode)."
                    releaseMulticastLock()
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Stop discovery failed: $errorCode")
            }

            override fun onDiscoveryStarted(serviceType: String) {
                mainHandler.post {
                    _isSearching.value = true
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                mainHandler.post {
                    _isSearching.value = false
                    releaseMulticastLock()
                }
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                // Match both "_wifiaudio._tcp" and "_wifiaudio._tcp." normalized by Android NSD.
                val type = serviceInfo.serviceType?.trimEnd('.') ?: return
                if (!type.equals(SERVICE_TYPE_NORMALIZED, ignoreCase = true)) return
                mainHandler.post {
                    resolveService(manager, serviceInfo)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val lostName = serviceInfo.serviceName ?: return
                mainHandler.post {
                    _discoveredTvs.value = _discoveredTvs.value.filterNot {
                        it.serviceName == lostName
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        activeCallbacks.remove(lostName)?.let { cb ->
                            runCatching { manager.unregisterServiceInfoCallback(cb) }
                        }
                    }
                }
            }
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE_NSD, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { err ->
            Log.e(TAG, "Failed to call discoverServices", err)
            discoveryListener = null
            _isSearching.value = false
            _discoveryError.value = err.message ?: "Unable to start wireless discovery."
            releaseMulticastLock()
        }
    }

    fun stopDiscovery() {
        val manager = nsdManager
        val listener = discoveryListener
        discoveryListener = null

        if (manager != null && listener != null) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activeCallbacks.values.forEach { cb ->
                runCatching { manager.unregisterServiceInfoCallback(cb) }
            }
            activeCallbacks.clear()
        }

        resolveQueue.clear()
        isResolving = false
        _isSearching.value = false
        releaseMulticastLock()
    }

    private fun resolveService(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val name = serviceInfo.serviceName ?: return
            if (activeCallbacks.containsKey(name)) return
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    activeCallbacks.remove(name)
                }

                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    val hostAddr = updated.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                        ?: updated.hostAddresses.firstOrNull()?.hostAddress
                        ?: return
                    val port = updated.port
                    if (port !in 1..65535) return
                    val friendly = extractFriendlyName(updated)
                    mainHandler.post {
                        upsertTv(
                            DiscoveredTv(
                                name = friendly,
                                host = hostAddr,
                                port = port,
                                serviceName = updated.serviceName ?: friendly
                            )
                        )
                    }
                }

                override fun onServiceLost() {
                    mainHandler.post {
                        _discoveredTvs.value = _discoveredTvs.value.filterNot {
                            it.serviceName == name
                        }
                    }
                }

                override fun onServiceInfoCallbackUnregistered() {
                    activeCallbacks.remove(name)
                }
            }
            activeCallbacks[name] = callback
            runCatching {
                manager.registerServiceInfoCallback(serviceInfo, resolveExecutor, callback)
            }.onFailure {
                activeCallbacks.remove(name)
            }
        } else {
            resolveQueue.addLast(serviceInfo)
            processNextLegacyResolve(manager)
        }
    }

    @Suppress("DEPRECATION")
    private fun processNextLegacyResolve(manager: NsdManager) {
        if (isResolving || resolveQueue.isEmpty()) return
        val next = resolveQueue.removeFirst()
        isResolving = true
        runCatching {
            manager.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    mainHandler.post {
                        isResolving = false
                        processNextLegacyResolve(manager)
                    }
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val hostAddr = resolved.host?.hostAddress
                    val port = resolved.port
                    mainHandler.post {
                        if (!hostAddr.isNullOrBlank() && port in 1..65535) {
                            val friendly = extractFriendlyName(resolved)
                            upsertTv(
                                DiscoveredTv(
                                    name = friendly,
                                    host = hostAddr,
                                    port = port,
                                    serviceName = resolved.serviceName ?: friendly
                                )
                            )
                        }
                        isResolving = false
                        processNextLegacyResolve(manager)
                    }
                }
            })
        }.onFailure {
            isResolving = false
            processNextLegacyResolve(manager)
        }
    }

    private fun extractFriendlyName(info: NsdServiceInfo): String {
        val attrName = info.attributes["name"]?.decodeToString()?.trim()
        if (!attrName.isNullOrBlank()) return attrName
        return info.serviceName?.trim().orEmpty().ifBlank { "Android TV" }
    }

    private fun upsertTv(tv: DiscoveredTv) {
        val current = _discoveredTvs.value.toMutableList()
        val index = current.indexOfFirst {
            it.serviceName == tv.serviceName || (it.host == tv.host && it.port == tv.port)
        }
        if (index >= 0) {
            current[index] = tv
        } else {
            current.add(tv)
        }
        _discoveredTvs.value = current.sortedBy { it.name.lowercase() }
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("wifi_audio_bridge_mdns")?.apply {
                    setReferenceCounted(false)
                }
            }
            multicastLock?.takeIf { !it.isHeld }?.acquire()
        }.onFailure { err ->
            Log.w(TAG, "Unable to acquire MulticastLock", err)
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            multicastLock?.takeIf { it.isHeld }?.release()
        }
    }

    fun shutdown() {
        stopDiscovery()
        resolveExecutor.shutdown()
    }

    companion object {
        private const val TAG = "NsdDiscoveryManager"
        const val SERVICE_TYPE_NSD = "_wifiaudio._tcp."
        const val SERVICE_TYPE_NORMALIZED = "_wifiaudio._tcp"
    }
}
