package com.aritraflix.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritraflix.app.domain.model.CaptionBackgroundStyle
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitlePreset
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.domain.model.SubtitleTrack
import com.aritraflix.app.engine.player.TrackOption
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixTextSecondary

/**
 * Right-side frosted glass **Subtitles Drawer** for the landscape video player (~40% width).
 *
 * Strictly decoupled from LibVLC's native instance: changing presets (`Cinema`, `Netflix`,
 * `Apple Glass`, `Anime Crisp`), font size, colors, opacity, border, or vertical position
 * updates ONLY the immutable Compose [SubtitleStyle] state backed by DataStore — zero video
 * reload, zero flicker, zero native crash!
 */
@Composable
fun SubtitlesGlassDrawer(
    subtitleTracks: List<TrackOption>,
    externalSubtitles: List<SubtitleTrack>,
    selectedExternalUrl: String?,
    isUsingOverlay: Boolean,
    style: SubtitleStyle,
    onSelectEmbeddedTrack: (TrackOption) -> Unit,
    onSelectExternalSubtitle: (SubtitleTrack) -> Unit,
    onPickLocalSubtitle: () -> Unit,
    onStyleChange: (SubtitleStyle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(1) } // Default to "Style & Place" so presets are instant!
    val presets = remember {
        listOf(
            SubtitlePreset.CINEMA,
            SubtitlePreset.NETFLIX,
            SubtitlePreset.APPLE_GLASS,
            SubtitlePreset.ANIME_CRISP
        )
    }
    val swatches = remember {
        listOf(
            "#FFFFFF" to "White",
            "#FFD54F" to "Yellow",
            "#80DEEA" to "Cyan",
            "#A5D6A7" to "Mint",
            "#FFAB91" to "Coral"
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim tap outside closes drawer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss)
        )

        Surface(
            color = Color(0xD9101218),
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.41f)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Header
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
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Segmented pill tabs: Tracks | Style & Place
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        listOf("Tracks", "Style & Place").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable { activeTab = idx }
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
                    // TRACKS TAB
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
                                    .clickable { onSelectEmbeddedTrack(track) }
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
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (externalSubtitles.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(10.dp))
                                Text("Online Subtitles (Apple Glass)", color = NetflixTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                                        .clickable { onSelectExternalSubtitle(sub) }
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
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onPickLocalSubtitle) {
                                Text("Load Local .srt / .vtt File", color = NetflixRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    // STYLE & PLACE TAB
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Live Preview Card with Reset button
                        val previewTextColor = remember(style.fontColorHex) {
                            style.fontColorHex.trim().removePrefix("#").toLongOrNull(16)
                                ?.let { Color(0xFF000000 or (it and 0xFFFFFF)) } ?: Color.White
                        }
                        val previewBgAlpha = (style.backgroundOpacityPercent.coerceIn(10, 95) / 100f)
                        val previewBoxColor = when (style.backgroundStyle) {
                            CaptionBackgroundStyle.NONE -> Color.Transparent
                            CaptionBackgroundStyle.GLASS_PILL -> Color.Black.copy(alpha = previewBgAlpha)
                            CaptionBackgroundStyle.SOFT_PILL -> Color.Black.copy(alpha = previewBgAlpha.coerceAtLeast(0.45f))
                            CaptionBackgroundStyle.SOLID_BOX -> Color.Black.copy(alpha = previewBgAlpha.coerceAtLeast(0.70f))
                        }
                        val previewBorder = if (style.backgroundStyle == CaptionBackgroundStyle.GLASS_PILL && style.showBackgroundBorder) {
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                        } else null

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF1A202C), Color(0xFF2E2A25), Color(0xFF0B0C10))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                        ) {
                            IconButton(
                                onClick = {
                                    onStyleChange(
                                        SubtitlePreset.APPLE_GLASS.applyPreservingPlacement(
                                            style.copy(backgroundOpacityPercent = 28, showBackgroundBorder = true)
                                        )
                                    )
                                },
                                modifier = Modifier.align(Alignment.TopEnd).size(30.dp).padding(4.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, "Reset style", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                            }
                            Surface(
                                color = previewBoxColor,
                                shape = RoundedCornerShape(16.dp),
                                border = previewBorder,
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "\"We'll always have Paris.\"",
                                    color = previewTextColor,
                                    fontFamily = when (style.fontFamily) {
                                        SubtitleFont.SERIF -> FontFamily.Serif
                                        SubtitleFont.MONO -> FontFamily.Monospace
                                        else -> FontFamily.SansSerif
                                    },
                                    fontSize = (style.fontSizeSp * 0.72f).coerceIn(11f, 19f).sp,
                                    fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Presets Row (Cinema | Netflix | Apple Glass | Anime Crisp)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        ) {
                            val activePreset = SubtitlePreset.matching(style)
                            presets.forEach { preset ->
                                val selected = activePreset == preset
                                Surface(
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.16f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            val updated = preset.applyPreservingPlacement(style).let {
                                                if (preset == SubtitlePreset.APPLE_GLASS) {
                                                    it.copy(backgroundOpacityPercent = 28, showBackgroundBorder = true)
                                                } else it
                                            }
                                            onStyleChange(updated)
                                        }
                                ) {
                                    Text(
                                        text = if (preset == SubtitlePreset.APPLE_GLASS) "Apple Glass" else preset.label,
                                        color = if (selected) Color.Black else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // Text size stepper
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Text size", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Surface(
                                color = Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                                    IconButton(
                                        onClick = { onStyleChange(style.copy(fontSizeSp = (style.fontSizeSp - 2).coerceAtLeast(12))) },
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
                                        onClick = { onStyleChange(style.copy(fontSizeSp = (style.fontSizeSp + 2).coerceAtMost(34))) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, "Larger", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }

                        // Text color swatches
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Text color", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                swatches.forEach { (hex, _) ->
                                    val c = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
                                    val selected = style.fontColorHex.equals(hex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(if (selected) 26.dp else 22.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                                            .clickable { onStyleChange(style.copy(fontColorHex = hex)) }
                                    )
                                }
                            }
                        }

                        // Pill Border toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Glass border", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Switch(
                                checked = style.showBackgroundBorder,
                                onCheckedChange = { onStyleChange(style.copy(showBackgroundBorder = it)) }
                            )
                        }

                        // Background Opacity slider
                        Column {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Opacity", color = NetflixTextSecondary, fontSize = 12.sp)
                                Text("${style.backgroundOpacityPercent}%", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = style.backgroundOpacityPercent.toFloat(),
                                onValueChange = { onStyleChange(style.copy(backgroundOpacityPercent = it.toInt().coerceIn(10, 95))) },
                                valueRange = 10f..95f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                            )
                        }

                        // Vertical Position (Place) slider
                        Column {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Place (height)", color = NetflixTextSecondary, fontSize = 12.sp)
                                Text("${style.verticalOffsetPx}dp", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = style.verticalOffsetPx.toFloat(),
                                onValueChange = { onStyleChange(style.copy(verticalOffsetPx = it.toInt().coerceIn(12, 200))) },
                                valueRange = 12f..200f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                            )
                        }
                    }
                }
            }
        }
    }
}
