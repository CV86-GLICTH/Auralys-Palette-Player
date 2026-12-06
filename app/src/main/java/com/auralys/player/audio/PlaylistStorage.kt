package com.auralys.player.audio

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class UserPlaylist(
    val name: String,
    val tracks: List<AudioTrack>
)

object PlaylistStorage {
    private const val PREF_NAME = "auralys_data"
    private const val KEY_PLAYLISTS = "playlists_json"
    private const val KEY_HISTORY = "search_history_json"

    fun loadPlaylists(context: Context): List<UserPlaylist> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PLAYLISTS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val result = mutableListOf<UserPlaylist>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val name = obj.getString("name")
            val tArr = obj.getJSONArray("tracks")
            val tracks = mutableListOf<AudioTrack>()
            for (j in 0 until tArr.length()) {
                val t = tArr.getJSONObject(j)
                tracks.add(
                    AudioTrack(
                        id = t.getLong("id"),
                        title = t.getString("title"),
                        artist = t.getString("artist"),
                        duration = t.getLong("duration"),
                        uri = Uri.parse(t.getString("uri")),
                        isOnline = t.optBoolean("isOnline", false),
                        streamId = t.optString("streamId", "").ifEmpty { null }
                    )
                )
            }
            result.add(UserPlaylist(name, tracks))
        }
        return result
    }

    fun savePlaylists(context: Context, playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val obj = JSONObject()
            obj.put("name", pl.name)
            val tArr = JSONArray()
            pl.tracks.forEach { t ->
                tArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("duration", t.duration)
                    put("uri", t.uri.toString())
                    put("isOnline", t.isOnline)
                    put("streamId", t.streamId ?: "")
                })
            }
            obj.put("tracks", tArr)
            arr.put(obj)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    fun loadSearchHistory(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun addSearchHistory(context: Context, query: String) {
        if (query.isBlank()) return
        val current = loadSearchHistory(context).toMutableList()
        current.removeAll { it.equals(query, ignoreCase = true) }
        current.add(0, query.trim())
        val trimmed = current.take(8)
        val arr = JSONArray(trimmed)
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun removeSearchHistory(context: Context, query: String) {
        val current = loadSearchHistory(context).filterNot { it == query }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_HISTORY, JSONArray(current).toString()).apply()
    }
}
