package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.PairedTv
import com.example.model.StreamItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.bridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wifi_audio_bridge_prefs"
)

/**
 * Stores paired TV info, last volume, user settings, and queue/recent streams locally via DataStore.
 */
class BridgePreferences(private val context: Context) {

    private object Keys {
        val PAIRED_NAME = stringPreferencesKey("paired_name")
        val PAIRED_HOST = stringPreferencesKey("paired_host")
        val PAIRED_PORT = intPreferencesKey("paired_port")
        val PAIRED_TOKEN = stringPreferencesKey("paired_token")
        val PAIRED_SERVICE = stringPreferencesKey("paired_service")

        val DEFAULT_PORT = intPreferencesKey("default_port")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUDIO_QUALITY_MODE = stringPreferencesKey("audio_quality_mode")
        val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
        val BATTERY_PROMPT_SHOWN = booleanPreferencesKey("battery_prompt_shown")

        val SLEEP_TIMER_TARGET_MS = androidx.datastore.preferences.core.longPreferencesKey("sleep_timer_target_ms")
        val SLEEP_TIMER_ARMED_SECONDS = androidx.datastore.preferences.core.longPreferencesKey("sleep_timer_armed_seconds")
        val SLEEP_TIMER_START_ON_PLAY = booleanPreferencesKey("sleep_timer_start_on_play")

        val LAST_VOLUME = intPreferencesKey("last_volume")
        val LAST_MUTED = booleanPreferencesKey("last_muted")
        val QUEUE_JSON = stringPreferencesKey("queue_json")
    }

    val pairedTvFlow: Flow<PairedTv?> = context.bridgeDataStore.data.map { prefs ->
        val host = prefs[Keys.PAIRED_HOST]
        val token = prefs[Keys.PAIRED_TOKEN]
        val port = prefs[Keys.PAIRED_PORT]
        val name = prefs[Keys.PAIRED_NAME]
        if (host.isNullOrBlank() || token.isNullOrBlank() || port == null || name.isNullOrBlank()) {
            null
        } else {
            PairedTv(
                name = name,
                host = host,
                port = port,
                token = token,
                serviceName = prefs[Keys.PAIRED_SERVICE] ?: name
            )
        }
    }

    val settingsFlow: Flow<AppSettings> = context.bridgeDataStore.data.map { prefs ->
        AppSettings(
            defaultPort = prefs[Keys.DEFAULT_PORT] ?: AppSettings.DEFAULT_RECEIVER_PORT,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            audioQualityMode = com.example.model.AudioQualityMode.fromWire(prefs[Keys.AUDIO_QUALITY_MODE]),
            notificationPromptShown = prefs[Keys.NOTIFICATION_PROMPT_SHOWN] ?: false,
            batteryPromptShown = prefs[Keys.BATTERY_PROMPT_SHOWN] ?: false
        )
    }

    val sleepTimerFlow: Flow<Triple<Long?, Long?, Boolean>> = context.bridgeDataStore.data.map { prefs ->
        val target = prefs[Keys.SLEEP_TIMER_TARGET_MS]?.takeIf { it > 0L }
        val armed = prefs[Keys.SLEEP_TIMER_ARMED_SECONDS]?.takeIf { it > 0L }
        val startOnPlay = prefs[Keys.SLEEP_TIMER_START_ON_PLAY] ?: false
        Triple(target, armed, startOnPlay)
    }

    val volumeFlow: Flow<Pair<Int, Boolean>> = context.bridgeDataStore.data.map { prefs ->
        (prefs[Keys.LAST_VOLUME] ?: 50) to (prefs[Keys.LAST_MUTED] ?: false)
    }

    val queueFlow: Flow<List<StreamItem>> = context.bridgeDataStore.data.map { prefs ->
        parseStreamList(prefs[Keys.QUEUE_JSON])
    }

    suspend fun savePairedTv(tv: PairedTv) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.PAIRED_NAME] = tv.name
            prefs[Keys.PAIRED_HOST] = tv.host
            prefs[Keys.PAIRED_PORT] = tv.port
            prefs[Keys.PAIRED_TOKEN] = tv.token
            prefs[Keys.PAIRED_SERVICE] = tv.serviceName
        }
    }

    suspend fun clearPairedTv() {
        context.bridgeDataStore.edit { prefs ->
            prefs.remove(Keys.PAIRED_NAME)
            prefs.remove(Keys.PAIRED_HOST)
            prefs.remove(Keys.PAIRED_PORT)
            prefs.remove(Keys.PAIRED_TOKEN)
            prefs.remove(Keys.PAIRED_SERVICE)
        }
    }

    suspend fun saveVolume(level: Int, muted: Boolean) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.LAST_VOLUME] = level.coerceIn(0, 100)
            prefs[Keys.LAST_MUTED] = muted
        }
    }

    suspend fun saveSleepTimer(targetEpochMs: Long?, armedSeconds: Long?, startOnPlay: Boolean) {
        context.bridgeDataStore.edit { prefs ->
            if (targetEpochMs != null && targetEpochMs > 0L) {
                prefs[Keys.SLEEP_TIMER_TARGET_MS] = targetEpochMs
            } else {
                prefs.remove(Keys.SLEEP_TIMER_TARGET_MS)
            }
            if (armedSeconds != null && armedSeconds > 0L) {
                prefs[Keys.SLEEP_TIMER_ARMED_SECONDS] = armedSeconds
            } else {
                prefs.remove(Keys.SLEEP_TIMER_ARMED_SECONDS)
            }
            prefs[Keys.SLEEP_TIMER_START_ON_PLAY] = startOnPlay
        }
    }

    suspend fun clearSleepTimer() {
        context.bridgeDataStore.edit { prefs ->
            prefs.remove(Keys.SLEEP_TIMER_TARGET_MS)
            prefs.remove(Keys.SLEEP_TIMER_ARMED_SECONDS)
        }
    }

    suspend fun updateSettings(
        defaultPort: Int? = null,
        autoReconnect: Boolean? = null,
        keepScreenOn: Boolean? = null,
        audioQualityMode: com.example.model.AudioQualityMode? = null,
        notificationPromptShown: Boolean? = null,
        batteryPromptShown: Boolean? = null
    ) {
        context.bridgeDataStore.edit { prefs ->
            defaultPort?.let { prefs[Keys.DEFAULT_PORT] = it.coerceIn(1, 65535) }
            autoReconnect?.let { prefs[Keys.AUTO_RECONNECT] = it }
            keepScreenOn?.let { prefs[Keys.KEEP_SCREEN_ON] = it }
            audioQualityMode?.let { prefs[Keys.AUDIO_QUALITY_MODE] = it.wireValue }
            notificationPromptShown?.let { prefs[Keys.NOTIFICATION_PROMPT_SHOWN] = it }
            batteryPromptShown?.let { prefs[Keys.BATTERY_PROMPT_SHOWN] = it }
        }
    }

    suspend fun saveQueue(items: List<StreamItem>) {
        val capped = items.take(MAX_QUEUE_ITEMS)
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.QUEUE_JSON] = encodeStreamList(capped)
        }
    }

    suspend fun clearQueue() {
        context.bridgeDataStore.edit { prefs ->
            prefs.remove(Keys.QUEUE_JSON)
        }
    }

    private fun parseStreamList(json: String?): List<StreamItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isBlank()) continue
                    add(
                        StreamItem(
                            id = obj.optString("id").ifBlank { url },
                            title = obj.optString("title").ifBlank { url },
                            subtitle = obj.optString("subtitle"),
                            url = url,
                            isLive = obj.optBoolean("isLive", true),
                            addedAtMs = obj.optLong("addedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStreamList(items: List<StreamItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("url", item.url)
                    put("isLive", item.isLive)
                    put("addedAtMs", item.addedAtMs)
                }
            )
        }
        return array.toString()
    }

    companion object {
        private const val MAX_QUEUE_ITEMS = 30
    }
}
