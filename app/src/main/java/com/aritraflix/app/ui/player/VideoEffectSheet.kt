package com.aritraflix.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CustomVideoEffect
import com.aritraflix.app.domain.model.VideoEffectCategory
import com.aritraflix.app.domain.model.VideoPictureConfig
import com.aritraflix.app.domain.model.VideoPicturePreset
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.ensureReadableTextColor
import com.aritraflix.app.ui.theme.rememberAritraHaptics
import kotlin.math.roundToInt

/**
 * Frosted Material 3 Expressive in-player sheet for native mpv/libplacebo video effects.
 *
 * Anchored to the right side in landscape so the live playing video stays visible beside it.
 * Holding the compare button temporarily bypasses the active shader to compare Before vs. After.
 */
@Composable
fun VideoEffectSheet(
    visible: Boolean,
    pictureConfig: VideoPictureConfig,
    customEffects: List<CustomVideoEffect>,
    isHdrContent: Boolean,
    isComparingOriginal: Boolean,
    onCompareOriginalChange: (Boolean) -> Unit,
    onSelectPreset: (VideoPicturePreset) -> Unit,
    onSelectCustomEffect: (CustomVideoEffect) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onSlidersChange: (Float, Float, Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberAritraHaptics()
    val tokens = LocalAritraTheme.current
    val cs = MaterialTheme.colorScheme
    val sheetBg = tokens.modalBackground.copy(alpha = tokens.modalBackground.alpha.coerceIn(0.84f, 0.96f))
    val onSheet = ensureReadableTextColor(sheetBg)
    val onSheetMuted = onSheet.copy(alpha = 0.70f)

    val picturePresets = remember {
        VideoPicturePreset.entries.filter { it.category == VideoEffectCategory.PICTURE }
    }
    val accessibilityPresets = remember {
        VideoPicturePreset.entries.filter { it.category == VideoEffectCategory.ACCESSIBILITY }
    }
    val creativePresets = remember {
        VideoPicturePreset.entries.filter { it.category == VideoEffectCategory.CREATIVE }
    }
    var creativeExpanded by remember {
        mutableStateOf(pictureConfig.preset.category == VideoEffectCategory.CREATIVE)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle tap-outside scrim that keeps the playing video clearly visible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable { onDismiss() }
            )

            Surface(
                color = sheetBg,
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(0.42f)
                    .widthIn(min = 290.dp, max = 420.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    // Drag handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(onSheet.copy(alpha = 0.26f))
                    )
                    Spacer(Modifier.height(10.dp))

                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Video effect",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onSheet
                            )
                            if (isHdrContent) {
                                Text(
                                    text = "HDR detected · Oversaturation guard active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFC107),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Hold to Preview Original button
                        Surface(
                            color = if (isComparingOriginal) cs.primary else onSheet.copy(alpha = 0.12f),
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (isComparingOriginal) cs.primary else onSheet.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier
                                .size(36.dp)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            haptics.lightTick()
                                            onCompareOriginalChange(true)
                                            tryAwaitRelease()
                                            onCompareOriginalChange(false)
                                        }
                                    )
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Compare,
                                    contentDescription = "Hold to compare original",
                                    tint = if (isComparingOriginal) cs.onPrimary else onSheet,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(6.dp))

                        if (!pictureConfig.isNeutral) {
                            Surface(
                                color = onSheet.copy(alpha = 0.10f),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable {
                                        haptics.lightTick()
                                        onReset()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = "Reset video effect",
                                        tint = onSheet,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }

                        Surface(
                            color = onSheet.copy(alpha = 0.10f),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .clickable {
                                    haptics.lightTick()
                                    onDismiss()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close video effect sheet",
                                    tint = onSheet,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Compare hint badge when held
                    if (isComparingOriginal) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = cs.primary.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Previewing original (release to re-apply effect)",
                                color = onSheet,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Intensity pill slider (visible whenever an effect is active)
                    if (pictureConfig.preset != VideoPicturePreset.OFF) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = onSheet.copy(alpha = 0.07f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, onSheet.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Intensity",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = onSheet,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${(pictureConfig.intensity * 100f).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = pictureConfig.intensity,
                                    onValueChange = { onIntensityChange(it) },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = cs.primary,
                                        activeTrackColor = cs.primary,
                                        inactiveTrackColor = onSheet.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "color_controls") {
                            Surface(
                                color = onSheet.copy(alpha = 0.06f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, onSheet.copy(alpha = 0.11f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "COLOR, SATURATION & CONTRAST",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = onSheetMuted,
                                        fontWeight = FontWeight.Bold
                                    )
                                    FxColorSliderRow(
                                        label = "Brightness",
                                        value = pictureConfig.brightness,
                                        valueRange = 0.5f..1.5f,
                                        defaultValue = 1.0f,
                                        accent = cs.primary,
                                        onSheet = onSheet,
                                        onSheetMuted = onSheetMuted,
                                        onChange = { onSlidersChange(it, pictureConfig.contrast, pictureConfig.saturation) }
                                    )
                                    FxColorSliderRow(
                                        label = "Contrast",
                                        value = pictureConfig.contrast,
                                        valueRange = 0.5f..1.8f,
                                        defaultValue = 1.0f,
                                        accent = cs.primary,
                                        onSheet = onSheet,
                                        onSheetMuted = onSheetMuted,
                                        onChange = { onSlidersChange(pictureConfig.brightness, it, pictureConfig.saturation) }
                                    )
                                    FxColorSliderRow(
                                        label = "Saturation",
                                        value = pictureConfig.saturation,
                                        valueRange = 0.0f..2.0f,
                                        defaultValue = 1.0f,
                                        accent = cs.primary,
                                        onSheet = onSheet,
                                        onSheetMuted = onSheetMuted,
                                        onChange = { onSlidersChange(pictureConfig.brightness, pictureConfig.contrast, it) }
                                    )
                                }
                            }
                        }

                        item {
                            SectionHeader("Picture Enhancement", onSheetMuted)
                        }
                        items(picturePresets, key = { it.name }) { preset ->
                            EffectPresetRow(
                                label = preset.label,
                                description = preset.description,
                                selected = pictureConfig.preset == preset,
                                accent = cs.primary,
                                textColor = onSheet,
                                mutedColor = onSheetMuted,
                                onClick = {
                                    haptics.confirm()
                                    onSelectPreset(preset)
                                }
                            )
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            SectionHeader("Accessibility & Utility", onSheetMuted)
                        }
                        items(accessibilityPresets, key = { it.name }) { preset ->
                            EffectPresetRow(
                                label = preset.label,
                                description = preset.description,
                                selected = pictureConfig.preset == preset,
                                accent = cs.primary,
                                textColor = onSheet,
                                mutedColor = onSheetMuted,
                                onClick = {
                                    haptics.confirm()
                                    onSelectPreset(preset)
                                }
                            )
                        }

                        if (customEffects.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                SectionHeader("Custom Effects", onSheetMuted)
                            }
                            items(customEffects, key = { "custom_${it.id}" }) { custom ->
                                EffectPresetRow(
                                    label = custom.name,
                                    description = if (custom.usesTime) "Animated GLSL shader" else "Custom GLSL shader",
                                    selected = pictureConfig.preset == VideoPicturePreset.CUSTOM &&
                                        pictureConfig.customEffectId == custom.id,
                                    accent = cs.primary,
                                    textColor = onSheet,
                                    mutedColor = onSheetMuted,
                                    onClick = {
                                        haptics.confirm()
                                        onSelectCustomEffect(custom)
                                    }
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptics.lightTick()
                                        creativeExpanded = !creativeExpanded
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CREATIVE / FUN",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = onSheetMuted
                                )
                                Icon(
                                    imageVector = if (creativeExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = onSheetMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (creativeExpanded) {
                            items(creativePresets, key = { it.name }) { preset ->
                                EffectPresetRow(
                                    label = preset.label,
                                    description = preset.description,
                                    selected = pictureConfig.preset == preset,
                                    accent = cs.primary,
                                    textColor = onSheet,
                                    mutedColor = onSheetMuted,
                                    onClick = {
                                        haptics.confirm()
                                        onSelectPreset(preset)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        text = title.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = color,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun EffectPresetRow(
    label: String,
    description: String,
    selected: Boolean,
    accent: Color,
    textColor: Color,
    mutedColor: Color,
    onClick: () -> Unit
) {
    val rowBg = if (selected) accent.copy(alpha = 0.18f) else textColor.copy(alpha = 0.05f)
    val borderColor = if (selected) accent.copy(alpha = 0.55f) else textColor.copy(alpha = 0.10f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = ensureReadableTextColor(accent),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun FxColorSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    accent: Color,
    onSheet: Color,
    onSheetMuted: Color,
    onChange: (Float) -> Unit
) {
    val pct = (value * 100f).roundToInt()
    val modified = kotlin.math.abs(value - defaultValue) >= 0.005f
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = onSheet,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.labelSmall,
                color = if (modified) accent else onSheetMuted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = modified) { onChange(defaultValue) }
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = onSheet.copy(alpha = 0.16f)
            ),
            modifier = Modifier.height(24.dp)
        )
    }
}
