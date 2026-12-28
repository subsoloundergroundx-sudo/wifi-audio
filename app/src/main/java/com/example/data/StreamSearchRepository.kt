package com.example.data

import com.example.model.AudioQualityMode
import com.example.model.StreamItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Searches real public internet radio streams via the keyless Radio Browser API,
 * preferring FLAC/uncompressed sources in Lossless mode and compressed streams in Low Latency mode.
 */
class StreamSearchRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val endpoints = listOf(
        "https://de1.api.radio-browser.info/json/stations/search",
        "https://nl1.api.radio-browser.info/json/stations/search"
    )

    suspend fun searchStations(
        query: String,
        qualityMode: AudioQualityMode = AudioQualityMode.LOW_LATENCY
    ): Result<List<StreamItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        var lastError: Throwable? = null
        for (base in endpoints) {
            val url = base.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("name", trimmed)
                ?.addQueryParameter("limit", "20")
                ?.addQueryParameter("hidebroken", "true")
                ?.addQueryParameter("order", "votes")
                ?.addQueryParameter("reverse", "true")
                ?.build() ?: continue

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "WiFiAudioBridge/1.0 (Android)")
                .get()
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IOException("Search returned ${response.code}")
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    val array = JSONArray(body)
                    val scored = buildList {
                        for (i in 0 until array.length()) {
                            val obj = array.optJSONObject(i) ?: continue
                            val streamUrl = obj.optString("url_resolved")
                                .ifBlank { obj.optString("url") }
                                .trim()
                            if (!isValidStreamUrl(streamUrl)) continue
                            val name = obj.optString("name").trim().ifBlank { "Radio Stream" }
                            val country = obj.optString("country").trim()
                            val bitrate = obj.optInt("bitrate", 0)
                            val codec = obj.optString("codec").trim().uppercase()
                            val subtitle = buildList {
                                if (country.isNotBlank()) add(country)
                                if (codec.isNotBlank()) add(codec)
                                if (bitrate > 0) add("${bitrate} kbps")
                            }.joinToString(" · ").ifBlank { "Internet radio" }

                            val rank = scoreForQuality(codec, bitrate, streamUrl, qualityMode)
                            add(
                                rank to StreamItem(
                                    id = obj.optString("stationuuid").ifBlank { streamUrl },
                                    title = name,
                                    subtitle = subtitle,
                                    url = streamUrl,
                                    isLive = true
                                )
                            )
                        }
                    }
                    return@withContext Result.success(
                        scored.sortedByDescending { it.first }.map { it.second }
                    )
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IOException("Unable to search streams right now."))
    }

    private fun scoreForQuality(
        codec: String,
        bitrate: Int,
        url: String,
        mode: AudioQualityMode
    ): Int {
        val isLossless = codec.contains("FLAC") || codec.contains("WAV") ||
            codec.contains("PCM") || codec.contains("ALAC") ||
            url.lowercase().let { it.endsWith(".flac") || it.endsWith(".wav") }
        return when (mode) {
            AudioQualityMode.LOSSLESS -> {
                val codecScore = if (isLossless) 10_000 else 0
                codecScore + bitrate.coerceIn(0, 2000)
            }
            AudioQualityMode.LOW_LATENCY -> {
                val compressedScore = if (!isLossless) 5_000 else 0
                val lowBitrateBonus = when {
                    bitrate in 64..160 -> 300
                    bitrate in 1..63 -> 200
                    bitrate > 160 -> 50
                    else -> 100
                }
                compressedScore + lowBitrateBonus
            }
        }
    }

    companion object {
        private val ALLOWED_SCHEMES = setOf("http", "https", "rtsp", "mms")

        fun isValidStreamUrl(input: String): Boolean {
            val trimmed = input.trim()
            if (trimmed.isBlank()) return false
            return runCatching {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase() ?: return false
                scheme in ALLOWED_SCHEMES && !uri.host.isNullOrBlank()
            }.getOrDefault(false)
        }

        fun buildTitleFromUrl(url: String): String = runCatching {
            val uri = URI(url.trim())
            val segment = uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            val cleanSegment = segment?.substringBefore('?')
                ?.replace('-', ' ')
                ?.replace('_', ' ')
                ?.takeIf { it.length >= 2 }
            cleanSegment ?: uri.host.orEmpty().ifBlank { url }
        }.getOrDefault(url)

        fun buildHostFromUrl(url: String): String = runCatching {
            URI(url.trim()).host.orEmpty().ifBlank { "Direct stream" }
        }.getOrDefault("Direct stream")
    }
}
