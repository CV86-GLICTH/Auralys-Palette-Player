package com.auralys.player.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ImportedTrackQuery(
    val title: String,
    val artist: String,
    val localUri: Uri? = null,
    val durationMs: Long = 180_000L
)

data class ImportResult(
    val playlist: UserPlaylist?,
    val totalFound: Int,
    val importedCount: Int,
    val errorMessage: String? = null
)

object PlaylistImporter {

    suspend fun importFromSpotifyUrl(
        context: Context,
        spotifyUrl: String,
        customName: String? = null,
        onProgress: (current: Int, total: Int, trackName: String) -> Unit = { _, _, _ -> }
    ): ImportResult = withContext(Dispatchers.IO) {
        val parsed = parseSpotifyEmbed(spotifyUrl)
            ?: return@withContext ImportResult(
                playlist = null,
                totalFound = 0,
                importedCount = 0,
                errorMessage = "Tautan Spotify tidak valid atau playlist bersifat privat."
            )

        val (defaultName, queries) = parsed
        val playlistName = customName?.takeIf { it.isNotBlank() } ?: defaultName
        resolveAndSave(context, playlistName, queries, onProgress)
    }

    suspend fun importFromFileUri(
        context: Context,
        fileUri: Uri,
        customName: String? = null,
        onProgress: (current: Int, total: Int, trackName: String) -> Unit = { _, _, _ -> }
    ): ImportResult = withContext(Dispatchers.IO) {
        val content = try {
            context.contentResolver.openInputStream(fileUri)?.bufferedReader()?.use { it.readText() }
        } catch (_: Exception) {
            null
        } ?: return@withContext ImportResult(
            playlist = null,
            totalFound = 0,
            importedCount = 0,
            errorMessage = "Gagal membaca file dari penyimpanan."
        )

        val isM3u = content.contains("#EXTM3U", ignoreCase = true) ||
            content.contains("#EXTINF:", ignoreCase = true) ||
            fileUri.toString().endsWith(".m3u", ignoreCase = true) ||
            fileUri.toString().endsWith(".m3u8", ignoreCase = true)

        val queries = if (isM3u) parseM3u(content) else parseCsv(content)
        if (queries.isEmpty()) {
            return@withContext ImportResult(
                playlist = null,
                totalFound = 0,
                importedCount = 0,
                errorMessage = "Tidak ada daftar lagu yang terbaca di dalam file."
            )
        }

        val fallbackName = if (isM3u) "Impor M3U" else "Impor CSV"
        val playlistName = customName?.takeIf { it.isNotBlank() } ?: fallbackName
        resolveAndSave(context, playlistName, queries, onProgress)
    }

    private suspend fun resolveAndSave(
        context: Context,
        playlistName: String,
        queries: List<ImportedTrackQuery>,
        onProgress: (Int, Int, String) -> Unit
    ): ImportResult {
        val resolvedTracks = mutableListOf<AudioTrack>()
        val total = queries.size

        queries.forEachIndexed { index, q ->
            onProgress(index + 1, total, "${q.title} - ${q.artist}".trim(' ', '-'))

            if (q.localUri != null) {
                resolvedTracks.add(
                    AudioTrack(
                        id = q.localUri.toString().hashCode().toLong(),
                        title = q.title,
                        artist = q.artist.ifBlank { "Lokal" },
                        duration = q.durationMs,
                        uri = q.localUri,
                        isOnline = false
                    )
                )
            } else {
                val searchQuery = "${q.title} ${q.artist}".trim()
                val match = OnlineMusicService.searchYouTubeMusic(searchQuery).firstOrNull()
                if (match != null) {
                    resolvedTracks.add(match)
                }
            }
        }

        if (resolvedTracks.isEmpty()) {
            return ImportResult(
                playlist = null,
                totalFound = total,
                importedCount = 0,
                errorMessage = "Lagu tidak ditemukan di sumber audio online."
            )
        }

        val existing = PlaylistStorage.loadPlaylists(context).toMutableList()
        val uniqueName = generateUniqueName(existing, playlistName)
        val newPlaylist = UserPlaylist(name = uniqueName, tracks = resolvedTracks)
        existing.add(newPlaylist)
        PlaylistStorage.savePlaylists(context, existing)

        return ImportResult(
            playlist = newPlaylist,
            totalFound = total,
            importedCount = resolvedTracks.size
        )
    }

    private fun parseSpotifyEmbed(rawUrl: String): Pair<String, List<ImportedTrackQuery>>? {
        val regex = Regex("""open\.spotify\.com/(?:intl-[a-z]+/)?(playlist|album)/([a-zA-Z0-9]+)""")
        val match = regex.find(rawUrl) ?: return null
        val type = match.groupValues[1]
        val id = match.groupValues[2]

        return try {
            val embedUrl = URL("https://open.spotify.com/embed/$type/$id")
            val conn = (embedUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            }
            if (conn.responseCode != 200) return null
            val html = conn.inputStream.bufferedReader().readText()

            val nextDataMatch = Regex(
                """<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
                RegexOption.DOT_MATCHES_ALL
            ).find(html) ?: return null

            val root = JSONObject(nextDataMatch.groupValues[1])
            val entity = root
                .optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity") ?: return null

            val title = entity.optString("name", "Playlist Spotify")
            val trackList = entity.optJSONArray("trackList") ?: return null
            val items = mutableListOf<ImportedTrackQuery>()

            for (i in 0 until trackList.length()) {
                val item = trackList.getJSONObject(i)
                val trackTitle = item.optString("title", "").trim()
                val artist = item.optString("subtitle", "").trim()
                val dur = item.optLong("duration", 180_000L)
                if (trackTitle.isNotEmpty()) {
                    items.add(ImportedTrackQuery(title = trackTitle, artist = artist, durationMs = dur))
                }
            }

            if (items.isEmpty()) null else (title to items)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCsv(content: String): List<ImportedTrackQuery> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return emptyList()

        val firstRow = splitCsvLine(lines.first())
        val lowerHeader = firstRow.map { it.lowercase() }

        val titleIdx = lowerHeader.indexOfFirst {
            it.contains("track name") || it == "title" || it == "song" || it == "track" || it == "judul"
        }
        val artistIdx = lowerHeader.indexOfFirst {
            it.contains("artist") || it == "artis" || it == "singer"
        }

        val hasHeader = titleIdx != -1 || artistIdx != -1
        val startRow = if (hasHeader) 1 else 0
        val resolvedTitleCol = if (titleIdx != -1) titleIdx else 0
        val resolvedArtistCol = if (artistIdx != -1) artistIdx else 1

        val result = mutableListOf<ImportedTrackQuery>()
        for (i in startRow until lines.size) {
            val cols = splitCsvLine(lines[i])
            val title = cols.getOrNull(resolvedTitleCol)?.trim().orEmpty()
            val artist = cols.getOrNull(resolvedArtistCol)?.trim().orEmpty()
            if (title.isNotEmpty()) {
                result.add(ImportedTrackQuery(title = title, artist = artist))
            }
        }
        return result
    }

    private fun splitCsvLine(line: String): List<String> {
        val cols = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    cols.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        cols.add(current.toString().trim())
        return cols
    }

    private fun parseM3u(content: String): List<ImportedTrackQuery> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val result = mutableListOf<ImportedTrackQuery>()

        var pendingTitle = ""
        var pendingArtist = ""
        var pendingDurationMs = 180_000L

        for (line in lines) {
            if (line.startsWith("#EXTM3U", ignoreCase = true)) continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val afterColon = line.substringAfter(":")
                val secStr = afterColon.substringBefore(",").trim()
                val sec = secStr.toLongOrNull() ?: 180L
                pendingDurationMs = (sec * 1000L).coerceAtLeast(10_000L)

                val meta = afterColon.substringAfter(",", "").trim()
                if (meta.contains(" - ")) {
                    pendingArtist = meta.substringBefore(" - ").trim()
                    pendingTitle = meta.substringAfter(" - ").trim()
                } else {
                    pendingArtist = ""
                    pendingTitle = meta
                }
                continue
            }

            if (line.startsWith("#")) continue

            val file = File(line)
            val localUri = if (file.exists()) Uri.fromFile(file) else null
            val fallbackTitle = pendingTitle.ifBlank {
                file.nameWithoutExtension.ifBlank { line }
            }

            result.add(
                ImportedTrackQuery(
                    title = fallbackTitle,
                    artist = pendingArtist,
                    localUri = localUri,
                    durationMs = pendingDurationMs
                )
            )
            pendingTitle = ""
            pendingArtist = ""
            pendingDurationMs = 180_000L
        }
        return result
    }

    private fun generateUniqueName(existing: List<UserPlaylist>, baseName: String): String {
        if (existing.none { it.name.equals(baseName, ignoreCase = true) }) return baseName
        var counter = 2
        while (existing.any { it.name.equals("$baseName ($counter)", ignoreCase = true) }) {
            counter++
        }
        return "$baseName ($counter)"
    }
}
