package com.aritraflix.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.BuildConfig
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.ui.components.SubtitleCustomizationDialog
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val accounts by viewModel.trackingStatuses.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showSubtitleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NetflixBg)
            .statusBarsPadding()
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        ui.statusMessage?.let { msg ->
            Text(
                text = msg,
                fontSize = 12.sp,
                color = NetflixGreen,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. LibVLC Decoder Mode
            item(key = "decoder") {
                SettingsCard(title = "LibVLC Decoding") {
                    DecoderMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setDecoderMode(mode) }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = settings.decoderMode == mode,
                                onClick = { viewModel.setDecoderMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // 2. Stream Selection Mode
            item(key = "stream_mode") {
                SettingsCard(title = "Stream Selection") {
                    StreamSelectionMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setStreamSelectionMode(mode) }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = settings.streamSelectionMode == mode,
                                onClick = { viewModel.setStreamSelectionMode(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // 3. Subtitles
            item(key = "subtitles") {
                SettingsCard(title = "Subtitles") {
                    Text(
                        "Font ${settings.subtitleStyle.fontSizeSp}sp · Color ${settings.subtitleStyle.fontColorHex} · Delay ${settings.subtitleStyle.delayMs}ms",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showSubtitleDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                    ) {
                        Text("Customize Subtitles")
                    }
                }
            }

            // 4. P2P Streaming (powered by Nuvio Engine v0.1.9)
            item(key = "p2p") {
                SettingsCard(title = "P2P Streaming") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("P2P Streaming", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Allow peer-to-peer (torrent) streams", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = settings.p2pEnabled, onCheckedChange = viewModel::setP2pEnabled)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide torrent stats", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Hide buffer, seeds, peers and speed during playback", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = settings.hideTorrentStats, onCheckedChange = viewModel::setHideTorrentStats)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Torrent profile", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        com.aritraflix.app.domain.model.TorrentProfile.entries.forEach { profile ->
                            val selected = settings.torrentProfile == profile
                            Surface(
                                color = if (selected) NetflixRed else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewModel.setTorrentProfile(profile) }
                            ) {
                                Text(
                                    text = profile.label,
                                    color = Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Torrent cache size", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    val cachePresets = listOf(0 to "Memory", 2048 to "2 GB", 5120 to "5 GB", 10240 to "10 GB")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        cachePresets.forEach { (mb, label) ->
                            val selected = settings.cacheLimitMb == mb
                            Surface(
                                color = if (selected) NetflixRed else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { viewModel.setCacheLimitMb(mb) }
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear cache when closing player", color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = settings.clearCacheOnClose, onCheckedChange = viewModel::setClearCacheOnClose)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clear torrent cache", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "${FormatUtils.formatBytes(ui.cacheSizeBytes)} currently used",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        OutlinedButton(
                            onClick = viewModel::clearTorrentCache,
                            border = BorderStroke(1.dp, NetflixDivider)
                        ) {
                            Text("Clear Cache", color = Color.White)
                        }
                    }
                }
            }

            // 5. Tracking (Trakt & Simkl)
            item(key = "tracking") {
                val traktStatus = accounts.firstOrNull { it.provider == TrackingProvider.TRAKT }
                val simklStatus = accounts.firstOrNull { it.provider == TrackingProvider.SIMKL }
                SettingsCard(title = "Trakt & Simkl Tracking") {
                    Text(
                        "Trakt: ${if (traktStatus?.isConnected == true) "Connected (${traktStatus.username})" else "Not connected"}",
                        color = if (traktStatus?.isConnected == true) NetflixGreen else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = ui.traktClientIdDraft,
                        onValueChange = { viewModel.updateTraktDrafts(it, ui.traktClientSecretDraft) },
                        label = { Text("Trakt Client ID") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = ui.traktClientSecretDraft,
                        onValueChange = { viewModel.updateTraktDrafts(ui.traktClientIdDraft, it) },
                        label = { Text("Trakt Client Secret") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.startLogin(TrackingProvider.TRAKT) },
                            colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                        ) { Text("Connect Trakt") }
                        if (traktStatus?.isConnected == true) {
                            OutlinedButton(onClick = { viewModel.disconnect(TrackingProvider.TRAKT) }) {
                                Text("Disconnect", color = Color.White)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Simkl: ${if (simklStatus?.isConnected == true) "Connected (${simklStatus.username})" else "Not connected"}",
                        color = if (simklStatus?.isConnected == true) NetflixGreen else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = ui.simklClientIdDraft,
                        onValueChange = viewModel::updateSimklDraft,
                        label = { Text("Simkl Client ID") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.startLogin(TrackingProvider.SIMKL) },
                            colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                        ) { Text("Connect Simkl") }
                        if (simklStatus?.isConnected == true) {
                            OutlinedButton(onClick = { viewModel.disconnect(TrackingProvider.SIMKL) }) {
                                Text("Disconnect", color = Color.White)
                            }
                        }
                    }
                }
            }

            // 6. Optional TMDB Enrichment
            item(key = "tmdb") {
                SettingsCard(title = "TMDB Metadata Enrichment (Optional)") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable TMDB enrichment", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Adds HD backdrops, logos, cast photos, and episode stills.", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = settings.tmdbEnrichmentEnabled, onCheckedChange = viewModel::setTmdbEnabled)
                    }
                    if (settings.tmdbEnrichmentEnabled) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = ui.tmdbKeyDraft,
                            onValueChange = viewModel::updateTmdbKey,
                            label = { Text("TMDB API Key (v3)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = darkFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = viewModel::saveTmdbKey,
                            colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                        ) {
                            Text("Save TMDB Key")
                        }
                    }
                }
            }

            item(key = "about") {
                Text(
                    text = "AritraFlix v${BuildConfig.VERSION_NAME} (LibVLC 3.7.8 · Nuvio Engine v0.1.9)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NetflixTextSecondary,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }
        }
    }

    if (showSubtitleDialog) {
        SubtitleCustomizationDialog(
            style = settings.subtitleStyle,
            onUpdate = viewModel::setSubtitleStyle,
            onDismiss = { showSubtitleDialog = false }
        )
    }

    ui.activeAuthSession?.let { session ->
        AlertDialog(
            onDismissRequest = viewModel::cancelLogin,
            containerColor = NetflixSurface,
            title = { Text("Connect ${session.provider.displayName}", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Visit:", style = MaterialTheme.typography.bodyMedium)
                    Text(session.verificationUrl, color = NetflixRed, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Enter this code:", style = MaterialTheme.typography.bodyMedium)
                    Text(session.userCode, fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = 2.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Waiting for approval…", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.verificationUrl)))
                        }
                    }
                ) {
                    Text("Open Browser", color = NetflixRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelLogin) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = NetflixSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, NetflixDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NetflixBg,
    unfocusedContainerColor = NetflixBg,
    focusedBorderColor = NetflixRed,
    unfocusedBorderColor = NetflixDivider,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = NetflixRed,
    unfocusedLabelColor = NetflixTextSecondary
)
