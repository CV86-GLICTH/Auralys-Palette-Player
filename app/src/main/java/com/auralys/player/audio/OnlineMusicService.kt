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
    private const val AUDIUS_APP_NAME = "AuralysPlayer"
    private const val FALLBACK_AUDIUS_HOST = "https://discoveryprovider.audius.co"

    @Volatile
    private var cachedAudiusHost: String? = null

    private fun getAudiusHost(): String {
        cachedAudiusHost?.let { return it }
        return try {
            val conn = (URL("https://api.audius.co").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
            }
            if (conn.responseCode == 200) {
                val data = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("data")
                val host = data?.optString(0, "")?.trim()?.trimEnd('/')
                if (!host.isNullOrEmpty() && host.startsWith("https://")) {
                    cachedAudiusHost = host
                    return host
                }
            }
            FALLBACK_AUDIUS_HOST
        } catch (_: Exception) {
            FALLBACK_AUDIUS_HOST
        }
    }

    suspend fun searchYouTubeMusic(query: String): List<AudioTrack> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val host = getAudiusHost()

        try {
            val url = URL("$host/v1/tracks/search?query=$encoded&app_name=$AUDIUS_APP_NAME")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
            }
            if (conn.responseCode == 200) {
                val arr = JSONObject(conn.inputStream.bufferedReader().readText())
                    .optJSONArray("data") ?: JSONArray()
                val results = mutableListOf<AudioTrack>()
                for (i in 0 until arr.length().coerceAtMost(25)) {
                    val item = arr.getJSONObject(i)
                    val isStreamable = item.optBoolean("is_streamable", true)
                    val trackId = item.optString("id", "")
                    if (isStreamable && trackId.isNotEmpty()) {
                        val artistName = item.optJSONObject("user")?.optString("name", "Audius Artist")
                            ?.takeIf { it.isNotBlank() } ?: "Audius Artist"
                        val durationSec = item.optLong("duration", 180L).coerceAtLeast(1L)
                        results.add(
                            AudioTrack(
                                id = trackId.hashCode().toLong(),
                                title = item.optString("title", "Unknown"),
                                artist = artistName,
                                duration = durationSec * 1000L,
                                uri = Uri.EMPTY,
                                isOnline = true,
                                streamId = trackId
                            )
                        )
                    }
                }
                return@withContext results
            } else {
                // Reset host cache jika node sedang bermasalah
                cachedAudiusHost = null
            }
        } catch (_: Exception) {
            cachedAudiusHost = null
        }

        emptyList()
    }

    suspend fun resolveAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val host = getAudiusHost()
        "$host/v1/tracks/$videoId/stream?app_name=$AUDIUS_APP_NAME"
    }

    suspend fun downloadForOffline(context: Context, track: AudioTrack): File? = withContext(Dispatchers.IO) {
        val trackId = track.streamId ?: return@withContext null
        val streamUrl = resolveAudioStreamUrl(trackId) ?: return@withContext null
        try {
            val offlineDir = File(context.filesDir, "offline_audio").apply { mkdirs() }
            val safeTitle = track.title.replace(Regex("[^a-zA-Z0-9\\s-]"), "").take(40).trim()
            val safeArtist = track.artist.replace(Regex("[^a-zA-Z0-9\\s-]"), "").take(30).trim()
            val outFile = File(offlineDir, "${safeTitle}___${safeArtist}.mp3")

            val conn = (URL(streamUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                return@withContext outFile
            }
            null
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
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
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
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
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
                setRequestProperty("User-Agent", "$AUDIUS_APP_NAME/5.0")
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
