package com.aritraflix.app.ui.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.PlaybackRequest
import com.aritraflix.app.domain.model.StreamSelectionMode
import com.aritraflix.app.ui.components.StreamSelectionBottomSheet
import com.aritraflix.app.ui.theme.ExpressiveDynamicTheme
import com.aritraflix.app.ui.theme.LocalExpressiveColors
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

private val ImdbGold = Color(0xFFF5C518)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    mediaType: MediaType,
    mediaId: String,
    preferredAddonUrl: String?,
    onBack: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
    onOpenItem: ((com.aritraflix.app.domain.model.CatalogItem) -> Unit)? = null,
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var synopsisExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(mediaType, mediaId) {
        viewModel.load(mediaType, mediaId, preferredAddonUrl)
    }

    val artworkUrl = state.details?.backdropUrl ?: state.details?.posterUrl

    ExpressiveDynamicTheme(artworkUrl = artworkUrl, cacheKey = mediaId) {
        val expressive = LocalExpressiveColors.current

        com.aritraflix.app.ui.components.AritraScreenContainer(
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading -> {
                    CircularProgressIndicator(
                        color = expressive.primary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                state.details == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp)
                    ) {
                        Text(
                            text = state.errorMessage ?: "Title unavailable.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onBack,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = expressive.primary,
                                contentColor = expressive.onPrimary
                            )
                        ) {
                            Text("Go Back")
                        }
                    }
                }
                else -> {
                    val details = state.details!!
                    val activeSeasonObj = details.seasons.firstOrNull { it.seasonNumber == state.selectedSeason }
                        ?: details.seasons.firstOrNull()
                    val progress = state.watchProgress
                    val hasResume = progress != null && progress.progressFraction in 0.01f..0.97f
                    val remainingMin = if (progress != null && progress.durationMs > progress.positionMs) {
                        ((progress.durationMs - progress.positionMs) / 60_000L).toInt().coerceAtLeast(1)
                    } else null

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 52.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // 1. Full-Bleed Backdrop Hero
                        item(key = "hero") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(410.dp)
                            ) {
                                com.aritraflix.app.ui.components.AritraPosterImage(
                                    posterUrl = details.backdropUrl ?: details.posterUrl,
                                    backdropUrl = details.posterUrl,
                                    imdbId = details.imdbId,
                                    tmdbId = details.tmdbId,
                                    mediaId = details.id,
                                    contentDescription = details.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.0f to Color.Black.copy(alpha = 0.42f),
                                                0.35f to Color.Transparent,
                                                0.72f to expressive.background.copy(alpha = 0.72f),
                                                1.0f to expressive.background
                                            )
                                        )
                                )
                                // Circular translucent back button
                                Surface(
                                    color = Color.Black.copy(alpha = 0.48f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                    modifier = Modifier
                                        .statusBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .size(42.dp)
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
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // 2. Centered Title Logo & Metadata Block
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 6.dp)
                                ) {
                                    if (!details.logoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = details.logoUrl,
                                            contentDescription = details.title,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth(0.76f)
                                                .height(72.dp)
                                        )
                                    } else {
                                        Text(
                                            text = details.title,
                                            style = MaterialTheme.typography.displaySmall,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    val runtimeLabel = com.aritraflix.app.core.FormatUtils.formatRuntimeMinutes(details.runtimeMinutes)
                                    val metaParts = buildList {
                                        details.year?.let { add("$it") }
                                        runtimeLabel?.let { add(it) }
                                        details.contentRating?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        add(if (details.type == MediaType.SERIES) "Series" else "HD")
                                    }
                                    Text(
                                        text = metaParts.joinToString("  •  "),
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center
                                    )

                                    details.rating?.takeIf { it > 0.0 }?.let { score ->
                                        Spacer(Modifier.height(8.dp))
                                        Surface(
                                            color = Color.White.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                ImdbBadge()
                                                Text(
                                                    text = String.format("%.1f", score),
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Primary Resume Action & Progress Bar
                        item(key = "primary_action") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 14.dp)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val firstEp = if (details.type == MediaType.SERIES) {
                                            activeSeasonObj?.episodes?.firstOrNull()
                                        } else null
                                        viewModel.requestPlay(firstEp, onPlay)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = expressive.primary,
                                        contentColor = expressive.onPrimary
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(vertical = 15.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (hasResume) "Resume" else "Play",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                if (hasResume && progress != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(progress.progressFraction.coerceIn(0.02f, 1f))
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(expressive.primary)
                                            )
                                        }
                                        Text(
                                            text = if (remainingMin != null) "$remainingMin min left" else "${(progress.progressFraction * 100).toInt()}%",
                                            color = NetflixTextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Quick Action Row (5 evenly spaced buttons)
                        item(key = "quick_actions") {
                            val inPlaylist = state.mediaPlaylistIds.isNotEmpty()
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 18.dp)
                            ) {
                                QuickActionItem(
                                    icon = if (state.isWatched) Icons.Rounded.CheckCircle else Icons.Rounded.Visibility,
                                    label = if (state.isWatched) "Watched" else "Watching",
                                    tint = if (state.isWatched) expressive.primary else Color.White,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleWatched()
                                    }
                                )
                                QuickActionItem(
                                    icon = if (inPlaylist) Icons.Rounded.PlaylistAddCheck else Icons.Rounded.PlaylistAdd,
                                    label = "Playlist",
                                    tint = if (inPlaylist) expressive.primary else Color.White,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.openPlaylistSheet()
                                    }
                                )
                                QuickActionItem(
                                    icon = Icons.Rounded.Download,
                                    label = "Download",
                                    onClick = {
                                        Toast.makeText(context, "Offline downloads coming soon", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                QuickActionItem(
                                    icon = Icons.Rounded.Share,
                                    label = "Share",
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Watching ${details.title} on AritraFlix")
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, "Share title")) }
                                    }
                                )
                                QuickActionItem(
                                    icon = Icons.Rounded.Cast,
                                    label = "TV",
                                    onClick = {
                                        Toast.makeText(context, "Select stream to play or cast externally", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        // 5. Expandable Synopsis
                        if (details.description.isNotBlank()) {
                            item(key = "synopsis") {
                                Text(
                                    text = details.description,
                                    color = Color.White.copy(alpha = 0.88f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    lineHeight = 20.sp,
                                    maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                        .animateContentSize()
                                        .clickable { synopsisExpanded = !synopsisExpanded }
                                )
                            }
                        }

                        // Series Seasons & Episodes (preserved cleanly!)
                        if (details.type == MediaType.SERIES && details.seasons.isNotEmpty()) {
                            item(key = "seasons") {
                                Spacer(Modifier.height(18.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(details.seasons, key = { it.seasonNumber }) { season ->
                                        val selected = season.seasonNumber == state.selectedSeason
                                        FilterChip(
                                            selected = selected,
                                            onClick = { viewModel.selectSeason(season.seasonNumber) },
                                            label = { Text("Season ${season.seasonNumber}", fontWeight = FontWeight.SemiBold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = expressive.primary,
                                                selectedLabelColor = expressive.onPrimary,
                                                containerColor = expressive.surfaceContainerHigh,
                                                labelColor = Color.White
                                            )
                                        )
                                    }
                                }
                            }
                            activeSeasonObj?.let { season ->
                                itemsIndexed(
                                    season.episodes,
                                    key = { idx, ep -> "${ep.id}:$idx" }
                                ) { _, ep ->
                                    Surface(
                                        color = expressive.surfaceContainer,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 5.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { viewModel.requestPlay(ep, onPlay) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(104.dp)
                                                    .height(60.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF1A1B22))
                                            ) {
                                                com.aritraflix.app.ui.components.AritraPosterImage(
                                                    posterUrl = ep.thumbnailUrl ?: details.backdropUrl,
                                                    backdropUrl = details.posterUrl,
                                                    imdbId = details.imdbId,
                                                    mediaId = details.id,
                                                    contentDescription = ep.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    null,
                                                    tint = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(26.dp)
                                                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                                        .padding(3.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${ep.codeLabel} · ${ep.title}",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (ep.overview.isNotBlank()) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = ep.overview,
                                                        color = NetflixTextSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 6. Trailers Section
                        if (state.trailers.isNotEmpty()) {
                            item(key = "trailers") {
                                Spacer(Modifier.height(24.dp))
                                SectionHeaderWithCount("Trailers", state.trailers.size)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(state.trailers, key = { it.id }) { trailer ->
                                        Column(
                                            modifier = Modifier
                                                .width(210.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    val yt = Intent(
                                                        Intent.ACTION_VIEW,
                                                        Uri.parse("https://www.youtube.com/watch?v=${trailer.youtubeKey}")
                                                    )
                                                    runCatching { context.startActivity(yt) }
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(expressive.surfaceContainer)
                                            ) {
                                                com.aritraflix.app.ui.components.AritraPosterImage(
                                                    posterUrl = trailer.thumbnailUrl,
                                                    contentDescription = trailer.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.62f),
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(24.dp))
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = trailer.title,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 7. Cast & Crew Section
                        if (details.cast.isNotEmpty()) {
                            item(key = "cast") {
                                Spacer(Modifier.height(24.dp))
                                SectionHeaderWithCount("Cast & Crew", details.cast.size)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        details.cast.take(18),
                                        key = { idx, c -> "${c.name}:$idx" }
                                    ) { _, member ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(80.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .clip(CircleShape)
                                                    .background(expressive.surfaceContainerHigh)
                                            ) {
                                                com.aritraflix.app.ui.components.AritraPosterImage(
                                                    posterUrl = member.profileUrl,
                                                    contentDescription = member.name,
                                                    contentScale = ContentScale.Crop,
                                                    placeholderText = member.name.take(1).uppercase(),
                                                    placeholderBackground = expressive.surfaceContainerHigh,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = member.name,
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (member.role.isNotBlank()) {
                                                Text(
                                                    text = member.role,
                                                    color = NetflixTextSecondary,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 8. Information Grid + Genres + Studios + Streaming Providers + Source Provider
                        item(key = "info_grid") {
                            Spacer(Modifier.height(24.dp))
                            val runtimeFormatted = com.aritraflix.app.core.FormatUtils.formatRuntimeMinutes(details.runtimeMinutes)
                            val directorLabel = if (details.type == MediaType.SERIES) "Creator" else "Director"
                            Surface(
                                color = expressive.surfaceContainer,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text("Information", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        InfoGridCell(
                                            directorLabel,
                                            details.director.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "—",
                                            Modifier.weight(1f)
                                        )
                                        InfoGridCell("Release", details.year?.toString() ?: "—", Modifier.weight(1f))
                                    }
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        InfoGridCell("Runtime", runtimeFormatted ?: "—", Modifier.weight(1f))
                                        InfoGridCell(
                                            "Content Rating",
                                            details.contentRating?.takeIf { it.isNotBlank() } ?: "NR",
                                            Modifier.weight(1f)
                                        )
                                    }
                                    details.rating?.takeIf { it > 0 }?.let { score ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("Rating", color = NetflixTextSecondary, fontSize = 12.sp)
                                            ImdbBadge()
                                            Text(String.format("%.1f / 10", score), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (details.genres.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            details.genres.forEach { genre ->
                                                Surface(
                                                    color = expressive.surfaceContainerHigh,
                                                    shape = RoundedCornerShape(50),
                                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                                ) {
                                                    Text(
                                                        text = genre,
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (details.studios.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("Studio", color = NetflixTextSecondary, fontSize = 11.sp)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                details.studios.forEach { studio ->
                                                    Surface(
                                                        color = Color.White.copy(alpha = 0.08f),
                                                        shape = RoundedCornerShape(10.dp),
                                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                                                    ) {
                                                        Text(
                                                            text = studio,
                                                            color = Color.White,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (details.streamingProviders.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("Streaming on", color = NetflixTextSecondary, fontSize = 11.sp)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                details.streamingProviders.forEach { provider ->
                                                    Surface(
                                                        color = expressive.primaryContainer,
                                                        shape = RoundedCornerShape(50),
                                                        border = BorderStroke(1.dp, expressive.primary.copy(alpha = 0.35f))
                                                    ) {
                                                        Text(
                                                            text = provider,
                                                            color = Color.White,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Source Provider: ${state.sourceProviderName}",
                                        color = NetflixTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        // 9. More Like This Section
                        if (state.similarItems.isNotEmpty()) {
                            item(key = "more_like_this") {
                                Spacer(Modifier.height(24.dp))
                                SectionHeaderWithCount("More like this", state.similarItems.size)
                                // Featured banner card
                                Surface(
                                    color = expressive.primaryContainer,
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, expressive.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                        .padding(bottom = 14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "More like ${details.title}…",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Curated mood & tone matches",
                                                color = Color.White.copy(alpha = 0.78f),
                                                fontSize = 11.sp
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Surface(
                                            color = expressive.primary,
                                            shape = CircleShape,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                    contentDescription = null,
                                                    tint = expressive.onPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        state.similarItems,
                                        key = { idx, item -> "sim:${item.id}:$idx" }
                                    ) { _, sim ->
                                        Column(
                                            modifier = Modifier
                                                .width(136.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    if (onOpenItem != null) {
                                                        onOpenItem(sim)
                                                    } else {
                                                        viewModel.preparePreview(sim)
                                                        viewModel.load(sim.type, sim.id, sim.addonUrl.ifBlank { null })
                                                    }
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(2f / 3f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(expressive.surfaceContainer)
                                            ) {
                                                com.aritraflix.app.ui.components.AritraPosterImage(
                                                    posterUrl = sim.posterUrl,
                                                    backdropUrl = sim.backdropUrl,
                                                    mediaId = sim.id,
                                                    contentDescription = sim.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                sim.rating?.takeIf { it > 0 }?.let { r ->
                                                    Surface(
                                                        color = Color.Black.copy(alpha = 0.72f),
                                                        shape = RoundedCornerShape(50),
                                                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                                                    ) {
                                                        Text(
                                                            text = String.format("%.1f", r),
                                                            color = ImdbGold,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(5.dp))
                                            Text(
                                                text = sim.title,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            sim.year?.let {
                                                Text("$it", color = NetflixTextSecondary, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Stream Selection Sheet (preserved!)
            if (state.showStreamSheet) {
                val sheetTitle = state.activeEpisodeForStreams?.let {
                    "${state.details?.title.orEmpty()} · ${it.codeLabel}"
                } ?: state.details?.title.orEmpty()
                StreamSelectionBottomSheet(
                    title = sheetTitle,
                    streams = state.streams,
                    addonStatuses = state.addonStreamStatuses,
                    isLoading = state.isLoadingStreams,
                    onSelectStream = { stream -> viewModel.selectManualStream(stream, onPlay) },
                    onDismiss = viewModel::dismissStreamSheet
                )
            }

            // Playlist Sheet (preserved!)
            if (state.showPlaylistSheet) {
                com.aritraflix.app.ui.components.AritraAlertDialog(
                    onDismissRequest = viewModel::dismissPlaylistSheet,
                    title = { Text("Save to Playlist", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.playlists.forEach { pl ->
                                val checked = pl.id in state.mediaPlaylistIds
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.toggleInPlaylist(pl.id) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { viewModel.toggleInPlaylist(pl.id) },
                                        colors = CheckboxDefaults.colors(checkedColor = expressive.primary)
                                    )
                                    Text(pl.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                                }
                            }
                            var newListName by remember { mutableStateOf("") }
                            OutlinedTextField(
                                value = newListName,
                                onValueChange = { newListName = it },
                                label = { Text("New playlist") },
                                singleLine = true,
                                colors = com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            TextButton(
                                onClick = {
                                    if (newListName.isNotBlank()) {
                                        viewModel.createPlaylistAndAdd(newListName.trim())
                                        newListName = ""
                                    }
                                }
                            ) {
                                Text("Create & Add", color = expressive.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = viewModel::dismissPlaylistSheet) {
                            Text("Done", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickActionItem(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(5.dp))
        Text(text = label, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionHeaderWithCount(title: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 10.dp)
    ) {
        Text(text = title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Surface(color = Color.White.copy(alpha = 0.1f), shape = RoundedCornerShape(50)) {
            Text(
                text = "$count",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun InfoGridCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, color = NetflixTextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ImdbBadge() {
    Surface(color = ImdbGold, shape = RoundedCornerShape(4.dp)) {
        Text(
            text = "IMDb",
            color = Color.Black,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}
