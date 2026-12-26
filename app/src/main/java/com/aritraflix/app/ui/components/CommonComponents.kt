package com.aritraflix.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    fillWidth: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            focused -> 1.06f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "posterScale"
    )

    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(152.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp))
                .background(NetflixSurface)
        ) {
            AsyncImage(
                model = item.posterUrl ?: item.backdropUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (focused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.08f))
                )
            }
            if (item.rating != null && item.rating > 0.0) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = String.format("%.1f", item.rating),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = NetflixGreen,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            if (progressFraction != null && progressFraction > 0.02f) {
                LinearProgressIndicator(
                    progress = { progressFraction.coerceIn(0f, 1f) },
                    color = NetflixRed,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        item.year?.let { year ->
            Spacer(Modifier.height(1.dp))
            Text(
                text = year.toString(),
                fontSize = 12.sp,
                color = NetflixTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = "ARITRA",
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            color = NetflixRed
        )
        Text(
            text = "FLIX",
            fontSize = 20.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 1.5.sp,
            color = Color.White
        )
    }
}

@Composable
fun HeroGradientOverlay(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.45f),
                0.35f to Color.Transparent,
                0.70f to NetflixBg.copy(alpha = 0.72f),
                1f to NetflixBg
            )
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreamSelectionBottomSheet(
    title: String,
    streams: List<StreamSource>,
    addonStatuses: List<com.aritraflix.app.domain.model.AddonStreamStatus> = emptyList(),
    isLoading: Boolean,
    onSelectStream: (StreamSource) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NetflixSurface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.3f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Select Stream",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (addonStatuses.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    addonStatuses.forEach { st ->
                        val label = when {
                            st.isLoading -> "${st.addonName}…"
                            st.errorMessage != null && st.streamCount == 0 -> "${st.addonName}: err"
                            else -> "${st.addonName}: ${st.streamCount}"
                        }
                        Surface(
                            color = if (st.streamCount > 0) NetflixGreen.copy(alpha = 0.16f) else NetflixSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                0.5.dp,
                                if (st.streamCount > 0) NetflixGreen.copy(alpha = 0.5f) else NetflixDivider
                            )
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = if (st.streamCount > 0) NetflixGreen else NetflixTextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (isLoading && streams.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    color = NetflixRed,
                    trackColor = NetflixSurfaceElevated,
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            when {
                isLoading && streams.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp)
                    ) {
                        LinearProgressIndicator(
                            color = NetflixRed,
                            trackColor = NetflixSurfaceElevated,
                            modifier = Modifier.fillMaxWidth(0.7f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Querying active add-ons…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                streams.isEmpty() -> {
                    Text(
                        text = "No streams returned by your active add-ons. Add a stream add-on in the Add-ons tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 28.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(420.dp)
                    ) {
                        itemsIndexed(
                            streams,
                            key = { idx, s -> "${s.id}:$idx" }
                        ) { _, stream ->
                            Surface(
                                color = NetflixSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, NetflixDivider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectStream(stream) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Surface(
                                            color = if (stream.isP2p) NetflixRed else Color(0xFF2B6CB0),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = stream.resolution,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stream.sourceAddonName,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (stream.isP2p) {
                                            Icon(Icons.Rounded.Group, null, tint = NetflixGreen, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "${stream.seeders}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = NetflixGreen
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Http, null, tint = Color(0xFF63B3ED), modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("HTTPS", fontSize = 11.sp, color = Color(0xFF63B3ED))
                                        }
                                    }

                                    if (stream.description.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stream.description.replace("\n", " · "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (stream.sizeLabel.isNotBlank()) {
                                            TagChip(icon = Icons.Rounded.Storage, label = stream.sizeLabel)
                                        }
                                        stream.tags.take(5).forEach { tag ->
                                            TagChip(icon = Icons.Rounded.Hd, label = tag)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagChip(icon: androidx.compose.ui.graphics.vector.ImageVector? = null, label: String) {
    Surface(
        color = Color.Black.copy(alpha = 0.45f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            if (icon != null) {
                Icon(icon, null, tint = NetflixTextSecondary, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(text = label, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun SubtitleCustomizationDialog(
    style: SubtitleStyle,
    onUpdate: (SubtitleStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val colorOptions = listOf("#FFFFFF", "#FFE066", "#64D2FF", "#46D369")
    val previewFont = when (style.fontFamily) {
        com.aritraflix.app.domain.model.SubtitleFont.DEFAULT -> androidx.compose.ui.text.font.FontFamily.Default
        com.aritraflix.app.domain.model.SubtitleFont.SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
        com.aritraflix.app.domain.model.SubtitleFont.BOLD_SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
        com.aritraflix.app.domain.model.SubtitleFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
        com.aritraflix.app.domain.model.SubtitleFont.MONO -> androidx.compose.ui.text.font.FontFamily.Monospace
    }
    val previewColor = remember(style.fontColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(style.fontColorHex)) }.getOrDefault(Color.White)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NetflixSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Subtitle Customization", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Live styled preview card
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFF1A1D24), Color(0xFF282E3A), Color(0xFF1A1D24)))
                        )
                ) {
                    Surface(
                        color = if (style.softBlurBackground || style.showBackgroundBox) {
                            Color.Black.copy(alpha = style.backgroundOpacity.coerceIn(0.2f, 0.9f))
                        } else Color.Transparent,
                        shape = RoundedCornerShape(if (style.softBlurBackground) 12.dp else 4.dp)
                    ) {
                        Text(
                            text = "Preview subtitle line",
                            color = previewColor,
                            fontFamily = previewFont,
                            fontWeight = if (style.fontFamily.isBold) FontWeight.Bold else FontWeight.Medium,
                            fontSize = style.fontSizeSp.coerceIn(13, 24).sp,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = if (style.glowEnabled || style.shadowEnabled) {
                                    androidx.compose.ui.graphics.Shadow(
                                        color = if (style.glowEnabled) previewColor.copy(alpha = 0.75f) else Color.Black,
                                        offset = androidx.compose.ui.geometry.Offset(0f, if (style.glowEnabled) 0f else 2f),
                                        blurRadius = if (style.glowEnabled) 12f else 4f
                                    )
                                } else null
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Font family picker
                Text("Font", style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    com.aritraflix.app.domain.model.SubtitleFont.entries.forEach { font ->
                        val selected = style.fontFamily == font
                        Surface(
                            color = if (selected) Color.White else NetflixSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdate(style.copy(fontFamily = font))
                                }
                        ) {
                            Text(
                                text = font.label,
                                color = if (selected) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                            )
                        }
                    }
                }

                Text("Font size: ${style.fontSizeSp} sp", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Slider(
                    value = style.fontSizeSp.toFloat(),
                    onValueChange = { onUpdate(style.copy(fontSizeSp = it.toInt())) },
                    valueRange = 14f..32f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                )

                Text("Text color", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorOptions.forEach { hex ->
                        val parsed = Color(android.graphics.Color.parseColor(hex))
                        val selected = style.fontColorHex.equals(hex, true)
                        Surface(
                            color = parsed,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) NetflixRed else Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdate(style.copy(fontColorHex = hex))
                                }
                        ) {}
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Font glow", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Soft halo glow for better readability", fontSize = 11.sp, color = NetflixTextSecondary)
                    }
                    Switch(
                        checked = style.glowEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(glowEnabled = it))
                        }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Soft blur background", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Translucent backing behind subtitle text", fontSize = 11.sp, color = NetflixTextSecondary)
                    }
                    Switch(
                        checked = style.softBlurBackground,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(softBlurBackground = it, showBackgroundBox = it || style.showBackgroundBox))
                        }
                    )
                }

                if (style.softBlurBackground || style.showBackgroundBox) {
                    Text("Background opacity: ${(style.backgroundOpacity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Slider(
                        value = style.backgroundOpacity,
                        onValueChange = { onUpdate(style.copy(backgroundOpacity = it)) },
                        valueRange = 0.15f..0.95f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                    )
                }

                Text("Vertical offset: ${style.verticalOffsetPx} px", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Slider(
                    value = style.verticalOffsetPx.toFloat(),
                    onValueChange = { onUpdate(style.copy(verticalOffsetPx = it.toInt())) },
                    valueRange = 0f..180f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                )

                Text("Outline thickness: ${style.outlineThickness}", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Slider(
                    value = style.outlineThickness.toFloat(),
                    onValueChange = { onUpdate(style.copy(outlineThickness = it.toInt())) },
                    valueRange = 0f..5f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Drop shadow", color = Color.White, modifier = Modifier.weight(1f))
                    Switch(
                        checked = style.shadowEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(shadowEnabled = it))
                        }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Subtitle sync: ${com.aritraflix.app.engine.player.VlcOptionsBuilder.formatAudioDelaySeconds(style.delayMs)}", color = Color.White, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(delayMs = (style.delayMs - 100L).coerceAtLeast(-5000L)))
                        }) {
                            Icon(Icons.Rounded.Remove, "Earlier", tint = Color.White)
                        }
                        TextButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(delayMs = 0L))
                        }) {
                            Text("Reset", color = NetflixTextSecondary, fontSize = 11.sp)
                        }
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdate(style.copy(delayMs = (style.delayMs + 100L).coerceAtMost(5000L)))
                        }) {
                            Icon(Icons.Rounded.Add, "Later", tint = Color.White)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = NetflixRed, fontWeight = FontWeight.Bold)
            }
        }
    )
}
