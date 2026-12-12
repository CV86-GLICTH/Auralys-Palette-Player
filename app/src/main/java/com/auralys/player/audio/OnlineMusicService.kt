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

data class LyricFetchResult(
    val lines: List<EnhancedLyricLine>,
    val sourceName: String
)

object OnlineMusicService {
    private val invidiousInstances = listOf(
        "https://inv.thepixora.com",
        "https://invidious.tiekoetter.com",
        "https://yt.chocolatemoo53.com",
        "https://inv.nadeko.net",
        "https://invidious.nerdvpn.de"
    )

    private val pipedInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://api.piped.private.coffee",
        "https://pipedapi.adminforge.de"
    )

    suspend fun searchYouTubeMusic(query: String): List<AudioTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")

        for (baseUrl in invidiousInstances) {
            try {
                val url = URL("$baseUrl/api/v1/search?q=$encoded&type=video")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/5.0")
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

        for (baseUrl in pipedInstances) {
            try {
                val url = URL("$baseUrl/search?q=$encoded&filter=all")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/5.0")
                }
                if (conn.responseCode == 200) {
                    val items = JSONObject(conn.inputStream.bufferedReader().readText())
                        .optJSONArray("items") ?: JSONArray()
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
        // METODE 1: InnerTube (prioritaskan ANDROID_VR & cek adaptiveFormats + formats)
        val clients = listOf(
            Triple(
                "ANDROID_VR",
                "1.60.19",
                "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            ),
            Triple(
                "ANDROID_MUSIC",
                "7.11.50",
                "com.google.android.apps.youtube.music/7.11.50 (Linux; U; Android 13) gzip"
            ),
            Triple(
                "ANDROID",
                "20.10.38",
                "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
            ),
            Triple(
                "IOS",
                "19.29.1",
                "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
            )
        )

        for ((clientName, clientVersion, userAgent) in clients) {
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
                            if (clientName.startsWith("ANDROID")) {
                                put("androidSdkVersion", 33)
                            }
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

                    // Fallback ke formats (mis. itag 18 MP4+AAC yang sering lolos tanpa PO Token)
                    val formats = streamingData.optJSONArray("formats") ?: JSONArray()
                    for (i in 0 until formats.length()) {
                        val fmt = formats.getJSONObject(i)
                        val directUrl = fmt.optString("url", "")
                        if (directUrl.isNotEmpty()) return@withContext directUrl
                    }
                }
            } catch (_: Exception) {
            }
        }

        // METODE 2: Invidious instances bawaan + dinamis dari api.invidious.io
        val dynamicInvidious = (invidiousInstances + fetchLiveInvidiousInstances()).distinct()
        for (baseUrl in dynamicInvidious) {
            fetchFromInvidiousVideo(baseUrl, videoId)?.let { return@withContext it }
        }

        // METODE 3: Piped instances
        for (baseUrl in pipedInstances) {
            try {
                val url = URL("$baseUrl/streams/$videoId")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode == 200) {
                    val audioStreams = JSONObject(conn.inputStream.bufferedReader().readText())
                        .optJSONArray("audioStreams") ?: continue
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

    private fun fetchFromInvidiousVideo(baseUrl: String, videoId: String): String? {
        return try {
            val url = URL("$baseUrl/api/v1/videos/$videoId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile) Auralys/5.0")
            }
            if (conn.responseCode != 200) return null

            val obj = JSONObject(conn.inputStream.bufferedReader().readText())

            val adaptive = obj.optJSONArray("adaptiveFormats") ?: JSONArray()
            for (i in 0 until adaptive.length()) {
                val fmt = adaptive.getJSONObject(i)
                if (fmt.optString("type", "").startsWith("audio/")) {
                    val rawUrl = fmt.optString("url", "")
                    if (rawUrl.isNotEmpty()) {
                        return if (rawUrl.startsWith("/")) "$baseUrl$rawUrl" else rawUrl
                    }
                }
            }

            val formatStreams = obj.optJSONArray("formatStreams") ?: JSONArray()
            for (i in 0 until formatStreams.length()) {
                val rawUrl = formatStreams.getJSONObject(i).optString("url", "")
                if (rawUrl.isNotEmpty()) {
                    return if (rawUrl.startsWith("/")) "$baseUrl$rawUrl" else rawUrl
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchLiveInvidiousInstances(): List<String> {
        return try {
            val url = URL("https://api.invidious.io/instances.json?sort_by=api")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "AuralysPlayer/5.0")
            }
            if (conn.responseCode != 200) return emptyList()

            val arr = JSONArray(conn.inputStream.bufferedReader().readText())
            val urls = mutableListOf<String>()
            for (i in 0 until arr.length().coerceAtMost(8)) {
                val pair = arr.optJSONArray(i) ?: continue
                val info = pair.optJSONObject(1) ?: continue
                if (info.optBoolean("api", false)) {
                    val uri = info.optString("uri", "")
                    if (uri.startsWith("https://")) urls.add(uri.trimEnd('/'))
                }
            }
            urls
        } catch (_: Exception) {
            emptyList()
        }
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

    suspend fun fetchEnhancedLyrics(
        title: String,
        artist: String,
        durationMs: Long = 240_000L,
        preferredSource: String? = null
    ): LyricFetchResult = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQueryText(title)
        val cleanArtist = cleanQueryText(artist)
        val safeDuration = durationMs.coerceAtLeast(60_000L)

        if (preferredSource.equals("NetEase", ignoreCase = true)) {
            fetchFromNetEase(cleanTitle, cleanArtist, safeDuration)?.let { return@withContext it }
        }

        if (preferredSource == null || preferredSource.equals("LRCLIB", ignoreCase = true)) {
            fetchFromLrcLibExact(cleanTitle, cleanArtist, safeDuration)?.let { return@withContext it }
            fetchFromLrcLibSearch(cleanTitle, cleanArtist, safeDuration)?.let { return@withContext it }
        }

        fetchFromNetEase(cleanTitle, cleanArtist, safeDuration)?.let { return@withContext it }
        fetchPlainFromLrcLib(cleanTitle, cleanArtist, safeDuration)?.let { return@withContext it }

        LyricFetchResult(emptyList(), "")
    }

    suspend fun fetchSyncedLyrics(title: String, artist: String): List<LyricLine> {
        val result = fetchEnhancedLyrics(title, artist)
        return result.lines.map { LyricLine(it.timeMs, it.text) }
    }

    private fun fetchFromLrcLibExact(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricFetchResult? {
        return try {
            val t = URLEncoder.encode(title, "UTF-8")
            val a = URLEncoder.encode(artist, "UTF-8")
            val durSec = (durationMs / 1000L).coerceAtLeast(1L)
            val url = URL("https://lrclib.net/api/get?track_name=$t&artist_name=$a&duration=$durSec")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "AuralysPlayer/5.0")
            }
            if (conn.responseCode == 200) {
                val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                val synced = obj.optString("syncedLyrics", "")
                if (synced.isNotBlank() && synced != "null") {
                    val parsed = EnhancedLrcParser.parse(synced, durationMs)
                    if (parsed.isNotEmpty()) return LyricFetchResult(parsed, "LRCLIB")
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLrcLibSearch(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricFetchResult? {
        return try {
            val q = URLEncoder.encode("$title $artist", "UTF-8")
            val url = URL("https://lrclib.net/api/search?q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "AuralysPlayer/5.0")
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val synced = obj.optString("syncedLyrics", "")
                    if (synced.isNotBlank() && synced != "null") {
                        val parsed = EnhancedLrcParser.parse(synced, durationMs)
                        if (parsed.isNotEmpty()) return LyricFetchResult(parsed, "LRCLIB")
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchPlainFromLrcLib(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricFetchResult? {
        return try {
            val q = URLEncoder.encode("$title $artist", "UTF-8")
            val url = URL("https://lrclib.net/api/search?q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "AuralysPlayer/5.0")
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val plain = obj.optString("plainLyrics", "")
                    if (plain.isNotBlank() && plain != "null") {
                        val rawLines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (rawLines.isNotEmpty()) {
                            val stepMs = (durationMs / rawLines.size).coerceAtLeast(1500L)
                            val timed = rawLines.mapIndexed { idx, line -> (idx * stepMs) to line }
                            return LyricFetchResult(
                                lines = EnhancedLrcParser.fromPlainLines(timed, durationMs),
                                sourceName = "LRCLIB (Teks)"
                            )
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromNetEase(
        title: String,
        artist: String,
        durationMs: Long
    ): LyricFetchResult? {
        return try {
            val q = URLEncoder.encode("$title $artist", "UTF-8")
            val searchUrl = URL("https://music.163.com/api/search/get?s=$q&type=1&limit=3")
            val searchConn = (searchUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Referer", "https://music.163.com/")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile)")
            }
            if (searchConn.responseCode != 200) return null

            val songs = JSONObject(searchConn.inputStream.bufferedReader().readText())
                .optJSONObject("result")
                ?.optJSONArray("songs") ?: return null
            if (songs.length() == 0) return null

            val songId = songs.getJSONObject(0).optLong("id", 0L)
            if (songId == 0L) return null

            val lyricUrl = URL("https://music.163.com/api/song/lyric?id=$songId&lv=1&tv=1")
            val lyricConn = (lyricUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Referer", "https://music.163.com/")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile)")
            }
            if (lyricConn.responseCode != 200) return null

            val root = JSONObject(lyricConn.inputStream.bufferedReader().readText())
            val lrc = root.optJSONObject("lrc")?.optString("lyric", "") ?: ""
            val tLrc = root.optJSONObject("tlyric")?.optString("lyric", "") ?: ""
            if (lrc.isBlank()) return null

            val combined = if (tLrc.isNotBlank()) "$lrc\n$tLrc" else lrc
            val parsed = EnhancedLrcParser.parse(combined, durationMs)
            if (parsed.isNotEmpty()) LyricFetchResult(parsed, "NetEase") else null
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanQueryText(raw: String): String {
        return raw.replace(
            Regex("\\(.*?\\)|\\[.*?]|Official.*|Video.*|Lirik.*|Lyrics.*|Topic", RegexOption.IGNORE_CASE),
            ""
        ).replace("-", " ").replace(Regex("\\s+"), " ").trim()
    }
}
