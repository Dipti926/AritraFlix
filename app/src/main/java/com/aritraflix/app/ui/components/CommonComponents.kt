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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.CatalogItem
import com.aritraflix.app.domain.model.StreamSource
import com.aritraflix.app.domain.model.SubtitleFont
import com.aritraflix.app.domain.model.SubtitleStyle
import com.aritraflix.app.ui.theme.LocalAritraTheme
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary
import com.aritraflix.app.ui.theme.ensureReadableTextColor

@Composable
fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    fillWidth: Boolean = false,
    recentlyAdded: Boolean = false,
    showTitle: Boolean = true,
    showRatingBadge: Boolean = true
) {
    val haptics = com.aritraflix.app.ui.theme.rememberAritraHaptics()
    val tokens = LocalAritraTheme.current
    val isNetflix = tokens.mode == com.aritraflix.app.domain.model.AppThemeMode.NETFLIX_CLASSIC
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.96f
            focused -> 1.04f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "posterScale"
    )
    val cardShape = if (isNetflix) RoundedCornerShape(4.dp) else RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(if (isNetflix) 114.dp else 152.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .clip(cardShape)
            .clickable(interactionSource = interaction, indication = null) {
                haptics.lightTick()
                onClick()
            }
    ) {
        Surface(
            color = tokens.cardBackground,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = cardShape,
            shadowElevation = if (isNetflix || pressed || tokens.isAmoled) 0.dp else 6.dp,
            border = if (isNetflix) {
                if (focused || pressed) BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)) else null
            } else {
                BorderStroke(
                    width = tokens.cardBorderWidthDp.dp,
                    color = if (focused || pressed) tokens.onSurface.copy(alpha = 0.28f) else tokens.cardBorder
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AritraPosterImage(
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    mediaId = item.id,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (focused || pressed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = if (isNetflix) 0.08f else 0.14f))
                    )
                }
                if (showRatingBadge && !isNetflix && item.rating != null && item.rating > 0.0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.74f),
                        contentColor = com.aritraflix.app.ui.theme.WarmGold,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(0.5.dp, com.aritraflix.app.ui.theme.WarmGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(9.dp)
                    ) {
                        Text(
                            text = String.format("%.1f", item.rating),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = com.aritraflix.app.ui.theme.WarmGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (recentlyAdded) {
                    Surface(
                        color = com.aritraflix.app.ui.theme.NetflixDesignSystem.Red,
                        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = "Recently Added",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (progressFraction != null && progressFraction > 0.02f) {
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        color = com.aritraflix.app.ui.theme.NetflixDesignSystem.Red,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(if (isNetflix) 3.dp else 4.dp)
                    )
                }
            }
        }
        if (showTitle) {
            Spacer(Modifier.height(if (isNetflix) 5.dp else 9.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = if (isNetflix) 12.sp else 14.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = if (isNetflix) 1.dp else 4.dp)
            )
            if (!isNetflix) {
                item.year?.let { year ->
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = year.toString(),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    val tokens = LocalAritraTheme.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = "ARITRA",
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            color = tokens.primary
        )
        Text(
            text = "FLIX",
            fontSize = 20.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 1.5.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun HeroGradientOverlay(modifier: Modifier = Modifier) {
    val tokens = LocalAritraTheme.current
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.45f),
                0.35f to Color.Transparent,
                0.70f to tokens.background.copy(alpha = 0.72f),
                1f to tokens.background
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
    val tokens = LocalAritraTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AritraModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Select Stream",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        val hasStreams = st.streamCount > 0
                        val pillBg = if (hasStreams) NetflixGreen.copy(alpha = 0.16f) else tokens.surfaceContainerHigh
                        val pillFg = if (hasStreams) NetflixGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        Surface(
                            color = pillBg,
                            contentColor = pillFg,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                0.5.dp,
                                if (hasStreams) NetflixGreen.copy(alpha = 0.5f) else tokens.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = pillFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (isLoading && streams.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    color = tokens.primary,
                    trackColor = tokens.surfaceContainerHigh,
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
                            color = tokens.primary,
                            trackColor = tokens.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(0.7f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Querying active add-ons…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                streams.isEmpty() -> {
                    Text(
                        text = "No streams returned by your active add-ons. Add a stream add-on in the Add-ons tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            val rowBg = if (tokens.isGlass) tokens.cardBackground else tokens.surfaceContainerHigh
                            AritraSurfaceCard(
                                containerColor = rowBg,
                                borderColor = tokens.cardBorder,
                                shape = RoundedCornerShape(16.dp),
                                onClick = { onSelectStream(stream) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val badgeBg = if (stream.isP2p) tokens.primary else Color(0xFF2B6CB0)
                                        val badgeFg = ensureReadableTextColor(badgeBg)
                                        Surface(
                                            color = badgeBg,
                                            contentColor = badgeFg,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = stream.resolution,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeFg,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stream.sourceAddonName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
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
                                            val httpTint = Color(0xFF7CC4FF)
                                            Icon(Icons.Rounded.Http, null, tint = httpTint, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = "HTTPS",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = httpTint
                                            )
                                        }
                                    }

                                    if (stream.description.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stream.description.replace("\n", " · "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val tokens = LocalAritraTheme.current
    val chipBg = tokens.surfaceContainerLow.copy(alpha = 0.85f)
    val chipFg = ensureReadableTextColor(chipBg, preferredLight = tokens.onSurface, backdropForTranslucent = tokens.surfaceContainerHigh)
    Surface(
        color = chipBg,
        contentColor = chipFg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, tokens.outlineVariant)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(text = label, fontSize = 10.sp, color = chipFg, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun SubtitleCustomizationDialog(
    style: SubtitleStyle,
    onUpdate: (SubtitleStyle) -> Unit,
    onDismiss: () -> Unit,
    applyOnConfirm: Boolean = false,
    onDelayPreview: ((Long) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var draft by remember(style, applyOnConfirm) { mutableStateOf(style) }
    val activeStyle = if (applyOnConfirm) draft else style

    val applyChange: (SubtitleStyle) -> Unit = { next ->
        if (applyOnConfirm) {
            draft = next
        } else {
            onUpdate(next)
        }
    }

    val colorOptions = listOf("#FFFFFF", "#FFE066", "#64D2FF", "#46D369")
    val previewFont = when (activeStyle.fontFamily) {
        SubtitleFont.DEFAULT -> androidx.compose.ui.text.font.FontFamily.Default
        SubtitleFont.SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
        SubtitleFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
        SubtitleFont.MONO -> androidx.compose.ui.text.font.FontFamily.Monospace
    }
    val previewColor = remember(activeStyle.fontColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(activeStyle.fontColorHex)) }.getOrDefault(Color.White)
    }

    val tokens = LocalAritraTheme.current
    val onPrimary = ensureReadableTextColor(tokens.primary)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AritraSurfaceCard(
            containerColor = tokens.modalBackground,
            borderColor = tokens.cardBorder,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 660.dp)
                .heightIn(max = 520.dp)
                .padding(vertical = 12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Subtitle Style",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            applyChange(SubtitleStyle(delayMs = activeStyle.delayMs))
                        }
                    ) {
                        Text("Reset", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }

                // Live plain preview card (crisp outline only — no background box or offset shadow)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFF181C24), Color(0xFF2B3240), Color(0xFF181C24)))
                        )
                ) {
                    Text(
                        text = "Sample subtitle preview",
                        color = previewColor,
                        fontFamily = previewFont,
                        fontWeight = if (activeStyle.isBold) FontWeight.Bold else FontWeight.Medium,
                        fontSize = activeStyle.fontSizeSp.coerceIn(13, 24).sp,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = if (activeStyle.outlineThickness > 0) {
                                androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = androidx.compose.ui.geometry.Offset.Zero,
                                    blurRadius = activeStyle.outlineThickness.toFloat().coerceIn(1f, 3f)
                                )
                            } else null
                        )
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Responsive 2-column layout in landscape (single column on narrow portrait phones)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    val useTwoColumns = maxWidth >= 500.dp
                    val leftColumn: @Composable (Modifier) -> Unit = { colMod ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = colMod
                        ) {
                            Text("Font", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SubtitleFont.entries.forEach { font ->
                                    val selected = activeStyle.fontFamily == font
                                    Surface(
                                        color = if (selected) Color.White else NetflixSurfaceElevated,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                applyChange(activeStyle.copy(fontFamily = font))
                                            }
                                    ) {
                                        Text(
                                            text = font.label,
                                            color = if (selected) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Bold text", color = Color.White, fontSize = 13.sp)
                                Switch(
                                    checked = activeStyle.isBold,
                                    onCheckedChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        applyChange(activeStyle.copy(isBold = it))
                                    }
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Color", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                                colorOptions.forEach { hex ->
                                    val parsed = Color(android.graphics.Color.parseColor(hex))
                                    val selected = activeStyle.fontColorHex.equals(hex, true)
                                    Surface(
                                        color = parsed,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(
                                            if (selected) 3.dp else 1.dp,
                                            if (selected) NetflixRed else Color.White.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                applyChange(activeStyle.copy(fontColorHex = hex))
                                            }
                                    ) {}
                                }
                            }
                        }
                    }

                    val rightColumn: @Composable (Modifier) -> Unit = { colMod ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = colMod
                        ) {
                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Size", color = Color.White, fontSize = 13.sp)
                                    Text("${activeStyle.fontSizeSp} sp", color = NetflixTextSecondary, fontSize = 12.sp)
                                }
                                Slider(
                                    value = activeStyle.fontSizeSp.toFloat(),
                                    onValueChange = { applyChange(activeStyle.copy(fontSizeSp = it.toInt())) },
                                    valueRange = 14f..32f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                                )
                            }

                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Outline thickness", color = Color.White, fontSize = 13.sp)
                                    Text("${activeStyle.outlineThickness}", color = NetflixTextSecondary, fontSize = 12.sp)
                                }
                                Slider(
                                    value = activeStyle.outlineThickness.toFloat(),
                                    onValueChange = { applyChange(activeStyle.copy(outlineThickness = it.toInt())) },
                                    valueRange = 0f..4f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                                )
                            }

                            Column {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Vertical offset", color = Color.White, fontSize = 13.sp)
                                    Text("${activeStyle.verticalOffsetPx} px", color = NetflixTextSecondary, fontSize = 12.sp)
                                }
                                Slider(
                                    value = activeStyle.verticalOffsetPx.toFloat(),
                                    onValueChange = { applyChange(activeStyle.copy(verticalOffsetPx = it.toInt())) },
                                    valueRange = 0f..180f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NetflixRed)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Sync: ${com.aritraflix.app.engine.player.MpvOptionsBuilder.formatAudioDelaySeconds(activeStyle.delayMs)}",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val nextDelay = (activeStyle.delayMs - 100L).coerceAtLeast(-5000L)
                                            onDelayPreview?.invoke(nextDelay)
                                            applyChange(activeStyle.copy(delayMs = nextDelay))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, "Earlier", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    TextButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDelayPreview?.invoke(0L)
                                            applyChange(activeStyle.copy(delayMs = 0L))
                                        }
                                    ) {
                                        Text("0s", color = NetflixTextSecondary, fontSize = 11.sp)
                                    }
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val nextDelay = (activeStyle.delayMs + 100L).coerceAtMost(5000L)
                                            onDelayPreview?.invoke(nextDelay)
                                            applyChange(activeStyle.copy(delayMs = nextDelay))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, "Later", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (useTwoColumns) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            leftColumn(Modifier.weight(1f))
                            rightColumn(Modifier.weight(1f))
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            leftColumn(Modifier.fillMaxWidth())
                            rightColumn(Modifier.fillMaxWidth())
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Footer buttons
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (applyOnConfirm) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onUpdate(draft)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = onPrimary
                            ),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Apply", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = onPrimary
                            ),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
