package com.xiger78.freetv

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

enum class MediaKind { TV, RADIO }

data class Country(
    val code: String,
    val label: String,
    val flag: String
)

val supportedCountries = listOf(
    Country("US", "미국", "🇺🇸"),
    Country("JP", "일본", "🇯🇵"),
    Country("KR", "한국", "🇰🇷"),
    Country("CN", "중국", "🇨🇳"),
    Country("KP", "북한", "🇰🇵")
)

data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val countryCode: String,
    val kind: MediaKind,
    val logo: String? = null,
    val quality: String? = null,
    val available: Boolean = true
)

data class SportsEvent(
    val id: String,
    val title: String,
    val date: String,
    val status: String,
    val detailUrl: String?
)

class AppPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("free_tv_preferences", Context.MODE_PRIVATE)

    var sourceUrl: String
        get() = preferences.getString(KEY_SOURCE, DEFAULT_SOURCE) ?: DEFAULT_SOURCE
        set(value) = preferences.edit().putString(KEY_SOURCE, value).apply()

    var subtitlesEnabled: Boolean
        get() = preferences.getBoolean(KEY_SUBTITLES, true)
        set(value) = preferences.edit().putBoolean(KEY_SUBTITLES, value).apply()

    fun isCountryVisible(kind: MediaKind, code: String): Boolean =
        preferences.getBoolean("visible_${kind.name}_$code", true)

    fun setCountryVisible(kind: MediaKind, code: String, visible: Boolean) {
        preferences.edit().putBoolean("visible_${kind.name}_$code", visible).apply()
    }

    fun isChannelVisible(channel: Channel): Boolean =
        preferences.getBoolean("channel_${channel.kind.name}_${channel.id}", true)

    fun setChannelVisible(channel: Channel, visible: Boolean) {
        preferences.edit().putBoolean("channel_${channel.kind.name}_${channel.id}", visible).apply()
    }

    companion object {
        const val DEFAULT_SOURCE = "https://iptv-org.github.io/api/streams.json"
        private const val KEY_SOURCE = "m3u_source"
        private const val KEY_SUBTITLES = "subtitles"
    }
}

class ChannelRepository(private val context: Context) {
    private val preferences = AppPreferences(context)
    private val cacheFile = File(context.filesDir, "streams.json")

    suspend fun refreshTv(): Int = withContext(Dispatchers.IO) {
        val text = request(preferences.sourceUrl)
        cacheFile.writeText(text)
        if (text.trimStart().startsWith("[")) JSONArray(text).length()
        else text.lineSequence().count { it.startsWith("#EXTINF", ignoreCase = true) }
    }

    suspend fun tvChannels(countryCode: String): List<Channel> = withContext(Dispatchers.IO) {
        val text = if (cacheFile.exists()) cacheFile.readText() else {
            request(preferences.sourceUrl).also { cacheFile.writeText(it) }
        }
        parseTv(text, countryCode)
    }

    suspend fun radioChannels(countryCode: String): List<Channel> = withContext(Dispatchers.IO) {
        val endpoint = "https://de1.api.radio-browser.info/json/stations/search" +
            "?countrycode=$countryCode&hidebroken=true&order=votes&reverse=true&limit=200"
        val array = JSONArray(request(endpoint))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val streamUrl = item.optString("url_resolved").ifBlank { item.optString("url") }
                if (streamUrl.isBlank()) continue
                add(
                    Channel(
                        id = item.optString("stationuuid", streamUrl),
                        name = item.optString("name", "Radio"),
                        url = streamUrl,
                        countryCode = countryCode,
                        kind = MediaKind.RADIO,
                        logo = item.optString("favicon").takeIf { it.isNotBlank() },
                        quality = item.optInt("bitrate").takeIf { it > 0 }?.let { "${it}kbps" }
                    )
                )
            }
        }.distinctBy { it.url }
    }

    suspend fun sportsEvents(baseball: Boolean): List<SportsEvent> = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now()
        val start = now.minusDays(30).toLocalDate().toString().replace("-", "")
        val end = now.plusDays(30).toLocalDate().toString().replace("-", "")
        val sportPath = if (baseball) "baseball/kbo" else "soccer/kor.1"
        val endpoint = "https://site.api.espn.com/apis/site/v2/sports/$sportPath/scoreboard?dates=$start-$end&limit=100"
        val events = JSONObject(request(endpoint)).optJSONArray("events") ?: JSONArray()
        buildList {
            for (index in 0 until events.length()) {
                val event = events.getJSONObject(index)
                val competition = event.optJSONArray("competitions")?.optJSONObject(0)
                val status = competition?.optJSONObject("status")
                    ?.optJSONObject("type")?.optString("description").orEmpty()
                add(
                    SportsEvent(
                        id = event.optString("id"),
                        title = event.optString("name", event.optString("shortName")),
                        date = event.optString("date").replace("T", " ").take(16),
                        status = status,
                        detailUrl = event.optJSONArray("links")?.optJSONObject(0)?.optString("href")
                    )
                )
            }
        }
    }

    private fun parseTv(text: String, countryCode: String): List<Channel> {
        if (!text.trimStart().startsWith("[")) return parseM3u(text, countryCode)
        val array = JSONArray(text)
        val suffix = ".${countryCode.lowercase()}"
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val channelId = item.optString("channel")
                if (!channelId.lowercase().endsWith(suffix)) continue
                val streamUrl = item.optString("url")
                if (streamUrl.isBlank()) continue
                add(
                    Channel(
                        id = channelId.ifBlank { streamUrl },
                        name = item.optString("title").ifBlank {
                            channelId.substringBeforeLast(".").replace("_", " ")
                        },
                        url = streamUrl,
                        countryCode = countryCode,
                        kind = MediaKind.TV,
                        quality = item.optString("quality").takeIf { it.isNotBlank() },
                        available = !item.optString("label").contains("offline", ignoreCase = true)
                    )
                )
            }
        }.distinctBy { it.url }
    }

    private fun parseM3u(text: String, countryCode: String): List<Channel> {
        val country = supportedCountries.first { it.code == countryCode }
        val aliases = listOf(country.code, country.label) + when (countryCode) {
            "US" -> listOf("USA", "United States", "America")
            "JP" -> listOf("Japan")
            "KR" -> listOf("Korea", "South Korea")
            "CN" -> listOf("China")
            "KP" -> listOf("North Korea", "DPRK")
            else -> emptyList()
        }
        val result = mutableListOf<Channel>()
        var metadata: String? = null
        text.lineSequence().map(String::trim).forEach { line ->
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> metadata = line
                line.isNotBlank() && !line.startsWith("#") && metadata != null -> {
                    val info = metadata.orEmpty()
                    val matchesCountry = aliases.any {
                        info.contains("group-title=\"$it", ignoreCase = true) ||
                            info.contains("country=\"$it\"", ignoreCase = true) ||
                            info.contains("[$it]", ignoreCase = true)
                    }
                    if (matchesCountry) {
                        val name = info.substringAfterLast(",").ifBlank { "TV" }
                        val id = Regex("""tvg-id="([^"]+)"""").find(info)?.groupValues?.get(1)
                            ?: "$countryCode:${line.hashCode()}"
                        result += Channel(
                            id = id,
                            name = name,
                            url = line,
                            countryCode = countryCode,
                            kind = MediaKind.TV
                        )
                    }
                    metadata = null
                }
            }
        }
        return result.distinctBy { it.url }
    }

    private fun request(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "freeTV/1.0 (github.com/xiger787/freeTV)")
        connection.setRequestProperty("Accept", "application/json, audio/x-mpegurl, */*")
        try {
            if (connection.responseCode !in 200..299) {
                error("서버 응답 오류: ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

class PlaylistRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = try {
        ChannelRepository(applicationContext).refreshTv()
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }

    companion object {
        private const val UNIQUE_NAME = "daily_playlist_refresh"

        fun schedule(context: Context) {
            val now = ZonedDateTime.now()
            var next = now.withHour(6).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val request = PeriodicWorkRequestBuilder<PlaylistRefreshWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}

class FreeTvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PlaylistRefreshWorker.schedule(this)
    }
}
