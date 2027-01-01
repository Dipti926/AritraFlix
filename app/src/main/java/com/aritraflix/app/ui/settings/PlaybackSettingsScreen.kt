package com.aritraflix.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritraflix.app.domain.model.AudioDecoderMode
import com.aritraflix.app.domain.model.CaptionAnimationStyle
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.CaptionEdgeStyle
import com.aritraflix.app.domain.model.CaptionHorizontalAlign
import com.aritraflix.app.domain.model.CaptionVerticalPosition
import com.aritraflix.app.domain.model.DecoderMode
import com.aritraflix.app.domain.model.PlaybackLanguageOptions
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitlePreset
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.engine.player.HttpStreamAccelerator
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixTextSecondary

private val PlaybackBg = Color(0xFF000000)
private val PlaybackCard = Color(0xFF101114)
private val PlaybackCardBorder = Color(0x1AFFFFFF)
private val PlaybackTrackBg = Color(0xFF0B0C0F)
private val PlaybackTrackBorder = Color(0x1EFFFFFF)
private val PlaybackDivider = Color(0x14FFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var previewBright by remember { mutableStateOf(false) }
    var replayKey by remember { mutableIntStateOf(0) }
    var showAudioLangSheet by remember { mutableStateOf(false) }
    var showSubtitleLangSheet by remember { mutableStateOf(false) }
    var showSubtitleStudio by remember { mutableStateOf(false) }
    var showCustomEffectsDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    val qualityOptions = remember { listOf("Auto", "1080p", "720p", "480p") }
    val bufferOptions = remember { listOf(25, 50, 75, 100) }
    val seekOptions = remember { listOf(5, 10, 15, 30) }

    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    com.aritraflix.app.ui.components.AritraScreenContainer(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
        // Editorial top bar matching reference screenshot
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Surface(
                color = Color(0xFF111216),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item(key = "title") {
                Text(
                    text = "Playback",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.7).sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                )
            }

            // Section 1: Video & streaming
            item(key = "section_video_header") {
                PlaybackSectionHeader("Video & streaming")
            }

            item(key = "section_video_card") {
                PlaybackGroupCard {
                    // Default stream quality
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "Default stream quality",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Adaptive resolution on playback start",
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = qualityOptions,
                            selected = settings.defaultStreamQuality,
                            labelFor = { it },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setDefaultStreamQuality(it)
                            }
                        )
                    }

                    RowDivider()

                    // Video buffer size
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Video buffer size",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${settings.videoBufferSizeMb} MB",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = bufferOptions,
                            selected = settings.videoBufferSizeMb,
                            labelFor = { "${it}M" },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setVideoBufferSizeMb(it)
                            }
                        )
                    }

                    RowDivider()

                    // Smart stream failover
                    PlaybackToggleRow(
                        title = "Smart stream failover",
                        subtitle = "Switch backup links on stall",
                        checked = settings.smartStreamFailover,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setSmartStreamFailover(it)
                        }
                    )

                    RowDivider()

                    // Allow P2P torrent streams
                    PlaybackToggleRow(
                        title = "Allow P2P torrent streams",
                        subtitle = "Include BitTorrent & magnet links",
                        checked = settings.p2pEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setP2pEnabled(it)
                        }
                    )

                    RowDivider()

                    // 3-way mpv Decoder selector
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "Video decoder",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = settings.decoderMode.description,
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = DecoderMode.entries,
                            selected = settings.decoderMode,
                            labelFor = { mode ->
                                when (mode) {
                                    DecoderMode.AUTO -> "HW"
                                    DecoderMode.HARDWARE -> "Copy"
                                    DecoderMode.SOFTWARE -> "SW"
                                }
                            },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setDecoderMode(it)
                            }
                        )
                    }

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Multi-Connection HTTP Accelerator",
                        subtitle = "Opens parallel connections to speed up throttled HTTP/HDHub4u hosters",
                        checked = settings.httpAcceleratorEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setHttpAcceleratorEnabled(it)
                        }
                    )
                    if (settings.httpAcceleratorEnabled) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            MonochromeSegmentedControl(
                                options = HttpStreamAccelerator.WORKER_OPTIONS,
                                selected = settings.httpAcceleratorConnections,
                                labelFor = { "$it connections" },
                                onSelect = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setHttpAcceleratorConnections(it)
                                }
                            )
                        }
                    }

                    RowDivider()

                    // Opt-in Experimental GPU-Next Renderer (OFF by default — vo=gpu is rock-solid)
                    PlaybackToggleRow(
                        title = "Experimental GPU-Next Renderer",
                        subtitle = "Switches from stable vo=gpu to vo=gpu-next. Keep OFF if frames freeze or stutter on Adreno/MediaTek.",
                        checked = settings.experimentalGpuNextEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setExperimentalGpuNextEnabled(it)
                        }
                    )
                }
            }

            // Section 1b: HDR & Video Effects
            item(key = "section_hdr_effects_header") {
                PlaybackSectionHeader("HDR & Video Effects")
            }

            item(key = "section_hdr_effects_card") {
                PlaybackGroupCard {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "HDR handling mode",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = settings.hdrHandlingMode.description,
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = com.aritraflix.app.domain.model.HdrHandlingMode.entries,
                            selected = settings.hdrHandlingMode,
                            labelFor = { mode ->
                                when (mode) {
                                    com.aritraflix.app.domain.model.HdrHandlingMode.AUTO -> "Auto"
                                    com.aritraflix.app.domain.model.HdrHandlingMode.FILMIC_TONE_MAP -> "Tone-Map"
                                    com.aritraflix.app.domain.model.HdrHandlingMode.NATIVE_HDR_PASSTHROUGH -> "Native HDR"
                                }
                            },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setHdrHandlingMode(it)
                            }
                        )
                    }

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Remember last video effect",
                        subtitle = "Keep the selected shader effect across videos",
                        checked = settings.rememberLastVideoEffect,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setRememberLastVideoEffect(it)
                        }
                    )

                    RowDivider()

                    PlaybackNavigationRow(
                        title = "Edit video effects",
                        value = if (settings.customVideoEffects.isEmpty()) "Add custom" else "${settings.customVideoEffects.size} custom",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCustomEffectsDialog = true
                        }
                    )
                }
            }

            // Section 2: Audio
            item(key = "section_audio_header") {
                PlaybackSectionHeader("Audio")
            }

            item(key = "section_audio_card") {
                PlaybackGroupCard {
                    PlaybackNavigationRow(
                        title = "Default audio language",
                        value = PlaybackLanguageOptions.labelForAudio(settings.preferredAudioLanguage),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAudioLangSheet = true
                        }
                    )

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Digital Audio Passthrough (HDMI / AVR)",
                        subtitle = "Enable for HDMI/AVR receivers supporting AC3/EAC3/DTS/TrueHD. Keep OFF for wired IEMs/headphones to use Bit-Perfect PCM.",
                        checked = settings.audioPassthrough,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setAudioPassthrough(it)
                        }
                    )

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Bit-Perfect USB-DAC Mode",
                        subtitle = "Bypasses Android's system resampler on Android 14+ when a USB-C DAC is attached",
                        checked = settings.bitPerfectUsbEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setBitPerfectUsbEnabled(it)
                        }
                    )

                    RowDivider()

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "Headphone / IEM Stereo Mode",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = settings.iemStereoMode.description,
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = com.aritraflix.app.domain.model.IemStereoMode.entries,
                            selected = settings.iemStereoMode,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setIemStereoMode(it)
                            }
                        )
                    }

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Volume Boost (up to 200%)",
                        subtitle = "Off by default in Bit-Perfect mode to prevent digital clipping on IEMs",
                        checked = settings.allowVolumeBoost,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setAllowVolumeBoost(it)
                        }
                    )

                    RowDivider()

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "Audio decoder",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "libmpv AudioTrack with DRC disabled preserves full dynamic range",
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = AudioDecoderMode.entries,
                            selected = settings.audioDecoderMode,
                            labelFor = { it.label },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setAudioDecoderMode(it)
                            }
                        )
                    }
                }
            }

            // Section 3: Controls & automation
            item(key = "section_controls_header") {
                PlaybackSectionHeader("Controls & automation")
            }

            item(key = "section_controls_card") {
                PlaybackGroupCard {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                        Text(
                            text = "Seek interval",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Double-tap & skip button duration",
                            color = NetflixTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        MonochromeSegmentedControl(
                            options = seekOptions,
                            selected = settings.seekIntervalSeconds,
                            labelFor = { "${it}s" },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setSeekIntervalSeconds(it)
                            }
                        )
                    }

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Auto-play next episode",
                        subtitle = "Starts the next episode automatically",
                        checked = settings.autoPlayNextEpisode,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setAutoPlayNextEpisode(it)
                        }
                    )

                    RowDivider()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (settings.autoPlayNextEpisode) 1f else 0.45f)
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Text(
                            text = "Countdown duration",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        MonochromeStepper(
                            value = settings.countdownDurationSeconds,
                            unit = "s",
                            min = 3,
                            max = 30,
                            step = 1,
                            enabled = settings.autoPlayNextEpisode,
                            onValueChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setCountdownDurationSeconds(it)
                            }
                        )
                    }

                    RowDivider()

                    PlaybackToggleRow(
                        title = "Auto-skip intro",
                        subtitle = "Skips opening & outro credits",
                        checked = settings.autoSkipIntro,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setAutoSkipIntro(it)
                        }
                    )

                    AnimatedVisibility(
                        visible = settings.autoSkipIntro,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column {
                            RowDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Intro duration", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("Skip length at episode start", color = NetflixTextSecondary, fontSize = 11.sp)
                                }
                                MonochromeStepper(
                                    value = settings.skipIntroDurationSeconds,
                                    unit = "s",
                                    min = 10,
                                    max = 180,
                                    step = 5,
                                    enabled = true,
                                    onValueChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setSkipIntroDurationSeconds(it)
                                    }
                                )
                            }
                            RowDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Outro duration", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("Trigger next before end credits", color = NetflixTextSecondary, fontSize = 11.sp)
                                }
                                MonochromeStepper(
                                    value = settings.skipOutroDurationSeconds,
                                    unit = "s",
                                    min = 10,
                                    max = 180,
                                    step = 5,
                                    enabled = true,
                                    onValueChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setSkipOutroDurationSeconds(it)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Subtitles (clean Netflix-style — only font style, size, color, vertical & horizontal offset)
            item(key = "section_subtitles_header") {
                PlaybackSectionHeader("Subtitles")
            }

            item(key = "section_subtitles_card") {
                val style = settings.subtitleStyle
                val swatches = remember {
                    listOf("#FFFFFF", "#FFD54F", "#80DEEA", "#A5D6A7", "#FFAB91", "#CFD8DC")
                }
                PlaybackGroupCard {
                    // Font style
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text("Font style", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        MonochromeSegmentedControl(
                            options = SubtitleFont.entries,
                            selected = style.fontFamily,
                            labelFor = { it.label },
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setSubtitleStyle(style.copy(fontFamily = it))
                            }
                        )
                    }

                    RowDivider()

                    // Font size
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Text("Font size", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        MonochromeStepper(
                            value = style.fontSizeSp,
                            unit = "sp",
                            min = 12,
                            max = 34,
                            step = 2,
                            enabled = true,
                            onValueChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setSubtitleStyle(style.copy(fontSizeSp = it))
                            }
                        )
                    }

                    RowDivider()

                    // Font color
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text("Font color", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            swatches.forEach { hex ->
                                val c = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
                                val selected = style.fontColorHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 34.dp else 28.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.setSubtitleStyle(style.copy(fontColorHex = hex))
                                        }
                                )
                            }
                        }
                    }

                    RowDivider()

                    // Vertical offset
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Vertical offset", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${style.verticalOffsetPx}dp", color = NetflixTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Slider(
                            value = style.verticalOffsetPx.toFloat(),
                            onValueChange = { viewModel.setSubtitleStyle(style.copy(verticalOffsetPx = it.toInt().coerceIn(8, 200))) },
                            valueRange = 8f..200f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            )
                        )
                    }

                    RowDivider()

                    // Horizontal offset
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Horizontal offset", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (style.horizontalOffsetDp == 0) "Center" else "${style.horizontalOffsetDp}dp",
                                color = if (style.horizontalOffsetDp != 0) Color.White else NetflixTextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable {
                                    if (style.horizontalOffsetDp != 0) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setSubtitleStyle(style.copy(horizontalOffsetDp = 0))
                                    }
                                }
                            )
                        }
                        Slider(
                            value = style.horizontalOffsetDp.toFloat(),
                            onValueChange = { viewModel.setSubtitleStyle(style.copy(horizontalOffsetDp = it.toInt().coerceIn(-120, 120))) },
                            valueRange = -120f..120f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            )
                        )
                    }

                    RowDivider()

                    PlaybackNavigationRow(
                        title = "Default subtitle language",
                        value = PlaybackLanguageOptions.labelForSubtitle(settings.preferredSubtitleLanguage),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSubtitleLangSheet = true
                        }
                    )

                    RowDivider()

                    PlaybackToggleRow(
                        title = "External online subtitles",
                        subtitle = "OpenSubtitles & SubDL lookup",
                        checked = settings.externalSubtitlesEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setExternalSubtitlesEnabled(it)
                        }
                    )
                }
            }

            // Reset playback defaults pill button
            item(key = "reset_defaults") {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = PlaybackCard,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, PlaybackCardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showResetDialog = true
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Reset playback defaults",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
    }

    if (showAudioLangSheet) {
        LanguagePickerSheet(
            title = "Default audio language",
            options = PlaybackLanguageOptions.audioLanguages,
            selectedCode = settings.preferredAudioLanguage,
            onSelect = {
                viewModel.setPreferredAudioLanguage(it)
                showAudioLangSheet = false
            },
            onDismiss = { showAudioLangSheet = false }
        )
    }

    if (showSubtitleLangSheet) {
        LanguagePickerSheet(
            title = "Default subtitle language",
            options = PlaybackLanguageOptions.subtitleLanguages,
            selectedCode = settings.preferredSubtitleLanguage,
            onSelect = {
                viewModel.setPreferredSubtitleLanguage(it)
                showSubtitleLangSheet = false
            },
            onDismiss = { showSubtitleLangSheet = false }
        )
    }

    if (showCustomEffectsDialog) {
        CustomVideoEffectsDialog(
            effects = settings.customVideoEffects,
            onSaveEffect = { viewModel.saveCustomVideoEffect(it) },
            onDeleteEffect = { viewModel.deleteCustomVideoEffect(it) },
            onDismiss = { showCustomEffectsDialog = false }
        )
    }

    if (showResetDialog) {
        val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
        com.aritraflix.app.ui.components.AritraAlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset playback defaults?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "All streaming, audio, automation, and subtitle style settings will return to their battery-optimized defaults.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetPlaybackDefaults()
                        replayKey++
                        showResetDialog = false
                    }
                ) {
                    Text("Reset", color = tokens.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

@Composable
private fun PlaybackSectionHeader(title: String) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 0.dp)
    )
}

@Composable
private fun PlaybackGroupCard(content: @Composable () -> Unit) {
    com.aritraflix.app.ui.components.AritraSurfaceCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = com.aritraflix.app.ui.theme.LocalAritraTheme.current.outlineVariant,
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun PlaybackToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = NetflixTextSecondary,
                fontSize = 12.sp
            )
        }
        MonochromePillSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PlaybackNavigationRow(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotBlank()) {
            Text(
                text = value,
                color = NetflixTextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = NetflixTextSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun <T> MonochromeSegmentedControl(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Surface(
        color = PlaybackTrackBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PlaybackTrackBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
        ) {
            options.forEachIndexed { idx, option ->
                val isSelected = option == selected
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (isSelected) Color.White else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(option) }
                        )
                ) {
                    Text(
                        text = labelFor(option),
                        color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (idx < options.lastIndex && !isSelected && options[idx + 1] != selected) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                }
            }
        }
    }
}

@Composable
private fun MonochromePillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val trackColor = if (checked) Color.White else Color(0xFF1F2127)
    val thumbColor = if (checked) Color.Black else Color.White
    val borderColor = if (checked) Color.White else Color.White.copy(alpha = 0.2f)
    Box(
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
private fun MonochromeStepper(
    value: Int,
    unit: String,
    min: Int,
    max: Int,
    step: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    Surface(
        color = PlaybackTrackBg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, PlaybackTrackBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled && value > min) {
                        onValueChange((value - step).coerceAtLeast(min))
                    }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease",
                    tint = Color.White.copy(alpha = if (enabled && value > min) 0.9f else 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = "$value$unit",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(38.dp)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled && value < max) {
                        onValueChange((value + step).coerceAtMost(max))
                    }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase",
                    tint = Color.White.copy(alpha = if (enabled && value < max) 0.9f else 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PreviewSceneChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/**
 * Battery-safe single-shot animated cinema preview stage inspired by Euthopiar.
 * Animations fire ONLY on initial render, style/animation change, or tapping Replay — ZERO idle looping.
 */
@Composable
private fun SubtitleLivePreviewStage(
    style: SubtitleStyle,
    isBrightScene: Boolean,
    replayKey: Int
) {
    val animProgress = remember { Animatable(1f) }
    LaunchedEffect(replayKey, style.animationStyle) {
        if (style.animationStyle == CaptionAnimationStyle.NONE) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = animProgress.value
    val textColor = remember(style.fontColorHex) {
        val hex = style.fontColorHex.trim().removePrefix("#")
        hex.toLongOrNull(16)?.let { Color(0xFF000000 or (it and 0xFFFFFF)) } ?: Color.White
    }
    val fontFamily = when (style.fontFamily) {
        SubtitleFont.SERIF -> FontFamily.Serif
        SubtitleFont.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val shadow = when (style.edgeStyle) {
        CaptionEdgeStyle.NONE -> null
        CaptionEdgeStyle.DROP_SHADOW -> Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 6f)
        CaptionEdgeStyle.CRISP_OUTLINE -> Shadow(Color.Black, Offset(1f, 1f), 2f)
        CaptionEdgeStyle.SOFT_GLOW -> Shadow(Color.Black.copy(alpha = 0.9f), Offset.Zero, 14f)
    }
    val bgAlpha = (style.backgroundOpacityPercent.coerceIn(15, 95) / 100f)
    val boxShape = when (style.backgroundStyle) {
        CaptionBackgroundStyle.SOLID_BOX -> RoundedCornerShape(6.dp)
        else -> RoundedCornerShape(50)
    }
    val boxColor = when (style.backgroundStyle) {
        CaptionBackgroundStyle.NONE -> Color.Transparent
        CaptionBackgroundStyle.SOFT_PILL -> Color(0xFF000000).copy(alpha = bgAlpha)
        CaptionBackgroundStyle.GLASS_PILL -> Color(0xFF1A1B20).copy(alpha = bgAlpha * 0.88f)
        CaptionBackgroundStyle.SOLID_BOX -> Color(0xFF000000).copy(alpha = bgAlpha)
    }
    val boxBorder = if (style.backgroundStyle == CaptionBackgroundStyle.GLASS_PILL) {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    } else null

    val stageBg = if (isBrightScene) {
        Brush.verticalGradient(listOf(Color(0xFFC4CCD6), Color(0xFFE7EBEF), Color(0xFFA6AEB9)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF111824), Color(0xFF2B2A26), Color(0xFF07080B)))
    }

    val captionAlignment = when (style.verticalPosition) {
        CaptionVerticalPosition.TOP -> when (style.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.TopStart
            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
            CaptionHorizontalAlign.END -> Alignment.TopEnd
        }
        CaptionVerticalPosition.LOWER_THIRD,
        CaptionVerticalPosition.BOTTOM -> when (style.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.BottomStart
            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
            CaptionHorizontalAlign.END -> Alignment.BottomEnd
        }
    }

    val verticalPad = when (style.verticalPosition) {
        CaptionVerticalPosition.TOP -> 16.dp
        CaptionVerticalPosition.LOWER_THIRD -> 34.dp
        CaptionVerticalPosition.BOTTOM -> 22.dp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(stageBg)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
    ) {
        // Subtle cinema horizon glow matching screenshot
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = if (isBrightScene) {
                            listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                        } else {
                            listOf(Color(0xFF5D5342).copy(alpha = 0.42f), Color.Transparent)
                        },
                        radius = 420f
                    )
                )
        )

        // Subtle viewfinder corner L-brackets
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val len = 10.dp.toPx()
            val stroke = 1.2.dp.toPx()
            val c = if (isBrightScene) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.32f)
            // Top-left
            drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Round)
            drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Round)
            // Top-right
            drawLine(c, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width, 0f), Offset(size.width, len), stroke, StrokeCap.Round)
        }

        // Animated sample caption
        Surface(
            color = boxColor,
            shape = boxShape,
            border = boxBorder,
            modifier = Modifier
                .align(captionAlignment)
                .padding(horizontal = 16.dp, vertical = verticalPad)
                .graphicsLayer {
                    alpha = when (style.animationStyle) {
                        CaptionAnimationStyle.NONE -> 1f
                        else -> p
                    }
                    translationY = when (style.animationStyle) {
                        CaptionAnimationStyle.SLIDE_UP -> (1f - p) * 18f
                        else -> 0f
                    }
                    val scale = when (style.animationStyle) {
                        CaptionAnimationStyle.SCALE_POP -> 0.88f + (0.12f * p)
                        CaptionAnimationStyle.OPTICAL_FOCUS -> 1.08f - (0.08f * p)
                        else -> 1f
                    }
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Text(
                text = "\"We'll always have Paris.\"",
                color = textColor,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = (style.fontSizeSp * 0.78f).coerceIn(11f, 22f).sp,
                    fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Medium,
                    shadow = shadow
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    horizontal = if (style.backgroundStyle == CaptionBackgroundStyle.NONE) 2.dp else 14.dp,
                    vertical = if (style.backgroundStyle == CaptionBackgroundStyle.NONE) 2.dp else 6.dp
                )
            )
        }

        // Bottom minimal timeline bar & timestamp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(if (isBrightScene) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.46f)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (isBrightScene) Color.Black.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.9f))
                )
            }
            Text(
                text = "01:14:22",
                color = if (isBrightScene) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.72f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguagePickerSheet(
    title: String,
    options: List<Pair<String, String>>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    com.aritraflix.app.ui.components.AritraModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(380.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                items(options, key = { it.first }) { (code, label) ->
                    val selected = code.equals(selectedCode, ignoreCase = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) tokens.onSurface.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable { onSelect(code) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = label,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleStudioSheet(
    style: SubtitleStyle,
    onUpdate: (SubtitleStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    val onPrimary = com.aritraflix.app.ui.theme.ensureReadableTextColor(tokens.primary)
    var replayKey by remember { mutableIntStateOf(0) }
    var brightPreview by remember { mutableStateOf(false) }

    val colorSwatches = remember {
        listOf(
            "#FFFFFF" to "White",
            "#FFD54F" to "Yellow",
            "#80DEEA" to "Cyan",
            "#A5D6A7" to "Mint",
            "#FFAB91" to "Coral",
            "#CFD8DC" to "Silver"
        )
    }

    com.aritraflix.app.ui.components.AritraModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Subtitle studio", color = MaterialTheme.colorScheme.onSurface, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = MaterialTheme.colorScheme.onSurface)
                }
            }

            SubtitleLivePreviewStage(
                style = style,
                isBrightScene = brightPreview,
                replayKey = replayKey
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                val activePreset = SubtitlePreset.matching(style)
                SubtitlePreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    val chipBg = if (selected) tokens.primary else tokens.cardBackground
                    val chipFg = if (selected) onPrimary else MaterialTheme.colorScheme.onSurface
                    Surface(
                        color = chipBg,
                        contentColor = chipFg,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (selected) tokens.primary else tokens.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdate(preset.applyPreservingPlacement(style))
                                replayKey++
                            }
                    ) {
                        Text(
                            text = preset.label,
                            color = chipFg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            PlaybackGroupCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("Font size", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    MonochromeStepper(
                        value = style.fontSizeSp,
                        unit = "sp",
                        min = 12,
                        max = 34,
                        step = 2,
                        enabled = true,
                        onValueChange = { onUpdate(style.copy(fontSizeSp = it)) }
                    )
                }
                RowDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Font style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = SubtitleFont.entries,
                        selected = style.fontFamily,
                        labelFor = { it.label },
                        onSelect = { onUpdate(style.copy(fontFamily = it)) }
                    )
                }
                RowDivider()
                PlaybackToggleRow(
                    title = "Bold text",
                    subtitle = "Improves readability over action scenes",
                    checked = style.isBold,
                    onCheckedChange = { onUpdate(style.copy(isBold = it)) }
                )
                RowDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Text color", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        colorSwatches.forEach { (hex, _) ->
                            val swatchColor = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
                            val selected = style.fontColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 34.dp else 28.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdate(style.copy(fontColorHex = hex))
                                    }
                            )
                        }
                    }
                }
            }

            PlaybackGroupCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Text edge", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = CaptionEdgeStyle.entries,
                        selected = style.edgeStyle,
                        labelFor = { it.shortLabel },
                        onSelect = {
                            val thickness = when (it) {
                                CaptionEdgeStyle.NONE -> 0
                                CaptionEdgeStyle.DROP_SHADOW -> 1
                                CaptionEdgeStyle.CRISP_OUTLINE -> 3
                                CaptionEdgeStyle.SOFT_GLOW -> 2
                            }
                            onUpdate(style.copy(edgeStyle = it, outlineThickness = thickness))
                        }
                    )
                }
                RowDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Background style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = CaptionBackgroundStyle.entries,
                        selected = style.backgroundStyle,
                        labelFor = { it.shortLabel },
                        onSelect = { onUpdate(style.copy(backgroundStyle = it)) }
                    )
                }
                AnimatedVisibility(visible = style.backgroundStyle != CaptionBackgroundStyle.NONE) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Background opacity", color = NetflixTextSecondary, fontSize = 12.sp)
                            Text("${style.backgroundOpacityPercent}%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = style.backgroundOpacityPercent.toFloat(),
                            onValueChange = { onUpdate(style.copy(backgroundOpacityPercent = it.toInt().coerceIn(15, 95))) },
                            valueRange = 15f..95f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
                RowDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Caption animation", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = listOf(
                            CaptionAnimationStyle.NONE,
                            CaptionAnimationStyle.FADE,
                            CaptionAnimationStyle.SLIDE_UP,
                            CaptionAnimationStyle.SCALE_POP
                        ),
                        selected = style.animationStyle,
                        labelFor = { it.shortLabel },
                        onSelect = {
                            onUpdate(style.copy(animationStyle = it))
                            replayKey++
                        }
                    )
                }
            }

            PlaybackGroupCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Position", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = CaptionVerticalPosition.entries,
                        selected = style.verticalPosition,
                        labelFor = { it.label },
                        onSelect = { onUpdate(style.copy(verticalPosition = it)) }
                    )
                }
                RowDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Alignment", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    MonochromeSegmentedControl(
                        options = CaptionHorizontalAlign.entries,
                        selected = style.horizontalAlign,
                        labelFor = { it.label },
                        onSelect = { onUpdate(style.copy(horizontalAlign = it)) }
                    )
                }
                RowDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text("Sync delay", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    MonochromeStepper(
                        value = (style.delayMs / 100L).toInt(),
                        unit = "×0.1s",
                        min = -50,
                        max = 50,
                        step = 1,
                        enabled = true,
                        onValueChange = { onUpdate(style.copy(delayMs = it * 100L)) }
                    )
                }
            }
        }
    }
}
