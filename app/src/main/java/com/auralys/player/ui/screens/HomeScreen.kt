package com.auralys.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.audio.*
import com.auralys.player.ui.components.LensNavBar
import com.auralys.player.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    tracks: List<AudioTrack>,
    controller: MusicPlayerController,
    onRefreshLocalTracks: () -> Unit,
    onOpenListenTogether: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var isLiquidGlass by remember { mutableStateOf(true) }
    var selectedMood by remember { mutableStateOf("Bersantai") }

    // State Pencarian (YouTube vs Ponsel)
    var searchQuery by remember { mutableStateOf("") }
    var isYouTubeMode by remember { mutableStateOf(true) }
    var onlineResults by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var isSearchingOnline by remember { mutableStateOf(false) }
    var searchStatusMessage by remember { mutableStateOf("") }
    var searchHistory by remember { mutableStateOf(PlaylistStorage.loadSearchHistory(context)) }

    // State Playlist
    var selectedPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var trackForPlaylist by remember { mutableStateOf<AudioTrack?>(null) }

    val moods = listOf("Bersantai", "Senang", "Pesta", "Perjalanan")
    val filteredLocalTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.artist.contains(searchQuery, ignoreCase = true)
        }
    }

    fun executeOnlineSearch(q: String) {
        if (q.isBlank()) return
        PlaylistStorage.addSearchHistory(context, q)
        searchHistory = PlaylistStorage.loadSearchHistory(context)
        isSearchingOnline = true
        searchStatusMessage = ""
        scope.launch {
            val res = OnlineMusicService.searchYouTubeMusic(q)
            onlineResults = res
            isSearchingOnline = false
            if (res.isEmpty()) {
                searchStatusMessage = "Tidak ada hasil atau server sibuk. Coba ketuk panah Cari lagi."
            }
        }
    }

    // Dialog Buat Playlist Baru
    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            containerColor = BistreSurface,
            title = { Text("Playlist Baru", color = ButterText, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistTitle,
                    onValueChange = { newPlaylistTitle = it },
                    placeholder = { Text("Nama playlist...", color = ButterText.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ButterText,
                        unfocusedTextColor = ButterText,
                        focusedBorderColor = GoldfinchAccent,
                        unfocusedBorderColor = IndianRedMuted
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.createPlaylist(newPlaylistTitle)
                        newPlaylistTitle = ""
                        showNewPlaylistDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent)
                ) {
                    Text("Simpan", color = BistreBg, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Dialog Pilih Playlist untuk Lagu
    trackForPlaylist?.let { targetTrack ->
        AlertDialog(
            onDismissRequest = { trackForPlaylist = null },
            containerColor = BistreSurface,
            title = { Text("Pilih Playlist", color = ButterText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (controller.userPlaylists.isEmpty()) {
                        Text("Belum ada playlist. Buat dulu di tab Pustaka.", color = ButterText.copy(alpha = 0.7f))
                    }
                    controller.userPlaylists.forEach { pl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GarnetDeep.copy(alpha = 0.45f))
                                .clickable {
                                    controller.addTrackToPlaylist(pl.name, targetTrack)
                                    trackForPlaylist = null
                                }
                                .padding(12.dp)
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = GoldfinchAccent)
                            Spacer(Modifier.width(10.dp))
                            Text(pl.name, color = ButterText)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackForPlaylist = null }) {
                    Text("Batal", color = GoldfinchAccent)
                }
            }
        )
    }

    val rootBackground = if (isLiquidGlass) {
        Brush.radialGradient(colors = listOf(GarnetDeep.copy(alpha = 0.45f), BistreBg), radius = 900f)
    } else {
        Brush.verticalGradient(listOf(BistreBg, BistreBg))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBackground)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            // Header Utama
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp)
            ) {
                Text(
                    text = when (selectedTab) {
                        0 -> "Beranda"
                        1 -> "Cari"
                        else -> selectedPlaylist?.name ?: "Pustaka"
                    },
                    color = ButterText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isLiquidGlass) IndianRedMuted else BistreSurface)
                            .border(1.dp, GoldfinchAccent.copy(alpha = 0.5f), CircleShape)
                            .clickable { isLiquidGlass = !isLiquidGlass }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isLiquidGlass) "LIQUID GLASS" else "EDITORIAL",
                            color = ButterText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    IconButton(
                        onClick = onOpenListenTogether,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(GoldfinchAccent.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = "Dengar Bersama", tint = GoldfinchAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // TAB 1: CARI (Gaya YouTube | Ponsel)
            if (selectedTab == 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari lagu, album, artis...", color = ButterText.copy(alpha = 0.5f)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ButterText) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    onlineResults = emptyList()
                                    searchStatusMessage = ""
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = ButterText)
                                }
                                if (isYouTubeMode) {
                                    IconButton(onClick = { executeOnlineSearch(searchQuery) }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Cari Sekarang", tint = GoldfinchAccent)
                                    }
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (isYouTubeMode) executeOnlineSearch(searchQuery)
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ButterText,
                        unfocusedTextColor = ButterText,
                        focusedContainerColor = BistreSurface,
                        unfocusedContainerColor = BistreSurface,
                        focusedBorderColor = GoldfinchAccent,
                        unfocusedBorderColor = IndianRedMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                // Toggle Ganda: YouTube | Ponsel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(BistreSurface)
                        .border(1.dp, IndianRedMuted.copy(alpha = 0.4f), CircleShape)
                        .padding(4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (isYouTubeMode) GoldfinchAccent else Color.Transparent)
                            .clickable { isYouTubeMode = true }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            "YouTube",
                            color = if (isYouTubeMode) BistreBg else ButterText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (!isYouTubeMode) GoldfinchAccent else Color.Transparent)
                            .clickable { isYouTubeMode = false }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            "Ponsel",
                            color = if (!isYouTubeMode) BistreBg else ButterText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (isYouTubeMode) {
                    if (isSearchingOnline) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = GoldfinchAccent)
                        }
                    } else if (onlineResults.isEmpty()) {
                        if (searchStatusMessage.isNotEmpty()) {
                            Text(
                                text = searchStatusMessage,
                                color = GoldfinchAccent,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        // Riwayat Pencarian + Terakhir Diputar
                        LazyColumn(contentPadding = PaddingValues(bottom = 175.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(searchHistory) { hist ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchQuery = hist
                                            executeOnlineSearch(hist)
                                        }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = ButterText.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text(hist, color = ButterText, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    IconButton(onClick = {
                                        PlaylistStorage.removeSearchHistory(context, hist)
                                        searchHistory = PlaylistStorage.loadSearchHistory(context)
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = ButterText.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            if (controller.recentPlayed.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(10.dp))
                                    Text("Terakhir diputar", color = ButterText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(controller.recentPlayed) { recent ->
                                            Column(
                                                modifier = Modifier
                                                    .width(115.dp)
                                                    .clickable { controller.setQueueAndPlay(listOf(recent), recent) }
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(115.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Brush.linearGradient(listOf(GarnetDeep, IndianRedMuted, GoldfinchAccent)))
                                                ) {
                                                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = ButterText, modifier = Modifier.size(40.dp))
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(recent.title, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(recent.artist, color = ButterText.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Hasil Pencarian YouTube Tanpa Iklan + Tombol Unduh Offline
                        LazyColumn(contentPadding = PaddingValues(bottom = 175.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(onlineResults) { item ->
                                TrackListRow(
                                    track = item,
                                    isCurrent = controller.currentTrack?.id == item.id,
                                    isLiquidGlass = isLiquidGlass,
                                    onClick = { controller.setQueueAndPlay(onlineResults, item) },
                                    onDownloadOffline = {
                                        controller.saveTrackOffline(item) { onRefreshLocalTracks() }
                                    },
                                    onAddToPlaylist = { trackForPlaylist = item }
                                )
                            }
                        }
                    }
                } else {
                    // Mode Ponsel (Filter Lokal)
                    LazyColumn(contentPadding = PaddingValues(bottom = 175.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredLocalTracks) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = controller.currentTrack?.id == track.id,
                                isLiquidGlass = isLiquidGlass,
                                onClick = { controller.setQueueAndPlay(filteredLocalTracks, track) },
                                onAddToPlaylist = { trackForPlaylist = track }
                            )
                        }
                    }
                }
            }

            // TAB 2: PUSTAKA & PLAYLIST
            if (selectedTab == 2) {
                if (selectedPlaylist != null) {
                    val pl = selectedPlaylist!!
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                        TextButton(onClick = { selectedPlaylist = null }) {
                            Text("← Semua Playlist", color = GoldfinchAccent)
                        }
                        Spacer(Modifier.weight(1f))
                        if (pl.tracks.isNotEmpty()) {
                            Button(
                                onClick = { controller.setQueueAndPlay(pl.tracks, pl.tracks.first()) },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent)
                            ) {
                                Text("Putar Semua", color = BistreBg, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    LazyColumn(contentPadding = PaddingValues(bottom = 175.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pl.tracks) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = controller.currentTrack?.id == track.id,
                                isLiquidGlass = isLiquidGlass,
                                onClick = { controller.setQueueAndPlay(pl.tracks, track) }
                            )
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Text("Playlist Kamu (${controller.userPlaylists.size})", color = ButterText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Button(
                            onClick = { showNewPlaylistDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = BistreBg, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Playlist Baru", color = BistreBg, fontWeight = FontWeight.Bold)
                        }
                    }

                    LazyColumn(contentPadding = PaddingValues(bottom = 175.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(controller.userPlaylists) { pl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BistreSurface)
                                    .border(1.dp, IndianRedMuted.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                    .clickable { selectedPlaylist = pl }
                                    .padding(14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(GarnetDeep)
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = ButterText)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(pl.name, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("${pl.tracks.size} lagu", color = GoldfinchAccent, fontSize = 12.sp)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ButterText)
                            }
                        }

                        item {
                            Spacer(Modifier.height(12.dp))
                            Text("Semua Lagu Offline & Lokal (${tracks.size})", color = ButterText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }

                        items(tracks) { track ->
                            TrackListRow(
                                track = track,
                                isCurrent = controller.currentTrack?.id == track.id,
                                isLiquidGlass = isLiquidGlass,
                                onClick = { controller.setQueueAndPlay(tracks, track) },
                                onAddToPlaylist = { trackForPlaylist = track }
                            )
                        }
                    }
                }
            }

            // TAB 0: BERANDA
            if (selectedTab == 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp)
                ) {
                    moods.forEach { mood ->
                        val active = mood == selectedMood
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) GoldfinchAccent else BistreSurface)
                                .border(1.dp, if (active) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.4f), CircleShape)
                                .clickable { selectedMood = mood }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(mood, color = if (active) BistreBg else ButterText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (tracks.isNotEmpty()) {
                    Text("Panggilan cepat", color = ButterText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(210.dp)
                    ) {
                        items(tracks.take(6)) { track ->
                            QuickPickCard(track = track, isLiquidGlass = isLiquidGlass) {
                                controller.setQueueAndPlay(tracks, track)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Dari perangkat lokal & offline", color = ButterText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 175.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tracks) { track ->
                        TrackListRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isLiquidGlass = isLiquidGlass,
                            onClick = { controller.setQueueAndPlay(tracks, track) },
                            onAddToPlaylist = { trackForPlaylist = track }
                        )
                    }
                }
            }
        }

        // Mini-Player + Navbar Lensa
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            controller.currentTrack?.let { activeTrack ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isLiquidGlass) Color(0xE62E0705) else BistreSurface)
                        .border(1.dp, GoldfinchAccent.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                        .clickable { onOpenNowPlaying() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(GarnetDeep)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = ButterText)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeTrack.title, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(activeTrack.artist, color = GoldfinchAccent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { controller.togglePlayPause() }) {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = ButterText,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            LensNavBar(
                selectedIndex = selectedTab,
                isLiquidGlass = isLiquidGlass,
                onSelectTab = { selectedTab = it }
            )
        }
    }
}

@Composable
private fun QuickPickCard(track: AudioTrack, isLiquidGlass: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLiquidGlass) GlassFill else BistreSurface)
            .border(1.dp, if (isLiquidGlass) GlassBorder else IndianRedMuted.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(GarnetDeep, IndianRedMuted, GoldfinchAccent)))
        ) {
            Icon(Icons.Rounded.Album, contentDescription = null, tint = ButterText, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(track.title, color = ButterText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrackListRow(
    track: AudioTrack,
    isCurrent: Boolean,
    isLiquidGlass: Boolean,
    onClick: () -> Unit,
    onDownloadOffline: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) GarnetDeep.copy(alpha = 0.45f) else if (isLiquidGlass) GlassFill else BistreSurface)
            .border(1.dp, if (isCurrent) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isCurrent) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.35f))
        ) {
            Icon(
                imageVector = if (track.isOnline) Icons.Rounded.CloudQueue else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = if (isCurrent) BistreBg else ButterText
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = ButterText, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = ButterText.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDownloadOffline != null) {
            IconButton(onClick = onDownloadOffline) {
                Icon(Icons.Rounded.Download, contentDescription = "Simpan Offline", tint = GoldfinchAccent)
            }
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Tambah ke Playlist", tint = ButterText.copy(alpha = 0.8f))
            }
        }
    }
}
