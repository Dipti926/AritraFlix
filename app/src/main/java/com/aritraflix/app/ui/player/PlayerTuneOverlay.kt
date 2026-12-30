package com.aritraflix.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.core.Constants
import com.aritraflix.app.domain.model.NightMode
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.IemStereoMode
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.engine.player.AudiophileAudioStatus
import com.aritraflix.app.engine.player.MpvOptionsBuilder
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.ensureReadableTextColor
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class PanelTab(val label: String, val icon: ImageVector) {
    AUDIO("Audio", Icons.Rounded.GraphicEq),
    SYNC("Sync", Icons.Rounded.Sync),
    PICTURE("Picture", Icons.Rounded.AutoAwesome)
}

/**
 * Sleek right-side glassmorphic Audio, Sync & Display tuning sheet.
 * Adapts to all 7 [AppThemeMode]s with guaranteed WCAG contrast and lets the user
 * preview Morphe-inspired display presets and fine-tune sliders live over video.
 */
@Composable
internal fun PlayerTuneOverlay(
    activeTab: PanelTab,
    onTabSelect: (PanelTab) -> Unit,
    activeAudioTrackName: String,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    amplificationDb: Int,
    keepAmplification: Boolean,
    nightMode: NightMode,
    audioStatus: AudiophileAudioStatus,
    bitPerfectUsbEnabled: Boolean,
    iemStereoMode: IemStereoMode,
    allowVolumeBoost: Boolean,
    pictureConfig: VideoPictureConfig,
    onOpenAudioTracks: () -> Unit,
    onAudioDelayChange: (Long) -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onAmplificationChange: (Int) -> Unit,
    onToggleKeepAmplification: () -> Unit,
    onNightModeSelect: (NightMode) -> Unit,
    onToggleBitPerfectUsb: () -> Unit,
    onIemStereoModeSelect: (IemStereoMode) -> Unit,
    onToggleAllowVolumeBoost: () -> Unit,
    onSelectPicturePreset: (VideoPicturePreset) -> Unit,
    onPictureSlidersChange: (Float, Float, Float) -> Unit,
    onResetPicture: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalAritraTheme.current
    val haptics = rememberAritraHaptics()
    val sheetBg = if (tokens.isGlass) {
        tokens.modalBackground.copy(alpha = 0.88f)
    } else if (tokens.isAmoled) {
        Color(0xF2060609)
    } else {
        Color(0xEA101219)
    }
    val contentFg = ensureReadableTextColor(sheetBg, preferredLight = tokens.onSurface, backdropForTranslucent = Color.Black)
    val mutedFg = contentFg.copy(alpha = 0.68f)
    val onPrimary = ensureReadableTextColor(tokens.primary)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)

    Surface(
        color = Color.Transparent,
        contentColor = contentFg,
        shape = sheetShape,
        border = BorderStroke(tokens.cardBorderWidthDp.dp, tokens.cardBorder),
        modifier = modifier
            .fillMaxHeight()
            .widthIn(min = 340.dp, max = 415.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Box {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(sheetBg, sheetShape)
            )
            if (tokens.topHighlightAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = tokens.topHighlightAlpha),
                                0.25f to Color.Transparent
                            ),
                            sheetShape
                        )
                )
            }

            CompositionLocalProvider(LocalContentColor provides contentFg) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = tokens.primary.copy(alpha = 0.18f),
                            contentColor = tokens.primary,
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Tune, null, tint = tokens.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Audio & Display",
                                color = contentFg,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = when (activeTab) {
                                    PanelTab.AUDIO -> "Track, boost & dialogue clarity"
                                    PanelTab.SYNC -> "Align audio & subtitles"
                                    PanelTab.PICTURE -> "Live GPU · saved automatically"
                                },
                                color = mutedFg,
                                fontSize = 11.sp
                            )
                        }
                        Surface(
                            color = contentFg.copy(alpha = 0.10f),
                            contentColor = contentFg,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.lightTick()
                                    onDismiss()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, "Close", tint = contentFg, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // M3 Expressive Segmented Pill Tabs
                    Surface(
                        color = Color.Black.copy(alpha = 0.34f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.75.dp, contentFg.copy(alpha = 0.10f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(4.dp)
                        ) {
                            PanelTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val tabBg by animateColorAsState(
                                    targetValue = if (selected) tokens.primary else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "tuneTabBg"
                                )
                                val tabFg by animateColorAsState(
                                    targetValue = if (selected) onPrimary else mutedFg,
                                    animationSpec = tween(180),
                                    label = "tuneTabFg"
                                )
                                Surface(
                                    color = tabBg,
                                    contentColor = tabFg,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            haptics.lightTick()
                                            onTabSelect(tab)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                    ) {
                                        Icon(tab.icon, null, tint = tabFg, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = tab.label,
                                            color = tabFg,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Scrollable Tab Content
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 8.dp)
                    ) {
                        when (activeTab) {
                            PanelTab.AUDIO -> AudioTabContent(
                                activeAudioTrackName = activeAudioTrackName,
                                amplificationDb = amplificationDb,
                                keepAmplification = keepAmplification,
                                nightMode = nightMode,
                                audioStatus = audioStatus,
                                bitPerfectUsbEnabled = bitPerfectUsbEnabled,
                                iemStereoMode = iemStereoMode,
                                allowVolumeBoost = allowVolumeBoost,
                                contentFg = contentFg,
                                mutedFg = mutedFg,
                                accent = tokens.primary,
                                onAccent = onPrimary,
                                onOpenAudioTracks = onOpenAudioTracks,
                                onAmplificationChange = onAmplificationChange,
                                onToggleKeepAmplification = onToggleKeepAmplification,
                                onNightModeSelect = onNightModeSelect,
                                onToggleBitPerfectUsb = onToggleBitPerfectUsb,
                                onIemStereoModeSelect = onIemStereoModeSelect,
                                onToggleAllowVolumeBoost = onToggleAllowVolumeBoost
                            )

                            PanelTab.SYNC -> {
                                SleekSyncCard(
                                    label = "Audio Delay",
                                    delayMs = audioDelayMs,
                                    contentFg = contentFg,
                                    mutedFg = mutedFg,
                                    accent = tokens.primary,
                                    onChange = onAudioDelayChange
                                )
                                SleekSyncCard(
                                    label = "Subtitle Delay",
                                    delayMs = subtitleDelayMs,
                                    contentFg = contentFg,
                                    mutedFg = mutedFg,
                                    accent = tokens.primary,
                                    onChange = onSubtitleDelayChange
                                )
                            }

                            PanelTab.PICTURE -> PictureTabContent(
                                config = pictureConfig,
                                contentFg = contentFg,
                                mutedFg = mutedFg,
                                accent = tokens.primary,
                                onAccent = onPrimary,
                                onSelectPreset = { preset ->
                                    haptics.lightTick()
                                    onSelectPicturePreset(preset)
                                },
                                onSlidersChange = onPictureSlidersChange,
                                onReset = {
                                    haptics.confirm()
                                    onResetPicture()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioTabContent(
    activeAudioTrackName: String,
    amplificationDb: Int,
    keepAmplification: Boolean,
    nightMode: NightMode,
    audioStatus: AudiophileAudioStatus,
    bitPerfectUsbEnabled: Boolean,
    iemStereoMode: IemStereoMode,
    allowVolumeBoost: Boolean,
    contentFg: Color,
    mutedFg: Color,
    accent: Color,
    onAccent: Color,
    onOpenAudioTracks: () -> Unit,
    onAmplificationChange: (Int) -> Unit,
    onToggleKeepAmplification: () -> Unit,
    onNightModeSelect: (NightMode) -> Unit,
    onToggleBitPerfectUsb: () -> Unit,
    onIemStereoModeSelect: (IemStereoMode) -> Unit,
    onToggleAllowVolumeBoost: () -> Unit
) {
    val boostCapped = bitPerfectUsbEnabled && !allowVolumeBoost
    val effAmpDb = MpvOptionsBuilder.computeEffectiveAmplificationDb(
        requestedDb = amplificationDb,
        bitPerfectMode = bitPerfectUsbEnabled,
        allowVolumeBoost = allowVolumeBoost
    )

    // Live Output Route Status & Audiophile Badge
    TuneSectionCard(contentFg = contentFg) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("OUTPUT MODE", color = mutedFg, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = audioStatus.deviceName,
                    color = contentFg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            val badgeBg = if (audioStatus.bitPerfectUsbActive) Color(0x3322C55E) else accent.copy(alpha = 0.18f)
            val badgeFg = if (audioStatus.bitPerfectUsbActive) Color(0xFF4ADE80) else accent
            Surface(color = badgeBg, shape = RoundedCornerShape(50)) {
                Text(
                    text = audioStatus.badgeLabel,
                    color = badgeFg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
        if (audioStatus.activeSampleRateHz > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Direct DAC clock: ${String.format("%.1f kHz", audioStatus.activeSampleRateHz / 1000f)} · System resampler bypassed",
                color = Color(0xFF4ADE80),
                fontSize = 10.sp
            )
        } else if (audioStatus.hasUsbDac && bitPerfectUsbEnabled) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Clean unresampled PCM path active (zero DRC/pitch DSP). Your phone firmware doesn't expose Android 14 exclusive USB mixer.",
                color = mutedFg,
                fontSize = 10.sp
            )
        }
        if (audioStatus.passthroughSuppressedForSafety) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "HDMI passthrough auto-paused while headphones/DAC are connected to protect your ears.",
                color = Color(0xFFFBBF24),
                fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = if (bitPerfectUsbEnabled) accent else contentFg.copy(alpha = 0.08f),
                contentColor = if (bitPerfectUsbEnabled) onAccent else contentFg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleBitPerfectUsb)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (bitPerfectUsbEnabled) "Bit-Perfect ON" else "Bit-Perfect OFF",
                        color = if (bitPerfectUsbEnabled) onAccent else contentFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Surface(
                color = if (allowVolumeBoost) Color(0xFFF59E0B) else contentFg.copy(alpha = 0.08f),
                contentColor = if (allowVolumeBoost) Color.Black else contentFg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleAllowVolumeBoost)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (allowVolumeBoost) "Boost 200% ON" else "Safe 100% Cap",
                        color = if (allowVolumeBoost) Color.Black else contentFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Active Audio Track Selector
    TuneSectionCard(contentFg = contentFg) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenAudioTracks)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("AUDIO TRACK", color = mutedFg, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = activeAudioTrackName,
                    color = contentFg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = accent.copy(alpha = 0.18f),
                contentColor = accent,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = "Switch",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }

    // Headphone / IEM Stereo Mode
    TuneSectionCard(contentFg = contentFg) {
        Text("Headphone / IEM Stereo Mode", color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(iemStereoMode.description, color = mutedFg, fontSize = 11.sp, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            IemStereoMode.entries.forEach { mode ->
                val selected = iemStereoMode == mode
                Surface(
                    color = if (selected) accent else contentFg.copy(alpha = 0.08f),
                    contentColor = if (selected) onAccent else contentFg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (selected) accent else contentFg.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onIemStereoModeSelect(mode) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = mode.shortLabel,
                            color = if (selected) onAccent else contentFg,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    // Dialogue / Volume Boost (real mpv 50%..200% gain with anti-clipping limiter!)
    TuneSectionCard(contentFg = contentFg) {
        Text("Volume & Gain", color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (boostCapped) {
                "Capped at 100% (Safe Cap). Tap 'Boost 200% ON' above to go up to 200%."
            } else {
                "Real mpv boost up to 200% (+6 dB) with soft limiter protection"
            },
            color = if (boostCapped) mutedFg else Color(0xFFFBBF24),
            fontSize = 10.sp
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayStepButton(Icons.Rounded.Remove, "Decrease boost", contentFg) { onAmplificationChange(effAmpDb - 1) }
            OverlayReadoutPill(
                MpvOptionsBuilder.formatAmplificationWithPercent(effAmpDb, bitPerfectUsbEnabled, allowVolumeBoost),
                contentFg,
                modifier = Modifier.weight(1f)
            )
            OverlayStepButton(Icons.Rounded.Add, "Increase boost", contentFg) {
                if (!boostCapped || effAmpDb < 0) onAmplificationChange(effAmpDb + 1)
            }
            Surface(
                color = if (keepAmplification) accent else contentFg.copy(alpha = 0.08f),
                contentColor = if (keepAmplification) onAccent else contentFg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (keepAmplification) accent else contentFg.copy(alpha = 0.14f)),
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleKeepAmplification)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
                    if (keepAmplification) {
                        Icon(Icons.Rounded.Check, null, tint = onAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        "Keep",
                        color = if (keepAmplification) onAccent else contentFg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.Slider(
            value = effAmpDb.coerceIn(-6, if (boostCapped) 0 else 6).toFloat(),
            onValueChange = { raw ->
                val target = raw.roundToInt().coerceIn(-6, if (boostCapped) 0 else 6)
                if (target != effAmpDb) onAmplificationChange(target)
            },
            valueRange = -6f..6f,
            steps = 11,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = contentFg.copy(alpha = 0.16f)
            ),
            modifier = Modifier.height(26.dp)
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("50%", color = mutedFg, fontSize = 9.5.sp)
            Text("100%", color = mutedFg, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
            Text("200%", color = if (boostCapped) mutedFg else Color(0xFFFBBF24), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    // Night Mode Dialogue Compression
    TuneSectionCard(contentFg = contentFg) {
        Text("Night Mode", color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text("Balances loud peaks and boosts quiet dialogue", color = mutedFg, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            NightMode.entries.forEach { mode ->
                val selected = nightMode == mode
                Surface(
                    color = if (selected) accent else contentFg.copy(alpha = 0.08f),
                    contentColor = if (selected) onAccent else contentFg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (selected) accent else contentFg.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNightModeSelect(mode) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = mode.label,
                            color = if (selected) onAccent else contentFg,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleekSyncCard(
    label: String,
    delayMs: Long,
    contentFg: Color,
    mutedFg: Color,
    accent: Color,
    onChange: (Long) -> Unit
) {
    TuneSectionCard(contentFg = contentFg) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (delayMs != 0L) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    contentColor = accent,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onChange(0L) }
                ) {
                    Text(
                        text = "Reset",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Text("Synced", color = mutedFg, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayStepButton(Icons.Rounded.Remove, "Earlier", contentFg) { onChange(delayMs - Constants.AUDIO_DELAY_STEP_MS) }
            OverlayReadoutPill(MpvOptionsBuilder.formatAudioDelaySeconds(delayMs), contentFg, modifier = Modifier.weight(1f))
            OverlayStepButton(Icons.Rounded.Add, "Later", contentFg) { onChange(delayMs + Constants.AUDIO_DELAY_STEP_MS) }
        }
    }
}

@Composable
private fun PictureTabContent(
    config: VideoPictureConfig,
    contentFg: Color,
    mutedFg: Color,
    accent: Color,
    onAccent: Color,
    onSelectPreset: (VideoPicturePreset) -> Unit,
    onSlidersChange: (Float, Float, Float) -> Unit,
    onReset: () -> Unit
) {
    val haptics = rememberAritraHaptics()
    var showAccessibility by remember { mutableStateOf(config.preset.isAccessibility) }

    val mainPresets = remember { VideoPicturePreset.entries.filter { !it.isAccessibility } }
    val accessibilityPresets = remember { VideoPicturePreset.entries.filter { it.isAccessibility } }

    // Active status bar + quick reset pill
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = if (config.isNeutral) contentFg.copy(alpha = 0.08f) else accent.copy(alpha = 0.16f),
            contentColor = if (config.isNeutral) mutedFg else accent,
            shape = RoundedCornerShape(50),
            border = BorderStroke(0.75.dp, if (config.isNeutral) contentFg.copy(alpha = 0.10f) else accent.copy(alpha = 0.45f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (config.isNeutral) mutedFg else accent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (config.isNeutral) "Original" else config.preset.label,
                    color = if (config.isNeutral) contentFg else accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Surface(
            color = if (!config.isNeutral) contentFg.copy(alpha = 0.12f) else contentFg.copy(alpha = 0.05f),
            contentColor = if (!config.isNeutral) contentFg else mutedFg.copy(alpha = 0.6f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(enabled = !config.isNeutral, onClick = onReset)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Fine-Tune Card (custom slim sliders with tap-to-reset % badge & 100% center notch)
    TuneSectionCard(contentFg = contentFg) {
        Text("Fine-Tune", color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text("Tap any % value to snap back to 100%", color = mutedFg, fontSize = 10.5.sp)
        Spacer(Modifier.height(10.dp))
        SleekPictureSlider(
            label = "Brightness",
            value = config.brightness,
            range = 0.5f..1.5f,
            defaultValue = 1.0f,
            accent = accent,
            contentFg = contentFg,
            mutedFg = mutedFg,
            onSnapReset = { haptics.lightTick(); onSlidersChange(1.0f, config.contrast, config.saturation) },
            onValueChange = { onSlidersChange(it, config.contrast, config.saturation) }
        )
        Spacer(Modifier.height(10.dp))
        SleekPictureSlider(
            label = "Contrast",
            value = config.contrast,
            range = 0.5f..1.8f,
            defaultValue = 1.0f,
            accent = accent,
            contentFg = contentFg,
            mutedFg = mutedFg,
            onSnapReset = { haptics.lightTick(); onSlidersChange(config.brightness, 1.0f, config.saturation) },
            onValueChange = { onSlidersChange(config.brightness, it, config.saturation) }
        )
        Spacer(Modifier.height(10.dp))
        SleekPictureSlider(
            label = "Saturation",
            value = config.saturation,
            range = 0.0f..2.0f,
            defaultValue = 1.0f,
            accent = accent,
            contentFg = contentFg,
            mutedFg = mutedFg,
            onSnapReset = { haptics.lightTick(); onSlidersChange(config.brightness, config.contrast, 1.0f) },
            onValueChange = { onSlidersChange(config.brightness, config.contrast, it) }
        )
    }

    // Morphe Video Effect Presets (stays open while tapping for instant live preview)
    TuneSectionCard(contentFg = contentFg) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Video Effect", color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Morphe Presets", color = mutedFg, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            mainPresets.forEach { preset ->
                PresetRow(
                    preset = preset,
                    selected = config.preset == preset,
                    contentFg = contentFg,
                    mutedFg = mutedFg,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = { onSelectPreset(preset) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = contentFg.copy(alpha = 0.10f))
        Spacer(Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    haptics.lightTick()
                    showAccessibility = !showAccessibility
                }
                .padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Rounded.AccessibilityNew, null, tint = mutedFg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Color Blind Assist",
                color = contentFg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (showAccessibility) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = mutedFg,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(
            visible = showAccessibility,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                accessibilityPresets.forEach { preset ->
                    PresetRow(
                        preset = preset,
                        selected = config.preset == preset,
                        contentFg = contentFg,
                        mutedFg = mutedFg,
                        accent = accent,
                        onAccent = onAccent,
                        onClick = { onSelectPreset(preset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetRow(
    preset: VideoPicturePreset,
    selected: Boolean,
    contentFg: Color,
    mutedFg: Color,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit
) {
    val bg = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent
    val border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.65f)) else null
    Surface(
        color = bg,
        contentColor = contentFg,
        shape = RoundedCornerShape(14.dp),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else contentFg.copy(alpha = 0.08f))
            ) {
                if (selected) {
                    Icon(Icons.Rounded.Check, null, tint = onAccent, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.label,
                    color = if (selected) contentFg else contentFg.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.description,
                    color = mutedFg,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SleekPictureSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    accent: Color,
    contentFg: Color,
    mutedFg: Color,
    onSnapReset: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    val pct = (value * 100f).roundToInt()
    val isModified = abs(value - defaultValue) >= 0.005f
    val span = (range.endInclusive - range.start).coerceAtLeast(0.001f)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    val notchFraction = ((defaultValue - range.start) / span).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, color = contentFg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Surface(
                color = if (isModified) accent.copy(alpha = 0.18f) else contentFg.copy(alpha = 0.08f),
                contentColor = if (isModified) accent else mutedFg,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = isModified, onClick = onSnapReset)
            ) {
                Text(
                    text = "$pct%",
                    color = if (isModified) accent else mutedFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
        }

        BoxWithConstraints(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(range) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(range.start + f * span)
                    }
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(range.start + f * span)
                    }
                }
        ) {
            val trackW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current
            val thumbHalfPx = with(density) { 8.dp.toPx() }
            val thumbDiameterPx = thumbHalfPx * 2f
            val notchHalfPx = with(density) { 1.dp.toPx() }
            // Inactive slim rounded track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(contentFg.copy(alpha = 0.16f))
            )
            // Neutral 100% notch indicator
            Box(
                modifier = Modifier
                    .offset { IntOffset((notchFraction * trackW - notchHalfPx).roundToInt(), 0) }
                    .size(width = 2.dp, height = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(contentFg.copy(alpha = 0.55f))
            )
            // Active filled bar
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
            // Crisp white thumb
            Surface(
                color = Color.White,
                shape = CircleShape,
                shadowElevation = 3.dp,
                border = BorderStroke(2.dp, accent.copy(alpha = 0.90f)),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (fraction * trackW - thumbHalfPx)
                                .roundToInt()
                                .coerceIn(0, (trackW - thumbDiameterPx).roundToInt().coerceAtLeast(0)),
                            0
                        )
                    }
                    .size(16.dp)
            ) {}
        }
    }
}

@Composable
private fun TuneSectionCard(
    contentFg: Color,
    content: @Composable () -> Unit
) {
    Surface(
        color = contentFg.copy(alpha = 0.055f),
        contentColor = contentFg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.75.dp, contentFg.copy(alpha = 0.10f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun OverlayStepButton(
    icon: ImageVector,
    contentDescription: String,
    contentFg: Color,
    onClick: () -> Unit
) {
    Surface(
        color = contentFg.copy(alpha = 0.09f),
        contentColor = contentFg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.75.dp, contentFg.copy(alpha = 0.12f)),
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = contentFg, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun OverlayReadoutPill(
    text: String,
    contentFg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.28f),
        contentColor = contentFg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.75.dp, contentFg.copy(alpha = 0.10f)),
        modifier = modifier.height(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(text = text, color = contentFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
