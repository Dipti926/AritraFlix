package com.aritraflix.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.BuildConfig
import com.aritraflix.app.core.Constants
import com.aritraflix.app.core.FormatUtils
import com.aritraflix.app.domain.model.AppThemeMode
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.DeviceAuthSession
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.domain.model.TorrentProfile
import com.aritraflix.app.domain.model.TrackingAccountStatus
import com.aritraflix.app.domain.model.TrackingProvider
import com.aritraflix.app.domain.model.VideoScaleMode
import com.aritraflix.app.domain.model.WatchProgressSource
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import com.aritraflix.app.ui.components.AritraModalSheet
import com.aritraflix.app.ui.components.AritraScreenContainer
import com.aritraflix.app.ui.components.AritraSurfaceCard
import com.aritraflix.app.ui.components.SubtitleCustomizationDialog
import com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import com.aritraflix.app.ui.theme.TraktGradientEnd
import com.aritraflix.app.ui.theme.TraktGradientStart
import com.aritraflix.app.ui.theme.ensureReadableTextColor
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenProfile: (() -> Unit)? = null,
    onOpenPlayback: (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val accounts by viewModel.trackingStatuses.collectAsStateWithLifecycle()
    val profileSummary by viewModel.profileSummary.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val aritraHaptics = rememberAritraHaptics()
    val tokens = LocalAritraTheme.current

    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showProgressSourceSheet by remember { mutableStateOf(false) }

    val openExternalUrl: (String) -> Unit = { url ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val copyCode: (String) -> Unit = { code ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("AritraFlix Auth Code", code))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    val traktConnected = accounts.firstOrNull { it.provider == TrackingProvider.TRAKT }?.isConnected == true
    val simklConnected = accounts.firstOrNull { it.provider == TrackingProvider.SIMKL }?.isConnected == true

    AritraScreenContainer(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
            )

            ui.statusMessage?.let { msg ->
                Surface(
                    color = if (ui.isErrorStatus) Color(0xFF3A1219) else Color(0xFF122B1B),
                    contentColor = if (ui.isErrorStatus) Color(0xFFFF9AA6) else NetflixGreen,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (ui.isErrorStatus) Color(0xFFFF6B7A).copy(alpha = 0.45f) else NetflixGreen.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = msg,
                        fontSize = 13.sp,
                        color = if (ui.isErrorStatus) Color(0xFFFF9AA6) else NetflixGreen,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            // 0. Profile & Google Cloud Sync Card
            if (onOpenProfile != null) {
                item(key = "profile_card") {
                    val (pName, pAvatar, googlePair) = profileSummary
                    val gEmail = googlePair.first
                    val gPhoto = googlePair.second
                    AritraSurfaceCard(
                        shape = RoundedCornerShape(24.dp),
                        borderColor = if (!gEmail.isNullOrBlank()) NetflixGreen.copy(alpha = 0.35f) else tokens.cardBorder,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenProfile()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            com.aritraflix.app.ui.profile.ProfileAvatar(
                                avatarId = pAvatar,
                                googlePhotoUrl = gPhoto,
                                size = 54.dp,
                                selected = !gEmail.isNullOrBlank(),
                                borderColor = if (!gEmail.isNullOrBlank()) NetflixGreen else tokens.primary
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pName,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = if (!gEmail.isNullOrBlank()) {
                                        "Google Sync · $gEmail"
                                    } else {
                                        "Edit avatar, name & sign in with Google"
                                    },
                                    color = if (!gEmail.isNullOrBlank()) NetflixGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Surface(
                                color = if (!gEmail.isNullOrBlank()) NetflixGreen.copy(alpha = 0.16f) else tokens.onSurface.copy(alpha = 0.1f),
                                contentColor = if (!gEmail.isNullOrBlank()) NetflixGreen else MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (!gEmail.isNullOrBlank()) "Synced" else "Profile",
                                    color = if (!gEmail.isNullOrBlank()) NetflixGreen else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 0b. Playback & Subtitle Studio (Euthopiar-inspired dedicated page)
            if (onOpenPlayback != null) {
                item(key = "playback_entry_card") {
                    AritraSurfaceCard(
                        shape = RoundedCornerShape(24.dp),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenPlayback()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Playback",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${settings.defaultStreamQuality} · ${settings.videoBufferSizeMb} MB buffer · ${settings.audioDecoderMode.shortLabel} audio · Subtitles",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Surface(
                                color = tokens.onSurface.copy(alpha = 0.1f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "Open",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 0c. Appearance & Theme Engine (7 live themes)
            item(key = "appearance_theme_card") {
                AppearanceThemeCard(
                    selectedMode = settings.appThemeMode,
                    onSelectMode = { mode ->
                        aritraHaptics.confirm()
                        viewModel.setAppThemeMode(mode)
                    }
                )
            }

            item(key = "intro_sound") {
                val introSound by viewModel.introSoundEnabled.collectAsStateWithLifecycle()
                SettingsCard(title = "Startup") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Intro sound", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "Plays with the opening animation. Always quiet in silent mode or while other audio is playing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NetflixTextSecondary
                            )
                        }
                        Switch(checked = introSound, onCheckedChange = {
                            aritraHaptics.lightTick()
                            viewModel.setIntroSoundEnabled(it)
                        })
                    }
                }
            }

            // 1. Tracking Accounts (Trakt & Simkl — high-contrast readable buttons!)
            item(key = "tracking_header") {
                Text(
                    text = "Accounts",
                    style = MaterialTheme.typography.labelSmall,
                    color = NetflixTextSecondary,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }

            item(key = "trakt_card") {
                val traktStatus = accounts.firstOrNull { it.provider == TrackingProvider.TRAKT }
                val activeTraktSession = ui.activeAuthSession?.takeIf { it.provider == TrackingProvider.TRAKT }
                TraktAccountCard(
                    status = traktStatus,
                    activeSession = activeTraktSession,
                    clientIdDraft = ui.traktClientIdDraft,
                    clientSecretDraft = ui.traktClientSecretDraft,
                    isStarting = ui.isStartingAuthFor == TrackingProvider.TRAKT,
                    isSyncing = ui.syncingProvider == TrackingProvider.TRAKT,
                    onDraftChange = viewModel::updateTraktDrafts,
                    onSaveCredentials = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.saveTraktCredentials()
                    },
                    onConnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.startLogin(TrackingProvider.TRAKT)
                    },
                    onCopyCode = copyCode,
                    onOpenBrowser = openExternalUrl,
                    onCancelAuth = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.cancelLogin()
                    },
                    onSyncNow = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.syncAccount(TrackingProvider.TRAKT)
                    },
                    onDisconnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.disconnect(TrackingProvider.TRAKT)
                    }
                )
            }

            item(key = "simkl_card") {
                val simklStatus = accounts.firstOrNull { it.provider == TrackingProvider.SIMKL }
                val activeSimklSession = ui.activeAuthSession?.takeIf { it.provider == TrackingProvider.SIMKL }
                SimklAccountCard(
                    status = simklStatus,
                    activeSession = activeSimklSession,
                    clientIdDraft = ui.simklClientIdDraft,
                    isStarting = ui.isStartingAuthFor == TrackingProvider.SIMKL,
                    isSyncing = ui.syncingProvider == TrackingProvider.SIMKL,
                    onDraftChange = viewModel::updateSimklDraft,
                    onSaveCredentials = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.saveSimklCredentials()
                    },
                    onConnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.startLogin(TrackingProvider.SIMKL)
                    },
                    onCopyCode = copyCode,
                    onOpenBrowser = openExternalUrl,
                    onCancelAuth = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.cancelLogin()
                    },
                    onSyncNow = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.syncAccount(TrackingProvider.SIMKL)
                    },
                    onDisconnect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.disconnect(TrackingProvider.SIMKL)
                    }
                )
            }

            // 2. Sources → Watch Progress (Nuvio Sync / Trakt / Simkl — matches reference sheet!)
            item(key = "sources_card") {
                Text(
                    text = "Sources",
                    style = MaterialTheme.typography.labelSmall,
                    color = NetflixTextSecondary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                SettingsCard(title = "Watch Progress") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showProgressSourceSheet = true
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose which source powers resume and Continue Watching.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NetflixTextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Scrobbling remains active for every connected service.",
                                fontSize = 11.sp,
                                color = NetflixTextSecondary.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            Text(
                                text = settings.watchProgressSource.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 3. Watched Threshold Slider
            item(key = "watched_threshold") {
                SettingsCard(title = "Watched threshold") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Playback percentage required to mark a title as watched.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NetflixTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${settings.watchedThresholdPercent}%",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Slider(
                        value = settings.watchedThresholdPercent.toFloat(),
                        onValueChange = { raw ->
                            val snapped = (kotlin.math.round(raw / 5f) * 5).toInt()
                                .coerceIn(Constants.WATCHED_THRESHOLD_MIN, Constants.WATCHED_THRESHOLD_MAX)
                            if (snapped != settings.watchedThresholdPercent) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            viewModel.setWatchedThresholdPercent(snapped)
                        },
                        valueRange = Constants.WATCHED_THRESHOLD_MIN.toFloat()..Constants.WATCHED_THRESHOLD_MAX.toFloat(),
                        steps = 8,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = NetflixRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                        )
                    )
                }
            }

            // 4. Playback Aspect Ratio, Audio & Night Mode Defaults
            item(key = "audio_night_mode") {
                SettingsCard(title = "Playback & Night Mode") {
                    Text("Default video aspect", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        VideoScaleMode.entries.forEach { mode ->
                            val selected = settings.videoScaleMode == mode
                            Surface(
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setVideoScaleMode(mode)
                                    }
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Night Mode preset", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NightMode.entries.forEach { mode ->
                            val selected = settings.nightMode == mode
                            Surface(
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setNightMode(mode)
                                    }
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Default amplification", color = Color.White, fontSize = 14.sp)
                        Text(
                            MpvOptionsBuilder.formatAmplificationDb(settings.audioAmplificationDb),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = settings.audioAmplificationDb.toFloat(),
                        onValueChange = { viewModel.setAudioAmplificationDb(it.toInt()) },
                        valueRange = Constants.AUDIO_AMP_MIN_DB.toFloat()..Constants.AUDIO_AMP_MAX_DB.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = NetflixRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                        )
                    )
                }
            }

            // 5. mpv Decoder Mode
            item(key = "decoder") {
                SettingsCard(title = "mpv Decoding") {
                    DecoderMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setDecoderMode(mode)
                                }
                                .padding(vertical = 5.dp)
                        ) {
                            RadioButton(
                                selected = settings.decoderMode == mode,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setDecoderMode(mode)
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = NetflixTextSecondary)
                            }
                        }
                    }
                }
            }

            // 6. Stream Selection Mode
            item(key = "stream_mode") {
                SettingsCard(title = "Stream Selection") {
                    StreamSelectionMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setStreamSelectionMode(mode)
                                }
                                .padding(vertical = 5.dp)
                        ) {
                            RadioButton(
                                selected = settings.streamSelectionMode == mode,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setStreamSelectionMode(mode)
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = NetflixRed)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = NetflixTextSecondary)
                            }
                        }
                    }
                }
            }

            // 7. Subtitles
            item(key = "subtitles") {
                SettingsCard(title = "Subtitles") {
                    Text(
                        "Font ${settings.subtitleStyle.fontSizeSp}sp · Color ${settings.subtitleStyle.fontColorHex} · Delay ${settings.subtitleStyle.delayMs}ms",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NetflixTextSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSubtitleDialog = true
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = NetflixRed, contentColor = Color.White)
                    ) {
                        Text("Customize Subtitles", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 8. P2P Streaming (powered by Nuvio Engine v0.1.9)
            item(key = "p2p") {
                SettingsCard(title = "P2P Streaming") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("P2P Streaming", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Allow peer-to-peer (torrent) streams", style = MaterialTheme.typography.bodyMedium, color = NetflixTextSecondary)
                        }
                        Switch(checked = settings.p2pEnabled, onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setP2pEnabled(it)
                        })
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide torrent stats", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Hide buffer, seeds, peers and speed during playback", style = MaterialTheme.typography.bodyMedium, color = NetflixTextSecondary)
                        }
                        Switch(checked = settings.hideTorrentStats, onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setHideTorrentStats(it)
                        })
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Torrent profile", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TorrentProfile.entries.forEach { profile ->
                            val selected = settings.torrentProfile == profile
                            Surface(
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setTorrentProfile(profile)
                                    }
                            ) {
                                Text(
                                    text = profile.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Torrent cache size", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    val cachePresets = listOf(0 to "Memory", 2048 to "2 GB", 5120 to "5 GB", 10240 to "10 GB")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        cachePresets.forEach { (mb, label) ->
                            val selected = settings.cacheLimitMb == mb
                            Surface(
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setCacheLimitMb(mb)
                                    }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear cache when closing player", color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Switch(checked = settings.clearCacheOnClose, onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setClearCacheOnClose(it)
                        })
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clear torrent cache", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "${FormatUtils.formatBytes(ui.cacheSizeBytes)} currently used",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NetflixTextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.clearTorrentCache()
                            },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, NetflixDivider)
                        ) {
                            Text("Clear Cache", color = Color.White)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    val trackerSt by viewModel.trackerStatus.collectAsStateWithLifecycle()
                    val updatedLabel = remember(trackerSt.lastUpdatedAtMs) {
                        if (trackerSt.lastUpdatedAtMs <= 0L) {
                            "Built-in verified defaults"
                        } else {
                            val ageMins = ((System.currentTimeMillis() - trackerSt.lastUpdatedAtMs) / 60_000L).coerceAtLeast(0L)
                            when {
                                ageMins < 1L -> "Updated just now"
                                ageMins < 60L -> "Updated ${ageMins}m ago"
                                else -> "Updated ${ageMins / 60L}h ago"
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Public trackers (ngosang + newTrackon)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                if (trackerSt.responsiveCount > 0) {
                                    "Using the ${trackerSt.responsiveCount} fastest · best ${trackerSt.fastestMs} ms · $updatedLabel"
                                } else {
                                    "${trackerSt.totalCount} active (${trackerSt.domainCount} domain · ${trackerSt.ipCount} IP) · $updatedLabel"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = NetflixTextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.refreshTrackers()
                            },
                            enabled = !trackerSt.isRefreshing,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, NetflixDivider)
                        ) {
                            Text(
                                if (trackerSt.isRefreshing) "Updating…" else "Refresh Trackers",
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 9. Optional TMDB Enrichment
            item(key = "tmdb") {
                val haptics = com.aritraflix.app.ui.theme.rememberAritraHaptics()
                var showTmdbSecret by remember { mutableStateOf(false) }

                LaunchedEffect(ui.tmdbVerifiedTick) {
                    if (ui.tmdbVerifiedTick > 0L) {
                        haptics.confirm()
                    }
                }

                SettingsCard(title = "TMDB Metadata Enrichment (Optional)") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable TMDB enrichment", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Adds HD backdrops, logos, cast photos, trailers, certifications, and similar titles.", style = MaterialTheme.typography.bodyMedium, color = NetflixTextSecondary)
                        }
                        Switch(checked = settings.tmdbEnrichmentEnabled, onCheckedChange = {
                            haptics.lightTick()
                            viewModel.setTmdbEnabled(it)
                        })
                    }
                    AnimatedVisibility(visible = settings.tmdbEnrichmentEnabled) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = ui.tmdbKeyDraft,
                                onValueChange = viewModel::updateTmdbKey,
                                label = { Text("TMDB API Key (v3) or Token (v4)") },
                                visualTransformation = if (showTmdbSecret) {
                                    androidx.compose.ui.text.input.VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    TextButton(onClick = {
                                        haptics.lightTick()
                                        showTmdbSecret = !showTmdbSecret
                                    }) {
                                        Text(
                                            text = if (showTmdbSecret) "Hide" else "Show",
                                            color = NetflixTextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                },
                                supportingText = ui.tmdbKeyTypeLabel?.let { label ->
                                    { Text("Detected: $label", color = NetflixTextSecondary, fontSize = 11.sp) }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = darkFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        haptics.lightTick()
                                        viewModel.saveTmdbKey()
                                    },
                                    enabled = !ui.isTestingTmdb,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed, contentColor = Color.White),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save TMDB Key", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.lightTick()
                                        viewModel.testTmdbConnection()
                                    },
                                    enabled = !ui.isTestingTmdb && ui.tmdbKeyDraft.isNotBlank(),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (ui.isTestingTmdb) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Testing…", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    } else {
                                        Text("Test Connection", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                            AnimatedVisibility(visible = ui.tmdbStatusMessage != null) {
                                val (bgColor, fgColor, borderColor) = when (ui.tmdbStatusType) {
                                    TmdbStatusType.VALID -> Triple(
                                        Color(0xFF122B1B),
                                        NetflixGreen,
                                        NetflixGreen.copy(alpha = 0.45f)
                                    )
                                    TmdbStatusType.INVALID -> Triple(
                                        Color(0xFF3A1219),
                                        Color(0xFFFF9AA6),
                                        Color(0xFFFF6B7A).copy(alpha = 0.45f)
                                    )
                                    TmdbStatusType.NETWORK_ERROR -> Triple(
                                        Color(0xFF35280D),
                                        Color(0xFFFFD166),
                                        Color(0xFFFFD166).copy(alpha = 0.45f)
                                    )
                                    TmdbStatusType.IDLE -> Triple(
                                        Color.Transparent,
                                        NetflixTextSecondary,
                                        Color.Transparent
                                    )
                                }
                                Surface(
                                    color = bgColor,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, borderColor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    ) {
                                        if (ui.tmdbStatusType == TmdbStatusType.VALID) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = fgColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = ui.tmdbStatusMessage.orEmpty(),
                                            color = fgColor,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "about") {
                Text(
                    text = "AritraFlix v${BuildConfig.VERSION_NAME} · A Nuvio fork built with minimalism in mind, using mpv as the media player instead of ExoPlayer · libmpv 0.5.1 (mpv 0.40.0) · Nuvio Engine v0.1.9",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NetflixTextSecondary,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }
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

    // Watch Progress Source Bottom Sheet (matches reference screenshot!)
    if (showProgressSourceSheet) {
        AritraModalSheet(
            onDismissRequest = { showProgressSourceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Watch Progress", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Choose the service AritraFlix reads for resume and Continue Watching. Scrobbling remains active for every connected service.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                WatchProgressSource.entries.forEach { source ->
                    val available = when (source) {
                        WatchProgressSource.NUVIO_SYNC -> true
                        WatchProgressSource.TRAKT -> traktConnected
                        WatchProgressSource.SIMKL -> simklConnected
                    }
                    val selected = settings.watchProgressSource == source
                    Surface(
                        color = if (selected) tokens.onSurface.copy(alpha = 0.08f) else Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = available) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setWatchProgressSource(source)
                                showProgressSourceSheet = false
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = source.description,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!available) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Connect ${source.label} first",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = tokens.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TraktAccountCard(
    status: TrackingAccountStatus?,
    activeSession: DeviceAuthSession?,
    clientIdDraft: String,
    clientSecretDraft: String,
    isStarting: Boolean,
    isSyncing: Boolean,
    onDraftChange: (String, String) -> Unit,
    onSaveCredentials: () -> Unit,
    onConnect: () -> Unit,
    onCopyCode: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onCancelAuth: () -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = status?.isConnected == true
    var expanded by remember(isConnected, activeSession != null) {
        mutableStateOf(activeSession != null || (!isConnected && clientIdDraft.isBlank()))
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Lightweight ambient gradient glow behind Trakt card (no offscreen RenderEffect blur pass)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(TraktGradientStart.copy(alpha = 0.22f), TraktGradientEnd.copy(alpha = 0.22f))
                    ),
                    shape = RoundedCornerShape(26.dp)
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(colors = listOf(TraktGradientStart, TraktGradientEnd)))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "trakt",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1).sp,
                            color = Color.White
                        )
                        Text(
                            text = when {
                                activeSession != null -> "Finish connection approval"
                                isConnected -> "Connected as ${status?.username ?: "Trakt user"}"
                                else -> "Sync watched history & scrobble progress"
                            },
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle details",
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }

                if (activeSession != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                text = "Enter this code on Trakt:",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = activeSession.userCode,
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 3.sp
                            )
                            TextButton(onClick = { onCopyCode(activeSession.userCode) }) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy code", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Button(
                        onClick = { onOpenBrowser(activeSession.verificationUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Open Trakt Login", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    OutlinedButton(
                        onClick = onCancelAuth,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = if (isConnected) onSyncNow else onConnect,
                        enabled = !isStarting && !isSyncing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.72f),
                            disabledContentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        when {
                            isStarting || isSyncing -> {
                                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isSyncing) "Syncing…" else "Connecting…", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                            isConnected -> {
                                Icon(Icons.Rounded.Sync, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync now", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            else -> Text("Connect Trakt", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    status?.lastSyncedAtMs?.takeIf { isConnected }?.let { ts ->
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Last synced ${formatSyncTime(ts)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Visit Trakt",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onOpenBrowser("https://trakt.tv/oauth/applications") }
                        )
                        if (isConnected) {
                            Text(
                                text = "Disconnect",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(onClick = onDisconnect)
                            )
                        }
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Text(
                                text = "Quick setup: paste your Trakt Client ID. Client Secret is optional for new PKCE apps.",
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 11.sp
                            )
                            OutlinedTextField(
                                value = clientIdDraft,
                                onValueChange = { onDraftChange(it, clientSecretDraft) },
                                label = { Text("Trakt Client ID") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = translucentFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = clientSecretDraft,
                                onValueChange = { onDraftChange(clientIdDraft, it) },
                                label = { Text("Trakt Client Secret (optional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = translucentFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(onClick = onSaveCredentials, modifier = Modifier.align(Alignment.End)) {
                                Text("Save keys", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimklAccountCard(
    status: TrackingAccountStatus?,
    activeSession: DeviceAuthSession?,
    clientIdDraft: String,
    isStarting: Boolean,
    isSyncing: Boolean,
    onDraftChange: (String) -> Unit,
    onSaveCredentials: () -> Unit,
    onConnect: () -> Unit,
    onCopyCode: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onCancelAuth: () -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = status?.isConnected == true
    var expanded by remember(isConnected, activeSession != null) {
        mutableStateOf(activeSession != null || (!isConnected && clientIdDraft.isBlank()))
    }

    Surface(
        color = NetflixSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, NetflixDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SIMKL",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        color = Color.White
                    )
                    Text(
                        text = when {
                            activeSession != null -> "Finish connection approval"
                            isConnected -> "Connected as ${status?.username ?: "Simkl user"}"
                            else -> "Connect Simkl to sync watched history & scrobbles"
                        },
                        fontSize = 13.sp,
                        color = NetflixTextSecondary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Toggle details",
                    tint = Color.White.copy(alpha = 0.8f)
                )
            }

            if (activeSession != null) {
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = "Enter this code on Simkl:",
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = activeSession.userCode,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp
                        )
                        TextButton(onClick = { onCopyCode(activeSession.userCode) }) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy code", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Button(
                    onClick = { onOpenBrowser(activeSession.verificationUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Open Simkl Login", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = onCancelAuth,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = BorderStroke(1.dp, NetflixDivider),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = if (isConnected) onSyncNow else onConnect,
                    enabled = !isStarting && !isSyncing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        disabledContainerColor = Color.White.copy(alpha = 0.72f),
                        disabledContentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    when {
                        isStarting || isSyncing -> {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isSyncing) "Syncing…" else "Connecting…", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        isConnected -> {
                            Icon(Icons.Rounded.Sync, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync now", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        else -> Text("Connect Simkl", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                status?.lastSyncedAtMs?.takeIf { isConnected }?.let { ts ->
                    Surface(
                        color = Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Last synced ${formatSyncTime(ts)}",
                            color = NetflixTextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Visit Simkl",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onOpenBrowser("https://simkl.com/settings/developer") }
                    )
                    if (isConnected) {
                        Text(
                            text = "Disconnect",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onDisconnect)
                        )
                    }
                }

                AnimatedVisibility(visible = expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            text = "Supports both AUTH V2 ('TV, devices & command line') and legacy V1 Client IDs automatically. No Client Secret needed.",
                            color = NetflixTextSecondary,
                            fontSize = 11.sp
                        )
                        OutlinedTextField(
                            value = clientIdDraft,
                            onValueChange = onDraftChange,
                            label = { Text("Simkl Client ID") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = darkFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = onSaveCredentials, modifier = Modifier.align(Alignment.End)) {
                            Text("Save Client ID", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun formatSyncTime(epochMs: Long): String = runCatching {
    SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()).format(Date(epochMs))
}.getOrDefault("just now")

@Composable
private fun AppearanceThemeCard(
    selectedMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit
) {
    val tokens = LocalAritraTheme.current
    val onPrimary = ensureReadableTextColor(tokens.primary)
    val modes = AppThemeMode.entries

    AritraSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Appearance & Theme",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Applies instantly across all screens, sheets & dialogs",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = tokens.primary.copy(alpha = 0.16f),
                    contentColor = tokens.primary,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.5.dp, tokens.primary.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = selectedMode.displayName.substringBefore(" ("),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3 rows of 2 equal cards + 1 full-width card for Pitch Black AMOLED (no nested scroll!)
            val pairs = modes.take(6).chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pairs.forEach { rowModes ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowModes.forEach { mode ->
                            ThemePreviewTile(
                                mode = mode,
                                selected = mode == selectedMode,
                                accentColor = tokens.primary,
                                onAccentColor = onPrimary,
                                onClick = { onSelectMode(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                modes.drop(6).forEach { mode ->
                    ThemePreviewTile(
                        mode = mode,
                        selected = mode == selectedMode,
                        accentColor = tokens.primary,
                        onAccentColor = onPrimary,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewTile(
    mode: AppThemeMode,
    selected: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAritraTheme.current
    val previewBg = Color(mode.previewBgHex)
    val previewCard = Color(mode.previewCardHex)
    val previewAccent = Color(mode.previewAccentHex)
    val previewBorder = Color(mode.previewBorderHex)
    val shape = RoundedCornerShape(18.dp)

    val tileBg = if (selected) tokens.surfaceContainerHigh else tokens.surfaceContainerLow
    val tileBorder = if (selected) accentColor else tokens.outlineVariant

    Surface(
        color = tileBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = BorderStroke(if (selected) 2.dp else 1.dp, tileBorder),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box {
            if (selected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                // Miniature live theme swatch preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(previewBg)
                ) {
                    if (mode == AppThemeMode.SOFT_BLUR || mode == AppThemeMode.DYNAMIC_SCREEN) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            previewAccent.copy(alpha = 0.28f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    } else if (mode == AppThemeMode.IOS_GLASS || mode == AppThemeMode.FROSTED_GLASS) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            previewAccent.copy(alpha = 0.20f),
                                            Color(0xFF10203A),
                                            previewBg
                                        )
                                    )
                                )
                        )
                    }
                    // Mini surface card inside preview
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.84f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(previewCard)
                            .padding(horizontal = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 16.dp, height = 8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(previewAccent)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 42.dp, height = 4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.85f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = 28.dp, height = 3.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.42f))
                                )
                            }
                        }
                    }
                    // Preview border ring
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, previewBorder),
                        modifier = Modifier.matchParentSize()
                    ) {}

                    if (selected) {
                        Surface(
                            color = accentColor,
                            contentColor = onAccentColor,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(18.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = onAccentColor,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = mode.displayName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = mode.shortDescription,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    AritraSurfaceCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun darkFieldColors() = aritraOutlinedTextFieldColors()

@Composable
private fun translucentFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.Black.copy(alpha = 0.22f),
    unfocusedContainerColor = Color.Black.copy(alpha = 0.16f),
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
    cursorColor = Color.White
)
