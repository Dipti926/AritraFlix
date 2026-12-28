package com.aritraflix.app.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.engine.player.TrackOption
import com.aritraflix.app.ui.theme.LocalExpressiveColors
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import kotlin.math.roundToInt

/**
 * Clean, fast right-side **Subtitles** sheet for the landscape video player.
 * Contains ONLY **Tracks** and clean Netflix-style controls:
 * Font style, Font size, Font color, Vertical offset, and Horizontal offset.
 * Strictly decoupled from LibVLC native state (zero reloads, zero crashes).
 */
@Composable
fun SubtitlesGlassDrawer(
    subtitleTracks: List<TrackOption>,
    externalSubtitles: List<SubtitleTrack>,
    selectedExternalUrl: String?,
    isUsingOverlay: Boolean,
    isLoadingExternalSubtitles: Boolean = false,
    style: SubtitleStyle,
    onSelectEmbeddedTrack: (TrackOption) -> Unit,
    onSelectExternalSubtitle: (SubtitleTrack) -> Unit,
    onSwitchToBestOnlineSubtitle: (() -> Unit)? = null,
    onPickLocalSubtitle: () -> Unit,
    onUpdateStyle: ((SubtitleStyle) -> SubtitleStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val expressive = LocalExpressiveColors.current
    val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
    val drawerBg = if (tokens.isGlass) tokens.modalBackground else Color(0xEC101116)
    val drawerContentColor = com.aritraflix.app.ui.theme.ensureReadableTextColor(drawerBg, preferredLight = tokens.onSurface, backdropForTranslucent = Color.Black)
    var activeTab by remember { mutableIntStateOf(0) } // Default cleanly to Tracks

    val swatches = remember {
        listOf(
            "#FFFFFF",
            "#FFD54F",
            "#80DEEA",
            "#A5D6A7",
            "#FFAB91",
            "#CFD8DC"
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss)
        )

        Surface(
            color = drawerBg,
            contentColor = drawerContentColor,
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
            border = BorderStroke(tokens.cardBorderWidthDp.dp, tokens.cardBorder),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.39f)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ClosedCaption, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Subtitles", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDismiss()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Segmented pill tabs: Tracks | Style
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        listOf("Tracks", "Style").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activeTab = idx
                                    }
                                    .padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (activeTab == 0) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Text("Embedded Tracks", color = NetflixTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                        }
                        itemsIndexed(subtitleTracks, key = { idx, t -> "emb:${t.id}:$idx" }) { _, track ->
                            val selected = track.isSelected && !isUsingOverlay
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectEmbeddedTrack(track)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = track.name,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, null, tint = expressive.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (externalSubtitles.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(10.dp))
                                Text("Online Subtitles (Live Style)", color = NetflixTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                            }
                            itemsIndexed(externalSubtitles, key = { idx, s -> "ext:${s.url}:$idx" }) { _, sub ->
                                val selected = selectedExternalUrl == sub.url
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectExternalSubtitle(sub)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${sub.label} (${sub.language})",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, tint = expressive.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPickLocalSubtitle()
                            }) {
                                Text("Load Local .srt / .vtt File", color = expressive.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (!isUsingOverlay) {
                            when {
                                isLoadingExternalSubtitles -> {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Loading live-styled subtitles…",
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                externalSubtitles.isNotEmpty() && onSwitchToBestOnlineSubtitle != null -> {
                                    Surface(
                                        color = expressive.primary.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, expressive.primary.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSwitchToBestOnlineSubtitle()
                                            }
                                    ) {
                                        Text(
                                            text = "Embedded track active · Tap for live-styled online subtitles",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                subtitleTracks.any { it.isSelected && it.id >= 0 } -> {
                                    Text(
                                        text = "Embedded video track active · Live styles apply to online & .srt/.vtt tracks",
                                        color = NetflixTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        // 1. Font style
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Font style", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Surface(
                                color = Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(3.dp)) {
                                    SubtitleFont.entries.forEach { font ->
                                        val selected = style.fontFamily == font
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (selected) Color.White else Color.Transparent)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onUpdateStyle { it.copy(fontFamily = font) }
                                                }
                                                .padding(vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = font.label,
                                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Font size
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Font size", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Surface(
                                color = Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUpdateStyle { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(12)) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, "Smaller", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                    Text(
                                        text = "${style.fontSizeSp}sp",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(38.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUpdateStyle { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(34)) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, "Larger", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }

                        // 3. Font color
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Font color", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                swatches.forEach { hex ->
                                    val c = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
                                    val selected = style.fontColorHex.equals(hex, ignoreCase = true)
                                    val scale by animateFloatAsState(
                                        targetValue = if (selected) 1.15f else 1f,
                                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                        label = "swatchScale"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .graphicsLayer { scaleX = scale; scaleY = scale }
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onUpdateStyle { it.copy(fontColorHex = hex) }
                                            }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // 4. Background pill / bar toggle + Blur amount + Opacity
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Background pill / bar",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (style.showBackground) "Glass bar behind text" else "Off · clean floating text",
                                        color = NetflixTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = style.showBackground,
                                    onCheckedChange = { checked ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUpdateStyle {
                                            it.copy(
                                                showBackground = checked,
                                                backgroundStyle = if (checked) CaptionBackgroundStyle.GLASS_PILL else CaptionBackgroundStyle.NONE,
                                                showBackgroundBorder = checked
                                            )
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = expressive.primary,
                                        uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                        uncheckedTrackColor = Color.White.copy(alpha = 0.14f)
                                    )
                                )
                            }

                            Column(modifier = Modifier.alpha(if (style.showBackground) 1f else 0.42f)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Blur amount", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${style.backgroundBlurDp.roundToInt()}dp", color = NetflixTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = style.backgroundBlurDp.coerceIn(0f, 25f),
                                    onValueChange = { raw ->
                                        onUpdateStyle { it.copy(backgroundBlurDp = raw.coerceIn(0f, 25f)) }
                                    },
                                    enabled = style.showBackground,
                                    valueRange = 0f..25f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = expressive.primary,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    )
                                )
                            }

                            Column(modifier = Modifier.alpha(if (style.showBackground) 1f else 0.42f)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Background opacity", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${(style.backgroundAlpha.coerceIn(0f, 0.85f) * 100f).roundToInt()}%", color = NetflixTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = style.backgroundAlpha.coerceIn(0f, 0.85f),
                                    onValueChange = { raw ->
                                        val clamped = raw.coerceIn(0f, 0.85f)
                                        onUpdateStyle {
                                            it.copy(
                                                backgroundAlpha = clamped,
                                                backgroundOpacityPercent = (clamped * 100f).roundToInt()
                                            )
                                        }
                                    },
                                    enabled = style.showBackground,
                                    valueRange = 0f..0.85f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = expressive.primary,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    )
                                )
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // 5. Vertical offset
                        Column {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Vertical offset", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("${style.verticalOffsetDp}dp", color = NetflixTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = style.verticalOffsetDp.toFloat(),
                                onValueChange = { raw ->
                                    onUpdateStyle { it.copy(verticalOffsetPx = raw.roundToInt().coerceIn(8, 200)) }
                                },
                                valueRange = 8f..200f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = expressive.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                )
                            )
                        }

                        // 5. Horizontal offset
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Horizontal offset", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (style.horizontalOffsetDp == 0) "Center" else "${style.horizontalOffsetDp}dp",
                                    color = if (style.horizontalOffsetDp != 0) expressive.primary else NetflixTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        if (style.horizontalOffsetDp != 0) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUpdateStyle { it.copy(horizontalOffsetDp = 0) }
                                        }
                                    }
                                )
                            }
                            Slider(
                                value = style.horizontalOffsetDp.toFloat(),
                                onValueChange = { raw ->
                                    onUpdateStyle { it.copy(horizontalOffsetDp = raw.roundToInt().coerceIn(-120, 120)) }
                                },
                                valueRange = -120f..120f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = expressive.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
