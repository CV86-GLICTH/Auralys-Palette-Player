package com.auralys.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.ui.theme.*

@Composable
fun ListenTogetherScreen(onBack: () -> Unit) {
    var sessionCode by remember { mutableStateOf("15KCJQ4A") }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BistreBg)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = ButterText)
            }
            Text("Bersama", color = ButterText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(16.dp))

        // Kartu Kode Sesi
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(BistreSurface)
                .border(1.dp, IndianRedMuted.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(GoldfinchAccent.copy(alpha = 0.2f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("● Terhubung", color = GoldfinchAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    border = ButtonDefaults.outlinedButtonBorder.copy(brush = androidx.compose.ui.graphics.SolidColor(IndianRedMuted))
                ) {
                    Text("Putuskan", color = ButterText)
                }
                Button(
                    onClick = {
                        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                        sessionCode = (1..8).map { chars.random() }.joinToString("")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldfinchAccent)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BistreBg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Acak Kode", color = BistreBg, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("Kode sesi", color = ButterText.copy(alpha = 0.7f), fontSize = 12.sp)
            Text(
                text = sessionCode,
                color = ButterText,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 4.sp
            )
            Text("Kamu adalah host", color = GoldfinchAccent, fontSize = 12.sp)

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { clipboard.setText(AnnotatedString("https://auralys.app/join/$sessionCode")) },
                    colors = ButtonDefaults.buttonColors(containerColor = IndianRedMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = ButterText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Salin link", color = ButterText)
                }
                Button(
                    onClick = { clipboard.setText(AnnotatedString(sessionCode)) },
                    colors = ButtonDefaults.buttonColors(containerColor = IndianRedMuted),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = ButterText, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Salin kode", color = ButterText)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Daftar Pengguna Tersambung
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(BistreSurface)
                .padding(16.dp)
        ) {
            Text("Pengguna tersambung (2)", color = ButterText, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                UserBadge(initial = "R", name = "Rizky", role = "Host", active = true)
                UserBadge(initial = "B", name = "Bichan", role = "Tamu", active = false)
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = GarnetDeep),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Keluar sesi", color = ButterText, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun UserBadge(initial: String, name: String, role: String, active: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) GoldfinchAccent else IndianRedMuted.copy(alpha = 0.4f))
        ) {
            Text(initial, color = if (active) BistreBg else ButterText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(name, color = ButterText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(role, color = ButterText.copy(alpha = 0.6f), fontSize = 11.sp)
    }
}
