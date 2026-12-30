package com.aritraflix.app.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.aritraflix.app.domain.model.LibraryFilter
import com.aritraflix.app.domain.model.LibraryStats
import com.aritraflix.app.domain.model.MediaType
import com.aritraflix.app.domain.model.Playlist
import com.aritraflix.app.domain.usecase.LibraryStatsCalculator
import com.aritraflix.app.ui.theme.NetflixBg
import com.aritraflix.app.ui.theme.NetflixDivider
import com.aritraflix.app.ui.theme.NetflixGreen
import com.aritraflix.app.ui.theme.NetflixRed
import com.aritraflix.app.ui.theme.NetflixSurface
import com.aritraflix.app.ui.theme.NetflixSurfaceElevated
import com.aritraflix.app.ui.theme.NetflixTextSecondary

@Composable
fun LibraryScreen(
    onOpenDetail: (MediaType, String, String?) -> Unit,
    onOpenItem: ((com.aritraflix.app.domain.model.CatalogItem) -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    val connectedNames = state.connectedAccounts.filter { it.isConnected }.map { it.provider.displayName }

    com.aritraflix.app.ui.components.AritraScreenContainer(
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // My AritraFlix (My Netflix) Header
            item(key = "header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "My AritraFlix",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = com.aritraflix.app.ui.theme.NetflixDesignSystem.ControlCharcoal,
                                shape = com.aritraflix.app.ui.theme.NetflixDesignSystem.ButtonShape,
                                modifier = Modifier
                                    .clip(com.aritraflix.app.ui.theme.NetflixDesignSystem.ButtonShape)
                                    .clickable(enabled = !state.isSyncing) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.syncNow()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    if (state.isSyncing) {
                                        CircularProgressIndicator(
                                            color = NetflixRed,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Sync, "Sync", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(5.dp))
                                    Text("Sync", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Surface(
                                color = NetflixRed,
                                shape = com.aritraflix.app.ui.theme.NetflixDesignSystem.ButtonShape,
                                modifier = Modifier
                                    .clip(com.aritraflix.app.ui.theme.NetflixDesignSystem.ButtonShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.showCreatePlaylistDialog(true)
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, "New playlist", tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("List", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    // Centered My Netflix profile tile
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(NetflixRed)
                    ) {
                        com.aritraflix.app.ui.theme.NetflixMonogramA(size = 38.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (connectedNames.isNotEmpty()) {
                            "Synced with ${connectedNames.joinToString(" & ")} + Local"
                        } else {
                            "Local Library · Connect Trakt or Simkl in Settings"
                        },
                        fontSize = 12.sp,
                        color = com.aritraflix.app.ui.theme.NetflixDesignSystem.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    state.syncMessage?.let { msg ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = com.aritraflix.app.ui.theme.NetflixDesignSystem.SurfaceDark,
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, NetflixGreen.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = NetflixGreen,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = viewModel::clearSyncMessage,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, "Dismiss", tint = NetflixTextSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Watch Stats Dashboard
            item(key = "stats") {
                WatchStatsCard(
                    stats = state.stats,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Category filter pills (crisp outlined Netflix pills)
            item(key = "filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LibraryFilter.entries) { filter ->
                        val selected = state.filter == filter
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectFilter(filter)
                            },
                            label = {
                                Text(
                                    filter.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = Color.Black,
                                containerColor = Color.Transparent,
                                labelColor = Color.White
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (selected) Color.White else com.aritraflix.app.ui.theme.NetflixDesignSystem.ChipBorder
                            ),
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }

            // Playlists section
            if (state.filter == LibraryFilter.ALL || state.filter == LibraryFilter.PLAYLISTS) {
                item(key = "playlists_header") {
                    SectionHeader(
                        title = "Playlists",
                        count = state.playlists.size
                    )
                }
                item(key = "playlists_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.playlists, key = { it.id }) { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.openPlaylist(playlist.id)
                                },
                                onDelete = if (!playlist.isDefault) {
                                    { viewModel.deletePlaylist(playlist.id) }
                                } else null
                            )
                        }
                    }
                }
            }

            // Currently Watching section
            if (state.filter == LibraryFilter.ALL || state.filter == LibraryFilter.WATCHING) {
                item(key = "watching_header") {
                    SectionHeader(
                        title = "Currently Watching",
                        count = state.currentlyWatching.size
                    )
                }
                if (state.currentlyWatching.isEmpty()) {
                    item(key = "watching_empty") {
                        EmptyHintCard(
                            text = "Titles you're in the middle of watching will appear here.",
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    item(key = "watching_row") {
                        TitleCarouselRow(
                            entries = state.currentlyWatching,
                            onOpenDetail = onOpenDetail
                        )
                    }
                }
            }

            // Completed section
            if (state.filter == LibraryFilter.ALL || state.filter == LibraryFilter.COMPLETED) {
                item(key = "completed_header") {
                    SectionHeader(
                        title = "Completed",
                        count = state.completedTitles.size
                    )
                }
                if (state.completedTitles.isEmpty()) {
                    item(key = "completed_empty") {
                        EmptyHintCard(
                            text = "Finished movies and series will appear here once watched.",
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    item(key = "completed_row") {
                        TitleCarouselRow(
                            entries = state.completedTitles,
                            onOpenDetail = onOpenDetail
                        )
                    }
                }
            }

            // Movies section
            if (state.filter == LibraryFilter.ALL || state.filter == LibraryFilter.MOVIES) {
                if (state.allMovies.isNotEmpty() || state.filter == LibraryFilter.MOVIES) {
                    item(key = "movies_header") {
                        SectionHeader(title = "Movies Played", count = state.allMovies.size)
                    }
                    if (state.allMovies.isEmpty()) {
                        item(key = "movies_empty") {
                            EmptyHintCard("No movies played yet.", modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    } else {
                        item(key = "movies_row") {
                            TitleCarouselRow(entries = state.allMovies, onOpenDetail = onOpenDetail)
                        }
                    }
                }
            }

            // Series section
            if (state.filter == LibraryFilter.ALL || state.filter == LibraryFilter.SERIES) {
                if (state.allSeries.isNotEmpty() || state.filter == LibraryFilter.SERIES) {
                    item(key = "series_header") {
                        SectionHeader(title = "Series Played", count = state.allSeries.size)
                    }
                    if (state.allSeries.isEmpty()) {
                        item(key = "series_empty") {
                            EmptyHintCard("No series played yet.", modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    } else {
                        item(key = "series_row") {
                            TitleCarouselRow(entries = state.allSeries, onOpenDetail = onOpenDetail)
                        }
                    }
                }
            }
        }

        // Create Playlist Dialog
        if (state.showCreatePlaylistDialog) {
            var name by remember { mutableStateOf("") }
            var desc by remember { mutableStateOf("") }
            val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
            val onPrimary = com.aritraflix.app.ui.theme.ensureReadableTextColor(tokens.primary)
            com.aritraflix.app.ui.components.AritraAlertDialog(
                onDismissRequest = { viewModel.showCreatePlaylistDialog(false) },
                title = { Text("New Playlist", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Created in your Nuvio Library and synced automatically to Trakt when connected.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Playlist name") },
                            singleLine = true,
                            colors = com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            label = { Text("Description (optional)") },
                            singleLine = true,
                            colors = com.aritraflix.app.ui.components.aritraOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showCreatePlaylistDialog(false) }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (name.isNotBlank()) viewModel.createPlaylist(name, desc)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Open Playlist Items Dialog
        val opened = state.playlists.firstOrNull { it.id == state.openedPlaylistId }
        if (opened != null) {
            val tokens = com.aritraflix.app.ui.theme.LocalAritraTheme.current
            com.aritraflix.app.ui.components.AritraAlertDialog(
                onDismissRequest = { viewModel.openPlaylist(null) },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opened.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                            Text("${opened.items.size} items", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                        if (!opened.isDefault) {
                            IconButton(onClick = { viewModel.deletePlaylist(opened.id) }) {
                                Icon(Icons.Rounded.Delete, "Delete playlist", tint = tokens.primary)
                            }
                        }
                    }
                },
                text = {
                    if (opened.items.isEmpty()) {
                        Text(
                            "No titles yet. Open any movie or series and tap the playlist icon to add it here.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(280.dp)
                        ) {
                            items(opened.items, key = { it.mediaId }) { item ->
                                Surface(
                                    color = tokens.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.openPlaylist(null)
                                            if (onOpenItem != null) {
                                                onOpenItem(
                                                    com.aritraflix.app.domain.model.CatalogItem(
                                                        id = item.mediaId,
                                                        type = item.mediaType,
                                                        title = item.title,
                                                        posterUrl = item.posterUrl,
                                                        backdropUrl = item.backdropUrl,
                                                        year = item.year,
                                                        rating = item.rating,
                                                        genres = item.genres
                                                    )
                                                )
                                            } else {
                                                onOpenDetail(item.mediaType, item.mediaId, null)
                                            }
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        com.aritraflix.app.ui.components.AritraPosterImage(
                                            posterUrl = item.posterUrl,
                                            backdropUrl = item.backdropUrl,
                                            imdbId = item.imdbId,
                                            tmdbId = item.tmdbId,
                                            mediaId = item.mediaId,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            placeholderIcon = if (item.mediaType == MediaType.SERIES) Icons.Rounded.Tv else Icons.Rounded.Movie,
                                            placeholderIconSize = 20.dp,
                                            modifier = Modifier
                                                .width(42.dp)
                                                .height(60.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                buildString {
                                                    append(item.mediaType.displayLabel)
                                                    item.year?.let { append(" · $it") }
                                                },
                                                color = NetflixTextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(onClick = { viewModel.removeItemFromPlaylist(opened.id, item.mediaId) }) {
                                            Icon(Icons.Rounded.Close, "Remove", tint = NetflixTextSecondary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.openPlaylist(null) }) {
                        Text("Close", color = NetflixRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
private fun WatchStatsCard(stats: LibraryStats, modifier: Modifier = Modifier) {
    Surface(
        color = NetflixSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Your Watch Stats",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            // 2x2 KPI tiles
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiTile(
                    icon = Icons.Rounded.Schedule,
                    value = LibraryStatsCalculator.formatWatchHours(stats.totalWatchTimeMs),
                    label = "Watched",
                    modifier = Modifier.weight(1f)
                )
                StatKpiTile(
                    icon = Icons.Rounded.CheckCircle,
                    value = "${stats.totalTitlesFinished}",
                    label = "Finished Titles",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiTile(
                    icon = Icons.Rounded.Tv,
                    value = "${stats.seriesFinished}",
                    label = "Series Finished",
                    modifier = Modifier.weight(1f)
                )
                StatKpiTile(
                    icon = Icons.Rounded.Hd,
                    value = stats.topQuality,
                    label = "Top Quality",
                    modifier = Modifier.weight(1f)
                )
            }

            // Favorite Genres breakdown
            if (stats.favoriteGenres.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Favorite Genres", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    stats.favoriteGenres.take(4).forEach { g ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(g.genre, color = NetflixTextSecondary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(104.dp))
                            LinearProgressIndicator(
                                progress = { g.shareFraction },
                                color = NetflixRed,
                                trackColor = Color.White.copy(alpha = 0.1f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("${g.count}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Quality breakdown (4K / 1080p / 720p / 480p)
            if (stats.qualityBreakdown.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Quality Breakdown", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    stats.qualityBreakdown.forEach { q ->
                        val pct = (q.shareFraction * 100).toInt()
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(q.quality, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
                            LinearProgressIndicator(
                                progress = { q.shareFraction.coerceIn(0f, 1f) },
                                color = if (q.quality == "4K") NetflixGreen else NetflixRed,
                                trackColor = Color.White.copy(alpha = 0.1f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("$pct%", color = NetflixTextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = NetflixSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(icon, null, tint = NetflixRed, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(value, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1)
                Text(label, color = NetflixTextSecondary, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count",
            color = NetflixTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        color = NetflixSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .width(185.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PlaylistPlay, null, tint = NetflixRed, modifier = Modifier.size(22.dp))
                Spacer(Modifier.weight(1f))
                if (playlist.traktListId != null || playlist.isDefault) {
                    Surface(color = NetflixGreen.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                        Text(
                            text = if (playlist.traktListId != null) "Trakt" else "Synced",
                            color = NetflixGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                } else if (onDelete != null) {
                    Icon(
                        Icons.Rounded.Delete,
                        "Delete",
                        tint = NetflixTextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onDelete)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = playlist.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${playlist.items.size} title${if (playlist.items.size == 1) "" else "s"}",
                color = NetflixTextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun TitleCarouselRow(
    entries: List<LibraryTitleEntry>,
    onOpenDetail: (MediaType, String, String?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(entries, key = { "${it.mediaType.apiValue}:${it.mediaId}" }) { entry ->
            Column(
                modifier = Modifier
                    .width(118.dp)
                    .clickable { onOpenDetail(entry.mediaType, entry.mediaId, null) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NetflixSurfaceElevated)
                ) {
                    com.aritraflix.app.ui.components.AritraPosterImage(
                        posterUrl = entry.posterUrl,
                        mediaId = entry.mediaId,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        placeholderIcon = if (entry.mediaType == MediaType.SERIES) Icons.Rounded.Tv else Icons.Rounded.Movie,
                        placeholderIconSize = 30.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    entry.qualityLabel?.takeIf { it.isNotBlank() && it != "Other" }?.let { q ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = q,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (entry.isCompleted) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            "Watched",
                            tint = NetflixGreen,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    } else if (entry.progressFraction > 0.01f) {
                        LinearProgressIndicator(
                            progress = { entry.progressFraction },
                            color = NetflixRed,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(4.dp)
                        )
                        Icon(
                            Icons.Rounded.PlayArrow,
                            null,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(28.dp)
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.title,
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

@Composable
private fun EmptyHintCard(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = NetflixSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = NetflixTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        )
    }
}
