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

        // 1. Cari lewat Invidious API
        for (baseUrl in invidiousInstances) {
            try {
                val url = URL("$baseUrl/api/v1/search?q=$encoded&type=video")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                    val results = mutableListOf<AudioTrack>()
                    for (i in 0 until arr.length().coerceAtMost(20)) {
                        val item = arr.getJSONObject(i)
                        val videoId = item.optString("videoId", "")
                        if (videoId.isNotEmpty()) {
                            results.add(
                                AudioTrack(
                                    id = videoId.hashCode().toLong(),
                                    title = item.optString("title", "Unknown"),
                                    artist = item.optString("author", "YouTube Music"),
                                    duration = item.optLong("lengthSeconds", 180L) * 1000L,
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
                    connectTimeout = 5000
                    readTimeout = 5000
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
        // METODE 1 (Paling Cepat & Stabil): InnerTube Android Client API langsung dari HP pengguna
        val androidClients = listOf(
            Triple("ANDROID_MUSIC", "7.11.50", "com.google.android.apps.youtube.music/7.11.50 (Linux; U; Android 13) gzip"),
            Triple("ANDROID", "19.29.37", "com.google.android.youtube/19.29.37 (Linux; U; Android 13) gzip"),
            Triple("IOS", "19.29.1", "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)")
        )

        for ((clientName, clientVersion, userAgent) in androidClients) {
            try {
                val url = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", userAgent)
                }

                val payload = JSONObject().apply {
                    put("videoId", videoId)
                    put("context", JSONObject().apply {
                        put("client", JSONObject().apply {
                            put("clientName", clientName)
                            put("clientVersion", clientVersion)
                            put("hl", "id")
                            put("gl", "ID")
                        })
                    })
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().readText())
                    val streamingData = root.optJSONObject("streamingData") ?: continue
                    val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()

                    var bestAudioUrl: String? = null
                    var bestBitrate = -1
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.getJSONObject(i)
                        val mime = fmt.optString("mimeType", "")
                        val directUrl = fmt.optString("url", "")
                        if (mime.startsWith("audio/") && directUrl.isNotEmpty()) {
                            val bitrate = fmt.optInt("bitrate", 0)
                            if (bitrate > bestBitrate) {
                                bestBitrate = bitrate
                                bestAudioUrl = directUrl
                            }
                        }
                    }
                    if (bestAudioUrl != null) return@withContext bestAudioUrl
                }
            } catch (_: Exception) {
            }
        }

        // METODE 2 (Cadangan): Invidious proxy stream
        for (baseUrl in invidiousInstances) {
            try {
                val url = URL("$baseUrl/api/v1/videos/$videoId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/4.2")
                }
                if (conn.responseCode == 200) {
                    val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                    val adaptive = obj.optJSONArray("adaptiveFormats") ?: continue
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.getJSONObject(i)
                        if (fmt.optString("type", "").startsWith("audio/")) {
                            val streamUrl = fmt.optString("url", "")
                            if (streamUrl.isNotEmpty()) return@withContext streamUrl
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // METODE 3 (Cadangan Terakhir): Piped stream
        for (baseUrl in pipedInstances) {
            try {
                val url = URL("$baseUrl/streams/$videoId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode == 200) {
                    val audioStreams = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("audioStreams") ?: continue
                    for (i in 0 until audioStreams.length()) {
                        val streamUrl = audioStreams.getJSONObject(i).optString("url", "")
                        if (streamUrl.isNotEmpty()) return@withContext streamUrl
                    }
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
                setRequestProperty("User-Agent", "com.google.android.apps.youtube.music/7.11.50 (Linux; U; Android 13) gzip")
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
            val cleanTitle = title.replace(Regex("\\(.*?\\)|\\[.*?]|Official.*|Video.*|Lirik.*", RegexOption.IGNORE_CASE), "").trim()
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
