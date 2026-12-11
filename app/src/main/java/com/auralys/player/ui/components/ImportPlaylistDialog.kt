package com.auralys.player.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.PlaylistImporter
import com.auralys.player.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ImportPlaylistDialog(
    onDismiss: () -> Unit,
    onImportSuccess: (playlistName: String, count: Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var spotifyUrl by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isImporting = true
            errorText = null
            progressText = "Membaca file..."
            scope.launch {
                val res = PlaylistImporter.importFromFileUri(
                    context = context,
                    fileUri = uri,
                    customName = customName
                ) { curr, total, name ->
                    progressText = "Mengimpor $curr/$total: $name"
                }
                isImporting = false
                if (res.playlist != null) {
                    onImportSuccess(res.playlist.name, res.importedCount)
                    onDismiss()
                } else {
                    errorText = res.errorMessage ?: "Gagal mengimpor file."
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        containerColor = BistreSurface,
        title = {
            Text("Impor Playlist", color = ButterText, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    enabled = !isImporting,
                    label = { Text("Nama Playlist (opsional)", color = ButterText.copy(alpha = 0.7f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ButterText,
                        unfocusedTextColor = ButterText,
                        focusedBorderColor = GoldfinchAccent,
                        unfocusedBorderColor = IndianRedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = spotifyUrl,
                    onValueChange = { spotifyUrl = it },
                    enabled = !isImporting,
                    label = { Text("Tautan Playlist / Album Spotify", color = ButterText.copy(alpha = 0.7f)) },
                    placeholder = { Text("https://open.spotify.com/playlist/...", color = ButterText.copy(alpha = 0.4f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ButterText,
                        unfocusedTextColor = ButterText,
                        focusedBorderColor = GoldfinchAccent,
                        unfocusedBorderColor = IndianRedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        isImporting = true
                        errorText = null
                        progressText = "Mengambil daftar lagu Spotify..."
                        scope.launch {
                            val res = PlaylistImporter.importFromSpotifyUrl(
                                context = context,
                                spotifyUrl = spotifyUrl.trim(),
                                customName = customName
                            ) { curr, total, name ->
                                progressText = "Mengimpor $curr/$total: $name"
                            }
                            isImporting = false
                            if (res.playlist != null) {
                                onImportSuccess(res.playlist.name, res.importedCount)
                                onDismiss()
                            } else {
                                errorText = res.errorMessage ?: "Gagal mengimpor tautan Spotify."
                            }
                        }
                    },
                    enabled = !isImporting && spotifyUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Impor dari Spotify", color = BistreBg, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        filePicker.launch(arrayOf("text/csv", "text/comma-separated-values", "audio/x-mpegurl", "*/*"))
                    },
                    enabled = !isImporting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pilih File CSV / M3U", color = GoldfinchAccent, fontWeight = FontWeight.Bold)
                }

                if (isImporting) {
                    LinearProgressIndicator(
                        color = GoldfinchAccent,
                        trackColor = ButterText.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(progressText, color = ButterText.copy(alpha = 0.8f), fontSize = 12.sp)
                }

                errorText?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            if (!isImporting) {
                TextButton(onClick = onDismiss) {
                    Text("Tutup", color = GoldfinchAccent)
                }
            }
        }
    )
}
