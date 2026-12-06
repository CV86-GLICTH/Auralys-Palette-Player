package com.auralys.player.audio

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val isOnline: Boolean = false,
    val streamId: String? = null
)

object LocalAudioRepository {
    fun loadDeviceMp3(context: Context): List<AudioTrack> {
        val tracks = mutableListOf<AudioTrack>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol) ?: "Unknown Track"
                val artist = cursor.getString(artistCol) ?: "Unknown Artist"
                val duration = cursor.getLong(durCol)
                val uri = ContentUris.withAppendedId(collection, id)
                if (duration > 5000L) {
                    tracks.add(AudioTrack(id, title, artist, duration, uri))
                }
            }
        }

        // Muat juga lagu offline yang diunduh dari menu Online
        val offlineDir = File(context.filesDir, "offline_audio")
        if (offlineDir.exists()) {
            offlineDir.listFiles()?.forEach { file ->
                if (file.extension == "m4a" || file.extension == "mp3") {
                    val parts = file.nameWithoutExtension.split("___")
                    val title = parts.getOrNull(0) ?: file.nameWithoutExtension
                    val artist = parts.getOrNull(1) ?: "Offline Download"
                    tracks.add(
                        AudioTrack(
                            id = file.absolutePath.hashCode().toLong(),
                            title = title,
                            artist = artist,
                            duration = 180000L,
                            uri = Uri.fromFile(file),
                            isOnline = false
                        )
                    )
                }
            }
        }
        return tracks
    }
}
