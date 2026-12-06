package com.auralys.player.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(
    val timeMs: Long,
    val text: String
)

object OnlineMusicService {
    // Daftar instance Invidious & Piped publik yang mendukung API pencarian & audio stream
    private val invidiousInstances = listOf(
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de",
        "https://iv.ggtyler.dev",
        "https://invidious.privacyredirect.com"
    )

    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://api.piped.private.coffee",
        "https://pipedapi.adminforge.de"
    )

    suspend fun searchYouTubeMusic(query: String): List<AudioTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")

        // 1. Coba cari lewat Invidious API (lebih stabil untuk pencarian lagu/video)
        for (baseUrl in invidiousInstances) {
            try {
                val url = URL("$baseUrl/api/v1/search?q=$encoded&type=video")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                    val results = mutableListOf<AudioTrack>()
                    for (i in 0 until arr.length().coerceAtMost(20)) {
                        val item = arr.getJSONObject(i)
                        val videoId = item.optString("videoId", "")
                        if (videoId.isNotEmpty()) {
                            val title = item.optString("title", "Unknown")
                            val author = item.optString("author", "YouTube Music")
                            val lengthSec = item.optLong("lengthSeconds", 180L)
                            results.add(
                                AudioTrack(
                                    id = videoId.hashCode().toLong(),
                                    title = title,
                                    artist = author,
                                    duration = lengthSec * 1000L,
                                    uri = Uri.EMPTY,
                                    isOnline = true,
                                    streamId = videoId
                                )
                            )
                        }
                    }
                    if (results.isNotEmpty()) return@withContext results
                }
            } catch (_: Exception) {
            }
        }

        // 2. Cadangan: Piped API
        for (baseUrl in pipedInstances) {
            try {
                val url = URL("$baseUrl/search?q=$encoded&filter=all")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val items = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("items") ?: JSONArray()
                    val results = mutableListOf<AudioTrack>()
                    for (i in 0 until items.length().coerceAtMost(20)) {
                        val item = items.getJSONObject(i)
                        val videoId = item.optString("url").substringAfter("v=", "")
                        if (videoId.isNotEmpty()) {
                            results.add(
                                AudioTrack(
                                    id = videoId.hashCode().toLong(),
                                    title = item.optString("title", "Unknown"),
                                    artist = item.optString("uploaderName", "YouTube Music"),
                                    duration = item.optLong("duration", 180L) * 1000L,
                                    uri = Uri.EMPTY,
                                    isOnline = true,
                                    streamId = videoId
                                )
                            )
                        }
                    }
                    if (results.isNotEmpty()) return@withContext results
                }
            } catch (_: Exception) {
            }
        }

        emptyList()
    }

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        // 1. Coba ambil stream audio dari Invidious
        for (baseUrl in invidiousInstances) {
            try {
                val url = URL("$baseUrl/api/v1/videos/$videoId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                    val adaptive = obj.optJSONArray("adaptiveFormats") ?: continue
                    var bestUrl: String? = null
                    var bestBitrate = -1
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.getJSONObject(i)
                        val type = fmt.optString("type", "")
                        if (type.startsWith("audio/")) {
                            val bitrate = fmt.optInt("bitrate", 0)
                            val streamUrl = fmt.optString("url", "")
                            if (streamUrl.isNotEmpty() && bitrate > bestBitrate) {
                                bestBitrate = bitrate
                                bestUrl = streamUrl
                            }
                        }
                    }
                    if (bestUrl != null) return@withContext bestUrl
                }
            } catch (_: Exception) {
            }
        }

        // 2. Cadangan: ambil stream audio dari Piped
        for (baseUrl in pipedInstances) {
            try {
                val url = URL("$baseUrl/streams/$videoId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val audioStreams = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("audioStreams") ?: continue
                    var bestUrl: String? = null
                    var bestBitrate = -1
                    for (i in 0 until audioStreams.length()) {
                        val stream = audioStreams.getJSONObject(i)
                        val bitrate = stream.optInt("bitrate", 0)
                        val streamUrl = stream.optString("url", "")
                        if (streamUrl.isNotEmpty() && bitrate > bestBitrate) {
                            bestBitrate = bitrate
                            bestUrl = streamUrl
                        }
                    }
                    if (bestUrl != null) return@withContext bestUrl
                }
            } catch (_: Exception) {
            }
        }
        null
    }

    suspend fun downloadForOffline(context: Context, track: AudioTrack): File? = withContext(Dispatchers.IO) {
        val videoId = track.streamId ?: return@withContext null
        val streamUrl = resolveAudioStreamUrl(videoId) ?: return@withContext null
        try {
            val offlineDir = File(context.filesDir, "offline_audio").apply { mkdirs() }
            val safeTitle = track.title.replace(Regex("[^a-zA-Z0-9\\s-]"), "").take(40).trim()
            val safeArtist = track.artist.replace(Regex("[^a-zA-Z0-9\\s-]"), "").take(30).trim()
            val outFile = File(offlineDir, "${safeTitle}___${safeArtist}.m4a")

            val conn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
            }
            conn.inputStream.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchSyncedLyrics(title: String, artist: String): List<LyricLine> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.replace(Regex("\\(.*?\\)|\\[.*?]"), "").trim()
            val q = URLEncoder.encode("$cleanTitle $artist", "UTF-8")
            val url = URL("https://lrclib.net/api/search?q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "AuralysPlayer/4.2")
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val synced = obj.optString("syncedLyrics", "")
                    if (synced.isNotBlank() && synced != "null") {
                        return@withContext parseLrc(synced)
                    }
                }
            }
        } catch (_: Exception) {
        }
        emptyList()
    }

    private fun parseLrc(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val regex = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})](.*)")
        lrcContent.lines().forEach { line ->
            val match = regex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val msPart = match.groupValues[3]
                val ms = if (msPart.length == 2) (msPart.toLongOrNull() ?: 0L) * 10L else (msPart.toLongOrNull() ?: 0L)
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(min * 60_000L + sec * 1_000L + ms, text))
                }
            }
        }
        return lines.sortedBy { it.timeMs }
    }
}
